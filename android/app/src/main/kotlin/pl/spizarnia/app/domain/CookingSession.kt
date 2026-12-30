package pl.spizarnia.app.domain

import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import pl.spizarnia.app.model.AppLanguage

/**
 * One kitchen timer. Time is kept as an absolute [endsAtEpochMs] (or [pausedRemainingMs] while
 * paused), so the remaining time is always recomputed from the clock: rotation, a phone call or
 * process death cannot make it drift.
 */
@Serializable
data class CookingTimer(
  val id: String,
  /** The step it belongs to ([pl.spizarnia.app.domain.StepView.id]) and that step's index. */
  val stepId: String,
  val stepIndex: Int,
  val labelPl: String = "",
  val labelUk: String = "",
  val endsAtEpochMs: Long,
  /** Non-null while paused: what was left when it was paused. */
  val pausedRemainingMs: Long? = null,
  /** For a range ("8–10 min"): when the timer rings at the minimum, it rings again at this time. */
  val reminderAtEpochMs: Long? = null,
  /** True once the minimum has rung and the timer now counts to the reminder at the maximum. */
  val isReminder: Boolean = false,
  /** The step runs on its own (simmering): shown as "W tle: …" on later steps. */
  val background: Boolean = false
) {
  val isPaused: Boolean get() = pausedRemainingMs != null
  fun label(lang: AppLanguage): String = lang.pick(labelPl, labelUk)
}

/** The cooking mode's single active session (the `cooking_session` row). */
@Serializable
data class CookingSessionState(
  val recipeId: String,
  val servings: Int,
  /** Pager page: 0 = "Przygotuj", 1..n = steps, n + 1 = finish. */
  val stepIndex: Int = 0,
  val startedAt: Long,
  val timers: List<CookingTimer> = emptyList(),
  val updatedAt: Long = startedAt
)

/**
 * How long a session has sat idle. When nothing counts down any more and nobody has touched it for
 * hours, the cook is long done (or gave up): the mode must not jump on screen at the next start
 * with a timer "overdue by 10 hours". Pure: the clock is an argument.
 */
object CookingSessionAge {
  /** Idle this long: the mode no longer reopens by itself and long-finished timers are dropped. */
  const val STALE_AFTER_MS = 6 * 60 * 60_000L

  /** Idle this long: the session is gone (nothing is deducted; the dish can be cooked anew). */
  const val EXPIRE_AFTER_MS = 24 * 60 * 60_000L

  enum class Freshness { ACTIVE, STALE, EXPIRED }

  /**
   * The last moment something happened: a change by the cook ([CookingSessionState.updatedAt]) or
   * a timer ending or reminding. A timer that still counts down lies in the future, so the session
   * stays active however long the timer is. Paused timers do not count: the pause is a change.
   */
  fun lastActivityAt(session: CookingSessionState): Long {
    var last = session.updatedAt
    for (t in session.timers) {
      if (t.isPaused) continue
      last = maxOf(last, t.endsAtEpochMs, t.reminderAtEpochMs ?: Long.MIN_VALUE)
    }
    return last
  }

  fun freshness(session: CookingSessionState, now: Long): Freshness {
    val idle = now - lastActivityAt(session)
    return when {
      idle >= EXPIRE_AFTER_MS -> Freshness.EXPIRED
      idle >= STALE_AFTER_MS -> Freshness.STALE
      else -> Freshness.ACTIVE
    }
  }

  /**
   * The session without the timers that rang long ago (paused ones stay). [CookingSessionState.updatedAt]
   * is kept on purpose, so tidying never makes a stale session look fresh and it still expires on time.
   */
  fun withoutFinishedTimers(session: CookingSessionState, now: Long): CookingSessionState {
    val kept = session.timers.filterNot { CookingTimers.isFinished(it, now) }
    return if (kept.size == session.timers.size) session else session.copy(timers = kept)
  }
}

