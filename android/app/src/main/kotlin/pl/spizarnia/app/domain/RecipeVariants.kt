package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeEvaluation

/** One way to cook a dish: its recipe and what sets it apart from the others, in two or three words. */
data class RecipeVariant(
  val recipe: Recipe,
  private val labelPl: String,
  private val labelUk: String,
  private val labelEn: String = labelPl,
  private val labelRu: String = labelUk
) {
  fun label(lang: AppLanguage): String = lang.pick(labelPl, labelUk, labelEn, labelRu)
}

/**
 * Recipes that are one dish cooked a little differently. The lists show such a dish once, and its page
 * offers the other ways to cook it. Every recipe keeps its id, so the hearts, the cooking history, the
 * dish on the stove and the shopping list go on pointing at the very recipe they were made for.
 */
object RecipeVariants {
  /** A way without a label is the same recipe word for word: it stands in no list and is not offered. */
  private class Way(
    val recipeId: String,
    val labelPl: String = "",
    val labelUk: String = "",
    val labelEn: String = "",
    val labelRu: String = ""
  )

  private val GROUPS: List<List<Way>> = listOf(
    listOf(
      Way("rec_french_toast", "na mleku", "на молоці", "with milk", "на молоке"),
      Way("rec_eh_french_toast_milk")
    ),
    listOf(
      Way("rec_nalesniki", "na oleju", "на олії", "with oil", "на растительном масле"),
      Way("rec_eh_thin_pancakes", "z masłem w cieście", "з маслом у тісті", "with butter in batter", "со сливочным маслом в тесте")
    ),
    listOf(
      Way("rec_syrnyky", "na oleju, ze śmietaną", "на олії, зі сметаною", "pan-fried, with sour cream", "на масле, со сметаной"),
      Way("rec_eh_twarog_syrnyky", "na maśle", "на маслі", "in butter", "на сливочном масле"),
      Way("rec_uk_syrniki_z_piekarnika", "z piekarnika", "у духовці", "baked", "в духовке")
    ),
    listOf(
      Way("rec_scrambled_tomatoes", "z serem", "із сиром", "with cheese", "с сыром"),
      Way("rec_eh_scrambled_tomatoes_butter", "bez sera", "без сиру", "without cheese", "без сыра")
    ),
    listOf(
      Way("rec_uk_ryz_na_mleku", "z cynamonem", "з корицею", "with cinnamon", "с корицей"),
      Way("rec_eh_sweet_milk_rice", "bez cynamonu, gęstszy", "без кориці, густіша", "no cinnamon, thicker", "без корицы, гуще")
    ),
    listOf(
      Way("rec_hc_tosty_z_serem", "z pomidorem", "з помідором", "with tomato", "с помидором"),
      Way("rec_eh_cheese_toast_pan", "sam ser", "лише сир", "cheese only", "только сыр")
    ),
    listOf(
      Way("rec_pierogi", "gotowane, z cebulką", "варені, з цибулею", "boiled, with onion", "варёные, с луком"),
      Way("rec_eh_pierogi_butter_fried", "podsmażane", "підсмажені", "pan-fried", "обжаренные")
    ),
    listOf(
      Way("rec_pl_pierogi_leniwe", "słodkie, z bułką tartą", "солодкі, з сухарями", "sweet, with breadcrumbs", "сладкие, с сухарями"),
      Way("rec_eh_lazy_dumplings", "z masłem, bez cukru", "з маслом, без цукру", "with butter, no sugar", "с маслом, без сахара")
    ),
    listOf(
      Way("rec_it_makaron_z_sosem_pomidorowym", "z cebulą i bazylią", "з цибулею й базиліком", "with onion & basil", "с луком и базиликом"),
      Way("rec_eh_pasta_tomato_butter", "szybki, z masłem", "швидка, з маслом", "quick, with butter", "быстрая, с маслом")
    ),
    listOf(
      Way("rec_pl_schabowy", "z ziemniakami", "з картоплею", "with potatoes", "с картофелем"),
      Way("rec_eh_schabowy_classic", "sam kotlet", "лише відбивна", "cutlet only", "только отбивная")
    ),
    listOf(
      Way("rec_placki_ziemniaczane", "z cebulą i śmietaną", "з цибулею та сметаною", "with onion & sour cream", "с луком и сметаной"),
      Way("rec_eh_potato_pancakes", "bez cebuli", "без цибулі", "without onion", "без лука")
    ),
    listOf(
      Way("rec_pl_kisiel", "gęsty", "густий", "thick", "густой"),
      Way("rec_uk_kisiel_do_picia", "do picia", "до пиття", "pourable", "питьевой")
    ),
    listOf(
      Way("rec_eh_banana_pancakes", "na mące", "на борошні", "with flour", "на муке"),
      Way("rec_hc_placuszki_bananowe", "z płatków owsianych", "з вівсянки", "with oats", "из овсянки")
    ),
    listOf(
      Way("rec_hc_piers_z_kurczaka_z_patelni", "z papryką i czosnkiem", "з паприкою й часником", "with paprika & garlic", "с паприкой и чесноком"),
      Way("rec_eh_chicken_butter_pan", "na maśle", "на вершковому маслі", "in butter", "на сливочном масле")
    ),
    listOf(
      Way("rec_pl_watrobka_z_cebula", "moczona w mleku, z majerankiem", "вимочена в молоці, з майораном", "soaked in milk, marjoram", "вымоченная в молоке, с майораном"),
      Way("rec_eh_chicken_liver_onion", "szybka", "швидка", "quick", "быстрая")
    ),
    listOf(
      Way("rec_uk_makaron_po_flotsku", "z pomidorem i marchewką", "з томатом і морквою", "with tomato & carrot", "с томатом и морковью"),
      Way("rec_eh_pasta_minced_navy", "samo mięso", "лише фарш", "mince only", "только фарш")
    ),
    listOf(
      Way("rec_uk_grechka_po_kupecku", "z marchewką i pomidorem", "з морквою й томатом", "with carrot & tomato", "с морковью и томатом"),
      Way("rec_eh_buckwheat_minced", "prosta, z cebulą", "проста, з цибулею", "simple, with onion", "простая, с луком")
    ),
    listOf(
      Way("rec_pl_pulpety_w_sosie_pomidorowym", "z marchewką i śmietaną", "з морквою й сметаною", "with carrot & cream", "с морковью и сметаной"),
      Way("rec_eh_meatballs_rice_tomato", "z ryżem, prostsze", "з рисом, простіші", "with rice, simpler", "с рисом, проще")
    ),
    listOf(
      Way("rec_uk_zupa_z_pulpetami", "z cebulą i zieleniną", "з цибулею й зеленню", "with onion & herbs", "с луком и зеленью"),
      Way("rec_eh_meatball_potato_soup", "z ryżem, szybka", "з рисом, швидкий", "with rice, quick", "с рисом, быстрый")
    ),
    listOf(
      Way("rec_pl_kotlety_mielone", "w bułce tartej", "у сухарях", "breaded", "в сухарях"),
      Way("rec_eh_minced_cutlets_bread_milk", "bez panierki", "без панірування", "unbreaded", "без панировки")
    ),
    listOf(
      Way("rec_pl_zeberka_pieczone", "z miodem i musztardą", "мед і гірчиця", "honey & mustard", "мёд и горчица"),
      Way("rec_eh_pork_ribs_glazed", "z ketchupem", "з кетчупом", "with ketchup", "с кетчупом")
    ),
    listOf(
      Way("rec_hc_udka_z_kurczaka_pieczone", "z ziołami prowansalskimi", "з прованськими травами", "herbes de Provence", "с прованскими травами"),
      Way("rec_uk_kurczak_z_ziemniakami_z_piekarnika", "z papryką", "з паприкою", "with paprika", "с паприкой"),
      Way("rec_eh_chicken_thighs_potatoes_oven", "najprostsze", "найпростіша", "simplest", "самый простой")
    ),
    listOf(
      Way("rec_uk_zapiekanka_ziemniaczana_z_miesem", "z serem", "з сиром", "with cheese", "с сыром"),
      Way("rec_eh_potato_minced_bake", "z jajkiem na wierzchu", "з яйцем зверху", "with egg topping", "с яйцом сверху")
    ),
    listOf(
      Way("rec_spaghetti_bolognese", "z cebulą, czosnkiem i serem", "з цибулею, часником і сиром", "onion, garlic & cheese", "с луком, чесноком и сыром"),
      Way("rec_eh_spaghetti_meat_tomato", "szybkie, bez sera", "швидка, без сиру", "quick, no cheese", "быстрая, без сыра")
    ),
    listOf(
      Way("rec_hc_skrzydelka_pieczone", "sojowo-miodowe", "соєво-медові", "soy & honey", "соево-медовые"),
      Way("rec_eh_chicken_wings_soy_glaze", "sojowo-ketchupowe", "соєво-кетчупові", "soy & ketchup", "соево-кетчуповые")
    ),
    listOf(
      Way("rec_uk_omlet_z_piekarnika", "z piekarnika", "у духовці", "baked", "в духовке"),
      Way("rec_eh_fluffy_omelette", "z patelni", "на пательні", "pan-fried", "на сковороде")
    )
  )

