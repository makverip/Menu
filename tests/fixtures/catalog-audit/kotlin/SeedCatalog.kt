package fixture
val ingredients = listOf(
  CanonicalIngredient("eggs", "Jajka", "Яйця", listOf("jaja"), AisleCategory.DAIRY_EGGS, UnitCode.PCS, 10.0),
  CanonicalIngredient(
    "butter", "Masło", "Масло", listOf(), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0
  ),
  CanonicalIngredient("carrot", "Marchew", "Морква", listOf(), AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0),
  CanonicalIngredient("twarog", "Twaróg", "Сир", listOf(), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0),
  CanonicalIngredient("sugar", "Cukier", "Цукор", listOf(), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 1000.0),
  CanonicalIngredient("bread", "Chleb", "Хліб", listOf(), AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0),
  CanonicalIngredient("hard_cheese", "Ser żółty", "Сир", listOf(), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0),
)
