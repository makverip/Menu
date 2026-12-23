package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

      // 1. Language
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionEyebrow(str.onboardingLangLabel)
        SegmentedTabBar(
          items = listOf("Українська", "Polski"),
          selectedIndex = if (lang == AppLanguage.UK) 0 else 1,
          onSelect = { idx -> lang = if (idx == 0) AppLanguage.UK else AppLanguage.PL }
        )
      }

      // 2. Store Picker (5 real Polish chains)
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
