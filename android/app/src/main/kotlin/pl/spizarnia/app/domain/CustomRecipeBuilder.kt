package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.CatalogSourceKind
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.UnitCode

/** One ingredient row of the recipe editor. [ingredientId] is set once the row is tied to the catalog. */
data class DraftIngredient(
  val name: String,
  val qtyText: String,
  val unit: UnitCode,
  val ingredientId: String? = null
)

/** What the recipe editor hands back on save (the photo travels separately). */
data class CustomRecipeDraft(
  /** Null for a new recipe. */
  val recipeId: String?,
  val title: String,
  val category: RecipeCategory,
  val timeMinutes: Int,
  val servings: Int,
  val ingredients: List<DraftIngredient>,
  val stepsText: String,
  val sharedWithFamily: Boolean
)

/** Turns the editor's rows into a recipe the pantry check understands. */
object CustomRecipeBuilder {

  /** Catalog products whose name matches [query], best first, for the editor's suggestion chips. */
  fun suggest(
    query: String,
    catalog: List<CanonicalIngredient>,
    lang: AppLanguage,
    limit: Int = 5
  ): List<CanonicalIngredient> {
    if (query.trim().length < 2) return emptyList()
    val byId = catalog.associateBy { it.id }
    return ProductSearchEngine.buildCatalogResults(
      query = query,
      storeFilter = null,
      onlyPromos = false,
      allPromos = emptyList(),
      catalog = catalog,
      brandedMatches = emptyList(),
      customProducts = emptyList(),
      lang = lang
    )
      .asSequence()
      .filter { it.sourceKind == CatalogSourceKind.CANONICAL_GENERIC }
      .mapNotNull { row -> row.ingredientId?.let(byId::get) }
      .distinctBy { it.id }
      .take(limit)
      .toList()
  }

  /** "1,5" and "1.5" both read as 1.5; anything else is not a usable amount. */
  fun parseQty(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 && it.isFinite() }

  /**
   * Rows with a name and an amount become ingredients. A row tied to the catalog keeps the catalog's
   * names in both languages; a free-text row is still matched to the catalog when its name is exact.
   */
  fun buildIngredients(rows: List<DraftIngredient>, catalog: List<CanonicalIngredient>): List<RecipeIngredient> =
    rows.mapNotNull { row ->
      val name = row.name.trim()
      val qty = parseQty(row.qtyText)
      if (name.isEmpty() || qty == null) return@mapNotNull null
      val canonical = row.ingredientId?.let { id -> catalog.firstOrNull { it.id == id } }
        ?: KitchenEngine.resolveCanonical(name, catalog)
      RecipeIngredient(
        ingredientId = canonical?.id,
        namePl = canonical?.namePl ?: name,
        nameUk = canonical?.nameUk ?: name,
        quantity = qty,
        unitCode = row.unit.id
      )
    }

  /**
   * The recipe to save, or null when the draft has no title or no usable ingredient. Editing keeps
   * the id, favourite mark, emoji, cuisine and photo of [existing].
   */
  fun build(
    draft: CustomRecipeDraft,
    existing: Recipe?,
    catalog: List<CanonicalIngredient>,
    newId: () -> String
  ): Recipe? {
    val title = draft.title.trim()
    val ingredients = buildIngredients(draft.ingredients, catalog)
    if (title.isEmpty() || ingredients.isEmpty()) return null
    val steps = draft.stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val base = existing ?: Recipe(
      id = newId(),
      titlePl = title,
      titleUk = title,
      categoryId = draft.category.id,
      timeMinutes = 1,
      baseServings = 1,
      ingredients = emptyList(),
      stepsPl = emptyList(),
      stepsUk = emptyList(),
      isCustom = true,
      isFavorite = true
    )
    return base.copy(
      titlePl = title,
      titleUk = title,
      categoryId = draft.category.id,
      timeMinutes = draft.timeMinutes.coerceIn(1, 24 * 60),
      baseServings = draft.servings.coerceIn(1, 50),
      ingredients = ingredients,
      stepsPl = steps,
      stepsUk = steps,
      isCustom = true,
      sharedWithFamily = draft.sharedWithFamily
    )
  }

  /** The editor's rows for an existing recipe, in the reader's language. */
  fun rowsOf(recipe: Recipe, lang: AppLanguage): List<DraftIngredient> =
    recipe.ingredients.map { ing ->
      DraftIngredient(
        name = ing.displayName(lang),
        qtyText = formatQty(ing.quantity),
        unit = ing.unit,
        ingredientId = ing.ingredientId
      )
    }

  private fun formatQty(q: Double): String =
    if (q == Math.floor(q) && q < 1e9) q.toLong().toString() else q.toString()
}
