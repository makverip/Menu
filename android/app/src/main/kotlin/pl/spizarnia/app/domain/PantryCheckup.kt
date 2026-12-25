package pl.spizarnia.app.domain

import kotlin.math.floor
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UsageObservation

/** What the app wants to ask about a product that has been lying around. */
enum class CheckupKind {
  /** "Is it finished?" */
  FINISHED,

  /** "It has been here as long as such a product stays good — is it still fine?" */
  FRESHNESS
}

data class CheckupItem(
  val item: PantryItem,
  val kind: CheckupKind,
  /** Whole days since the product was last stocked up. */
  val daysLying: Int,
  /** Day on which the first question is due. */
  val askAfterDays: Int,
  /** False for spices and household goods: listed in the app, never pushed as a notification. */
  val push: Boolean
)

/** What the user can answer to a [CheckupItem] question. */
enum class CheckupAnswer {
  /** Eaten / used up: the product leaves the pantry. */
  FINISHED,

  /** Still plenty: ask again later. */
  STILL_HAVE,

  /** A little is left: a quarter of the amount stays, ask again in a few days. */
  LITTLE_LEFT,

  /** Thrown away: the product leaves the pantry. */
  WASTED
}

/**
 * Decides which pantry products are worth asking about today.
 *
 * First question after `A = min(S, round(1.5 × U))` days, where U is how long the amount in the
 * pantry usually lasts a household and S how long such a product stays good (see [ShelfLife]).
 */
object PantryCheckup {

  const val DAY_MS = 24L * 60 * 60 * 1000

  /** A household of this many people is what the table's "days to finish" is written for. */
  const val BASELINE_HOUSEHOLD = 2

  /** Products whose shelf life is this short or shorter also get a "still fresh?" question. */
  const val PERISHABLE_DAYS = 30

  /** Questions asked in one sitting; the rest wait for the next visit. */
  const val MAX_QUESTIONS = 5

  /** After this many "still have" answers in a row the product is asked about only monthly. */
  private const val MONTHLY_AFTER_SNOOZES = 3
  private const val MIN_DAYS = 2

  /** Round half up: 10.5 → 11. */
  private fun roundDays(x: Double): Int = floor(x + 0.5).toInt()

  /**
   * Days a household takes to use up what is lying in the pantry now: the table's U scaled to the
   * quantity (a half-litre bottle lasts half as long as a litre one) and to the household size.
   */
  fun useDaysFor(
    item: PantryItem,
    profile: ShelfProfile,
    canonical: CanonicalIngredient?,
    householdSize: Int
  ): Double {
    val haveBase = KitchenEngine.toBaseUnit(item.quantity, item.unit)
    val refBase = profile.refBaseQty
      ?: canonical?.let { c ->
        if (KitchenEngine.areUnitsCompatible(item.unit, c.defaultUnit)) {
          KitchenEngine.toBaseUnit(c.typicalPackQty, c.defaultUnit)
        } else null
      }
    val quantityScale = if (refBase != null && refBase > 0.0) (haveBase / refBase).coerceIn(0.1, 4.0) else 1.0
    val people = householdSize.coerceIn(1, 5)
    return profile.useDays * quantityScale * BASELINE_HOUSEHOLD / people
  }

  /** Day on which to ask the first "is it finished?" about [item]. */
  fun askAfterDays(
    item: PantryItem,
    profile: ShelfProfile,
    canonical: CanonicalIngredient?,
    householdSize: Int
  ): Int {
    val byUse = roundDays(1.5 * useDaysFor(item, profile, canonical, householdSize))
    val capped = profile.shelfDays?.let { minOf(it, byUse) } ?: byUse
    return capped.coerceAtLeast(MIN_DAYS)
  }

  /** The table's profile for [item], with its use time pulled towards what this household did. */
  private fun profileOf(item: PantryItem, usage: Map<String, List<UsageObservation>>): ShelfProfile {
    val base = ShelfLife.profileFor(item.ingredientId, item.namePl, item.nameUk, item.aisle)
    val seen = item.ingredientId?.let { usage[it] }.orEmpty()
    return if (seen.isEmpty()) base else base.copy(useDays = UsageStats.learnedUseDays(base.useDays, seen))
  }

  /**
   * Products due for a question at [now], most pressing first: freshness doubts, then the ones
   * furthest past their first-question day. A product the user said "still have" about stays quiet
   * until its `remindAfter`.
   */
  fun due(
    pantry: List<PantryItem>,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>,
    usage: List<UsageObservation> = emptyList()
  ): List<CheckupItem> {
    val out = ArrayList<CheckupItem>()
    val seen = usage.groupBy { it.ingredientId }
    for (item in pantry) {
      if (item.remindAfter > now) continue
      val profile = profileOf(item, seen)
      val canonical = item.ingredientId?.let { catalog[it] }
      val days = ((now - item.stocked) / DAY_MS).toInt().coerceAtLeast(0)
      val ask = askAfterDays(item, profile, canonical, householdSize)
      if (days < ask) continue
      val shelf = profile.shelfDays
      val kind =
        if (shelf != null && shelf <= PERISHABLE_DAYS && days >= shelf) CheckupKind.FRESHNESS
        else CheckupKind.FINISHED
      out += CheckupItem(item, kind, days, ask, profile.push)
    }
    return out.sortedWith(
      compareBy<CheckupItem> { it.kind != CheckupKind.FRESHNESS }
        .thenByDescending { it.daysLying.toDouble() / it.askAfterDays.coerceAtLeast(1) }
        .thenBy { it.item.id }
    )
  }

