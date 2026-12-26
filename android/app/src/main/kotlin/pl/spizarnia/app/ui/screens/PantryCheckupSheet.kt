package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.domain.CheckupAnswer
import pl.spizarnia.app.domain.CheckupKind
import pl.spizarnia.app.domain.PantryCheckup
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

private const val DOUBLE_TAP_MS = 400L

/**
 * Asks about the products that have lain the longest, one at a time: "Is it finished?" for a product
 * that should be used up by now, "Still fresh?" for one that is past its shelf life. At most
 * [PantryCheckup.MAX_QUESTIONS] per visit; the rest wait for next time.
 */
@Composable
fun PantryCheckupSheet(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val haptics = LocalHapticFeedback.current

  // How many questions this visit holds, fixed when the sheet opens.
  val total = remember { minOf(state.checkupItems.size, PantryCheckup.MAX_QUESTIONS).coerceAtLeast(1) }
  // The due list is recomputed a moment after each answer; ids answered here are skipped meanwhile.
  val answeredIds = remember { mutableStateListOf<String>() }
  val answered = answeredIds.size
  val checkup = state.checkupItems.firstOrNull { it.item.id !in answeredIds }?.takeIf { answered < total }

  // A product just taken out has its own message with "undo": "all checked" must not push it away.
  var isUndoShown by remember { mutableStateOf(false) }

  LaunchedEffect(checkup == null) {
    if (checkup == null) vm.closeCheckup(allDone = answered > 0 && !isUndoShown)
  }
  if (checkup == null) return

  // The product taken out by the last answer: the message with "undo" lies under this sheet.
  var removed by remember { mutableStateOf<Pair<PantryItem, CheckupAnswer>?>(null) }
  val askedAt = remember(checkup.item.id) { System.currentTimeMillis() }

  val isFreshness = checkup.kind == CheckupKind.FRESHNESS
  var addToShopping by remember(checkup.item.id) { mutableStateOf(true) }
  fun answer(answer: CheckupAnswer) {
    // The next question takes the place of the last one: the second tap of a double one is not its answer.
    if (System.currentTimeMillis() - askedAt < DOUBLE_TAP_MS) return
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    answeredIds += checkup.item.id
    isUndoShown = answer == CheckupAnswer.FINISHED || answer == CheckupAnswer.WASTED
    removed = if (isUndoShown) checkup.item to answer else null
    vm.answerCheckup(checkup.item.id, answer, addToShopping && answer == CheckupAnswer.FINISHED)
  }

  AppSheet(
    onDismiss = { vm.closeCheckup() },
    title = checkup.item.displayName(lang),
    subtitle = str.checkupLyingLong(checkup.daysLying),
    leading = { ProductThumb(item = checkup.item, size = 56.dp) }
  ) {
    removed?.let { (item, how) ->
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = item.displayName(lang).let { if (how == CheckupAnswer.WASTED) str.toastCheckupWasted(it) else str.toastCheckupFinished(it) },
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          modifier = Modifier.weight(1f)
        )
        TextLinkButton(
          text = str.undoBtn,
          onClick = {
            removed = null
            isUndoShown = false
            vm.restorePantryItem(item)
          }
        )
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      if (total > 1) SectionEyebrow(text = str.checkupProgress(answered + 1, total))
      Text(
        text = if (isFreshness) str.checkupQuestionFresh else str.checkupQuestionFinished,
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      PrimaryGreenButton(
        text = if (isFreshness) str.checkupStillFresh else str.checkupYesFinished,
        leadingIcon = SpizarniaIcons.Check,
        onClick = { answer(if (isFreshness) CheckupAnswer.STILL_HAVE else CheckupAnswer.FINISHED) },
        modifier = Modifier.fillMaxWidth()
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isFreshness) {
          SecondaryGrayButton(str.checkupAlreadyEaten, { answer(CheckupAnswer.FINISHED) }, Modifier.weight(1f))
          SecondaryGrayButton(str.checkupWasted, { answer(CheckupAnswer.WASTED) }, Modifier.weight(1f))
        } else {
          SecondaryGrayButton(str.checkupStillHave, { answer(CheckupAnswer.STILL_HAVE) }, Modifier.weight(1f))
          SecondaryGrayButton(str.checkupLittleLeft, { answer(CheckupAnswer.LITTLE_LEFT) }, Modifier.weight(1f))
        }
      }
    }

    // Belongs to "finished", so it stands right under the buttons it affects.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = Dims.ButtonSmall)
        .clip(AppShapes.Badge)
        .toggleable(value = addToShopping, role = Role.Checkbox) { addToShopping = it },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      SpizarniaCheckbox(checked = addToShopping)
      Text(text = str.checkupAddToShopping, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      TextLinkButton(text = str.checkupLater, onClick = { vm.closeCheckup() })
      if (!isFreshness) TextLinkButton(text = str.checkupWasted, onClick = { answer(CheckupAnswer.WASTED) })
    }
  }
}
