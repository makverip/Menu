package com.google.android.gms.tasks

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Work running in the background, with a result or an error at the end. */
class Task<T> internal constructor(work: () -> T) {
  internal val result = CompletableDeferred<T>()

  init {
    background.launch {
      try {
        result.complete(work())
      } catch (e: Throwable) {
        result.completeExceptionally(e)
      }
    }
  }

  fun addOnSuccessListener(listener: (T) -> Unit): Task<T> = apply {
    main.launch { runCatching { result.await() }.onSuccess(listener) }
  }

  fun addOnCompleteListener(listener: (Task<T>) -> Unit): Task<T> = apply {
    main.launch {
      result.join()
      listener(this@Task)
    }
  }

  private companion object {
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  }
}
