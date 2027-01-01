package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Store
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun OnboardingScreen(
  initialLanguage: AppLanguage,
  initialStoreId: String,
  stores: List<Store>,
  onComplete: (AppLanguage, String, Set<String>) -> Unit
) {
  var lang by remember { mutableStateOf(initialLanguage) }
  var storeId by remember { mutableStateOf(initialStoreId) }
  val str = stringsFor(lang)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp),
      verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
      // Brand Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        SpizarniaJarLogoTile(tileSize = 68.dp, cornerRadius = 20.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = str.onboardingTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary
          )
          Text(
            text = str.onboardingSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
        }
      }

      // 1. Language (2x2 grid for UK / PL / EN / RU)
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionEyebrow(str.onboardingLangLabel)
        LanguageGridPicker(
          selectedLanguage = lang,
          onSelect = { lang = it }
        )
      }

      // 2. Store Picker (6 real Polish chains)
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionEyebrow(str.onboardingStoreLabel)
        StorePickerRow(stores = stores, selectedId = storeId, onSelect = { storeId = it })
      }
    }

    BottomActionBar(aboveSystemBar = false) {
      PrimaryGreenButton(
        text = str.onboardingStartBtn,
        onClick = { onComplete(lang, storeId, emptySet()) },
        modifier = Modifier.weight(1f)
      )
    }
  }
}

/** 2x2 grid of selectable language tiles so all four languages fit cleanly on narrow screens. */
@Composable
internal fun LanguageGridPicker(
  selectedLanguage: AppLanguage,
  onSelect: (AppLanguage) -> Unit,
  modifier: Modifier = Modifier
) {
  val rows = listOf(
    listOf(AppLanguage.UK, AppLanguage.PL),
    listOf(AppLanguage.EN, AppLanguage.RU)
  )
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in rows) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in row) {
          val active = option == selectedLanguage
          Box(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(AppShapes.Control)
              .background(if (active) TextPrimary else LocalControlColor.current)
              .semantics { selected = active }
              .clickable(role = Role.RadioButton) { onSelect(option) }
              .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = option.displayName,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
              color = if (active) OnAccentDark else TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}
