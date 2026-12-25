package pl.spizarnia.app.data

/**
 * Where the family code, which opens the family's lists like a password, is kept on this phone. On
 * Android that is the database: its cloud copy is made only when it is encrypted end to end
 * (`res/xml/data_extraction_rules.xml`). The iPhone has a twin of this file.
 */
internal object FamilyCodeKeeper {
  fun load(db: SpizarniaDatabase): String = db.getSetting(SpizarniaDatabase.KEY_FAMILY_CODE, "")
  fun save(db: SpizarniaDatabase, code: String) = db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, code)
}
