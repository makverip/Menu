package pl.spizarnia.app.ui.i18n

import pl.spizarnia.app.model.AppLanguage

/**
 * PL / UK / EN / RU labels of the recipe taxonomy (courses, meal times, tags). Course labels equal
 * content/schema/vocab.json (TaxonomyLabelsTest compares them). An unknown id is shown as itself.
 */

private class Label(
  val pl: String,
  val uk: String,
  val en: String,
  val ru: String
) {
  fun text(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> pl
    AppLanguage.UK -> uk
    AppLanguage.EN -> en
    AppLanguage.RU -> ru
  }
}

private val COURSE_LABELS: Map<String, Label> = mapOf(
  "breakfast" to Label("Śniadanie", "Сніданок", "Breakfast", "Завтрак"),
  "sandwich" to Label("Kanapki i tosty", "Канапки й тости", "Sandwiches & toast", "Бутерброды и тосты"),
  "soup" to Label("Zupa", "Суп", "Soup", "Суп"),
  "main" to Label("Danie główne", "Друга страва", "Main dish", "Основное блюдо"),
  "side" to Label("Dodatek", "Гарнір", "Side dish", "Гарнир"),
  "salad" to Label("Sałatka", "Салат", "Salad", "Салат"),
  "snack" to Label("Przekąska", "Закуска / перекус", "Snack", "Закуска / перекус"),
  "dessert" to Label("Deser", "Десерт", "Dessert", "Десерт"),
  "baking" to Label("Wypieki", "Випічка", "Baking", "Выпечка"),
  "drink" to Label("Napój", "Напій", "Drink", "Напиток"),
  "sauce" to Label("Sosy i dodatki", "Соуси й заготовки", "Sauces & condiments", "Соусы и заготовки")
)

private val MEAL_TIME_LABELS: Map<String, Label> = mapOf(
  "breakfast" to Label("Śniadanie", "Сніданок", "Breakfast", "Завтрак"),
  "second_breakfast" to Label("Drugie śniadanie", "Другий сніданок", "Mid-morning snack", "Второй завтрак"),
  "lunch" to Label("Obiad", "Обід", "Lunch", "Обед"),
  "dinner" to Label("Kolacja", "Вечеря", "Dinner", "Ужин"),
  "snack" to Label("Podwieczorek", "Перекус", "Snack", "Перекус")
)

private val MEAL_SLOT_HINTS: Map<String, Label> = mapOf(
  "breakfast" to Label("Na śniadanie", "На сніданок", "For breakfast", "На завтрак"),
  "second_breakfast" to Label("Na drugie śniadanie", "На другий сніданок", "For a mid-morning snack", "На второй завтрак"),
  "lunch" to Label("Na obiad", "На обід", "For lunch", "На обед"),
  "dinner" to Label("Na kolację", "На вечерю", "For dinner", "На ужин")
)

