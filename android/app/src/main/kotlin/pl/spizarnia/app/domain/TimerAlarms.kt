package pl.spizarnia.app.domain

import pl.spizarnia.app.model.PrepAhead

/**
 * When the cooking timers must make a sound, and when the phone must be woken for that (plan §B4).
 * Pure: the clock is always an argument, so the alarm receiver, the foreground service and the
 * in-app alert all agree on the same answer.
 */
object TimerAlarms {
  /** A ring nobody reacts to stops after this long; the timer stays "finished" in the dock. */
  const val RING_DURATION_MS = 5 * 60_000L

  /**
   * When the current ring of [t] began: its end, or the reminder at the range maximum once that
   * moment has passed too. Null while the timer still counts down or is paused.
   */
  fun ringStartedAt(t: CookingTimer, now: Long): Long? {
    if (!CookingTimers.isFinished(t, now)) return null
    val reminder = t.reminderAtEpochMs
    return if (reminder != null && now >= reminder) reminder else t.endsAtEpochMs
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

  /** The foreground service runs while a timer counts down (not paused) or rings. */
  fun needsService(session: CookingSessionState?, now: Long): Boolean =
    session?.timers.orEmpty().any { t ->
      !t.isPaused && (!CookingTimers.isFinished(t, now) || isRinging(t, now))
    }

  /**
   * What the ongoing notification shows: the timer that rings next (a ringing one first), and how
   * many other timers are active besides it. Null when nothing counts down or rings.
   */
  fun ongoingFocus(session: CookingSessionState?, now: Long): OngoingFocus? {
    val timers = session?.timers.orEmpty()
    val ringingNow = ringing(session, now)
    val counting = timers
      .filter { !it.isPaused && !CookingTimers.isFinished(it, now) }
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

  /** When "Remind me in N h" should ring: now plus the longest lead time. */
  fun reminderAt(items: List<PrepAhead>, now: Long): Long? =
    leadMinutes(items)?.let { now + it * 60_000L }
}
