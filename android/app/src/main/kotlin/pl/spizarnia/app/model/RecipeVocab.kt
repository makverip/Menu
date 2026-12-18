package pl.spizarnia.app.model

/**
 * The recipe v2 vocabulary. Source of truth: content/schema/vocab.json (the content tools read it
 * directly); RecipeVocabTest fails when these sets drift from that file.
 *
 * Parsers keep only known values: an unknown value in a v2 field is dropped, never the recipe, so a
 * newer vocabulary in a content pack does not break this app version.
 */
object RecipeVocab {
  /** courseId → old categoryId (breakfast | soup | lunch | snack). */
  val COURSE_CATEGORY: Map<String, String> = linkedMapOf(
    "breakfast" to "breakfast",
    "sandwich" to "breakfast",
    "soup" to "soup",
    "main" to "lunch",
    "side" to "lunch",
    "salad" to "snack",
    "snack" to "snack",
    "dessert" to "snack",
    "baking" to "snack",
    "drink" to "snack",
    "sauce" to "snack"
  )
  val COURSES: Set<String> = COURSE_CATEGORY.keys

  val MEAL_TIMES: Set<String> = linkedSetOf("breakfast", "second_breakfast", "lunch", "dinner", "snack")

  val TAGS: Set<String> = linkedSetOf(
    "vegetarian", "vegan", "gluten_free", "lactose_free", "high_protein", "light",
    "quick", "one_pot", "sheet_pan", "no_cook", "few_ingredients", "make_ahead", "freezer_friendly",
    "kids", "lunchbox", "budget", "party", "leftovers",
    "oven", "no_oven", "air_fryer", "multicooker", "blender", "grill",
    "wigilia", "wielkanoc", "tlusty_czwartek", "rizdvo", "velykden", "grill_season",
    "indian", "korean", "japanese", "greek", "spanish", "american", "jewish", "french"
  )

  val ACTIONS: Set<String> = linkedSetOf(
    "prep", "wash", "peel", "chop", "slice", "dice", "grate", "mix", "whisk", "knead",
    "roll", "shape", "coat", "marinate", "soak", "season", "spread", "assemble", "pour",
    "fry", "saute", "stew", "boil", "simmer", "blanch", "steam", "bake", "roast", "grill",
    "toast", "blend", "mash", "drain", "cool", "rest", "serve"
  )

  val TOOLS: Set<String> = linkedSetOf(
    "pan", "pot", "saucepan", "wok", "grill_pan", "oven", "baking_tray", "baking_dish", "cake_tin",
    "bowl", "cutting_board", "grater", "sieve", "whisk", "blender", "mixer", "toaster", "microwave",
    "multicooker", "air_fryer"
  )

  val HEAT: Set<String> = linkedSetOf("low", "medium", "high")
  val OVEN_MODES: Set<String> = linkedSetOf("top_bottom", "fan", "grill", "fan_grill")
  val SCALING: Set<String> = linkedSetOf("linear", "fixed", "to_taste")
  val YIELD_MODES: Set<String> = linkedSetOf("portions", "pieces", "pan")
  val SECTIONS: Set<String> = linkedSetOf("dough", "filling", "sauce", "topping", "marinade", "dressing", "serve")

  /** The course an old recipe stands for: breakfast → breakfast, soup → soup, lunch → main, snack → snack. */
  fun courseForCategory(categoryId: String): String = when (categoryId) {
    "breakfast" -> "breakfast"
    "soup" -> "soup"
    "snack" -> "snack"
    else -> "main"
  }

  /** The meal times an old recipe stands for: breakfast → breakfast, soup → lunch, lunch → lunch + dinner, snack → snack. */
  fun mealTimesForCategory(categoryId: String): List<String> = when (categoryId) {
    "breakfast" -> listOf("breakfast")
    "soup" -> listOf("lunch")
    "snack" -> listOf("snack")
    else -> listOf("lunch", "dinner")
  }

  /** The old categoryId of a course; blank for an unknown course. */
  fun categoryForCourse(courseId: String): String = COURSE_CATEGORY[courseId].orEmpty()
}
