package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.StepTimer
import pl.spizarnia.app.model.UnitCode

/** One piece of a step's text as the cooking mode shows it. */
sealed interface RenderedSegment {
  data class Text(val text: String) : RenderedSegment

  /** An inline chip: [label] is the author's form or the ingredient's name; [amountText] is scaled. */
  data class IngredientChip(
    val key: String,
    val label: String,
    val amountText: String,
    val ingredient: RecipeIngredient?
  ) : RenderedSegment

  /** A scaled free quantity (`{q:1800 ml}` → "2,7 l"). */
  data class Quantity(val text: String) : RenderedSegment
}

/** An ingredient card under the step text: photo, name, scaled amount. */
data class StepIngredient(
  val key: String,
  val ingredient: RecipeIngredient,
  val amount: ScaledAmount,
  val amountText: String
)

/** Everything one page of the cooking mode needs, for structured and text-only steps alike. */
data class StepView(
  val index: Int,
  val id: String,
  val action: String,
  val segments: List<RenderedSegment>,
  val ingredients: List<StepIngredient>,
  /** The structured timer, or every duration found in a text-only step. */
  val timers: List<StepTimer>,
  val heat: String,
  val oven: OvenSetting?,
  val tools: List<String>,
  val background: Boolean,
  val after: List<String>,
  val section: String,
  val cue: String,
  /** True when the step came from plain text through [StepTextAnalyzer]. */
  val fromText: Boolean
) {
  /** The step's text without chips, for the overview sheet and screen readers. */
  val plainText: String
    get() = segments.joinToString("") {
      when (it) {
        is RenderedSegment.Text -> it.text
        is RenderedSegment.IngredientChip -> if (it.amountText.isBlank()) it.label else "${it.label} (${it.amountText})"
        is RenderedSegment.Quantity -> it.text
      }
    }
}

/**
 * Turns recipe steps into [StepView]s for the chosen servings (plan §B2/§B6). Structured steps get
 * their tokens rendered (ingredient chips with `quantity × part × k`, scaled `{q:}` amounts);
 * text-only steps are read by [StepTextAnalyzer] and keep their text as written: numbers inside
 * free text are never scaled, only the ingredient cards are.
 */
object StepRenderer {

  fun render(recipe: Recipe, servings: Int, lang: AppLanguage): List<StepView> {
    val k = CookingScaler.factor(recipe, servings)
    return if (recipe.hasStructuredSteps) {
      recipe.steps.mapIndexed { i, step -> renderStructured(recipe, step, i, k, lang) }
    } else {
      recipe.steps(lang).ifEmpty { listOf(recipe.title(lang)) }
        .mapIndexed { i, text -> renderText(recipe, text, i, k, lang) }
    }
  }

  fun renderStructured(recipe: Recipe, step: RecipeStep, index: Int, k: Double, lang: AppLanguage): StepView {
    val partByKey = step.uses.associate { it.key to it.part }
    val segments = StepTokens.parse(step.text(lang)).map { seg ->
      when (seg) {
        is StepSegment.Text -> RenderedSegment.Text(seg.text)
        is StepSegment.Ingredient -> {
          val ing = recipe.ingredientByKey(seg.key)
          if (ing == null) {
            RenderedSegment.Text(seg.form.ifBlank { seg.key })
          } else {
            val part = partByKey[seg.key] ?: 1.0
            RenderedSegment.IngredientChip(
              key = seg.key,
              label = seg.form.ifBlank { ing.displayName(lang).lowercase() },
              amountText = amountText(CookingScaler.scale(ing, k, part), part, lang),
              ingredient = ing
            )
          }
        }
        is StepSegment.Quantity -> {
          val unit = UnitCode.fromAny(seg.unitCode)
          RenderedSegment.Quantity(CookingScaler.format(CookingScaler.scaleFree(seg.amount, unit, k), lang))
        }
      }
    }
    // Cards: the step's `uses`, then any ingredient the text names that `uses` left out.
    val keys = (step.uses.map { it.key } + StepTokens.ingredientKeys(step.text(lang))).distinct()
    val cards = keys.mapNotNull { key ->
      val ing = recipe.ingredientByKey(key) ?: return@mapNotNull null
      val part = partByKey[key] ?: 1.0
      val amount = CookingScaler.scale(ing, k, part)
      StepIngredient(key, ing, amount, amountText(amount, part, lang))
    }
    return StepView(
      index = index,
      id = step.id.ifBlank { "s${index + 1}" },
      action = step.action,
      segments = segments,
      ingredients = cards,
      timers = listOfNotNull(step.timer),
      heat = step.heat,
      oven = step.oven,
      tools = step.tools,
      background = step.background,
      after = step.after,
      section = step.section(lang),
      cue = step.cue(lang),
      fromText = false
    )
  }

  /** A mention (`part: 0`) names a product another step measures, so it carries no amount. */
  private fun amountText(amount: ScaledAmount, part: Double, lang: AppLanguage): String =
    if (part == 0.0) "" else CookingScaler.format(amount, lang)

