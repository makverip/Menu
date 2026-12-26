package pl.spizarnia.app.domain

import java.time.LocalTime
import pl.spizarnia.app.model.PrepAhead

/**
 * When the cooking timers must make a sound, and when the phone must be woken for that (plan §B4).
 * Pure: the clock is always an argument, so the alarm receiver, the foreground service and the
 * in-app alert all agree on the same answer.
 */
object TimerAlarms {
  /** A ring nobody reacts to stops after this long; the timer stays "finished" in the dock. */
  const val RING_DURATION_MS = 5 * 60_000L

  /** The dish of a timer that ended longer ago is long done, one way or the other. */
  private const val WORTH_TELLING_MS = 6 * 60 * 60_000L

  /**
   * When the current ring of [t] began: its end, or the reminder at the range maximum once that
   * moment has passed too. Null while the timer still counts down or is paused.
   */
  fun ringStartedAt(t: CookingTimer, now: Long): Long? {
    if (!CookingTimers.isFinished(t, now)) return null
    val reminder = t.reminderAtEpochMs
    return if (reminder != null && now >= reminder) maxOf(reminder, t.endsAtEpochMs) else t.endsAtEpochMs
  }

  /** One ring of one timer: a timer that rings again (+1 min, the range maximum) has another key. */
  fun ringKey(t: CookingTimer, ringStart: Long): String = "${t.id}@$ringStart"

  /** The rings that have begun, silent ones too, by [ringKey]. */
  fun begun(session: CookingSessionState?, now: Long): Map<String, CookingTimer> =
    session?.timers.orEmpty().mapNotNull { t -> ringStartedAt(t, now)?.let { ringKey(t, it) to t } }.toMap()

  /**
   * Timers whose ring is over although nobody was told ([told] holds the keys of the rings that were
   * shown): the phone woke up too late, or was off. Worth one "ended N min ago", not hours later.
   */
  fun missed(session: CookingSessionState?, now: Long, told: Set<String>): Map<String, CookingTimer> =
    begun(session, now).filter { (key, t) ->
      key !in told && !isRinging(t, now) && now - ringStartedAt(t, now)!! < WORTH_TELLING_MS
    }

  /** True while [t] rings: finished, and its ring started less than [RING_DURATION_MS] ago. */
  fun isRinging(t: CookingTimer, now: Long): Boolean {
    val start = ringStartedAt(t, now) ?: return false
    return now < start + RING_DURATION_MS
  }

  /** The ring is the "check if it's done" one at the maximum of a range ("8–10 min"). */
  fun isReminderRing(t: CookingTimer, now: Long): Boolean {
    if (t.isReminder) return true
    val reminder = t.reminderAtEpochMs ?: return false
    return !t.isPaused && now >= reminder
  }

  /** Timers ringing now, the one that started ringing first first (one alert at a time). */
  fun ringing(session: CookingSessionState?, now: Long): List<CookingTimer> =
    session?.timers.orEmpty()
      .filter { isRinging(it, now) }
      .sortedBy { ringStartedAt(it, now) }

  /**
   * The next moment something changes for the alarms: a timer ends, a range reaches its maximum,
   * or a ring times out (so its notification is withdrawn and the service can stop). Null when
   * nothing is pending: no alarm is needed. Paused timers never wake the phone.
   */
  fun nextWakeUp(session: CookingSessionState?, now: Long): Long? =
    session?.timers.orEmpty()
      .asSequence()
      .filterNot { it.isPaused }
      .flatMap { t ->
        val reminder = t.reminderAtEpochMs
        sequenceOf(
          t.endsAtEpochMs,
          t.endsAtEpochMs + RING_DURATION_MS,
          reminder,
          reminder?.plus(RING_DURATION_MS)
        ).filterNotNull()
      }
      .filter { it > now }
      .minOrNull()

  /** [t] has rung at the minimum of a range and will ring again at its maximum. */
  private fun isBetweenRings(t: CookingTimer, now: Long): Boolean =
    !t.isPaused && CookingTimers.isFinished(t, now) && (t.reminderAtEpochMs ?: 0L) > now

