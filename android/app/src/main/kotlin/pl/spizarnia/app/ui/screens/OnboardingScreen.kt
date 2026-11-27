package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.SeedCatalog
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
  var selectedPacks by remember {
    mutableStateOf(setOf("pack_basics", "pack_dinner"))
  }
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
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionEyebrow(str.onboardingLangLabel)
        SegmentedTabBar(
          items = listOf("Українська", "Polski"),
          selectedIndex = if (lang == AppLanguage.UK) 0 else 1,
          onSelect = { idx -> lang = if (idx == 0) AppLanguage.UK else AppLanguage.PL }
        )
      }

      // 2. Store Picker (5 real Polish chains)
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionEyebrow(str.onboardingStoreLabel)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          for (store in stores) {
            val active = store.id == storeId
            Column(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (active) BgInput else Color.Transparent)
                .border(
                  width = if (active) 2.dp else 0.dp,
                  color = if (active) TextPrimary else Color.Transparent,
                  shape = RoundedCornerShape(14.dp)
                )
                .clickable { storeId = store.id }
                .padding(vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              StoreLogoTile(
                storeId = store.id,
                storeName = store.name,
                size = 48.dp,
                cornerRadius = 14.dp
              )
              Text(
                text = store.name,
                fontFamily = InterFamily,
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }

      // 3. Basic Pantry Starter Packs
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionEyebrow(str.onboardingBasicsLabel)
        for (pack in SeedCatalog.starterPacks) {
          val checked = pack.id in selectedPacks
          val toggle = {
            selectedPacks = if (checked) selectedPacks - pack.id else selectedPacks + pack.id
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(BgCard)
              .border(
                width = 1.dp,
                color = if (checked) AccentGreen.copy(alpha = 0.5f) else LineSubtle,
                shape = RoundedCornerShape(18.dp)
              )
              .clickable(onClick = toggle)
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            SpizarniaCheckbox(checked = checked, onToggle = toggle)
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              Text(
                text = pack.title(lang),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
              )
              Text(
                text = pack.subtitle(lang),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
              )
            }
          }
        }
      }
    }

    // Sticky Bottom CTA
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(BgPrimary)
        .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
      PrimaryGreenButton(
        text = str.onboardingStartBtn,
        onClick = { onComplete(lang, storeId, selectedPacks) },
        height = 54.dp,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}