/**
 * Pure state machine of the cooking timers: start, pause, resume, add time, dismiss, and the
 * "finished" queue for alerts. Every function takes the clock as an argument.
 */
object CookingTimers {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val listSerializer = ListSerializer(CookingTimer.serializer())

  fun encode(timers: List<CookingTimer>): String = json.encodeToString(listSerializer, timers)

  fun decode(raw: String): List<CookingTimer> =
    runCatching { json.decodeFromString(listSerializer, raw.ifBlank { "[]" }) }.getOrDefault(emptyList())

  /** Id of a step's timer: the step id, with "#n" for the second and later timers of a text step. */
  fun timerId(stepId: String, timerIndex: Int): String = if (timerIndex == 0) stepId else "$stepId#$timerIndex"

  fun newSession(recipeId: String, servings: Int, now: Long): CookingSessionState =
    CookingSessionState(recipeId = recipeId, servings = servings.coerceAtLeast(1), startedAt = now, updatedAt = now)

  /**
   * Starts a timer of [minSec] (rings at the minimum; for a range up to [maxSec] it reminds again
   * at the maximum). Starting a step's timer again replaces the running one of the same [timerId].
   */
  fun start(
    session: CookingSessionState,
    timerId: String,
    stepId: String,
    stepIndex: Int,
    minSec: Int,
    maxSec: Int = minSec,
    labelPl: String = "",
    labelUk: String = "",
    background: Boolean = false,
    now: Long
  ): CookingSessionState {
    val min = minSec.coerceAtLeast(1)
    val timer = CookingTimer(
      id = timerId,
      stepId = stepId,
      stepIndex = stepIndex,
      labelPl = labelPl,
      labelUk = labelUk,
      endsAtEpochMs = now + min * 1000L,
      reminderAtEpochMs = if (maxSec > min) now + maxSec * 1000L else null,
      background = background
    )
    return session.copy(timers = session.timers.filterNot { it.id == timerId } + timer, updatedAt = now)
  }

  fun remainingMs(timer: CookingTimer, now: Long): Long =
    timer.pausedRemainingMs ?: (timer.endsAtEpochMs - now)

  fun isFinished(timer: CookingTimer, now: Long): Boolean = !timer.isPaused && now >= timer.endsAtEpochMs

  /** Timers that have rung and wait for "Stop" / "+1 min", the earliest first (one alert at a time). */
  fun finished(session: CookingSessionState?, now: Long): List<CookingTimer> =
    session?.timers.orEmpty().filter { isFinished(it, now) }.sortedBy { it.endsAtEpochMs }

  fun running(session: CookingSessionState?, now: Long): List<CookingTimer> =
    session?.timers.orEmpty().filterNot { isFinished(it, now) }

  fun pause(session: CookingSessionState, timerId: String, now: Long): CookingSessionState =
    update(session, timerId, now) { t ->
      if (t.isPaused || isFinished(t, now)) t
      else t.copy(
        pausedRemainingMs = (t.endsAtEpochMs - now).coerceAtLeast(0L),
        reminderAtEpochMs = t.reminderAtEpochMs?.let { it - now }
      )
    }

  fun resume(session: CookingSessionState, timerId: String, now: Long): CookingSessionState =
    update(session, timerId, now) { t ->
      val left = t.pausedRemainingMs ?: return@update t
      // While paused the reminder is kept relative to the pause, so it moves with the timer.
      t.copy(
        pausedRemainingMs = null,
        endsAtEpochMs = now + left,
        reminderAtEpochMs = t.reminderAtEpochMs?.let { now + it }
      )
    }

