package pl.spizarnia.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.KeychainText

/**
 * The iPhone's side of android/…/data/FamilyCodeKeeper.kt. The database goes into ordinary iCloud and
 * computer copies, which others may be able to read, so the code itself is kept in the keychain of this
 * iPhone, and the database only says that there is one.
 */
internal object FamilyCodeKeeper {
  private const val NAME = "family_code"
  private const val IN_KEYCHAIN = "keychain"

  /**
   * True when the phone was in a family, but its keychain has no code: the database came here from a copy
   * of another iPhone, and the keychain does not travel with it. The screen then asks for the code.
   */
  var isCodeLost by mutableStateOf(false)
    private set

  fun load(db: SpizarniaDatabase): String {
    val stored = db.getSetting(SpizarniaDatabase.KEY_FAMILY_CODE, "")
    if (stored == IN_KEYCHAIN) {
      val code = KeychainText.read(NAME)
      isCodeLost = code == null
      return code.orEmpty()
    }
    // Written by a version that kept it in the database.
    if (FamilyCode.isValid(stored)) save(db, stored)
    return stored
  }

  /** Asks no more until the next start of the app. */
  fun askLater() {
    isCodeLost = false
  }

  /** Asks no more at all, unless the code is there after all. */
  fun giveUpLost(db: SpizarniaDatabase) {
    isCodeLost = false
    if (KeychainText.read(NAME) == null) db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, "")
  }

  fun save(db: SpizarniaDatabase, code: String) {
    isCodeLost = false
    val isKept = if (code.isEmpty()) {
      KeychainText.delete(NAME)
      false
    } else {
      KeychainText.write(NAME, code)
    }
    db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, if (isKept) IN_KEYCHAIN else code)
  }
}
