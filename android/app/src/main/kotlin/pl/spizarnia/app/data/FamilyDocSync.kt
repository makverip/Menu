package pl.spizarnia.app.data

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * One family document (the lists, or the recipes) going round: take in what the server has, then
 * send this phone's edits if nobody saved in between.
 *
 * A round that has begun is never cut short. The server may already have saved an upload when its
 * caller is cancelled (the next tap, leaving the app), and a phone that does not write that down
 * takes its own upload for somebody else's change: 3 → 2 → 1 would end at 0.
 */
class FamilyDocSync<T>(
  private val same: (T, T) -> Boolean,
  /** This phone's document as it stands now. */
  private val local: () -> T,
  /** Merges the server's copy into the phone's, comparing both with [base], and stores it as the new base. */
  private val takeIn: suspend (base: T?, incoming: FamilyCopy<T>) -> Unit,
  private val put: suspend (doc: T, baseRev: Long) -> Result<FamilyPutOutcome<T>>,
  private val saveBase: suspend (rev: Long, doc: T) -> Unit,
  /** The document of an upload whose answer never came (no network, the app was closed), if any. */
  private val loadSent: suspend () -> T?,
  private val saveSent: suspend (T) -> Unit,
  /** The server's copy as this app understands it. */
  private val clean: (T) -> T = { it }
) {

  /** Null when the round is complete; otherwise what stopped it. The edits stay on the phone. */
  suspend fun run(startBase: FamilySyncStore.Base<T>?, startRemote: FamilyCopy<T>?): Throwable? = withContext(NonCancellable) {
    var base = startBase
    var remote = startRemote
    repeat(ATTEMPTS) {
      val incoming = remote?.let { it.copy(doc = clean(it.doc)) }
      if (incoming != null && incoming.rev != base?.rev) {
        // The server's copy is what this phone sent last: the upload arrived, only its answer was lost.
        val isOwn = loadSent()?.let { same(it, incoming.doc) } == true
        takeIn(if (isOwn) incoming.doc else base?.doc, incoming)
        base = FamilySyncStore.Base(incoming.rev, incoming.doc)
      }
      remote = null
      val current = base ?: return@withContext null
      val mine = local()
      if (same(mine, current.doc)) return@withContext null
      saveSent(mine)
      val outcome = put(mine, current.rev).getOrElse { return@withContext it }
      when (outcome) {
        is FamilyPutOutcome.Saved -> {
          saveBase(outcome.rev, mine)
          return@withContext null
        }
        is FamilyPutOutcome.Conflict -> remote = outcome.current
      }
    }
    null
  }

  private companion object {
    /** A family saving all the time is left for the next round after this many refused uploads. */
    const val ATTEMPTS = 4
  }
}