  fun renderText(recipe: Recipe, text: String, index: Int, k: Double, lang: AppLanguage): StepView {
    val analysis = StepTextAnalyzer.analyze(text, recipe, lang)
    val cards = analysis.ingredientKeys.mapNotNull { key ->
      val idx = recipe.ingredients.indices.firstOrNull { CookingScaler.ingredientKey(recipe.ingredients[it], it) == key }
        ?: return@mapNotNull null
      val ing = recipe.ingredients[idx]
      val amount = CookingScaler.scale(ing, k)
      StepIngredient(key, ing, amount, CookingScaler.format(amount, lang))
    }
    val timers = analysis.durations
      .map { StepTimer(minSec = it.minSec, maxSec = it.maxSec) }
      .distinct()
    return StepView(
      index = index,
      id = "t${index + 1}",
      action = analysis.action,
      segments = listOf(RenderedSegment.Text(text)),
      ingredients = cards,
      timers = timers,
      heat = analysis.heat,
      oven = analysis.celsius?.let { OvenSetting(celsius = it, mode = analysis.ovenMode) },
      tools = emptyList(),
      background = false,
      after = emptyList(),
      section = "",
      cue = "",
      fromText = true
    )
  }
}

/** Preheat hint: the first oven step and roughly how long until the cook gets there. */
data class OvenHint(val stepIndex: Int, val oven: OvenSetting, val minutesUntil: Int)

/** "Switch the oven on now": shown on step [stepIndex], with the settings of the first oven step. */
data class OvenReminder(
  val stepIndex: Int,
  val oven: OvenSetting,
  /** How long into the step: dough that rises for two hours needs the oven near their end. 0 = at once. */
  val minutesLater: Int = 0
)

/** One kind of kitchen tool and how many a recipe needs at the same time. */
data class ToolNeed(val id: String, val count: Int)

/** Small pure helpers over a recipe's [StepView]s (plan §B3: parallel work, oven preheating). */
object CookingFlow {
  /** A step with no timer still takes the cook a moment. */
  private const val UNTIMED_STEP_MINUTES = 3

  /** How long an oven takes to heat up when neither the vocabulary nor the recipe says otherwise. */
  const val DEFAULT_PREHEAT_MINUTES = 12

  /** Sooner than this it is simply "now": the cook reads the step once. */
  private const val WORTH_WAITING_MINUTES = 15

  private fun stepSeconds(s: StepView): Int = s.timers.firstOrNull()?.minSec ?: (UNTIMED_STEP_MINUTES * 60)

  private fun firstPreheatStep(steps: List<StepView>): Int =
    steps.indexOfFirst { it.oven != null && it.oven.preheat }

  /**
   * When each step can begin, in seconds from the first one. A background step (rising, marinating,
   * simmering) keeps the cook waiting only for the steps that may not start without it: with `after`
   * those are the named ones, without it the author said nothing and the oven waits for all of them,
   * while the hands do the steps in between.
   */
  private fun startSeconds(steps: List<StepView>): List<Int> {
    val starts = ArrayList<Int>(steps.size)
    val endOf = HashMap<String, Int>()
    var handsFree = 0
    var allDone = 0
    for (s in steps) {
      val waitsFor = when {
        s.after.isNotEmpty() -> s.after.maxOf { endOf[it] ?: 0 }
        s.oven != null || s.background -> allDone
        else -> 0
      }
      val start = maxOf(handsFree, waitsFor)
      val end = start + stepSeconds(s)
      starts += start
      endOf[s.id] = end
      allDone = maxOf(allDone, end)
      handsFree = if (s.background) start else end
    }
    return starts
  }

  /** The first step that needs a preheated oven, and the minutes until it can begin. */
  fun ovenHint(steps: List<StepView>): OvenHint? {
    val first = firstPreheatStep(steps)
    if (first < 0) return null
    return OvenHint(first, steps[first].oven!!, (startSeconds(steps)[first] + 59) / 60)
  }

  /**
   * The step during which the oven should be switched on: the last one that begins [preheatMinutes]
   * or more before the oven is needed, and how long into it. When all the work before the oven is
   * shorter, the very first step. Null without an oven step, or when the oven step is the first one
   * (the "Przygotuj" page already says to heat it right away).
   */
  fun ovenReminder(steps: List<StepView>, preheatMinutes: Int = DEFAULT_PREHEAT_MINUTES): OvenReminder? {
    val first = firstPreheatStep(steps)
    if (first <= 0) return null
    val oven = steps[first].oven!!
    val starts = startSeconds(steps)
    val switchOn = starts[first] - preheatMinutes.coerceAtLeast(1) * 60
    val step = (first - 1 downTo 0).firstOrNull { starts[it] <= switchOn } ?: return OvenReminder(0, oven)
    val later = (switchOn - starts[step]) / 60
    return OvenReminder(step, oven, if (later >= WORTH_WAITING_MINUTES) later else 0)
  }

  /**
   * While background step [index] runs, a later step the author allowed to start already (its
   * `after` only names steps before [index]); null when there is none or the next step is it anyway.
   */
  fun parallelStep(steps: List<StepView>, index: Int): Int? {
    val current = steps.getOrNull(index) ?: return null
    if (!current.background) return null
    val doneIds = steps.subList(0, index).map { it.id }.toSet()
    for (j in index + 1 until steps.size) {
      val s = steps[j]
      if (s.after.isEmpty()) continue
      if (current.id in s.after) continue
      if (doneIds.containsAll(s.after)) return j
    }
    return null
  }

  /**
   * The tools the steps use, in first-use order, with how many of each. A step that names a pot
   * twice needs a second one while the first is busy, so the recipe needs two.
   */
  fun tools(steps: List<StepView>): List<ToolNeed> =
    steps.flatMap { it.tools }.distinct().map { tool -> ToolNeed(tool, steps.maxOf { s -> s.tools.count { it == tool } }) }
}
