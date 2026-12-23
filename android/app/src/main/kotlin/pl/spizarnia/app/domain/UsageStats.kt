package pl.spizarnia.app.domain

import java.util.UUID
import pl.spizarnia.app.model.CanonicalIngredient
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
   */
  fun observationFor(
    checkup: CheckupItem,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>
  ): UsageObservation? {
    val id = checkup.item.ingredientId ?: return null
    if (checkup.daysLying < 1) return null
    val profile = ShelfLife.profileFor(id, checkup.item.namePl, checkup.item.nameUk, checkup.item.aisle)
    val perReferencePack = checkup.daysLying / packScale(profile, catalog[id])
    val forTwoPeople = perReferencePack * householdSize.coerceIn(1, 5) / PantryCheckup.BASELINE_HOUSEHOLD
    return UsageObservation("use-${UUID.randomUUID()}", id, forTwoPeople, now)
  }

  /** How much of the table's reference amount a typical pack is (1 when the table is per pack). */
  private fun packScale(profile: ShelfProfile, canonical: CanonicalIngredient?): Double {
    val ref = profile.refBaseQty ?: return 1.0
    val pack = canonical?.let { KitchenEngine.toBaseUnit(it.typicalPackQty, it.defaultUnit) } ?: return 1.0
    return (pack / ref).coerceIn(0.1, 4.0)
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
