package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode
import kotlin.math.abs
import kotlin.math.round

/** What the user made of a scanned barcode. */
object ScannedProduct {

  class Named(
    val canonical: CanonicalIngredient?,
    val namePl: String,
    val nameUk: String,
    val nameEn: String = canonical?.nameEn.orEmpty(),
    val nameRu: String = canonical?.nameRu.orEmpty()
  )

  /** The user's own words stay as typed; the other languages get the catalog's name for them. */
  fun named(typed: String, lang: AppLanguage, catalog: List<CanonicalIngredient>): Named {
    val canonical = KitchenEngine.resolveCanonical(typed, catalog)
    return Named(
      canonical,
      namePl = if (lang == AppLanguage.PL) typed else canonical?.namePl ?: typed,
      nameUk = if (lang == AppLanguage.UK) typed else canonical?.nameUk ?: typed,
      nameEn = if (lang == AppLanguage.EN) typed else canonical?.nameEn.orEmpty(),
      nameRu = if (lang == AppLanguage.RU) typed else canonical?.nameRu.orEmpty()
    )
  }

  /** Whether the user put the size of the pack right, and did not just say that there are several of them. */
  fun isSizeCorrected(knownQty: Double, knownUnit: UnitCode, qty: Double, unit: UnitCode): Boolean {
    if (unit != knownUnit) return true
    if (knownQty <= 0.0) return true
    val packs = qty / knownQty
    return packs < 0.99 || abs(packs - round(packs)) > 0.01
  }
}
