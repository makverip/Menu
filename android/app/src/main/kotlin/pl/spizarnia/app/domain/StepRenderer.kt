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
data class OvenReminder(val stepIndex: Int, val oven: OvenSetting)

/** One kind of kitchen tool and how many a recipe needs at the same time. */
data class ToolNeed(val id: String, val count: Int)

/** Small pure helpers over a recipe's [StepView]s (plan §B3: parallel work, oven preheating). */
object CookingFlow {
  /** A step with no timer still takes the cook a moment. */
  private const val UNTIMED_STEP_MINUTES = 3

  /** How long an oven takes to heat up when neither the vocabulary nor the recipe says otherwise. */
  const val DEFAULT_PREHEAT_MINUTES = 12

  /**
   * Rough length of one step for planning: its timer, a few minutes when it has none, nothing for
   * a background step (it runs while the cook does the next ones).
   */
  private fun stepSeconds(s: StepView): Int {
    val t = s.timers.firstOrNull()
    return when {
      s.background -> 0
      t != null -> t.minSec
      else -> UNTIMED_STEP_MINUTES * 60
    }
  }

  private fun firstPreheatStep(steps: List<StepView>): Int =
    steps.indexOfFirst { it.oven != null && it.oven.preheat }

  /**
   * The first step that needs a preheated oven, and the minutes of work before it: the timers of
   * the earlier foreground steps (background ones run meanwhile) plus a few minutes per untimed step.
   */
  fun ovenHint(steps: List<StepView>): OvenHint? {
    val first = firstPreheatStep(steps)
    if (first < 0) return null
    val seconds = steps.subList(0, first).sumOf { stepSeconds(it) }
    return OvenHint(first, steps[first].oven!!, (seconds + 59) / 60)
  }

  /**
   * The step during which the oven should be switched on: going back from the first oven step, the
   * first step from which the work until the oven reaches [preheatMinutes]. When all the work
   * before it is shorter, the very first step. Null without an oven step, or when the oven step is
   * the first one (the "Przygotuj" page already says to heat it right away).
   */
  fun ovenReminder(steps: List<StepView>, preheatMinutes: Int = DEFAULT_PREHEAT_MINUTES): OvenReminder? {
    val first = firstPreheatStep(steps)
    if (first <= 0) return null
    val oven = steps[first].oven!!
    val needed = preheatMinutes.coerceAtLeast(1) * 60
    var seconds = 0
    for (j in first - 1 downTo 0) {
      seconds += stepSeconds(steps[j])
      if (seconds >= needed) return OvenReminder(j, oven)
    }
    return OvenReminder(0, oven)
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
