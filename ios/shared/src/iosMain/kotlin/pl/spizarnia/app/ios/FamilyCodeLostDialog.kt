package pl.spizarnia.app.ios

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.spizarnia.app.data.FamilyCodeKeeper
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.timers.background
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.AppDialog
import pl.spizarnia.app.ui.i18n.stringsFor

/**
 * On a new iPhone set up from a copy of the old one: the lists are there, the family's code is not. Without
 * this the lists would quietly stop being shared.
 */
@Composable
internal fun FamilyCodeLostDialog(vm: KitchenViewModel) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  if (!FamilyCodeKeeper.isCodeLost || !state.isLoaded || state.showOnboarding) return
  val isPolish = state.language == AppLanguage.PL
  AppDialog(
    title = if (isPolish) "Wpisz ponownie kod rodziny" else "Введіть код сім'ї ще раз",
    text = if (isPolish) {
      "Dane przeniesiono z kopii zapasowej, ale kodu rodziny w niej nie ma. Listy na tym iPhonie nie aktualizują się teraz razem z rodziną. Kod znajdziesz w profilu na starym telefonie lub u kogoś z rodziny."
    } else {
      "Дані перенесено з резервної копії, але коду сім'ї в ній немає. Списки на цьому iPhone зараз не оновлюються разом із сім'єю. Код є в профілі на старому телефоні або в когось із рідних."
    },
    confirmText = if (isPolish) "Otwórz profil" else "Відкрити профіль",
    onConfirm = {
      FamilyCodeKeeper.askLater()
      vm.setProfileOpen(true)
    },
    dismissText = stringsFor(state.language).closeBtn,
    onDismissButton = { background { FamilyCodeKeeper.giveUpLost(SpizarniaDatabase.shared(Activity)) } },
    onDismiss = { FamilyCodeKeeper.askLater() }
  )
}