  /** The foreground service runs while a timer counts down (not paused), rings or has a second ring ahead. */
  fun needsService(session: CookingSessionState?, now: Long): Boolean =
    session?.timers.orEmpty().any { t ->
      !t.isPaused && (!CookingTimers.isFinished(t, now) || isRinging(t, now) || isBetweenRings(t, now))
    }

  /**
   * What the ongoing notification shows: the timer that rings next (a ringing one first), and how
   * many other timers are active besides it. Null when nothing counts down or rings. A range between
   * its two rings counts down to the second one.
   */
  fun ongoingFocus(session: CookingSessionState?, now: Long): OngoingFocus? {
    val timers = session?.timers.orEmpty()
    val ringingNow = ringing(session, now)
    val counting = timers
      .filter { it !in ringingNow }
      .mapNotNull { t ->
        when {
          isBetweenRings(t, now) -> t.copy(endsAtEpochMs = t.reminderAtEpochMs!!)
          t.isPaused || CookingTimers.isFinished(t, now) -> null
          else -> t
        }
      }
      .sortedBy { it.endsAtEpochMs }
    val focus = ringingNow.firstOrNull() ?: counting.firstOrNull() ?: return null
    val active = (ringingNow + counting + timers.filter { it.isPaused }).distinctBy { it.id }
    return OngoingFocus(timer = focus, ringing = focus in ringingNow, others = active.size - 1)
  }
}

/** The ongoing notification's subject: [timer], whether it [ringing], and the [others] still active. */
data class OngoingFocus(val timer: CookingTimer, val ringing: Boolean, val others: Int)

/** "Prepare ahead" (soak, marinate overnight): when to remind the cook that the dish can be made. */
object PrepAheadPlan {
  /** The longest lead time among the items, in minutes; null when there is nothing to prepare. */
  fun leadMinutes(items: List<PrepAhead>): Int? =
    items.maxOfOrNull { it.minutesBefore }?.takeIf { it > 0 }

  /**
   * When "Remind me in N h" should come: now plus the longest lead time, but not at night. Beans put
   * to soak at five in the evening are not worth waking anyone at three: the morning is soon enough.
   */
  fun reminder(items: List<PrepAhead>, now: Long, localNow: LocalTime): PrepReminder? =
    leadMinutes(items)?.let { awake(now + it * 60_000L, now, localNow) }

  /** [at], or the next morning when it falls into the night. [localNow] is what the clock shows at [now]. */
  fun awake(at: Long, now: Long, localNow: LocalTime): PrepReminder {
    val sinceMidnight = localNow.toSecondOfDay() + (at - now) / 1000
    val ofDay = sinceMidnight.mod(DAY_SEC)
    val shift = when {
      ofDay < MORNING_SEC -> MORNING_SEC - ofDay
      ofDay >= NIGHT_SEC -> DAY_SEC - ofDay + MORNING_SEC
      else -> 0L
    }
    val moved = sinceMidnight + shift
    val minute = (moved.mod(DAY_SEC) / 60).toInt()
    return PrepReminder(at + shift * 1000, minute / 60, minute % 60, moved.floorDiv(DAY_SEC).toInt())
  }

  private const val DAY_SEC = 24 * 3600L
  private const val MORNING_SEC = 8 * 3600L
  private const val NIGHT_SEC = 22 * 3600L
}

/** A "prepare ahead" reminder: the moment, and how the cook reads it ("tomorrow at 8:00"). */
data class PrepReminder(val at: Long, val hour: Int, val minute: Int, val inDays: Int) {
  val clock: String get() = "$hour:${minute.toString().padStart(2, '0')}"
}

/** The reminders that wait, recipe id → moment, kept in the settings: the system forgets its alarms on a restart. */
object PrepReminders {
  const val KEY = "prep_reminders"

  fun encode(reminders: Map<String, Long>): String = reminders.entries.joinToString("\n") { "${it.value} ${it.key}" }

  fun decode(raw: String): Map<String, Long> = raw.lineSequence().mapNotNull { line ->
    val at = line.substringBefore(' ').toLongOrNull() ?: return@mapNotNull null
    line.substringAfter(' ', "").takeIf { it.isNotBlank() }?.let { it to at }
  }.toMap()
}
