package pl.spizarnia.app.domain

import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UnitGroup

/**
 * Products that do for a recipe's more general one: a receipt and the catalogue tell a baguette from a loaf,
 * while the recipe only says "bread". It works one way (a recipe for rye bread does not take any bread) and
 * only where the dish comes out the same, needs no more cooking to be safe and keeps its diet labels: raw
 * white sausage is not on the list for "sausage", nor raw bacon for "ham".
 */
internal object ProductKin {

  private val servingAs: Map<String, List<String>> = mapOf(
    "bread" to listOf("sourdough_bread", "rye_bread", "baguette", "ciabatta"),
    "rolls" to listOf("graham_rolls"),
    "sugar" to listOf("cane_sugar", "brown_sugar"),
    "brown_sugar" to listOf("cane_sugar"),
    "milk" to listOf("lactose_free_milk"),
    "tomatoes" to listOf("cherry_tomatoes"),
    "hard_cheese" to listOf("maasdam_cheese", "radamer_cheese", "cheddar"),
    "mozzarella" to listOf("mozzarella_mini"),
    "sausage" to listOf("silesian_sausage", "kabanosy_sausage", "frankfurters_thin"),
    "bacon_ham" to listOf("smoked_bacon_slices", "pork_ham_cooked", "poultry_ham", "poledwica_sopocka"),
    "minced_meat" to listOf("minced_turkey"),
    "salmon_fish" to listOf("fresh_salmon"),
    "lettuce" to listOf("romaine_lettuce", "salad_mix", "arugula"),
    "mushrooms" to listOf("brown_champignons"),
    "pasta" to listOf("fusilli"),
    "mustard" to listOf("french_mustard", "dijon_mustard"),
    "tortilla" to listOf("lavash")
  )

  /** A piece of one is not a piece of the other; by weight they are the same. */
  private val onlyByWeight = setOf("cherry_tomatoes")

  val all: Map<String, List<String>> get() = servingAs

  fun of(ingredientId: String?): List<String> = servingAs[ingredientId].orEmpty()

  fun counts(item: PantryItem): Boolean = item.ingredientId !in onlyByWeight || item.unit.group == UnitGroup.MASS
}
