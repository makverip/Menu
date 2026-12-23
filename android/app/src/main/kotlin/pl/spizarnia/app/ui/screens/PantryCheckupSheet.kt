package pl.spizarnia.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.domain.CheckupAnswer
import pl.spizarnia.app.domain.CheckupItem
import pl.spizarnia.app.domain.CheckupKind
import pl.spizarnia.app.domain.PantryCheckup
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.AppStrings
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/**
 * Bottom sheet that asks about the products that have lain the longest, one at a time:
 * "Is it finished?" for a product that should be used up by now, "Still fresh?" for one that is
 * past its shelf life. At most [PantryCheckup.MAX_QUESTIONS] per visit; the rest wait for next time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantryCheckupSheet(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val str = stringsFor(state.language)
  val haptics = LocalHapticFeedback.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  // How many questions this visit holds, fixed when the sheet opens.
  val total = remember { minOf(state.checkupItems.size, PantryCheckup.MAX_QUESTIONS).coerceAtLeast(1) }
  // The due list is recomputed a moment after each answer; ids answered here are skipped meanwhile.
  val answeredIds = remember { mutableStateListOf<String>() }
  val answered = answeredIds.size
  val current = state.checkupItems.firstOrNull { it.item.id !in answeredIds }
  val finished = current == null || answered >= total

  LaunchedEffect(finished) {
    if (finished) vm.closeCheckup(allDone = answered > 0)
  }

  ModalBottomSheet(
    onDismissRequest = { vm.closeCheckup() },
    sheetState = sheetState,
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        SectionEyebrow(
          text = str.checkupProgress((answered + 1).coerceAtMost(total), total),
          modifier = Modifier.weight(1f)
        )
        Text(
          text = str.checkupLater,
          fontFamily = InterFamily,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = TextSecondary,
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { vm.closeCheckup() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
        )
      }

      Spacer(Modifier.height(12.dp))

      AnimatedContent(
        targetState = current,
        contentKey = { it?.item?.id },
        transitionSpec = {
          (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
        },
        label = "checkup_question"
      ) { checkup ->
        if (checkup != null) {
          CheckupQuestion(
            checkup = checkup,
            lang = state.language,
            str = str,
            onAnswer = { answer, addToShopping ->
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              answeredIds += checkup.item.id
              vm.answerCheckup(checkup.item.id, answer, addToShopping)
            }
          )
        } else {
          Spacer(Modifier.height(260.dp))
        }
      }
    }
  }
}

@Composable
private fun CheckupQuestion(
  checkup: CheckupItem,
  lang: pl.spizarnia.app.model.AppLanguage,
  str: AppStrings,
  onAnswer: (CheckupAnswer, Boolean) -> Unit
) {
  var addToShopping by remember(checkup.item.id) { mutableStateOf(true) }
  val fresh = checkup.kind == CheckupKind.FRESHNESS

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      ProductThumb(item = checkup.item, size = 64.dp)
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = checkup.item.displayName(lang),
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = str.checkupLyingLong(checkup.daysLying),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      }
    }

    Spacer(Modifier.height(18.dp))

    Text(
      text = if (fresh) str.checkupQuestionFresh else str.checkupQuestionFinished,
      style = MaterialTheme.typography.headlineSmall,
      color = TextPrimary
    )

    Spacer(Modifier.height(18.dp))

    if (fresh) {
      PrimaryGreenButton(
        text = str.checkupStillFresh,
        leadingIcon = SpizarniaIcons.Check,
        onClick = { onAnswer(CheckupAnswer.STILL_HAVE, false) },
        modifier = Modifier.fillMaxWidth()
      )
    } else {
      PrimaryGreenButton(
        text = str.checkupYesFinished,
        leadingIcon = SpizarniaIcons.Check,
        onClick = { onAnswer(CheckupAnswer.FINISHED, addToShopping) },
        modifier = Modifier.fillMaxWidth()
      )
    }

    Spacer(Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (fresh) {
        SecondaryGrayButton(
          text = str.checkupAlreadyEaten,
          height = 48.dp,
          onClick = { onAnswer(CheckupAnswer.FINISHED, addToShopping) },
          modifier = Modifier.weight(1f)
        )
        SecondaryGrayButton(
          text = str.checkupWasted,
          height = 48.dp,
          leadingIcon = SpizarniaIcons.Trash,
          onClick = { onAnswer(CheckupAnswer.WASTED, false) },
          modifier = Modifier.weight(1f)
        )
      } else {
        SecondaryGrayButton(
          text = str.checkupStillHave,
          height = 48.dp,
          onClick = { onAnswer(CheckupAnswer.STILL_HAVE, false) },
          modifier = Modifier.weight(1f)
        )
        SecondaryGrayButton(
          text = str.checkupLittleLeft,
          height = 48.dp,
          onClick = { onAnswer(CheckupAnswer.LITTLE_LEFT, false) },
          modifier = Modifier.weight(1f)
        )
      }
    }

    Spacer(Modifier.height(8.dp))

    // The shopping tick belongs to "finished", so it sits right under the buttons it affects.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable { addToShopping = !addToShopping }
        .padding(horizontal = 4.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      SpizarniaCheckbox(
        checked = addToShopping,
        onToggle = { addToShopping = !addToShopping },
        size = 22.dp
      )
      Text(
        text = str.checkupAddToShopping,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        modifier = Modifier.weight(1f)
      )
      if (!fresh) {
        Text(
          text = str.checkupWasted,
          fontFamily = InterFamily,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = TextSecondary,
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(BgInput)
            .clickable { onAnswer(CheckupAnswer.WASTED, false) }
            .padding(horizontal = 12.dp, vertical = 8.dp)
        )
      }
    }
  }
}
