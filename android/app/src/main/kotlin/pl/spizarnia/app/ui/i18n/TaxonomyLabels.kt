package pl.spizarnia.app.ui.i18n

import pl.spizarnia.app.model.AppLanguage

/**
 * PL / UK labels of the recipe taxonomy (courses, meal times, tags). Course labels equal
 * content/schema/vocab.json (TaxonomyLabelsTest compares them). An unknown id is shown as itself.
 */

private class Label(val pl: String, val uk: String) {
  fun text(lang: AppLanguage): String = if (lang == AppLanguage.PL) pl else uk
}

private val COURSE_LABELS: Map<String, Label> = mapOf(
  "breakfast" to Label("Śniadanie", "Сніданок"),
  "sandwich" to Label("Kanapki i tosty", "Канапки й тости"),
  "soup" to Label("Zupa", "Суп"),
  "main" to Label("Danie główne", "Друга страва"),
  "side" to Label("Dodatek", "Гарнір"),
  "salad" to Label("Sałatka", "Салат"),
  "snack" to Label("Przekąska", "Закуска / перекус"),
  "dessert" to Label("Deser", "Десерт"),
  "baking" to Label("Wypieki", "Випічка"),
  "drink" to Label("Napój", "Напій"),
  "sauce" to Label("Sosy i dodatki", "Соуси й заготовки")
)

private val MEAL_TIME_LABELS: Map<String, Label> = mapOf(
  "breakfast" to Label("Śniadanie", "Сніданок"),
  "second_breakfast" to Label("Drugie śniadanie", "Другий сніданок"),
  "lunch" to Label("Obiad", "Обід"),
  "dinner" to Label("Kolacja", "Вечеря"),
  "snack" to Label("Podwieczorek", "Перекус")
)

private val MEAL_SLOT_HINTS: Map<String, Label> = mapOf(
  "breakfast" to Label("Na śniadanie", "На сніданок"),
  "second_breakfast" to Label("Na drugie śniadanie", "На другий сніданок"),
  "lunch" to Label("Na obiad", "На обід"),
  "dinner" to Label("Na kolację", "На вечерю")
)

private val TAG_LABELS: Map<String, Label> = mapOf(
  // Diet
  "vegetarian" to Label("Wegetariańskie", "Вегетаріанське"),
  "vegan" to Label("Wegańskie", "Веганське"),
  "gluten_free" to Label("Bez glutenu", "Без глютену"),
  "lactose_free" to Label("Bez nabiału", "Без молочного"),
  "light" to Label("Lekkie", "Легке"),
  "high_protein" to Label("Dużo białka", "Багато білка"),
  // Quick and easy
  "quick" to Label("Szybkie", "Швидко"),
  "few_ingredients" to Label("Mało składników", "Мало продуктів"),
  "one_pot" to Label("Z jednego garnka", "В одній каструлі"),
  "sheet_pan" to Label("Z jednej blachy", "На одному деку"),
  "no_cook" to Label("Bez gotowania", "Без готування"),
  "make_ahead" to Label("Można zrobić wcześniej", "Можна наперед"),
  "freezer_friendly" to Label("Do mrożenia", "Можна заморозити"),
  // For whom / occasion
  "kids" to Label("Dla dzieci", "Для дітей"),
  "lunchbox" to Label("Do pracy i szkoły", "Із собою"),
  "budget" to Label("Tanio", "Бюджетно"),
  "party" to Label("Dla gości", "Для гостей"),
  "leftovers" to Label("Z resztek", "Із залишків"),
  // Equipment
  "oven" to Label("Piekarnik", "Духовка"),
  "no_oven" to Label("Bez piekarnika", "Без духовки"),
  "air_fryer" to Label("Air fryer", "Аерогриль"),
  "multicooker" to Label("Multicooker", "Мультиварка"),
  "blender" to Label("Blender", "Блендер"),
  "grill" to Label("Grill", "Гриль"),
  // Holidays
  "wigilia" to Label("Wigilia", "Святвечір (польський)"),
  "wielkanoc" to Label("Wielkanoc", "Великдень (польський)"),
  "tlusty_czwartek" to Label("Tłusty czwartek", "Жирний четвер"),
  "rizdvo" to Label("Boże Narodzenie (ukraińskie)", "Різдво"),
  "velykden" to Label("Wielkanoc (ukraińska)", "Великдень"),
  "grill_season" to Label("Sezon grillowy", "Сезон гриля"),
  // Cuisine nuances
  "indian" to Label("Indyjska", "Індійська"),
  "korean" to Label("Koreańska", "Корейська"),
  "japanese" to Label("Japońska", "Японська"),
  "greek" to Label("Grecka", "Грецька"),
  "spanish" to Label("Hiszpańska", "Іспанська"),
  "american" to Label("Amerykańska", "Американська"),
  "jewish" to Label("Żydowska", "Єврейська"),
  "french" to Label("Francuska", "Французька")
)

fun courseLabel(id: String, lang: AppLanguage): String = COURSE_LABELS[id]?.text(lang) ?: id

fun mealTimeLabel(id: String, lang: AppLanguage): String = MEAL_TIME_LABELS[id]?.text(lang) ?: id

/** "Na śniadanie" for the meal slot of the moment; the id itself for a meal time without a hint. */
fun mealSlotHint(id: String, lang: AppLanguage): String = MEAL_SLOT_HINTS[id]?.text(lang) ?: id

fun tagLabel(id: String, lang: AppLanguage): String = TAG_LABELS[id]?.text(lang) ?: id

/** Tag groups of the filter sheet, in display order; a group with no available tag is not shown. */
object TagGroups {
  val DIET = listOf("vegetarian", "vegan", "gluten_free", "lactose_free", "light", "high_protein")
  val QUICK_EASY = listOf("quick", "few_ingredients", "one_pot", "sheet_pan", "no_cook", "make_ahead", "freezer_friendly")
  val FOR_WHOM = listOf("kids", "lunchbox", "budget", "party", "leftovers")
  val EQUIPMENT = listOf("oven", "no_oven", "air_fryer", "multicooker", "blender", "grill")
  val HOLIDAYS = listOf("wigilia", "wielkanoc", "tlusty_czwartek", "rizdvo", "velykden", "grill_season")

  /** Shown with the cuisines; they toggle tags, not a cuisine. */
  val CUISINE_NUANCES = listOf("indian", "korean", "japanese", "greek", "spanish", "american", "jewish", "french")
}
