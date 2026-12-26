package pl.spizarnia.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.data.CommunityClient.SuggestionKind
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.stringsFor

/**
 * Text-only change request sent to the moderation queue (no photos, no personal data). [draft] is a text
 * that was not sent last time; closing the dialog hands the written text back, so it is not lost.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuggestionDialog(
  lang: AppLanguage,
  kinds: List<SuggestionKind>,
  draft: String,
  onDismiss: (String) -> Unit,
  onSend: (SuggestionKind, String) -> Unit
) {
  val str = stringsFor(lang)
  var kind by rememberSaveable { mutableStateOf(kinds.first()) }
  var text by rememberSaveable { mutableStateOf(draft) }
  fun label(k: SuggestionKind) = when (k) {
    SuggestionKind.RECIPE_PHOTO -> str.suggestKindPhoto
    SuggestionKind.RECIPE_FIX -> str.suggestKindFix
    SuggestionKind.NEW_RECIPE -> str.suggestKindNew
    SuggestionKind.REPORT -> str.suggestKindReport
    SuggestionKind.OTHER -> str.suggestKindOther
  }

  AppDialog(
    title = str.suggestTitle,
    text = str.suggestHint,
    confirmText = str.suggestSend,
    confirmEnabled = text.trim().length >= 3,
    dismissText = str.cancelBtn,
    onConfirm = { onSend(kind, text) },
    onDismiss = { onDismiss(text) }
  ) {
    if (kinds.size > 1) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (k in kinds) AppChip(label = label(k), selected = k == kind, onClick = { kind = k })
      }
    }
    SpizarniaInputField(
      value = text,
      onValueChange = { text = it.take(1000) },
      placeholder = str.suggestPlaceholder,
      singleLine = false,
      minLines = 3,
      trailingClear = false,
      modifier = Modifier.fillMaxWidth()
    )
  }
}