  /** "+1 min": a running timer gets longer; a finished one starts again from now. */
  fun addTime(session: CookingSessionState, timerId: String, deltaMs: Long, now: Long): CookingSessionState =
    update(session, timerId, now) { t ->
      when {
        // While paused both times are counted from the pause, see [pause].
        t.isPaused -> (t.pausedRemainingMs!! + deltaMs).let { left ->
          t.copy(pausedRemainingMs = left, reminderAtEpochMs = t.reminderAtEpochMs?.takeIf { it > left })
        }
        isFinished(t, now) -> t.copy(endsAtEpochMs = now + deltaMs, reminderAtEpochMs = null)
        // Longer than the range's maximum: there is only one moment left to ring at.
        else -> (t.endsAtEpochMs + deltaMs).let { end ->
          t.copy(endsAtEpochMs = end, reminderAtEpochMs = t.reminderAtEpochMs?.takeIf { it > end })
        }
      }
    }

  /**
   * "Stop": a range timer that rang at its minimum goes on to remind at the maximum; any other
   * timer is removed.
   */
  fun dismiss(session: CookingSessionState, timerId: String, now: Long): CookingSessionState {
    val t = session.timers.firstOrNull { it.id == timerId } ?: return session
    val reminder = t.reminderAtEpochMs
    val next = if (!t.isPaused && reminder != null && reminder > now) {
      session.timers.map {
        if (it.id == timerId) it.copy(endsAtEpochMs = reminder, reminderAtEpochMs = null, isReminder = true) else it
      }
    } else {
      session.timers.filterNot { it.id == timerId }
    }
    return session.copy(timers = next, updatedAt = now)
  }

  /** Removes the timer whatever its state (the cook cancels it on its step). */
  fun cancel(session: CookingSessionState, timerId: String, now: Long): CookingSessionState =
    session.copy(timers = session.timers.filterNot { it.id == timerId }, updatedAt = now)

  fun withStep(session: CookingSessionState, stepIndex: Int, now: Long): CookingSessionState =
    if (session.stepIndex == stepIndex) session else session.copy(stepIndex = stepIndex.coerceAtLeast(0), updatedAt = now)

  /** The phone's clock was moved by [byMs]: the timers move with it and keep what was left. */
  fun movedBy(session: CookingSessionState, byMs: Long): CookingSessionState = session.copy(
    startedAt = session.startedAt + byMs,
    updatedAt = session.updatedAt + byMs,
    timers = session.timers.map { t ->
      if (t.isPaused) t
      else t.copy(endsAtEpochMs = t.endsAtEpochMs + byMs, reminderAtEpochMs = t.reminderAtEpochMs?.plus(byMs))
    }
  )

  /** Servings change rescales amounts only: timers keep running untouched. */
  fun withServings(session: CookingSessionState, servings: Int, now: Long): CookingSessionState =
    session.copy(servings = servings.coerceIn(1, 99), updatedAt = now)

  /** "12:30", "1:05:00", "-0:05" (overtime) for the dock and the big button. */
  fun formatClock(ms: Long): String {
    val negative = ms < 0
    val totalSec = if (negative) (-ms + 999) / 1000 else (ms + 999) / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    val body = if (h > 0) {
      String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
      String.format(Locale.ROOT, "%d:%02d", m, s)
    }
    return if (negative) "-$body" else body
  }

  private inline fun update(
    session: CookingSessionState,
    timerId: String,
    now: Long,
    change: (CookingTimer) -> CookingTimer
  ): CookingSessionState {
    if (session.timers.none { it.id == timerId }) return session
    return session.copy(timers = session.timers.map { if (it.id == timerId) change(it) else it }, updatedAt = now)
  }

  /** "5:00" for a fixed timer, "8–10 min" / "8–10 хв" for a range. */
  fun formatSpec(minSec: Int, maxSec: Int, lang: AppLanguage): String {
    if (maxSec <= minSec) return formatClock(minSec * 1000L)
    val unit = when (lang) {
      AppLanguage.PL, AppLanguage.EN -> "min"
      AppLanguage.UK -> "хв"
      AppLanguage.RU -> "мин"
    }
    return if (minSec % 60 == 0 && maxSec % 60 == 0) {
      "${minSec / 60}–${maxSec / 60} $unit"
    } else {
      "${formatClock(minSec * 1000L)}–${formatClock(maxSec * 1000L)}"
    }
  }
}
