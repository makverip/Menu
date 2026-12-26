package pl.spizarnia.app.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.RecipeSubmission
import pl.spizarnia.app.domain.RecipeSubmissionRules
import pl.spizarnia.app.domain.SubmissionProblem
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.AppStrings
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextSecondary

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

  AppDialog(
    title = str.offerRecipeTitle,
    text = str.offerRecipeBody,
    confirmText = if (check.canSend) str.suggestSend else str.editRecipeBtn,
    confirmEnabled = !check.canSend || (consent && !isSending),
    onConfirm = if (check.canSend) onSend else onEdit,
    dismissText = str.cancelBtn,
    onDismiss = onDismiss
  ) {
    if (!check.canSend) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(str.offerRecipeFixTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        for (problem in check.problems) {
          Text(
            text = "• " + problemText(str, problem, check.unlinkedIngredients),
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
          )
        }
      }
    } else {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(AppShapes.Inner)
          .toggleable(value = consent, role = Role.Checkbox) { consent = it },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
      ) {
        SpizarniaCheckbox(checked = consent)
        Text(str.offerRecipeConsent, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
      }
    }
    TextLinkButton(text = str.privacyLink, onClick = { runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) } })
  }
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
  val label = when {
    published -> str.submissionPublished
    submission.status == RecipeSubmission.STATUS_ACCEPTED -> str.submissionAccepted
    submission.status == RecipeSubmission.STATUS_REJECTED -> str.submissionRejected
    else -> str.submissionPending
  }
  // Plain text, not a pill: the longest status needs two lines on a phone.
  Text(
    text = "${str.offerRecipeTitle}: $label",
    style = MaterialTheme.typography.bodySmall,
    color = TextSecondary,
    modifier = modifier
  )
}
