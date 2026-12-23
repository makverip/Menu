package pl.spizarnia.app.data

import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.PrepAhead
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.StepTimer
import pl.spizarnia.app.model.StepUse

/** A recipe with every v2 field set to a non-default value. */
object RecipeV2Samples {
  val full = Recipe(
    id = "custom_v2",
    titlePl = "Naleśniki",
    titleUk = "Млинці",
    categoryId = "breakfast",
    timeMinutes = 40,
    baseServings = 4,
    emoji = "🥞",
    ingredients = listOf(
      RecipeIngredient("flour", "Mąka", "Борошно", 250.0, "g", section = "dough", notePl = "przesiana", noteUk = "просіяне"),
      RecipeIngredient("butter", "Masło", "Масло", 20.0, "g", key = "butter_fry", scaling = "fixed"),
      RecipeIngredient("sugar", "Cukier", "Цукор", 1.0, "tbsp", optional = true, scaling = "to_taste", section = "serve")
    ),
    stepsPl = listOf("Zmieszaj.", "Smaż."),
    stepsUk = listOf("Змішайте.", "Смажте."),
    isCustom = true,
    isFavorite = true,
    imageUrl = "https://example.com/n.webp",
    cuisineId = "polish",
    sharedWithFamily = true,
    schema = 2,
    courseId = "breakfast",
    mealTimes = listOf("breakfast", "dinner"),
    tags = listOf("kids", "quick"),
    difficulty = 2,
    activeMinutes = 25,
    prepAhead = listOf(PrepAhead("Wyjmij masło.", "Дістаньте масло.", 30)),
    yieldMode = "pieces",
    yieldCount = 12,
    seasonMonths = listOf(2, 3),
    popularity = 80,
    steps = listOf(
      RecipeStep(
        id = "s1", action = "whisk", textPl = "Zmieszaj {i:flour|mąkę}.", textUk = "Змішайте {i:flour|борошно}.",
        uses = listOf(StepUse("flour")), tools = listOf("bowl", "whisk"), sectionPl = "Ciasto", sectionUk = "Тісто"
      ),
      RecipeStep(
        id = "s2", action = "fry", textPl = "Smaż na {i:butter_fry|maśle}.", textUk = "Смажте на {i:butter_fry|маслі}.",
        uses = listOf(StepUse("butter_fry", 0.5)), timer = StepTimer(60, 90, "Naleśnik", "Млинець"), heat = "medium",
        oven = OvenSetting(200, "fan", false), background = true, after = listOf("s1"),
        cuePl = "aż się zarumieni", cueUk = "до рум'яності", photo = "asset:///recipes/x.webp"
      )
    )
  )
}
