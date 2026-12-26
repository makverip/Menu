package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeEvaluation

/** One way to cook a dish: its recipe and what sets it apart from the others, in two or three words. */
data class RecipeVariant(val recipe: Recipe, private val labelPl: String, private val labelUk: String) {
  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PL) labelPl else labelUk
}

/**
 * Recipes that are one dish cooked a little differently. The lists show such a dish once, and its page
 * offers the other ways to cook it. Every recipe keeps its id, so the hearts, the cooking history, the
 * dish on the stove and the shopping list go on pointing at the very recipe they were made for.
 */
object RecipeVariants {
  /** A way without a label is the same recipe word for word: it stands in no list and is not offered. */
  private class Way(val recipeId: String, val labelPl: String = "", val labelUk: String = "")

  private val GROUPS: List<List<Way>> = listOf(
    listOf(
      Way("rec_french_toast", "na mleku", "на молоці"),
      Way("rec_eh_french_toast_milk")
    ),
    listOf(
      Way("rec_nalesniki", "na oleju", "на олії"),
      Way("rec_eh_thin_pancakes", "z masłem w cieście", "з маслом у тісті")
    ),
    listOf(
      Way("rec_syrnyky", "na oleju, ze śmietaną", "на олії, зі сметаною"),
      Way("rec_eh_twarog_syrnyky", "na maśle", "на маслі"),
      Way("rec_uk_syrniki_z_piekarnika", "z piekarnika", "у духовці")
    ),
    listOf(
      Way("rec_scrambled_tomatoes", "z serem", "із сиром"),
      Way("rec_eh_scrambled_tomatoes_butter", "bez sera", "без сиру")
    ),
    listOf(
      Way("rec_uk_ryz_na_mleku", "z cynamonem", "з корицею"),
      Way("rec_eh_sweet_milk_rice", "bez cynamonu, gęstszy", "без кориці, густіша")
    ),
    listOf(
      Way("rec_hc_tosty_z_serem", "z pomidorem", "з помідором"),
      Way("rec_eh_cheese_toast_pan", "sam ser", "лише сир")
    ),
    listOf(
      Way("rec_pierogi", "gotowane, z cebulką", "варені, з цибулею"),
      Way("rec_eh_pierogi_butter_fried", "podsmażane", "підсмажені")
    ),
    listOf(
      Way("rec_pl_pierogi_leniwe", "słodkie, z bułką tartą", "солодкі, з сухарями"),
      Way("rec_eh_lazy_dumplings", "z masłem, bez cukru", "з маслом, без цукру")
    ),
    listOf(
      Way("rec_it_makaron_z_sosem_pomidorowym", "z cebulą i bazylią", "з цибулею й базиліком"),
      Way("rec_eh_pasta_tomato_butter", "szybki, z masłem", "швидка, з маслом")
    ),
    listOf(
      Way("rec_pl_schabowy", "z ziemniakami", "з картоплею"),
      Way("rec_eh_schabowy_classic", "sam kotlet", "лише відбивна")
    ),
    listOf(
      Way("rec_placki_ziemniaczane", "z cebulą i śmietaną", "з цибулею та сметаною"),
      Way("rec_eh_potato_pancakes", "bez cebuli", "без цибулі")
    ),
    listOf(
      Way("rec_pl_kisiel", "gęsty", "густий"),
      Way("rec_uk_kisiel_do_picia", "do picia", "до пиття")
    ),
    listOf(
      Way("rec_eh_banana_pancakes", "na mące", "на борошні"),
      Way("rec_hc_placuszki_bananowe", "z płatków owsianych", "з вівсянки")
    ),
    listOf(
      Way("rec_hc_piers_z_kurczaka_z_patelni", "z papryką i czosnkiem", "з паприкою й часником"),
      Way("rec_eh_chicken_butter_pan", "na maśle", "на вершковому маслі")
    ),
    listOf(
      Way("rec_pl_watrobka_z_cebula", "moczona w mleku, z majerankiem", "вимочена в молоці, з майораном"),
      Way("rec_eh_chicken_liver_onion", "szybka", "швидка")
    ),
    listOf(
      Way("rec_uk_makaron_po_flotsku", "z pomidorem i marchewką", "з томатом і морквою"),
      Way("rec_eh_pasta_minced_navy", "samo mięso", "лише фарш")
    ),
    listOf(
      Way("rec_uk_grechka_po_kupecku", "z marchewką i pomidorem", "з морквою й томатом"),
      Way("rec_eh_buckwheat_minced", "prosta, z cebulą", "проста, з цибулею")
    ),
    listOf(
      Way("rec_pl_pulpety_w_sosie_pomidorowym", "z marchewką i śmietaną", "з морквою й сметаною"),
      Way("rec_eh_meatballs_rice_tomato", "z ryżem, prostsze", "з рисом, простіші")
    ),
    listOf(
      Way("rec_uk_zupa_z_pulpetami", "z cebulą i zieleniną", "з цибулею й зеленню"),
      Way("rec_eh_meatball_potato_soup", "z ryżem, szybka", "з рисом, швидкий")
    ),
    listOf(
      Way("rec_pl_kotlety_mielone", "w bułce tartej", "у сухарях"),
      Way("rec_eh_minced_cutlets_bread_milk", "bez panierki", "без панірування")
    ),
    listOf(
      Way("rec_pl_zeberka_pieczone", "z miodem i musztardą", "мед і гірчиця"),
      Way("rec_eh_pork_ribs_glazed", "z ketchupem", "з кетчупом")
    ),
    listOf(
      Way("rec_hc_udka_z_kurczaka_pieczone", "z ziołami prowansalskimi", "з прованськими травами"),
      Way("rec_uk_kurczak_z_ziemniakami_z_piekarnika", "z papryką", "з паприкою"),
      Way("rec_eh_chicken_thighs_potatoes_oven", "najprostsze", "найпростіша")
    ),
    listOf(
      Way("rec_uk_zapiekanka_ziemniaczana_z_miesem", "z serem", "з сиром"),
      Way("rec_eh_potato_minced_bake", "z jajkiem na wierzchu", "з яйцем зверху")
    ),
    listOf(
      Way("rec_spaghetti_bolognese", "z cebulą, czosnkiem i serem", "з цибулею, часником і сиром"),
      Way("rec_eh_spaghetti_meat_tomato", "szybkie, bez sera", "швидка, без сиру")
    ),
    listOf(
      Way("rec_hc_skrzydelka_pieczone", "sojowo-miodowe", "соєво-медові"),
      Way("rec_eh_chicken_wings_soy_glaze", "sojowo-ketchupowe", "соєво-кетчупові")
    ),
    listOf(
      Way("rec_uk_omlet_z_piekarnika", "z piekarnika", "у духовці"),
      Way("rec_eh_fluffy_omelette", "z patelni", "на пательні")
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
        recipes.firstOrNull { it.id == way.recipeId }?.let { RecipeVariant(it, way.labelPl, way.labelUk) }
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
