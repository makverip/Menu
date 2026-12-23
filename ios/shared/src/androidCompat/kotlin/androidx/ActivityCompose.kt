@file:OptIn(ExperimentalComposeUiApi::class)

package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi

/** On iPhone "back" is the swipe from the left edge. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) =
  androidx.compose.ui.backhandler.BackHandler(enabled, onBack)

class ManagedActivityResultLauncher<I, O> internal constructor(
  private val contract: ActivityResultContract<I, O>,
  private val deliver: (O) -> Unit
) {
  fun launch(input: I) = contract.launch(input, deliver)
}

@Composable
fun <I, O> rememberLauncherForActivityResult(
  contract: ActivityResultContract<I, O>,
  onResult: (O) -> Unit
): ManagedActivityResultLauncher<I, O> {
  val latest by rememberUpdatedState(onResult)
  // The first contract is kept: every caller passes an equal one, and it remembers what was asked before.
  return remember { ManagedActivityResultLauncher(contract) { latest(it) } }
}