  /**
   * Moment before which [checkup]'s product is not asked about again after "still have": half the
   * usual time to use it up (a third of the shelf life for a freshness doubt), at least two days,
   * and a month once the user has said so three times running.
   */
  fun nextRemindAfter(
    checkup: CheckupItem,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>,
    usage: List<UsageObservation> = emptyList()
  ): Long {
    val item = checkup.item
    val profile = profileOf(item, usage.groupBy { it.ingredientId })
    val days = when {
      item.snoozeCount + 1 >= MONTHLY_AFTER_SNOOZES -> 30
      checkup.kind == CheckupKind.FRESHNESS ->
        roundDays((profile.shelfDays ?: MIN_DAYS) / 3.0).coerceAtLeast(MIN_DAYS)
      else -> {
        val canonical = item.ingredientId?.let { catalog[it] }
        roundDays(0.5 * useDaysFor(item, profile, canonical, householdSize)).coerceAtLeast(MIN_DAYS)
      }
    }
    return now + days * DAY_MS
  }

  /** [item] after a "still have" answer: asked about again later, one more snooze on record. */
  fun snoozed(
    checkup: CheckupItem,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>,
    usage: List<UsageObservation> = emptyList()
  ): PantryItem = checkup.item.copy(
    remindAfter = nextRemindAfter(checkup, now, householdSize, catalog, usage),
    snoozeCount = checkup.item.snoozeCount + 1,
    updatedAt = now
  )

  /**
   * [after] with the question about every product that [before] had more of put off: what is left
   * begins to be used up now, not on the day the whole of it was bought. Never past its shelf life.
   */
  fun afterUse(
    before: List<PantryItem>,
    after: List<PantryItem>,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>,
    usage: List<UsageObservation> = emptyList()
  ): List<PantryItem> {
    val had = before.associateBy { it.id }
    val seen = usage.groupBy { it.ingredientId }
    return after.map { item ->
      val old = had[item.id] ?: return@map item
      val isUsed = KitchenEngine.areUnitsCompatible(old.unit, item.unit) &&
        KitchenEngine.toBaseUnit(item.quantity, item.unit) < KitchenEngine.toBaseUnit(old.quantity, old.unit)
      if (!isUsed) return@map item
      val profile = profileOf(item, seen)
      val byUse = now + askAfterDays(item, profile, item.ingredientId?.let { catalog[it] }, householdSize) * DAY_MS
      val byShelf = profile.shelfDays?.let { item.stocked + it * DAY_MS } ?: Long.MAX_VALUE
      item.copy(remindAfter = maxOf(item.remindAfter, minOf(byUse, byShelf)))
    }
  }

  /** After "a little left" the product is asked about again in this many days. */
  private const val LITTLE_LEFT_DAYS = 3
  private const val LITTLE_LEFT_SHARE = 0.25

  /** The pantry after the user gave [answer] about [checkup]'s product. */
  fun applyAnswer(
    pantry: List<PantryItem>,
    checkup: CheckupItem,
    answer: CheckupAnswer,
    now: Long,
    householdSize: Int,
    catalog: Map<String, CanonicalIngredient>,
    usage: List<UsageObservation> = emptyList()
  ): List<PantryItem> {
    val id = checkup.item.id
    return when (answer) {
      CheckupAnswer.FINISHED, CheckupAnswer.WASTED -> pantry.filterNot { it.id == id }
      CheckupAnswer.STILL_HAVE ->
        pantry.map { if (it.id == id) snoozed(checkup.copy(item = it), now, householdSize, catalog, usage) else it }
      CheckupAnswer.LITTLE_LEFT -> pantry.map {
        if (it.id != id) it else {
          val quarter = it.quantity * LITTLE_LEFT_SHARE
          val left = if (it.unit.group == pl.spizarnia.app.model.UnitGroup.MASS ||
            it.unit.group == pl.spizarnia.app.model.UnitGroup.VOLUME
          ) KitchenEngine.roundQty(quarter) else kotlin.math.ceil(quarter).coerceAtLeast(1.0)
          it.copy(
            quantity = left.coerceAtMost(it.quantity),
            remindAfter = now + LITTLE_LEFT_DAYS * DAY_MS,
            snoozeCount = it.snoozeCount + 1,
            updatedAt = now
          )
        }
      }
    }
  }
}
