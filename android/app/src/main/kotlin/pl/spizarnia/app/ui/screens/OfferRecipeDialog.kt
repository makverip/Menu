package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.RecipeSubmission
import pl.spizarnia.app.domain.RecipeSubmissionRules
import pl.spizarnia.app.domain.SubmissionProblem
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.ui.components.PrimaryGreenButton
import pl.spizarnia.app.ui.components.SecondaryGrayButton
import pl.spizarnia.app.ui.components.SpizarniaCheckbox
import pl.spizarnia.app.ui.components.SpizarniaIcons
import pl.spizarnia.app.ui.i18n.AppStrings
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.BgCard
import pl.spizarnia.app.ui.theme.BgInput
import pl.spizarnia.app.ui.theme.InterFamily
import pl.spizarnia.app.ui.theme.SoftGreenBg
import pl.spizarnia.app.ui.theme.SoftGreenText
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextSecondary
import pl.spizarnia.app.ui.theme.TextTertiary

const val PRIVACY_POLICY_URL = "${LiveCatalogSync.BAKED_SERVER_URL}/privacy.html"

/**
 * Offers a custom recipe for everyone: says what is sent, lists what to fix first (only catalog
 * products, at least one step…) and sends nothing until the user ticks the consent box.
 */
@Composable
fun OfferRecipeDialog(
  recipe: Recipe,
  lang: AppLanguage,
  isSending: Boolean,
  onDismiss: () -> Unit,
  onEdit: () -> Unit,
  onSend: () -> Unit
) {
  val str = stringsFor(lang)
  val check = remember(recipe) { RecipeSubmissionRules.check(recipe) }
  var consent by rememberSaveable(recipe.id) { mutableStateOf(false) }
  val uriHandler = LocalUriHandler.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text(str.offerRecipeTitle, style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(str.offerRecipeBody, fontFamily = InterFamily, fontSize = 14.sp, color = TextSecondary)
        if (!check.canSend) {
          Text(str.offerRecipeFixTitle, fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
          for (problem in check.problems) {
            Text(
              text = "• " + problemText(str, problem, check.unlinkedIngredients),
              fontFamily = InterFamily,
              fontSize = 13.sp,
              color = TextSecondary
            )
          }
        } else {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .clickable { consent = !consent }
              .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
          ) {
            SpizarniaCheckbox(checked = consent, onToggle = { consent = !consent })
            Text(str.offerRecipeConsent, fontFamily = InterFamily, fontSize = 13.sp, color = TextPrimary)
          }
        }
        Text(
          text = str.privacyLink,
          fontFamily = InterFamily,
          fontSize = 13.sp,
          color = TextTertiary,
          textDecoration = TextDecoration.Underline,
          modifier = Modifier
            .clickable { runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) } }
            .padding(vertical = 4.dp)
        )
      }
    },
    confirmButton = {
      if (check.canSend) {
        PrimaryGreenButton(
          text = str.suggestSend,
          enabled = consent && !isSending,
          onClick = onSend,
          height = 44.dp
        )
      } else {
        PrimaryGreenButton(text = str.editRecipeBtn, onClick = onEdit, height = 44.dp)
      }
    },
    dismissButton = {
      SecondaryGrayButton(text = str.cancelBtn, onClick = onDismiss, height = 44.dp)
    }
  )
}

private fun problemText(str: AppStrings, problem: SubmissionProblem, unlinked: List<String>): String = when (problem) {
  SubmissionProblem.TITLE -> str.problemTitle
  SubmissionProblem.NO_INGREDIENTS -> str.problemNoIngredients
  SubmissionProblem.TOO_MANY_INGREDIENTS -> str.problemTooManyIngredients
  SubmissionProblem.NOT_IN_CATALOG -> str.problemNotInCatalog(unlinked.joinToString(", "))
  SubmissionProblem.AMOUNT -> str.problemAmount
  SubmissionProblem.NO_STEPS -> str.problemNoSteps
  SubmissionProblem.STEPS -> str.problemSteps
  SubmissionProblem.TIME -> str.problemTime
  SubmissionProblem.SERVINGS -> str.problemServings
}

/** "На розгляді" / "Прийнято" / "Додано для всіх" / "Не прийнято" under a recipe the user offered. */
@Composable
fun SubmissionStatusChip(submission: RecipeSubmission, published: Boolean, lang: AppLanguage, modifier: Modifier = Modifier) {
  val str = stringsFor(lang)
  val good = published || submission.status == RecipeSubmission.STATUS_ACCEPTED
  val label = when {
    published -> str.submissionPublished
    submission.status == RecipeSubmission.STATUS_ACCEPTED -> str.submissionAccepted
    submission.status == RecipeSubmission.STATUS_REJECTED -> str.submissionRejected
    else -> str.submissionPending
  }
  Row(
    modifier = modifier
      .widthIn(max = 320.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (good) SoftGreenBg else BgInput)
      .padding(horizontal = 10.dp, vertical = 5.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (published) {
      Icon(
        imageVector = SpizarniaIcons.Check,
        contentDescription = null,
        tint = SoftGreenText,
        modifier = Modifier.size(14.dp)
      )
    }
    Text(
      text = "${str.offerRecipeTitle}: $label",
      fontFamily = InterFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (good) SoftGreenText else TextSecondary
    )
  }
}
