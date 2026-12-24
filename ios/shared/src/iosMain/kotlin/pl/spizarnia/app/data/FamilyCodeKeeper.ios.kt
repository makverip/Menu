package pl.spizarnia.app.data

import java.security.KeychainText

/**
 * The iPhone's side of android/…/data/FamilyCodeKeeper.kt. The database goes into ordinary iCloud and
 * computer copies, which others may be able to read, so the code itself is kept in the keychain of this
 * iPhone, and the database only says that there is one.
 */
internal object FamilyCodeKeeper {
  private const val NAME = "family_code"
  private const val IN_KEYCHAIN = "keychain"

  fun load(db: SpizarniaDatabase): String {
    val stored = db.getSetting(SpizarniaDatabase.KEY_FAMILY_CODE, "")
    if (stored == IN_KEYCHAIN) return KeychainText.read(NAME).orEmpty()
    // Written by a version that kept it in the database.
    if (FamilyCode.isValid(stored)) save(db, stored)
    return stored
  }

  fun save(db: SpizarniaDatabase, code: String) {
    val isKept = if (code.isEmpty()) {
      KeychainText.delete(NAME)
      false
    } else {
      KeychainText.write(NAME, code)
    }
    db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, if (isKept) IN_KEYCHAIN else code)
  }
}
