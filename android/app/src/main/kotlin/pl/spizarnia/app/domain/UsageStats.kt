package pl.spizarnia.app.domain

import java.util.UUID
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UsageObservation

/**
 * Learns how fast this household really uses a product up. The table ([ShelfLife]) is the starting
 * point; every "yes, it is finished" answer nudges it towards this family's habits.
 */
object UsageStats {

  /** Only the newest observations of a product count, so habits can change. */
  const val MAX_PER_PRODUCT = 5

  /** How much the table is trusted: with this many answers the family's median weighs half. */
  private const val TABLE_WEIGHT = 3.0

  /** Learned values stay within this multiple of the table, so a few odd answers cannot wreck it. */
  private const val MIN_FACTOR = 0.5
  private const val MAX_FACTOR = 2.0

  /**
   * The observation a "finished" answer about [checkup] gives, or null when it says nothing
   * (a hand-typed product, or one that was added today).
   *
   * The question comes later than the product should have run out, so a "yes" to the first one only
   * says that it did not last longer: it never makes the known time ([usage]) longer. After "still
   * have" the days do count in full.
   */
  fun observationFor(
    checkup: CheckupItem,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>,
    usage: List<UsageObservation> = emptyList()
  ): UsageObservation? {
    val id = checkup.item.ingredientId ?: return null
    if (checkup.daysLying < 1) return null
    val profile = ShelfLife.profileFor(id, checkup.item.namePl, checkup.item.nameUk, checkup.item.aisle)
    val perReferencePack = checkup.daysLying / amountScale(checkup.item, profile, catalog[id])
    val forTwoPeople = perReferencePack * householdSize.coerceIn(1, 5) / PantryCheckup.BASELINE_HOUSEHOLD
    val known = learnedUseDays(profile.useDays, usage.filter { it.ingredientId == id })
    val days = if (checkup.item.snoozeCount > 0) forTwoPeople else minOf(forTwoPeople, known)
    return UsageObservation("use-${UUID.randomUUID()}", id, days, now)
  }

  /**
   * How many of the table's reference amounts were bought: four litres of milk in twelve days are
   * three days a litre. A row partly used up already counts as at least one typical pack.
   */
  private fun amountScale(item: PantryItem, profile: ShelfProfile, canonical: CanonicalIngredient?): Double {
    if (canonical == null) return 1.0
    val pack = KitchenEngine.toBaseUnit(canonical.typicalPackQty, canonical.defaultUnit)
    val ref = profile.refBaseQty ?: pack
    if (ref <= 0.0) return 1.0
    val have = if (KitchenEngine.areUnitsCompatible(item.unit, canonical.defaultUnit)) {
      maxOf(pack, KitchenEngine.toBaseUnit(item.quantity, item.unit))
    } else pack
    return (have / ref).coerceIn(0.1, 4.0)
  }

  /** The table's days to use up the reference amount, pulled towards what this family did. */
  fun learnedUseDays(tableUseDays: Double, observations: List<UsageObservation>): Double {
    if (observations.isEmpty()) return tableUseDays
    val days = observations.map { it.useDays }.sorted()
    val median = if (days.size % 2 == 1) days[days.size / 2] else (days[days.size / 2 - 1] + days[days.size / 2]) / 2
    val n = days.size.toDouble()
    val blended = (n * median + TABLE_WEIGHT * tableUseDays) / (n + TABLE_WEIGHT)
    return blended.coerceIn(tableUseDays * MIN_FACTOR, tableUseDays * MAX_FACTOR)
  }

  /** [log] with the newest [MAX_PER_PRODUCT] observations of each product kept. */
  fun trimmed(log: List<UsageObservation>): List<UsageObservation> =
    log.groupBy { it.ingredientId }
      .flatMap { (_, list) -> list.sortedByDescending { it.at }.take(MAX_PER_PRODUCT) }
      .sortedBy { it.at }
}