private val TAG_LABELS: Map<String, Label> = mapOf(
  // Diet
  "vegetarian" to Label("Wegetariańskie", "Вегетаріанське", "Vegetarian", "Вегетарианское"),
  "vegan" to Label("Wegańskie", "Веганське", "Vegan", "Веганское"),
  "gluten_free" to Label("Bez glutenu", "Без глютену", "Gluten-free", "Без глютена"),
  "lactose_free" to Label("Bez nabiału", "Без молочного", "Dairy-free", "Без молочного"),
  "light" to Label("Lekkie", "Легке", "Light", "Лёгкое"),
  "high_protein" to Label("Dużo białka", "Багато білка", "High protein", "Много белка"),
  // Quick and easy
  "quick" to Label("Szybkie", "Швидко", "Quick", "Быстро"),
  "few_ingredients" to Label("Mało składników", "Мало продуктів", "Few ingredients", "Мало продуктов"),
  "one_pot" to Label("Z jednego garnka", "В одній каструлі", "One-pot", "В одной кастрюле"),
  "sheet_pan" to Label("Z jednej blachy", "На одному деку", "Sheet pan", "На одном противне"),
  "no_cook" to Label("Bez gotowania", "Без готування", "No-cook", "Без готовки"),
  "make_ahead" to Label("Można zrobić wcześniej", "Можна наперед", "Make ahead", "Можно заранее"),
  "freezer_friendly" to Label("Do mrożenia", "Можна заморозити", "Freezer-friendly", "Для заморозки"),
  // For whom / occasion
  "kids" to Label("Dla dzieci", "Для дітей", "Kid-friendly", "Для детей"),
  "lunchbox" to Label("Do pracy i szkoły", "Із собою", "Lunchbox", "С собой"),
  "budget" to Label("Tanio", "Бюджетно", "Budget", "Бюджетно"),
  "party" to Label("Dla gości", "Для гостей", "For guests", "Для гостей"),
  "leftovers" to Label("Z resztek", "Із залишків", "From leftovers", "Из остатков"),
  // Equipment
  "oven" to Label("Piekarnik", "Духовка", "Oven", "Духовка"),
  "no_oven" to Label("Bez piekarnika", "Без духовки", "No oven", "Без духовки"),
  "air_fryer" to Label("Air fryer", "Аерогриль", "Air fryer", "Аэрогриль"),
  "multicooker" to Label("Multicooker", "Мультиварка", "Multicooker", "Мультиварка"),
  "blender" to Label("Blender", "Блендер", "Blender", "Блендер"),
  "grill" to Label("Grill", "Гриль", "Grill", "Гриль"),
  // Holidays
  "wigilia" to Label("Wigilia", "Святвечір (польський)", "Christmas Eve (Polish)", "Сочельник (польский)"),
  "wielkanoc" to Label("Wielkanoc", "Великдень (польський)", "Easter (Polish)", "Пасха (польская)"),
  "tlusty_czwartek" to Label("Tłusty czwartek", "Жирний четвер", "Fat Thursday", "Жирный четверг"),
  "rizdvo" to Label("Boże Narodzenie (ukraińskie)", "Різдво", "Christmas (Ukrainian)", "Рождество"),
  "velykden" to Label("Wielkanoc (ukraińska)", "Великдень", "Easter (Ukrainian)", "Пасха"),
  "grill_season" to Label("Sezon grillowy", "Сезон гриля", "Grill season", "Сезон гриля"),
  // Cuisine nuances
  "indian" to Label("Indyjska", "Індійська", "Indian", "Индийская"),
  "korean" to Label("Koreańska", "Корейська", "Korean", "Корейская"),
  "japanese" to Label("Japońska", "Японська", "Japanese", "Японская"),
  "greek" to Label("Grecka", "Грецька", "Greek", "Греческая"),
  "spanish" to Label("Hiszpańska", "Іспанська", "Spanish", "Испанская"),
  "american" to Label("Amerykańska", "Американська", "American", "Американская"),
  "jewish" to Label("Żydowska", "Єврейська", "Jewish", "Еврейская"),
  "french" to Label("Francuska", "Французька", "French", "Французская")
)

fun courseLabel(id: String, lang: AppLanguage): String = COURSE_LABELS[id]?.text(lang) ?: id

fun mealTimeLabel(id: String, lang: AppLanguage): String = MEAL_TIME_LABELS[id]?.text(lang) ?: id

/** "Na śniadanie" for the meal slot of the moment; the id itself for a meal time without a hint. */
fun mealSlotHint(id: String, lang: AppLanguage): String = MEAL_SLOT_HINTS[id]?.text(lang) ?: id

fun tagLabel(id: String, lang: AppLanguage): String = TAG_LABELS[id]?.text(lang) ?: id

/** Tags grouped for the recipe filter sheet, in the order a cook picks them. */
object TagGroups {
  val DIET = listOf("vegetarian", "vegan", "gluten_free", "lactose_free", "light", "high_protein")
  val QUICK_EASY = listOf("quick", "few_ingredients", "one_pot", "sheet_pan", "no_cook", "make_ahead", "freezer_friendly")
  val FOR_WHOM = listOf("kids", "lunchbox", "budget", "party", "leftovers")
  val EQUIPMENT = listOf("oven", "no_oven", "air_fryer", "multicooker", "blender", "grill")
  val HOLIDAYS = listOf("wigilia", "wielkanoc", "tlusty_czwartek", "rizdvo", "velykden", "grill_season")
  val CUISINE_NUANCES = listOf("indian", "korean", "japanese", "greek", "spanish", "american", "jewish", "french")
}
