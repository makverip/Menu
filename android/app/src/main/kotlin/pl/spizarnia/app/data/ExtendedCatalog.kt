package pl.spizarnia.app.data

import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode

/**
 * Everyday Polish-shop products that are not recipe staples but that people search for and put on
 * the shopping list: burger buns, ready sauces, plant drinks, frozen food, sweets, household goods.
 *
 * Kept apart from [SeedCatalog.coreIngredients] (which backs the built-in recipes) so this list can
 * grow to the full shop assortment without touching the recipe catalog. The bulk of the shop
 * assortment (bakery, pantry, dairy, meat, frozen, produce, sweets, drinks, household) lives in
 * [ExtendedCatalogFood] and [ExtendedCatalogHome]; all three are merged into [SeedCatalog.ingredients],
 * which stays the single catalog the whole app reads.
 *
 * This object must never read [SeedCatalog]: SeedCatalog builds its own list from this one.
 */
object ExtendedCatalog {

  val ingredients: List<CanonicalIngredient> = listOf(
    // Bakery — the specific buns that must never collapse into generic "Bułki"
    CanonicalIngredient(
      "burger_buns", "Bułki do burgerów", "Булочки для бургерів",
      listOf("bułki burgerowe", "bułka do burgera", "bułki hamburgerowe", "burger buns", "булочки для бургера", "бургерні булочки"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, lowStockBaseQty = 2.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "hotdog_buns", "Bułki do hot-dogów", "Булочки для хот-догів",
      listOf("bułki hot dog", "bułka do hot doga", "bułki hotdogowe", "булочки для хот дога"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, lowStockBaseQty = 2.0, referencePackPricePln = 5.49
    ),

    // Ready sauces — "sos czosnkowy" is a product, not garlic
    CanonicalIngredient(
      "garlic_sauce", "Sos czosnkowy", "Часниковий соус",
      listOf("sos czosnkowy łagodny", "czosnkowy sos", "соус часниковий", "часниковий дип"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, lowStockBaseQty = 80.0, referencePackPricePln = 7.49
    ),
    CanonicalIngredient(
      "burger_sauce", "Sos do burgerów", "Соус бургерний",
      listOf("sos burger", "sos hamburgerowy", "burger sauce", "бургерний соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, lowStockBaseQty = 80.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "bbq_sauce", "Sos BBQ", "Соус барбекю (BBQ)",
      listOf("sos barbecue", "sos barbeque", "bbq", "соус bbq", "барбекю соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, lowStockBaseQty = 80.0, referencePackPricePln = 7.99
    ),

    // Dairy — cheddar is not interchangeable with "ser żółty"
    CanonicalIngredient(
      "cheddar", "Ser cheddar", "Сир чедер",
      listOf("cheddar w plastrach", "ser cheddar plastry", "чедер", "сир чеддер"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, lowStockBaseQty = 50.0, referencePackPricePln = 9.49
    ),

    // Meat — ready burger patties
    CanonicalIngredient(
      "burger_patties", "Burgery wołowe", "Котлети для бургерів",
      listOf("burgery wołowe mrożone", "kotlety do burgerów", "hamburgery wołowe", "яловичі котлети", "котлета для бургера"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, lowStockBaseQty = 150.0, referencePackPricePln = 18.99
    ),

    // Plant drinks — must never collapse into cow's milk
    CanonicalIngredient(
      "almond_milk", "Napój migdałowy", "Мигдальне молоко",
      listOf("mleko migdałowe", "napój roślinny migdałowy", "мигдалеве молоко", "мигдальний напій"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, lowStockBaseQty = 300.0, referencePackPricePln = 8.49
    ),
    CanonicalIngredient(
      "oat_milk", "Napój owsiany", "Вівсяне молоко",
      listOf("mleko owsiane", "napój roślinny owsiany", "вівсяний напій", "вівсяне молоко"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, lowStockBaseQty = 300.0, referencePackPricePln = 6.99
    )
  ) + ExtendedCatalogFood.ingredients + ExtendedCatalogHome.ingredients
}