  /** The ids of every dish that is written down more than once, in the order its page offers them. */
  val groupIds: List<List<String>> = GROUPS.map { ways -> ways.map { it.recipeId } }

  private val groupOf: Map<String, List<Way>> =
    HashMap<String, List<Way>>().apply { for (ways in GROUPS) for (way in ways) put(way.recipeId, ways) }

  /** One id for all the ways to cook a dish; a recipe that stands alone is its own dish. */
  fun dishIdOf(recipeId: String): String = groupOf[recipeId]?.first()?.recipeId ?: recipeId

  /**
   * The ways to cook the dish of [recipeId] that its page offers, or nothing when there is no choice.
   * [recipes] are the ones the app has now: a content pack may have taken one away.
   */
  fun of(recipeId: String, recipes: List<Recipe>): List<RecipeVariant> {
    val ways = groupOf[recipeId] ?: return emptyList()
    return ways.filter { it.labelUk.isNotEmpty() }
      .mapNotNull { way ->
        recipes.firstOrNull { it.id == way.recipeId }?.let { RecipeVariant(it, way.labelPl, way.labelUk, way.labelEn, way.labelRu) }
      }
      .takeIf { it.size > 1 }
      .orEmpty()
  }

  /**
   * One card per dish: of the ways to cook it, the one closest to being cooked from the pantry, and of
   * equally close ones the first in the list's own order. Filter before this and count after it: a filter
   * then finds the way that fits it, and the numbers match what is on the screen.
   */
  fun onePerDish(evaluations: List<RecipeEvaluation>): List<RecipeEvaluation> {
    val shown = HashMap<String, RecipeEvaluation>()
    for (ev in evaluations) {
      if (ev.recipe.id !in groupOf) continue
      val dishId = dishIdOf(ev.recipe.id)
      val best = shown[dishId]
      if (best == null || KitchenEngine.readinessRank(ev) < KitchenEngine.readinessRank(best)) shown[dishId] = ev
    }
    if (shown.isEmpty()) return evaluations
    return evaluations.filter { it.recipe.id !in groupOf || shown[dishIdOf(it.recipe.id)] === it }
  }
}
