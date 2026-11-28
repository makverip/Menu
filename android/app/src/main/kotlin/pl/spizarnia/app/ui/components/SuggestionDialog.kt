package pl.spizarnia.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.data.CommunityClient.SuggestionKind
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.AccentGreen
import pl.spizarnia.app.ui.theme.BgCard
import pl.spizarnia.app.ui.theme.BgInput
import pl.spizarnia.app.ui.theme.LineSubtle
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextSecondary
import pl.spizarnia.app.ui.theme.TextTertiary

/** Text-only change request sent to the moderation queue (no photos, no personal data). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuggestionDialog(
  lang: AppLanguage,
  kinds: List<SuggestionKind>,
  onDismiss: () -> Unit,
  onSend: (SuggestionKind, String) -> Unit
) {
  val str = stringsFor(lang)
  var kind by remember { mutableStateOf(kinds.first()) }
  var text by remember { mutableStateOf("") }
  fun label(k: SuggestionKind) = when (k) {
    SuggestionKind.RECIPE_PHOTO -> str.suggestKindPhoto
    SuggestionKind.RECIPE_FIX -> str.suggestKindFix
    SuggestionKind.NEW_RECIPE -> str.suggestKindNew
    SuggestionKind.OTHER -> str.suggestKindOther
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text(str.suggestTitle, style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (kinds.size > 1) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in kinds) {
              FilterChip(
                selected = k == kind,
                onClick = { kind = k },
                label = { Text(label(k)) },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = BgInput,
                  labelColor = TextSecondary,
                  selectedContainerColor = AccentGreen.copy(alpha = 0.18f),
                  selectedLabelColor = TextPrimary
                )
              )
            }
          }
        }
        OutlinedTextField(
          value = text,
          onValueChange = { text = it.take(1000) },
          minLines = 3,
          maxLines = 6,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = AccentGreen,
            unfocusedBorderColor = LineSubtle,
            cursorColor = AccentGreen
          ),
          modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
        )
        Text(str.suggestHint, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
      }
    },
    confirmButton = {
      PrimaryGreenButton(
        text = str.suggestSend,
        enabled = text.trim().length >= 3,
        onClick = { onSend(kind, text) },
        height = 44.dp
      )
    },
    dismissButton = {
      SecondaryGrayButton(text = str.cancelBtn, onClick = onDismiss, height = 44.dp)
    }
  )
}
