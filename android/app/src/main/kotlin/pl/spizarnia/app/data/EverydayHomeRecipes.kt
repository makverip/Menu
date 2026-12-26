package pl.spizarnia.app.data

import pl.spizarnia.app.data.SeedCatalog.ri
import pl.spizarnia.app.domain.StepRenderer
import pl.spizarnia.app.domain.StepTextAnalyzer
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.RecipeCuisine
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.StepTimer
import pl.spizarnia.app.model.StepUse
import pl.spizarnia.app.model.UnitCode

/**
 * The dishes people actually cook on a Tuesday evening: a chicken fillet in butter, cutlets in egg
 * and flour, potatoes in a pan, pasta with mince, pancakes. Two to five real ingredients, plus the
 * salt and pepper every kitchen already has (see `KitchenEngine.assumedHouseholdStaples`).
 *
 * The curated world catalog answers "what shall we eat?"; this one answers "what can I cook right
 * now with a fillet, potatoes and eggs?" — which is the question a half-empty pantry actually asks.
 */
internal object EverydayHomeRecipes {
  /** Bump when a recipe here changes, so installed databases pick it up. */
  const val REVISION = 5

  private fun r(
    id: String,
    titlePl: String,
    titleUk: String,
    category: RecipeCategory,
    timeMinutes: Int,
    baseServings: Int,
    image: String,
    ingredients: List<pl.spizarnia.app.model.RecipeIngredient>,
    stepsPl: List<String>,
    stepsUk: List<String>,
    cuisine: RecipeCuisine = RecipeCuisine.HOME_CLASSIC,
    /** Shown in the photo slot when [image] is blank. */
    emoji: String = "",
    courseId: String = ""
  ) = Recipe(
    id = id,
    titlePl = titlePl,
    titleUk = titleUk,
    categoryId = category.id,
    cuisineId = cuisine.id,
    timeMinutes = timeMinutes,
    baseServings = baseServings,
    imageUrl = if (image.isBlank()) "" else "asset:///recipes/$image",
    emoji = emoji,
    courseId = courseId,
    ingredients = ingredients,
    stepsPl = stepsPl,
    stepsUk = stepsUk
  )

  /**
   * A text step is shown as written, so an amount in it would ignore the servings. A recipe whose
   * text writes one as {q:300 ml} gets structured steps instead: the amount is scaled, and the
   * timer, heat and ingredient cards are still read from the text.
   */
  private fun withAmounts(recipe: Recipe): Recipe {
    if ((recipe.stepsPl + recipe.stepsUk).none { "{q:" in it }) return recipe
    fun plain(step: RecipeStep, lang: AppLanguage) =
      StepRenderer.renderStructured(recipe, step, 0, 1.0, lang).plainText
    val steps = recipe.stepsPl.indices.map { i ->
      val draft = RecipeStep(id = "s${i + 1}", textPl = recipe.stepsPl[i], textUk = recipe.stepsUk[i])
      val polish = StepTextAnalyzer.analyze(plain(draft, AppLanguage.PL), recipe, AppLanguage.PL)
      val ukrainian = StepTextAnalyzer.analyze(plain(draft, AppLanguage.UK), recipe, AppLanguage.UK)
      draft.copy(
        action = polish.action,
        uses = (polish.ingredientKeys + ukrainian.ingredientKeys).distinct().map { StepUse(it) },
        timer = polish.durations.firstOrNull()?.let { StepTimer(it.minSec, it.maxSec) },
        heat = polish.heat,
        oven = polish.celsius?.let { OvenSetting(it, polish.ovenMode) }
      )
    }
    return recipe.copy(
      schema = 2,
      steps = steps,
      stepsPl = steps.map { plain(it, AppLanguage.PL) },
      stepsUk = steps.map { plain(it, AppLanguage.UK) }
    )
  }

  // ==================== 1. Pierś z kurczaka i drób ====================

  private val poultry: List<Recipe> = listOf(
    r(
      "rec_eh_chicken_butter_pan",
      "Złocisty filet z kurczaka z patelni",
      "Золотисте куряче філе з пательні",
      RecipeCategory.LUNCH_DINNER, 15, 2, "rec_eh_chicken_butter_pan.webp",
      listOf(
        ri("chicken_fillet", 400.0, UnitCode.GRAM),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Przekrój piersi wzdłuż na dwa cieńsze płaty, osusz je i obficie dopraw solą i pieprzem.",
        "Rozgrzej masło na średnio-wysokim ogniu i smaż mięso 4–5 minut z jednej strony, bez ruszania, aż zrobi się złote.",
        "Przewróć, przełącz na średni ogień i smaż kolejne 4–5 minut, polewając mięso masłem z patelni.",
        "Zdejmij z ognia i odstaw na 3 minuty pod przykryciem — sok zostanie w środku."
      ),
      listOf(
        "Розріжте філе вдовж на два тонші пласти, обсушіть і щедро посоліть та поперчіть.",
        "Розігрійте масло на середньо-сильному вогні й смажте м'ясо 4–5 хвилин з одного боку, не рухаючи, до золотої кірочки.",
        "Переверніть, перемкніть на середній вогонь і смажте ще 4–5 хвилин, поливаючи м'ясо маслом із пательні.",
        "Знявши з вогню, дайте полежати 3 хвилини під кришкою — сік залишиться всередині."
      )
    ),
    r(
      "rec_eh_chicken_egg_flour_cutlets",
      "Kotlety z kurczaka w jajku i mące",
      "Котлети з курячого філе в яйці та борошні",
      RecipeCategory.LUNCH_DINNER, 20, 3, "rec_eh_chicken_egg_flour_cutlets.webp",
      listOf(
        ri("chicken_fillet", 450.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("flour", 60.0, UnitCode.GRAM),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój filet na płaty grubości 1 cm, rozbij tłuczkiem i posól z obu stron.",
        "Roztrzep jajka w jednej miseczce, mąkę wsyp do drugiej; obtocz każdy kotlet najpierw w mące, potem w jajku.",
        "Smaż na rozgrzanym oleju na średnim ogniu po 3–4 minuty z każdej strony, aż panierka będzie równo złota.",
        "Odkładaj na papierowy ręcznik, by odsączyć nadmiar tłuszczu."
      ),
      listOf(
        "Наріжте філе пластами по 1 см, відбийте молоточком і посоліть з обох боків.",
        "Збийте яйця в одній мисці, борошно насипте в другу; обкачайте кожну котлету спершу в борошні, потім у яйці.",
        "Смажте на розігрітій олії на середньому вогні по 3–4 хвилини з кожного боку, до рівної золотої кірочки.",
        "Викладайте на паперовий рушник, щоб стік надлишок жиру."
      )
    ),
    r(
      "rec_eh_chicken_fried_potatoes",
      "Smażone ziemniaki z kurczakiem na jednej patelni",
      "Смажена картопля з куркою на одній пательні",
      RecipeCategory.LUNCH_DINNER, 25, 3, "rec_eh_chicken_fried_potatoes.webp",
      listOf(
        ri("chicken_fillet", 400.0, UnitCode.GRAM),
        ri("potatoes", 600.0, UnitCode.GRAM),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w cienkie półplasterki, a kurczaka w kostkę 2 cm.",
        "Na dużej patelni rozpuść masło, wrzuć kurczaka i smaż 5 minut na dużym ogniu, aż się zrumieni; przełóż na talerz.",
        "Na tę samą patelnię wsyp ziemniaki, przykryj i smaż 12 minut na średnim ogniu, mieszając co 4 minuty.",
        "Dodaj kurczaka z powrotem, posól i smaż razem jeszcze 4 minuty bez przykrycia, żeby ziemniaki chrupnęły."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її тонкими півкружальцями, а курку — кубиком 2 см.",
        "На великій пательні розтопіть масло, викладіть курку і смажте 5 хвилин на сильному вогні до рум'яності; відкладіть на тарілку.",
        "На ту саму пательню висипте картоплю, накрийте й смажте 12 хвилин на середньому вогні, перемішуючи кожні 4 хвилини.",
        "Поверніть курку, посоліть і смажте разом ще 4 хвилини без кришки, щоб картопля стала хрусткою."
      )
    ),
    r(
      "rec_eh_chicken_mash",
      "Kremowe purée ziemniaczane z podsmażonym kurczakiem",
      "Картопляне пюре з підсмаженою куркою",
      RecipeCategory.LUNCH_DINNER, 30, 3, "rec_eh_chicken_mash.webp",
      listOf(
        ri("chicken_fillet", 400.0, UnitCode.GRAM),
        ri("potatoes", 700.0, UnitCode.GRAM),
        ri("milk", 120.0, UnitCode.MILLILITER),
        ri("butter", 40.0, UnitCode.GRAM),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je, zalej osoloną wodą i gotuj 18–20 minut, aż będą zupełnie miękkie.",
        "W tym czasie pokrój kurczaka w paski, posól i smaż na {q:15 g} masła 8 minut na średnio-wysokim ogniu.",
        "Odcedź ziemniaki, wlej ciepłe mleko, dodaj resztę masła i rozgnieć na gładkie purée.",
        "Nałóż purée na talerze i ułóż na nim gorące paski kurczaka wraz z masłem z patelni."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її, залийте підсоленою водою і варіть 18–20 хвилин до повної м'якості.",
        "Тим часом наріжте курку смужками, посоліть і смажте на {q:15 g} масла 8 хвилин на середньо-сильному вогні.",
        "Злийте воду, влийте тепле молоко, додайте решту масла і розімніть у гладке пюре.",
        "Викладіть пюре на тарілки, а згори — гарячі смужки курки разом із маслом із пательні."
      )
    ),
    r(
      "rec_eh_chicken_pasta_milk_sauce",
      "Makaron z kurczakiem w szybkim sosie mleczno-masłowym",
      "Макарони з куркою у молочно-масляному соусі",
      RecipeCategory.LUNCH_DINNER, 20, 3, "rec_eh_chicken_pasta_milk_sauce.webp",
      listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("milk", 200.0, UnitCode.MILLILITER),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("flour", 15.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Wrzuć makaron do osolonego wrzątku i gotuj zgodnie z opakowaniem, zwykle 9 minut.",
        "Kurczaka pokrój w kostkę, posól i smaż na maśle 7 minut na średnio-wysokim ogniu.",
        "Oprósz mięso mąką, wymieszaj i po pół minuty wlej mleko; gotuj 3 minuty na małym ogniu, aż sos zgęstnieje.",
        "Przełóż odcedzony makaron na patelnię i wymieszaj z sosem przez minutę."
      ),
      listOf(
        "Закиньте макарони в підсолений окріп і варіть за інструкцією на упаковці, зазвичай 9 хвилин.",
        "Курку наріжте кубиком, посоліть і смажте на маслі 7 хвилин на середньо-сильному вогні.",
        "Притрусіть м'ясо борошном, перемішайте і через півхвилини влийте молоко; варіть 3 хвилини на малому вогні до загустіння.",
        "Викладіть зціджені макарони на пательню і перемішайте із соусом протягом хвилини."
      )
    ),
    r(
      "rec_eh_chicken_pasta_tomato",
      "Makaron z kurczakiem w sosie pomidorowym",
      "Макарони з курячим філе в томатному соусі",
      RecipeCategory.LUNCH_DINNER, 20, 3, "rec_eh_chicken_pasta_tomato.webp",
      listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("tomato_passata", 250.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj makaron w osolonej wodzie, zachowując pół szklanki wody z gotowania.",
        "Kurczaka pokrój w kostkę i smaż na oleju 6 minut na dużym ogniu, aż złapie kolor.",
        "Wlej passatę, posól i duś 6 minut na małym ogniu, rozcieńczając wodą z makaronu, jeśli sos zrobi się zbyt gęsty.",
        "Wmieszaj makaron do sosu i podgrzewaj razem jeszcze minutę."
      ),
      listOf(
        "Відваріть макарони в підсоленій воді, залишивши півсклянки відвару.",
        "Курку наріжте кубиком і смажте на олії 6 хвилин на сильному вогні до рум'яності.",
        "Влийте пасату, посоліть і тушкуйте 6 хвилин на малому вогні, розводячи відваром, якщо соус надто густий.",
        "Вмішайте макарони в соус і прогрійте разом ще хвилину."
      )
    ),
    r(
      "rec_eh_chicken_fried_rice_egg",
      "Smażony ryż z kurczakiem i jajkiem",
      "Смажений рис з куркою та яєчнею",
      RecipeCategory.LUNCH_DINNER, 25, 3, "rec_eh_chicken_fried_rice_egg.webp",
      listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("rice", 200.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj ryż w osolonej wodzie 12 minut, potem odcedź i rozłóż na talerzu, żeby odparował.",
        "Na połowie masła usmaż na dużym ogniu pokrojonego w kostkę kurczaka — 6 minut, aż się zrumieni.",
        "Odsuń mięso na brzeg patelni, wlej roztrzepane jajka i mieszaj 1 minutę, aż się zetną.",
        "Dodaj ryż i resztę masła, posól i smaż razem 4 minuty na dużym ogniu, cały czas mieszając."
      ),
      listOf(
        "Відваріть рис у підсоленій воді 12 хвилин, потім зцідіть і розкладіть на тарілці, щоб випарувалася волога.",
        "На половині масла обсмажте на сильному вогні нарізану кубиком курку — 6 хвилин до рум'яності.",
        "Відсуньте м'ясо до краю пательні, влийте збиті яйця і мішайте 1 хвилину, доки не схопляться.",
        "Додайте рис і решту масла, посоліть і смажте разом 4 хвилини на сильному вогні, постійно перемішуючи."
      )
    ),
    r(
      "rec_eh_chicken_noodle_potato_soup",
      "Prosty domowy rosół z kurczakiem, ziemniakami i makaronem",
      "Простий домашній суп з куркою, картоплею та макаронами",
      RecipeCategory.SOUP, 42, 4, "rec_eh_chicken_noodle_potato_soup.webp",
      listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("potatoes", 400.0, UnitCode.GRAM),
        ri("pasta", 100.0, UnitCode.GRAM),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 15.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM),
        ri("water", 1800.0, UnitCode.MILLILITER).copy(namePl = "Woda", nameUk = "Вода")
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w kostkę.",
        "Zalej pokrojonego w kostkę kurczaka {q:1800 ml} zimnej wody, zagotuj i zbierz szumowiny.",
        "Dodaj ziemniaki, posól i gotuj 12 minut na małym ogniu pod uchyloną pokrywką.",
        "Wsyp makaron i gotuj kolejne 8 minut, aż będzie miękki.",
        "Zdejmij z ognia, wrzuć masło, dopraw solą i pieprzem do smaku i odstaw na 5 minut pod przykryciem."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її кубиком.",
        "Залийте нарізану кубиком курку {q:1800 ml} холодної води, доведіть до кипіння і зніміть шумовиння.",
        "Додайте картоплю, посоліть і варіть 12 хвилин на малому вогні під нещільно накритою кришкою.",
        "Засипте макарони і варіть ще 8 хвилин до м'якості.",
        "Знявши з вогню, покладіть масло, досоліть і поперчіть до смаку та дайте настоятися 5 хвилин під кришкою."
      )
    ),
    r(
      "rec_eh_chicken_rice_soup",
      "Domowa zupa ryżowa z kurczakiem",
      "Домашній курячий суп з рисом і картоплею",
      RecipeCategory.SOUP, 48, 4, "rec_eh_chicken_rice_soup.webp",
      listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("potatoes", 400.0, UnitCode.GRAM),
        ri("rice", 80.0, UnitCode.GRAM),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 15.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM),
        ri("water", 1800.0, UnitCode.MILLILITER).copy(namePl = "Woda", nameUk = "Вода")
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w kostkę.",
        "Pokrój kurczaka w kostkę, zalej {q:1800 ml} wody, zagotuj, zbierz szumowiny i gotuj 10 minut na małym ogniu.",
        "Wsyp opłukany ryż i ziemniaki, posól i gotuj 15 minut, aż ryż zmięknie.",
        "Dodaj masło, zamieszaj i gotuj jeszcze 2 minuty.",
        "Dopraw solą i pieprzem do smaku i odstaw pod przykryciem na 5 minut przed podaniem."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її кубиком.",
        "Наріжте курку кубиком, залийте {q:1800 ml} води, доведіть до кипіння, зніміть шумовиння і варіть 10 хвилин на малому вогні.",
        "Засипте промитий рис і картоплю, посоліть і варіть 15 хвилин, доки рис не стане м'яким.",
        "Додайте масло, перемішайте і проваріть ще 2 хвилини.",
        "Досоліть і поперчіть до смаку та дайте настоятися під кришкою 5 хвилин перед подачею."
      )
    ),
    r(
      "rec_eh_chicken_chopped_patties_mayo",
      "Siekane placuszki z kurczaka z majonezem",
      "Рубані курячі котлетки-оладки з майонезом",
      RecipeCategory.LUNCH_DINNER, 35, 3, "rec_eh_chicken_chopped_patties_mayo.webp",
      listOf(
        ri("chicken_fillet", 450.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("flour", 45.0, UnitCode.GRAM),
        ri("mayo", 45.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój filet ostrym nożem w drobną kostkę 5 mm — nie miel go, od tego zależy soczystość.",
        "Wymieszaj mięso z jajkami, mąką, majonezem i solą; odstaw na 10 minut, żeby masa się związała.",
        "Nakładaj łyżką placuszki na rozgrzany olej i smaż po 3–4 minuty z każdej strony na średnim ogniu; przy przewracaniu dociśnij łopatką, by placki były równe i dopiekły się w środku."
      ),
      listOf(
        "Наріжте філе гострим ножем дрібним кубиком 5 мм — не перекручуйте, від цього залежить сочність.",
        "Змішайте м'ясо з яйцями, борошном, майонезом і сіллю; залиште на 10 хвилин, щоб маса зв'язалася.",
        "Викладайте ложкою оладки на розігріту олію і смажте по 3–4 хвилини з кожного боку на середньому вогні; перевертаючи, притискайте лопаткою, щоб котлетки були рівні й пропеклися всередині."
      )
    ),
    r(
      "rec_eh_chicken_warm_salad",
      "Ciepła sałatka z kurczakiem, jajkiem i pomidorem",
      "Теплий салат із курячим філе, яйцем і помідорами",
      RecipeCategory.LUNCH_DINNER, 18, 2, "rec_eh_chicken_warm_salad.webp",
      listOf(
        ri("chicken_fillet", 300.0, UnitCode.GRAM),
        ri("salad_mix", 120.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("mayo", 35.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      listOf(
        "Zalej jajka wodą i gotuj 9 minut od zagotowania, potem ostudź pod zimną wodą i obierz.",
        "Kurczaka pokrój w paski, posól i smaż 8 minut na suchej, dobrze rozgrzanej patelni na średnio-wysokim ogniu.",
        "Na talerzach rozłóż mix sałat, pomidory w ósemkach i ćwiartki jajek.",
        "Ułóż na wierzchu ciepłego kurczaka i polej majonezem rozprowadzonym łyżką wody."
      ),
      listOf(
        "Залийте яйця водою і варіть 9 хвилин від закипання, потім остудіть під холодною водою і почистіть.",
        "Курку наріжте смужками, посоліть і смажте 8 хвилин на сухій добре розігрітій пательні на середньо-сильному вогні.",
        "На тарілках розкладіть салатний мікс, помідори часточками та четвертинки яєць.",
        "Викладіть згори теплу курку і полийте майонезом, розведеним ложкою води."
      )
    ),
    r(
      "rec_eh_chicken_tomato_toast",
      "Ciepłe tosty z kurczakiem, pomidorem i majonezem",
      "Гарячі тости з куркою, помідором і майонезом",
      RecipeCategory.BREAKFAST, 15, 2, "rec_eh_chicken_tomato_toast.webp",
      listOf(
        ri("chicken_fillet", 250.0, UnitCode.GRAM),
        ri("bread", 4.0, UnitCode.SLICE),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("mayo", 30.0, UnitCode.GRAM),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój kurczaka w cienkie paski, posól i smaż na maśle 7 minut na średnio-wysokim ogniu. Przełóż kurczaka na talerz.",
        "Podsmaż kromki chleba na tej samej patelni po minucie z każdej strony, aż się zarumienią.",
        "Posmaruj tosty majonezem i ułóż na nich plasterki pomidora.",
        "Nałóż gorącego kurczaka, przykryj drugą kromką i przekrój na pół."
      ),
      listOf(
        "Наріжте курку тонкими смужками, посоліть і смажте на маслі 7 хвилин на середньо-сильному вогні. Перекладіть курку на тарілку.",
        "Підсмажте скибки хліба на тій самій пательні по хвилині з кожного боку до рум'яності.",
        "Намажте тости майонезом і викладіть кружальця помідора.",
        "Покладіть гарячу курку, накрийте другою скибкою і розріжте навпіл."
      )
    ),
    r(
      "rec_eh_chicken_omelette",
      "Omlet z podsmażonym kurczakiem i pomidorami",
      "Омлет з куркою та помідорами",
      RecipeCategory.BREAKFAST, 15, 2, "rec_eh_chicken_omelette.webp",
      listOf(
        ri("chicken_fillet", 200.0, UnitCode.GRAM),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("milk", 50.0, UnitCode.MILLILITER),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój kurczaka w drobną kostkę i smaż na maśle 6 minut na średnim ogniu.",
        "Dodaj pomidory w kostce i smaż 2 minuty, aż puszczą sok i odparują.",
        "Roztrzep jajka z mlekiem i solą, wlej na patelnię i zmniejsz ogień do małego.",
        "Przykryj i trzymaj 5 minut, aż omlet się zetnie, ale zostanie wilgotny w środku."
      ),
      listOf(
        "Наріжте курку дрібним кубиком і смажте на маслі 6 хвилин на середньому вогні.",
        "Додайте помідори кубиком і смажте 2 хвилини, доки не випарується сік.",
        "Збийте яйця з молоком і сіллю, влийте на пательню і зменшіть вогонь до малого.",
        "Накрийте кришкою і тримайте 5 хвилин, щоб омлет схопився, але залишився вологим усередині."
      )
    ),
    r(
      "rec_eh_chicken_onion_cream",
      "Kurczak duszony w cebuli i śmietanie",
      "Курка, тушкована в цибулі зі сметаною",
      RecipeCategory.LUNCH_DINNER, 22, 3, "rec_eh_chicken_onion_cream.webp",
      listOf(
        ri("chicken_fillet", 450.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("sour_cream", 150.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój kurczaka w kostkę, a cebulę w piórka.",
        "Rozpuść masło i smaż mięso 6 minut na dużym ogniu, aż złapie złoty kolor.",
        "Dodaj cebulę, przełącz na średni ogień i smaż 5 minut, aż zmięknie i zeszkli się.",
        "Zdejmij patelnię z ognia, wmieszaj śmietanę i sól, a potem duś 8 minut na małym ogniu bez przykrycia, aż sos zgęstnieje."
      ),
      listOf(
        "Наріжте курку кубиком, а цибулю — пір'ячками.",
        "Розтопіть масло і смажте м'ясо 6 хвилин на сильному вогні до золотого кольору.",
        "Додайте цибулю, перемкніть на середній вогонь і смажте 5 хвилин, доки вона не стане прозорою.",
        "Зніміть пательню з вогню, вмішайте сметану з сіллю, а тоді тушкуйте 8 хвилин на малому вогні без кришки до загустіння соусу."
      )
    ),
    r(
      "rec_eh_chicken_thighs_potatoes_oven",
      "Pieczone udka z kurczaka z ziemniakami",
      "Запечені курячі стегна з картоплею",
      RecipeCategory.LUNCH_DINNER, 60, 4, "rec_eh_chicken_thighs_potatoes_oven.webp",
      listOf(
        ri("chicken_thighs", 600.0, UnitCode.GRAM),
        ri("potatoes", 700.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("salt", 8.0, UnitCode.GRAM),
        ri("black_pepper", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Rozgrzej piekarnik do 200 °C. Obierz i umyj ziemniaki, pokrój je w grube ćwiartki.",
        "Wymieszaj ziemniaki z olejem i połową soli i pieprzu, rozłóż na blasze. Udka natrzyj resztą soli i pieprzu i ułóż na ziemniakach skórą do góry.",
        "Piecz 35 minut w 200 °C.",
        "Podnieś temperaturę do 220 °C i dopiekaj w piekarniku 10 minut, aż skórka będzie chrupiąca, a sok z nakłutego udka będzie przezroczysty."
      ),
      listOf(
        "Розігрійте духовку до 200 °C. Почистіть і помийте картоплю, наріжте її великими четвертинками.",
        "Перемішайте картоплю з олією та половиною солі й перцю, розкладіть на деко. Стегна натріть рештою солі й перцю та покладіть на картоплю шкірою догори.",
        "Запікайте 35 хвилин при 200 °C.",
        "Підніміть температуру до 220 °C і допікайте в духовці 10 хвилин, доки шкірка не стане хрусткою, а сік із проколу не піде прозорий."
      )
    ),
    r(
      "rec_eh_chicken_drumsticks_garlic",
      "Pałki z kurczaka z czosnkiem w złocistej skórce",
      "Курячі гомілки з часником на пательні",
      RecipeCategory.LUNCH_DINNER, 35, 3, "rec_eh_chicken_drumsticks_garlic.webp",
      listOf(
        ri("chicken_drumsticks", 600.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Osusz pałki papierowym ręcznikiem i natrzyj solą — mokra skóra nigdy nie zbrązowieje.",
        "Rozgrzej olej i smaż pałki 10 minut na średnio-wysokim ogniu, obracając je co 2–3 minuty.",
        "Dodaj rozgnieciony czosnek, przykryj patelnię i duś 18 minut na małym ogniu.",
        "Zdejmij pokrywkę i podsmaż jeszcze 4 minuty, żeby skórka odzyskała chrupkość. Sok z mięsa nakłutego przy kości ma być przezroczysty."
      ),
      listOf(
        "Обсушіть гомілки паперовим рушником і натріть сіллю — мокра шкірка ніколи не підрум'яниться.",
        "Розігрійте олію і смажте гомілки 10 хвилин на середньо-сильному вогні, перевертаючи кожні 2–3 хвилини.",
        "Додайте роздавлений часник, накрийте пательню і тушкуйте 18 хвилин на малому вогні.",
        "Зніміть кришку і підсмажте ще 4 хвилини, щоб шкірка знову стала хрусткою. Сік із проколу біля кістки має бути прозорим."
      )
    ),
    r(
      "rec_eh_chicken_wings_soy_glaze",
      "Chrupiące skrzydełka w glazurze sojowo-ketchupowej",
      "Хрусткі курячі крильця в соєво-кетчуповій глазурі",
      RecipeCategory.SNACK, 42, 3, "rec_eh_chicken_wings_soy_glaze.webp",
      listOf(
        ri("chicken_wings", 600.0, UnitCode.GRAM),
        ri("soy_sauce", 30.0, UnitCode.MILLILITER),
        ri("ketchup", 30.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Rozgrzej piekarnik do 210 °C i wymieszaj skrzydełka z olejem, sosem sojowym, ketchupem i pieprzem.",
        "Rozłóż je w jednej warstwie na blasze — stłoczone będą się dusić, a nie piec.",
        "Piecz 20 minut, potem przewróć i polej sosem, który zebrał się na blasze.",
        "Dopiekaj 10 minut, aż glazura skarmelizuje się i zacznie lepko błyszczeć, a sok z nakłutego skrzydełka będzie przezroczysty."
      ),
      listOf(
        "Розігрійте духовку до 210 °C і перемішайте крильця з олією, соєвим соусом, кетчупом і перцем.",
        "Розкладіть їх одним шаром на деко — скупчені вони тушкуватимуться, а не запікатимуться.",
        "Запікайте 20 хвилин, потім переверніть і полийте соусом, що зібрався на деку.",
        "Допікайте 10 хвилин, доки глазур не скарамелізується і не почне липко блищати, а сік із проколу не стане прозорим."
      )
    ),
    r(
      "rec_eh_chicken_liver_onion",
      "Wątróbka drobiowa smażona z cebulką",
      "Куряча печінка смажена з цибулею",
      RecipeCategory.LUNCH_DINNER, 18, 3, "rec_eh_chicken_liver_onion.webp",
      listOf(
        ri("chicken_liver", 450.0, UnitCode.GRAM),
        ri("onion", 2.0, UnitCode.PCS),
        ri("flour", 30.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Oczyść wątróbkę z błon, osusz ręcznikiem papierowym i obtocz w mące — to ona utrzyma sok w środku.",
        "Smaż ją na rozgrzanym oleju 3 minuty z każdej strony na dużym ogniu i przełóż na talerz.",
        "Na tej samej patelni podsmaż cebulę w piórkach 6 minut na średnim ogniu, aż zmięknie i zrobi się słodka.",
        "Dodaj wątróbkę z powrotem, posól i smaż razem 2 minuty — solona wcześniej stwardnieje. W środku nie może być różowa."
      ),
      listOf(
        "Очистіть печінку від плівок, обсушіть паперовим рушником і обкачайте в борошні — саме воно втримає сік усередині.",
        "Смажте її на розігрітій олії по 3 хвилини з кожного боку на сильному вогні і відкладіть на тарілку.",
        "На тій самій пательні підсмажте цибулю пір'ячками 6 хвилин на середньому вогні, доки не стане солодкою.",
        "Поверніть печінку, посоліть і смажте разом 2 хвилини — посолена раніше, вона затвердіє. Усередині вона не має бути рожевою."
      )
    )
  )

  // ==================== 2. Wieprzowina, mięso mielone, wołowina, kiełbasa i boczek ====================

  private val meat: List<Recipe> = listOf(
    r(
      "rec_eh_schabowy_classic",
      "Klasyczny kotlet schabowy z patelni",
      "Класична свиняча відбивна (шніцель) на пательні",
      RecipeCategory.LUNCH_DINNER, 30, 4, "rec_eh_schabowy_classic.webp",
      listOf(
        ri("pork_loin", 500.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("breadcrumbs", 80.0, UnitCode.GRAM),
        ri("flour", 30.0, UnitCode.GRAM),
        ri("oil", 40.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój schab na plastry 1,5 cm, rozbij tłuczkiem do 7 mm i dopraw solą z obu stron.",
        "Przygotuj trzy miseczki: mąka, roztrzepane jajka, bułka tarta — i obtaczaj w tej kolejności.",
        "Smaż na dobrze rozgrzanym oleju po 3–4 minuty z każdej strony na średnio-wysokim ogniu.",
        "Odkładaj na kratkę, nie na talerz — panierka zostanie chrupiąca także od spodu."
      ),
      listOf(
        "Наріжте свинячу корейку скибками 1,5 см, відбийте молоточком до 7 мм і посоліть з обох боків.",
        "Підготуйте три мисочки: борошно, збиті яйця, сухарі — і обкачуйте саме в такому порядку.",
        "Смажте на добре розігрітій олії по 3–4 хвилини з кожного боку на середньо-сильному вогні.",
        "Викладайте на решітку, а не на тарілку — панірування залишиться хрустким і знизу."
      )
    ),
    r(
      "rec_eh_pork_fried_potatoes",
      "Smażona wieprzowina z ziemniakami po domowemu",
      "Смажена свинина з картоплею по-домашньому",
      RecipeCategory.LUNCH_DINNER, 38, 4, "rec_eh_pork_fried_potatoes.webp",
      listOf(
        ri("pork_loin", 450.0, UnitCode.GRAM),
        ri("potatoes", 700.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w półplasterki.",
        "Pokrój mięso w kostkę 2 cm i smaż na oleju 8 minut na dużym ogniu, nie mieszając zbyt często.",
        "Dodaj cebulę w piórkach i smaż 4 minuty, aż się zeszkli.",
        "Wsyp ziemniaki, przykryj i smaż 12 minut na średnim ogniu, mieszając dwa razy.",
        "Posól, zdejmij pokrywkę i smaż 4 minuty na dużym ogniu, aż ziemniaki się zrumienią."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її півкружальцями.",
        "Наріжте м'ясо кубиком 2 см і смажте на олії 8 хвилин на сильному вогні, не перемішуючи надто часто.",
        "Додайте цибулю пір'ячками і смажте 4 хвилини, доки не стане прозорою.",
        "Висипте картоплю, накрийте і смажте 12 хвилин на середньому вогні, двічі перемішавши.",
        "Посоліть, зніміть кришку і смажте 4 хвилини на сильному вогні, доки картопля не зарум'яниться."
      )
    ),
    r(
      "rec_eh_pork_gravy_pasta",
      "Wieprzowina w prostym sosie własnym z makaronem",
      "Свинина, тушкована в підливі, з макаронами",
      RecipeCategory.LUNCH_DINNER, 35, 4, "rec_eh_pork_gravy_pasta.webp",
      listOf(
        ri("pork_loin", 450.0, UnitCode.GRAM),
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("flour", 20.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój mięso w paski i obsmaż na oleju 7 minut na dużym ogniu, aż zbrązowieje.",
        "Dodaj cebulę w kostce, smaż 4 minuty, oprósz mąką i wymieszaj, żeby wchłonęła tłuszcz.",
        "Wlej {q:300 ml} wrzątku, posól i duś 18 minut na małym ogniu pod przykryciem, aż sos zgęstnieje.",
        "W tym czasie ugotuj makaron i podaj go polany gorącym sosem z mięsem."
      ),
      listOf(
        "Наріжте м'ясо смужками і обсмажте на олії 7 хвилин на сильному вогні до рум'яності.",
        "Додайте цибулю кубиком, смажте 4 хвилини, притрусіть борошном і перемішайте, щоб воно ввібрало жир.",
        "Влийте {q:300 ml} окропу, посоліть і тушкуйте 18 хвилин на малому вогні під кришкою до загустіння.",
        "Тим часом відваріть макарони і подайте їх, политі гарячою підливою з м'ясом."
      )
    ),
    r(
      "rec_eh_pork_neck_onion",
      "Soczysta karkówka z patelni z cebulką",
      "Соковита свиняча шия (карківка) на пательні",
      RecipeCategory.LUNCH_DINNER, 25, 3, "rec_eh_pork_neck_onion.webp",
      listOf(
        ri("pork_neck", 500.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM),
        ri("black_pepper", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój karkówkę na steki grubości 1,5 cm, osusz i dopraw solą oraz pieprzem.",
        "Rozgrzej olej do lekkiego dymu i smaż mięso 4 minuty z jednej strony bez ruszania.",
        "Przewróć, dołóż cebulę w piórkach i smaż razem 6 minut na średnim ogniu.",
        "Przykryj i trzymaj 5 minut na najmniejszym ogniu — karkówka dojdzie i zostanie soczysta."
      ),
      listOf(
        "Наріжте шию стейками по 1,5 см, обсушіть і приправте сіллю та перцем.",
        "Розігрійте олію до легкого диму і смажте м'ясо 4 хвилини з одного боку, не рухаючи.",
        "Переверніть, додайте цибулю пір'ячками і смажте разом 6 хвилин на середньому вогні.",
        "Накрийте і тримайте 5 хвилин на найменшому вогні — м'ясо дійде і залишиться соковитим."
      )
    ),
    r(
      "rec_eh_pork_ribs_glazed",
      "Pieczone żeberka wieprzowe w glazurze",
      "Запечені свинячі реберця в глазурі",
      RecipeCategory.LUNCH_DINNER, 115, 3, "rec_eh_pork_ribs_glazed.webp",
      listOf(
        ri("pork_ribs", 700.0, UnitCode.GRAM),
        ri("ketchup", 60.0, UnitCode.GRAM),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("salt", 8.0, UnitCode.GRAM)
      ),
      listOf(
        "Natrzyj żeberka solą i rozgniecionym czosnkiem, włóż do naczynia i przykryj folią.",
        "Piecz 90 minut w 175 °C — pod folią mięso odejdzie od kości.",
        "Zdejmij folię, posmaruj żeberka ketchupem i podnieś temperaturę piekarnika do 220 °C.",
        "Dopiekaj w piekarniku 15 minut, smarując raz w połowie, aż glazura zrobi się ciemna i lepka."
      ),
      listOf(
        "Натріть реберця сіллю та роздавленим часником, складіть у форму і накрийте фольгою.",
        "Запікайте 90 хвилин при 175 °C — під фольгою м'ясо відійде від кістки.",
        "Зніміть фольгу, намажте реберця кетчупом і підніміть температуру в духовці до 220 °C.",
        "Допікайте в духовці 15 хвилин, змастивши ще раз посередині, доки глазур не стане темною і липкою."
      )
    ),
    r(
      "rec_eh_minced_cutlets_bread_milk",
      "Domowe kotlety mielone z patelni",
      "Домашні котлети з фаршу на пательні",
      RecipeCategory.LUNCH_DINNER, 25, 4, "rec_eh_minced_cutlets_bread_milk.webp",
      listOf(
        ri("minced_meat", 500.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("bread", 2.0, UnitCode.SLICE),
        ri("milk", 60.0, UnitCode.MILLILITER),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      listOf(
        "Zalej kromki chleba mlekiem i odstaw na 5 minut, potem rozdrobnij widelcem.",
        "Wymieszaj mięso z namoczonym chlebem, jajkiem i solą i wyrabiaj masę 2 minuty, aż zrobi się kleista.",
        "Formuj zwilżonymi rękami kotlety i smaż na oleju po 4 minuty z każdej strony na średnim ogniu.",
        "Wlej {q:50 ml} wody, przykryj i duś 6 minut — kotlety dojdą w środku i zostaną puszyste."
      ),
      listOf(
        "Залийте скибки хліба молоком і залиште на 5 хвилин, потім розімніть виделкою.",
        "Змішайте фарш із розмоченим хлібом, яйцем і сіллю та вимішуйте 2 хвилини, доки маса не стане тягучою.",
        "Формуйте котлети змоченими руками і смажте на олії по 4 хвилини з кожного боку на середньому вогні.",
        "Влийте {q:50 ml} води, накрийте і тушкуйте 6 хвилин — котлети дійдуть усередині й залишаться пишними."
      )
    ),
    r(
      "rec_eh_pasta_minced_navy",
      "Makaron z podsmażonym mięsem mielonym (po marynarsku)",
      "Макарони по-флотськи зі смаженим фаршем",
      RecipeCategory.LUNCH_DINNER, 22, 4, "rec_eh_pasta_minced_navy.webp",
      listOf(
        ri("minced_meat", 400.0, UnitCode.GRAM),
        ri("pasta", 300.0, UnitCode.GRAM),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj makaron w osolonej wodzie i odcedź, zachowując pół szklanki wody.",
        "Rozpuść masło i smaż mięso 10 minut na dużym ogniu, rozbijając je łyżką na drobne grudki.",
        "Posól i smaż jeszcze 3 minuty, aż mięso naprawdę się zrumieni, a nie tylko zszarzeje.",
        "Dodaj makaron i łyżkę wody z gotowania, wymieszaj i podgrzewaj razem 2 minuty."
      ),
      listOf(
        "Відваріть макарони в підсоленій воді і зцідіть, залишивши півсклянки відвару.",
        "Розтопіть масло і смажте фарш 10 хвилин на сильному вогні, розбиваючи ложкою на дрібні крупинки.",
        "Посоліть і смажте ще 3 хвилини, щоб фарш справді зарум'янився, а не просто посірів.",
        "Додайте макарони і ложку відвару, перемішайте і прогрійте разом 2 хвилини."
      )
    ),
    r(
      "rec_eh_spaghetti_meat_tomato",
      "Spaghetti z szybkim sosem mięsno-pomidorowym",
      "Спагеті з фаршем у томатному соусі",
      RecipeCategory.LUNCH_DINNER, 22, 4, "rec_eh_spaghetti_meat_tomato.webp",
      listOf(
        ri("minced_meat", 400.0, UnitCode.GRAM),
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("tomato_passata", 300.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      listOf(
        "Wrzuć makaron do osolonego wrzątku i gotuj al dente, zwykle 9 minut.",
        "Smaż mięso na oleju 8 minut na dużym ogniu, rozbijając je na drobne grudki.",
        "Wlej passatę, posól i duś 8 minut na małym ogniu, aż sos przestanie być wodnisty.",
        "Wmieszaj odcedzone spaghetti do sosu i podgrzewaj razem minutę."
      ),
      listOf(
        "Закиньте макарони в підсолений окріп і варіть al dente, зазвичай 9 хвилин.",
        "Смажте фарш на олії 8 хвилин на сильному вогні, розбиваючи на дрібні крупинки.",
        "Влийте пасату, посоліть і тушкуйте 8 хвилин на малому вогні, доки соус не перестане бути водянистим.",
        "Вмішайте зціджені спагеті в соус і прогрійте разом хвилину."
      )
    ),
    r(
      "rec_eh_buckwheat_minced",
      "Kasza gryczana z mięsem mielonym na jednej patelni",
      "Гречка по-купецьки з фаршем на пательні",
      RecipeCategory.LUNCH_DINNER, 35, 4, "rec_eh_buckwheat_minced.webp",
      listOf(
        ri("minced_meat", 400.0, UnitCode.GRAM),
        ri("buckwheat", 250.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Smaż mięso na oleju 8 minut na dużym ogniu, aż odparuje sok z mięsa i zacznie się ono rumienić.",
        "Dodaj cebulę w kostce i smaż 4 minuty na średnim ogniu.",
        "Wsyp przebraną kaszę, wlej {q:500 ml} wrzątku, posól i zagotuj.",
        "Przykryj i gotuj 18 minut na najmniejszym ogniu, nie mieszając, aż kasza wchłonie całą wodę."
      ),
      listOf(
        "Смажте фарш на олії 8 хвилин на сильному вогні, доки не випарується сік і він не почне рум'янитися.",
        "Додайте цибулю кубиком і смажте 4 хвилини на середньому вогні.",
        "Засипте перебрану гречку, влийте {q:500 ml} окропу, посоліть і дайте закипіти.",
        "Накрийте і варіть 18 хвилин на найменшому вогні, не перемішуючи, доки крупа не вбере всю воду."
      )
    ),
    r(
      "rec_eh_meatballs_rice_tomato",
      "Pulpeciki w sosie pomidorowym z ryżem",
      "Тефтельки з фаршу в томатному соусі з рисом",
      RecipeCategory.LUNCH_DINNER, 50, 4, "rec_eh_meatballs_rice_tomato.webp",
      listOf(
        ri("minced_meat", 450.0, UnitCode.GRAM),
        ri("rice", 350.0, UnitCode.GRAM),
        ri("tomato_passata", 300.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj {q:270 g} ryżu na sypko w osolonej wodzie; resztę surowego wmieszaj do mięsa z jajkiem i solą.",
        "Formuj pulpeciki wielkości orzecha włoskiego i obsmaż je na suchej patelni 5 minut, obracając.",
        "Zalej passatą rozcieńczoną {q:300 ml} wody, zagotuj i duś 30 minut na małym ogniu pod przykryciem.",
        "Podawaj pulpeciki z sosem na ugotowanym ryżu."
      ),
      listOf(
        "Відваріть {q:270 g} рису в підсоленій воді; решту сирого вмішайте у фарш із яйцем і сіллю.",
        "Скачайте тефтельки розміром з волоський горіх і обсмажте на сухій пательні 5 хвилин, перевертаючи.",
        "Залийте пасатою, розведеною {q:300 ml} води, доведіть до кипіння і тушкуйте 30 хвилин на малому вогні під кришкою.",
        "Подавайте тефтельки з соусом на відвареному рисі."
      )
    ),
    r(
      "rec_eh_meatball_potato_soup",
      "Szybka zupa z klopsikami i ziemniakami",
      "Швидкий суп з фрикадельками та картоплею",
      RecipeCategory.SOUP, 43, 4, "rec_eh_meatball_potato_soup.webp",
      listOf(
        ri("minced_meat", 350.0, UnitCode.GRAM),
        ri("potatoes", 500.0, UnitCode.GRAM),
        ri("rice", 60.0, UnitCode.GRAM),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("salt", 8.0, UnitCode.GRAM),
        ri("water", 1800.0, UnitCode.MILLILITER).copy(namePl = "Woda", nameUk = "Вода")
      ),
      listOf(
        "Obierz i umyj ziemniaki i marchewkę. Ziemniaki pokrój w kostkę, a marchewkę zetrzyj.",
        "Zagotuj {q:1800 ml} wody, wsyp opłukany ryż, ziemniaki i marchewkę.",
        "Posól mięso, formuj mokrymi rękami małe klopsiki i wrzucaj je pojedynczo do wrzątku.",
        "Gotuj 15 minut na małym ogniu, zbierając szumowiny z powierzchni.",
        "Dopraw solą do smaku i odstaw na 5 minut pod przykryciem."
      ),
      listOf(
        "Почистіть і помийте картоплю та моркву. Картоплю наріжте кубиком, а моркву натріть.",
        "Закип'ятіть {q:1800 ml} води, засипте промитий рис, картоплю і моркву.",
        "Посоліть фарш, формуйте мокрими руками маленькі фрикадельки і вкидайте їх по одній в окріп.",
        "Варіть 15 хвилин на малому вогні, знімаючи шумовиння з поверхні.",
        "Досоліть до смаку і дайте настоятися 5 хвилин під кришкою."
      )
    ),
    r(
      "rec_eh_potato_minced_bake",
      "Zapiekanka z purée ziemniaczanego z mięsem mielonym",
      "Запіканка з пюре з фаршем",
      RecipeCategory.LUNCH_DINNER, 55, 4, "rec_eh_potato_minced_bake.webp",
      listOf(
        ri("minced_meat", 450.0, UnitCode.GRAM),
        ri("potatoes", 800.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("milk", 100.0, UnitCode.MILLILITER),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("salt", 8.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je na równe kawałki.",
        "Ugotuj ziemniaki w osolonej wodzie 18 minut, odcedź i rozgnieć z masłem i mlekiem.",
        "Podsmaż mięso na suchej patelni 8 minut na dużym ogniu, posól i odparuj nadmiar soku.",
        "Wyłóż połowę purée do formy, rozłóż mięso, przykryj resztą purée i wygładź.",
        "Posmaruj roztrzepanymi jajkami i piecz 20 minut w 190 °C, aż wierzch będzie złoty."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її однаковими шматками.",
        "Відваріть картоплю в підсоленій воді 18 хвилин, зцідіть і розімніть з маслом і молоком.",
        "Підсмажте фарш на сухій пательні 8 хвилин на сильному вогні, посоліть і випаруйте надлишок соку.",
        "Викладіть половину пюре у форму, розподіліть фарш, накрийте рештою пюре і вирівняйте.",
        "Змастіть збитими яйцями і запікайте 20 хвилин при 190 °C до золотої поверхні."
      )
    ),
    r(
      "rec_eh_beef_goulash_potatoes",
      "Prosty gulasz wołowy z ziemniakami",
      "Простий гуляш з яловичини з картоплею",
      RecipeCategory.LUNCH_DINNER, 130, 4, "rec_eh_beef_goulash_potatoes.webp",
      listOf(
        ri("beef_meat", 500.0, UnitCode.GRAM),
        ri("potatoes", 600.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tomato_passata", 150.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("salt", 8.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój wołowinę w kostkę 3 cm, osusz i obsmaż partiami na oleju po 3 minuty na dużym ogniu.",
        "Dodaj cebulę w kostce, smaż 5 minut, wlej passatę i {q:400 ml} wrzątku.",
        "Przykryj i duś 90 minut na małym ogniu, w razie potrzeby dolewając wody, aż mięso zacznie się rozpadać pod widelcem. W tym czasie obierz i umyj ziemniaki, pokrój je w kostkę.",
        "Dołóż ziemniaki, posól i gotuj jeszcze 15 minut, aż zmiękną."
      ),
      listOf(
        "Наріжте яловичину кубиком 3 см, обсушіть і обсмажте партіями на олії по 3 хвилини на сильному вогні.",
        "Додайте цибулю кубиком, смажте 5 хвилин, влийте пасату і {q:400 ml} окропу.",
        "Накрийте і тушкуйте 90 хвилин на малому вогні, за потреби доливаючи води, доки м'ясо не почне розпадатися під виделкою. Тим часом почистіть і помийте картоплю, наріжте її кубиком.",
        "Додайте картоплю, посоліть і варіть ще 15 хвилин до м'якості."
      )
    ),
    r(
      "rec_eh_sausage_fried_potatoes",
      "Kiełbasa smażona z ziemniakami z patelni",
      "Смажена ковбаса з картоплею на пательні",
      RecipeCategory.LUNCH_DINNER, 25, 3, "rec_eh_sausage_fried_potatoes.webp",
      listOf(
        ri("sausage", 350.0, UnitCode.GRAM),
        ri("potatoes", 600.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w półplasterki, a kiełbasę w grube krążki.",
        "Smaż ziemniaki na oleju pod przykryciem 14 minut na średnim ogniu, mieszając dwa razy.",
        "Dodaj kiełbasę i smaż 6 minut bez przykrycia, aż krążki się wybrzuszą i zrumienią.",
        "Posól ostrożnie — kiełbasa jest już słona — i podaj od razu z patelni."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її півкружальцями, а ковбасу — товстими кільцями.",
        "Смажте картоплю на олії під кришкою 14 хвилин на середньому вогні, двічі перемішавши.",
        "Додайте ковбасу і смажте 6 хвилин без кришки, доки кільця не вигнуться і не зарум'яняться.",
        "Посоліть обережно — ковбаса вже солона — і подавайте відразу з пательні."
      )
    ),
    r(
      "rec_eh_sausage_eggs_toast",
      "Kiełbaski lub parówki z jajecznicą i tostami",
      "Ковбаски з яєчнею і тостами",
      RecipeCategory.BREAKFAST, 12, 2, "rec_eh_sausage_eggs_toast.webp",
      listOf(
        ri("sausage", 250.0, UnitCode.GRAM),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("bread", 2.0, UnitCode.SLICE),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Zrumień kromki chleba na suchej patelni po minucie z każdej strony i odłóż na talerz.",
        "Natnij kiełbaski po skosie i smaż na tej samej patelni na maśle 5 minut na średnim ogniu, obracając.",
        "Odsuń je na brzeg patelni i wlej roztrzepane jajka na wolne miejsce.",
        "Mieszaj jajka 2 minuty na małym ogniu, zdejmij z ognia, gdy są jeszcze lekko wilgotne, posól i od razu podaj z tostami."
      ),
      listOf(
        "Підрум'яньте скибки хліба на сухій пательні по хвилині з кожного боку і відкладіть на тарілку.",
        "Надріжте ковбаски навскіс і смажте на тій самій пательні на маслі 5 хвилин на середньому вогні, перевертаючи.",
        "Відсуньте їх до краю пательні і влийте збиті яйця на вільне місце.",
        "Мішайте яйця 2 хвилини на малому вогні, зніміть, доки вони ще трохи вологі, посоліть і відразу подавайте з тостами."
      )
    ),
    r(
      "rec_eh_pasta_bacon_egg",
      "Makaron z chrupiącym boczkiem i jajkiem",
      "Макарони з хрустким беконом і яйцем",
      RecipeCategory.LUNCH_DINNER, 16, 2, "rec_eh_pasta_bacon_egg.webp",
      listOf(
        ri("bacon_ham", 180.0, UnitCode.GRAM),
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("black_pepper", 3.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj makaron w osolonej wodzie, zachowując pół szklanki wody z gotowania.",
        "Pokrój boczek w słupki i wytop go na maśle 6 minut na średnim ogniu, aż będzie chrupiący.",
        "Roztrzep jajka z pieprzem i wodą z makaronu: po łyżce na każde jajko.",
        "Zdejmij patelnię z ognia, wrzuć gorący makaron, wlej jajka i mieszaj energicznie 30 sekund — sos zrobi się kremowy, a nie zważy się. Jajka ścina tu tylko ciepło makaronu: dla małych dzieci, kobiet w ciąży i osób starszych użyj pasteryzowanych."
      ),
      listOf(
        "Відваріть макарони в підсоленій воді, залишивши півсклянки відвару.",
        "Наріжте бекон брусочками і витопіть його на маслі 6 хвилин на середньому вогні до хрусткості.",
        "Збийте яйця з перцем і відваром: по ложці на кожне яйце.",
        "Знявши пательню з вогню, викладіть гарячі макарони, влийте яйця і швидко мішайте 30 секунд — соус стане кремовим, а не зсядеться. Яйця тут гріє лише тепло макаронів: для маленьких дітей, вагітних і літніх людей беріть пастеризовані."
      )
    ),
    r(
      "rec_eh_bacon_eggs_tomatoes",
      "Jajecznica na boczku z pomidorami",
      "Яєчня з беконом і свіжими помідорами",
      RecipeCategory.BREAKFAST, 10, 2, "rec_eh_bacon_eggs_tomatoes.webp",
      listOf(
        ri("bacon_ham", 120.0, UnitCode.GRAM),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój boczek w kostkę i wytop go na suchej patelni 4 minuty na średnim ogniu.",
        "Dodaj pomidory w kostce i smaż 2 minuty, aż puszczą sok i lekko odparują.",
        "Wlej roztrzepane jajka, zmniejsz ogień do małego i mieszaj 2 minuty.",
        "Zdejmij z ognia, gdy jajka są jeszcze wilgotne, i dopraw pieprzem — soli boczek dał już dość."
      ),
      listOf(
        "Наріжте бекон кубиком і витопіть на сухій пательні 4 хвилини на середньому вогні.",
        "Додайте помідори кубиком і смажте 2 хвилини, доки не випарується частина соку.",
        "Влийте збиті яйця, зменшіть вогонь до малого і мішайте 2 хвилини.",
        "Знімайте з вогню, доки яйця ще вологі, і приправте перцем — солі бекон дав уже достатньо."
      )
    ),
    r(
      "rec_eh_bacon_fried_rice",
      "Smażony ryż z boczkiem i jajkiem",
      "Смажений рис з беконом та яйцем",
      RecipeCategory.LUNCH_DINNER, 28, 3, "rec_eh_bacon_fried_rice.webp",
      listOf(
        ri("bacon_ham", 150.0, UnitCode.GRAM),
        ri("rice", 200.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj ryż w osolonej wodzie 12 minut, odcedź i rozłóż, żeby wystygł i nie był kleisty.",
        "Wytop boczek w kostce na maśle 5 minut na średnio-wysokim ogniu.",
        "Odsuń go na brzeg, wlej roztrzepane jajka i mieszaj minutę, aż się zetną.",
        "Dodaj ryż, posól i smaż 4 minuty na dużym ogniu, cały czas przewracając."
      ),
      listOf(
        "Відваріть рис у підсоленій воді 12 хвилин, зцідіть і розсипте, щоб він охолов і не був клейким.",
        "Витопіть бекон кубиком на маслі 5 хвилин на середньо-сильному вогні.",
        "Відсуньте його до краю, влийте збиті яйця і мішайте хвилину до схоплення.",
        "Додайте рис, посоліть і смажте 4 хвилини на сильному вогні, постійно перевертаючи."
      )
    )
  )

  // ==================== 3. Ziemniaki, jajka, makaron, nabiał i śniadania ====================

  private val staples: List<Recipe> = listOf(
    r(
      "rec_eh_butter_fried_potatoes",
      "Złociste ziemniaki smażone na maśle",
      "Золотиста картопля по-селянськи на маслі",
      RecipeCategory.LUNCH_DINNER, 32, 3, "rec_eh_butter_fried_potatoes.webp",
      listOf(
        ri("potatoes", 700.0, UnitCode.GRAM),
        ri("butter", 35.0, UnitCode.GRAM),
        ri("salt", 6.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w półplasterki 5 mm, opłucz z nadmiaru skrobi i dobrze osusz.",
        "Rozpuść masło na dużej patelni i rozłóż ziemniaki (jeśli się nie mieszczą w cienkiej warstwie, użyj dwóch patelni); smaż 6 minut, nie mieszając.",
        "Przewróć, przykryj i smaż 10 minut na średnim ogniu, mieszając raz w połowie.",
        "Zdejmij pokrywkę, posól i pieprz i smaż 5 minut na dużym ogniu, aż brzegi staną się chrupiące."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її півкружальцями по 5 мм, промийте від зайвого крохмалю і добре обсушіть.",
        "Розтопіть масло на великій пательні і розкладіть картоплю (якщо вона не вміщується тонким шаром, візьміть дві пательні); смажте 6 хвилин, не перемішуючи.",
        "Переверніть, накрийте і смажте 10 хвилин на середньому вогні, перемішавши раз посередині.",
        "Зніміть кришку, посоліть і поперчіть, смажте 5 хвилин на сильному вогні до хрустких країв."
      )
    ),
    r(
      "rec_eh_potatoes_fried_egg",
      "Smażone ziemniaki z jajkiem sadzonym",
      "Смажена картопля з яйцем на пательні",
      RecipeCategory.LUNCH_DINNER, 32, 2, "rec_eh_potatoes_fried_egg.webp",
      listOf(
        ri("potatoes", 600.0, UnitCode.GRAM),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój je w kostkę 1,5 cm.",
        "Smaż ziemniaki na maśle pod przykryciem 14 minut na średnim ogniu.",
        "Zdejmij pokrywkę, posól i smaż 4 minuty na dużym ogniu, aż kostki się zrumienią.",
        "Zrób w ziemniakach tyle wgłębień, ile jest jajek, i wbij w każde po jednym.",
        "Przykryj i trzymaj 3 minuty na małym ogniu — białko zetnie się, a żółtko zostanie płynne."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її кубиком 1,5 см.",
        "Смажте картоплю на маслі під кришкою 14 хвилин на середньому вогні.",
        "Зніміть кришку, посоліть і смажте 4 хвилини на сильному вогні, доки кубики не зарум'яняться.",
        "Зробіть у картоплі стільки заглибин, скільки є яєць, і вбийте в кожну по одному.",
        "Накрийте і тримайте 3 хвилини на малому вогні — білок схопиться, а жовток залишиться рідким."
      )
    ),
    r(
      "rec_eh_classic_mash",
      "Domowe purée ziemniaczane na mleku i maśle",
      "Домашнє картопляне пюре на молоці з маслом",
      RecipeCategory.LUNCH_DINNER, 35, 4, "rec_eh_classic_mash.webp",
      listOf(
        ri("potatoes", 800.0, UnitCode.GRAM),
        ri("milk", 150.0, UnitCode.MILLILITER),
        ri("butter", 45.0, UnitCode.GRAM),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, pokrój na równe kawałki, zalej osoloną wodą i gotuj 20 minut.",
        "Odcedź i odparuj je 1 minutę w gorącym garnku — mokre ziemniaki nigdy nie dadzą gładkiego purée.",
        "Dodaj masło i rozgnieć tłuczkiem, potem wlewaj ciepłe mleko stopniowo, mieszając.",
        "Dopraw solą i ubijaj jeszcze pół minuty, aż purée będzie puszyste."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте однаковими шматками, залийте підсоленою водою і варіть 20 хвилин.",
        "Зцідіть і випаруйте 1 хвилину у гарячій каструлі — мокра картопля ніколи не дасть гладкого пюре.",
        "Додайте масло і розімніть товкачем, потім поступово вливайте тепле молоко, помішуючи.",
        "Досоліть і збивайте ще півхвилини, доки пюре не стане пишним."
      ),
      courseId = "side"
    ),
    r(
      "rec_eh_potato_pancakes",
      "Chrupiące placki ziemniaczane (deruny)",
      "Хрусткі картопляні деруни",
      RecipeCategory.LUNCH_DINNER, 40, 3, "rec_eh_potato_pancakes.webp",
      listOf(
        ri("potatoes", 700.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("flour", 45.0, UnitCode.GRAM),
        ri("oil", 40.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz ziemniaki i dobrze je umyj.",
        "Zetrzyj ziemniaki na drobnej tarce i odciśnij sok dłońmi — to on sprawia, że placki są gumowate.",
        "Wymieszaj masę z jajkiem, mąką i solą i smaż od razu, bo starte ziemniaki szybko ciemnieją.",
        "Nakładaj cienkie placki na dobrze rozgrzany olej i smaż po 3 minuty z każdej strony na średnio-wysokim ogniu.",
        "Odkładaj na papierowy ręcznik i podawaj gorące, dopóki brzegi są chrupiące."
      ),
      listOf(
        "Почистіть картоплю і добре її помийте.",
        "Натріть картоплю на дрібній тертці й відіжміть сік руками — саме він робить деруни гумовими.",
        "Змішайте масу з яйцем, борошном і сіллю і смажте відразу, бо натерта картопля швидко темніє.",
        "Викладайте тонкі деруни на добре розігріту олію і смажте по 3 хвилини з кожного боку на середньо-сильному вогні.",
        "Викладайте на паперовий рушник і подавайте гарячими, доки краї хрусткі."
      )
    ),
    r(
      "rec_eh_fluffy_omelette",
      "Puszysty omlet na mleku z masłem",
      "Пишний омлет на молоці з маслом",
      RecipeCategory.BREAKFAST, 10, 2, "rec_eh_fluffy_omelette.webp",
      listOf(
        ri("eggs", 4.0, UnitCode.PCS),
        ri("milk", 80.0, UnitCode.MILLILITER),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Roztrzep jajka z mlekiem i solą widelcem przez pełną minutę, aż masa się spieni.",
        "Rozpuść masło na patelni na średnim ogniu, nie dopuszczając, by zbrązowiało.",
        "Wlej masę, policz do dziesięciu i zmniejsz ogień do najmniejszego.",
        "Przykryj i trzymaj 6 minut, aż wierzch się zetnie — bez mieszania omlet wyrośnie."
      ),
      listOf(
        "Збийте яйця з молоком і сіллю виделкою цілу хвилину, доки маса не запіниться.",
        "Розтопіть масло на пательні на середньому вогні, не давши йому підрум'янитися.",
        "Влийте масу, порахуйте до десяти і зменшіть вогонь до найменшого.",
        "Накрийте і тримайте 6 хвилин, доки верх не схопиться — без перемішування омлет підніметься."
      )
    ),
    r(
      "rec_eh_scrambled_tomatoes_butter",
      "Jajecznica z pomidorami na maśle",
      "Домашня яєчня з помідорами на маслі",
      RecipeCategory.BREAKFAST, 10, 2, "rec_eh_scrambled_tomatoes_butter.webp",
      listOf(
        ri("eggs", 3.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Pokrój pomidory w grubą kostkę i podsmaż na maśle 3 minuty na średnio-wysokim ogniu, aż odparuje sok.",
        "Wlej roztrzepane jajka i natychmiast zmniejsz ogień do małego.",
        "Mieszaj łopatką 2 minuty, zgarniając masę od brzegów do środka.",
        "Zdejmij z ognia, gdy jajka są jeszcze wilgotne, posól i podaj od razu."
      ),
      listOf(
        "Наріжте помідори великим кубиком і підсмажте на маслі 3 хвилини на середньо-сильному вогні, щоб випарувався сік.",
        "Влийте збиті яйця і відразу зменшіть вогонь до малого.",
        "Мішайте лопаткою 2 хвилини, згортаючи масу від країв до центру.",
        "Знімайте з вогню, доки яйця ще вологі, посоліть і подавайте відразу."
      )
    ),
    r(
      "rec_eh_french_toast_milk",
      "Tosty francuskie w jajku i mleku",
      "Грінки в яйці з молоком на маслі",
      RecipeCategory.BREAKFAST, 10, 2, "rec_french_toast.webp",
      listOf(
        ri("bread", 4.0, UnitCode.SLICE),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("milk", 60.0, UnitCode.MILLILITER),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("salt", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Roztrzep jajka z mlekiem i szczyptą soli w szerokim, płaskim naczyniu.",
        "Zanurz każdą kromkę na 10 sekund z każdej strony — dłużej i chleb się rozpadnie.",
        "Smaż na maśle po 2 minuty z każdej strony na średnim ogniu, aż będą równo złote.",
        "Podawaj od razu, same lub z łyżką dżemu albo startym serem."
      ),
      listOf(
        "Збийте яйця з молоком і дрібкою солі в широкій плоскій посудині.",
        "Занурте кожну скибку на 10 секунд з кожного боку — довше, і хліб розлізеться.",
        "Смажте на маслі по 2 хвилини з кожного боку на середньому вогні до рівного золотого кольору.",
        "Подавайте відразу — самі або з ложкою джему чи тертим сиром."
      )
    ),
    r(
      "rec_eh_thin_pancakes",
      "Cienkie naleśniki domowe na mleku",
      "Тонкі домашні млинці на молоці",
      RecipeCategory.BREAKFAST, 32, 4, "rec_eh_thin_pancakes.webp",
      listOf(
        ri("milk", 400.0, UnitCode.MILLILITER),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("flour", 180.0, UnitCode.GRAM),
        ri("sugar", 20.0, UnitCode.GRAM),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("salt", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Roztrzep jajka z cukrem i solą, wlej połowę mleka i wsyp mąkę — wymieszaj do gładkości.",
        "Dolej resztę mleka i rozpuszczone masło; ciasto ma mieć konsystencję śmietanki.",
        "Odstaw na 10 minut, żeby mąka wchłonęła płyn — naleśniki nie będą się rwać.",
        "Smaż na gorącej patelni po 60 sekund z pierwszej strony i 30 sekund z drugiej."
      ),
      listOf(
        "Збийте яйця з цукром і сіллю, влийте половину молока і всипте борошно — розмішайте до гладкості.",
        "Долийте решту молока і розтоплене масло; тісто має бути консистенції вершків.",
        "Дайте постояти 10 хвилин, щоб борошно вбрало рідину — млинці не рватимуться.",
        "Смажте на гарячій пательні по 60 секунд з першого боку і 30 секунд з другого."
      )
    ),
    r(
      "rec_eh_banana_pancakes",
      "Puszyste placuszki bananowe",
      "Пишні оладки з бананом",
      RecipeCategory.BREAKFAST, 15, 3, "rec_eh_banana_pancakes.webp",
      listOf(
        ri("banana", 2.0, UnitCode.PCS),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("flour", 120.0, UnitCode.GRAM),
        ri("baking_powder", 4.0, UnitCode.GRAM),
        ri("milk", 100.0, UnitCode.MILLILITER),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("salt", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Rozgnieć widelcem bardzo dojrzałe banany — one zastępują w tym ciaście cukier.",
        "Wmieszaj jajka, mleko, mąkę z proszkiem do pieczenia i sól; mieszaj krótko, grudki są tu w porządku.",
        "Nakładaj łyżką małe placuszki na rozgrzane masło i smaż 2–3 minuty na średnim ogniu.",
        "Przewróć, gdy na wierzchu pojawią się pęcherzyki, i dosmaż jeszcze 2 minuty."
      ),
      listOf(
        "Розімніть виделкою дуже стиглі банани — саме вони замінюють у цьому тісті цукор.",
        "Вмішайте яйця, молоко, борошно з розпушувачем і сіль; мішайте недовго, грудочки тут не завадять.",
        "Викладайте ложкою маленькі оладки на розігріте масло і смажте 2–3 хвилини на середньому вогні.",
        "Перевертайте, коли на поверхні з'являться бульбашки, і досмажте ще 2 хвилини."
      )
    ),
    r(
      "rec_eh_cocoa_pancakes",
      "Naleśniki kakaowe (czekoladowe)",
      "Шоколадні млинці з какао на молоці",
      RecipeCategory.BREAKFAST, 32, 4, "rec_eh_cocoa_pancakes.webp",
      listOf(
        ri("milk", 350.0, UnitCode.MILLILITER),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("flour", 150.0, UnitCode.GRAM),
        ri("cocoa", 25.0, UnitCode.GRAM),
        ri("sugar", 30.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM)
      ),
      listOf(
        "Przesiej mąkę z kakao — nieprzesiane kakao zostanie w cieście ciemnymi grudkami.",
        "Roztrzep jajka z cukrem, wlej mleko i wmieszaj suche składniki do gładkości.",
        "Dodaj rozpuszczone masło i odstaw ciasto na 10 minut.",
        "Smaż na gorącej patelni po 60 sekund z każdej strony; kakaowe ciasto rumieni się szybciej, więc pilnuj ognia."
      ),
      listOf(
        "Просійте борошно з какао — непросіяне какао залишиться в тісті темними грудочками.",
        "Збийте яйця з цукром, влийте молоко і вмішайте сухі складники до гладкості.",
        "Додайте розтоплене масло і дайте тісту постояти 10 хвилин.",
        "Смажте на гарячій пательні по 60 секунд з кожного боку; тісто з какао рум'яниться швидше, тож пильнуйте вогонь."
      ),
      emoji = "🥞"
    ),
    r(
      "rec_eh_sweet_milk_rice",
      "Słodki ryż na mleku z masłem",
      "Солодка рисова каша на молоці з маслом",
      RecipeCategory.BREAKFAST, 32, 3, "rec_eh_sweet_milk_rice.webp",
      listOf(
        ri("rice", 150.0, UnitCode.GRAM),
        ri("milk", 500.0, UnitCode.MILLILITER),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("sugar", 20.0, UnitCode.GRAM),
        ri("salt", 2.0, UnitCode.GRAM)
      ),
      listOf(
        "Zalej opłukany ryż {q:200 ml} wody i gotuj 7 minut na małym ogniu, aż woda wsiąknie.",
        "Wlej mleko, dodaj cukier i szczyptę soli, zagotuj i zmniejsz ogień do najmniejszego.",
        "Gotuj 12 minut, mieszając co 2–3 minuty, żeby mleko nie przypaliło się na dnie.",
        "Zdejmij z ognia, wmieszaj masło i odstaw na 5 minut pod przykryciem, aż ryż zgęstnieje."
      ),
      listOf(
        "Залийте промитий рис {q:200 ml} води і варіть 7 хвилин на малому вогні, доки вода не вбереться.",
        "Влийте молоко, додайте цукор і дрібку солі, доведіть до кипіння і зменшіть вогонь до найменшого.",
        "Варіть 12 хвилин, помішуючи кожні 2–3 хвилини, щоб молоко не пригоріло на дні.",
        "Знявши з вогню, вмішайте масло і дайте настоятися 5 хвилин під кришкою до загустіння."
      )
    ),
    r(
      "rec_eh_pasta_tomato_butter",
      "Szybki makaron w sosie pomidorowo-masłowym",
      "Швидкі макарони в томатно-масляному соусі",
      RecipeCategory.LUNCH_DINNER, 20, 3, "rec_eh_pasta_tomato_butter.webp",
      listOf(
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("tomato_passata", 250.0, UnitCode.GRAM),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj makaron w osolonej wodzie al dente, zachowując pół szklanki wody.",
        "Na drugiej patelni zagotuj passatę i gotuj ją 6 minut na średnim ogniu, aż zgęstnieje.",
        "Zdejmij z ognia i wmieszaj zimne masło w kawałkach — to ono zrobi sos aksamitnym.",
        "Dodaj makaron i łyżkę wody z gotowania, posól i wymieszaj przez minutę."
      ),
      listOf(
        "Відваріть макарони в підсоленій воді al dente, залишивши півсклянки відвару.",
        "На пательні закип'ятіть пасату і варіть 6 хвилин на середньому вогні до загустіння.",
        "Знявши з вогню, вмішайте холодне масло шматочками — саме воно зробить соус бархатистим.",
        "Додайте макарони і ложку відвару, посоліть і перемішайте протягом хвилини."
      )
    ),
    r(
      "rec_eh_pasta_egg_pan",
      "Makaron z jajkiem z patelni",
      "Підсмажені макарони з яйцем",
      RecipeCategory.LUNCH_DINNER, 20, 2, "rec_eh_pasta_egg_pan.webp",
      listOf(
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      listOf(
        "Ugotuj makaron w osolonej wodzie i dobrze odcedź.",
        "Rozpuść masło na dużej patelni i podsmaż makaron 4 minuty na średnio-wysokim ogniu, aż gdzieniegdzie się zrumieni.",
        "Wlej roztrzepane z solą jajka i mieszaj 1,5 minuty, żeby oblepiły każdą nitkę.",
        "Zdejmij z ognia natychmiast, gdy jajka się zetną — przesmażone zrobią się sypkie."
      ),
      listOf(
        "Відваріть макарони в підсоленій воді і добре зцідіть.",
        "Розтопіть масло на великій пательні і підсмажте макарони 4 хвилини на середньо-сильному вогні до місцями рум'яного кольору.",
        "Влийте збиті з сіллю яйця і мішайте 1,5 хвилини, щоб вони обліпили кожну макаронину.",
        "Знімайте з вогню відразу, як яйця схопляться — пересмажені стануть сухими."
      ),
      emoji = "🍝"
    ),
    r(
      "rec_eh_twarog_syrnyky",
      "Syrniki – placuszki twarogowe z patelni",
      "Сирники з кисломолочного сиру",
      RecipeCategory.BREAKFAST, 18, 3, "rec_eh_twarog_syrnyky.webp",
      listOf(
        ri("twarog", 400.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("flour", 50.0, UnitCode.GRAM),
        ri("sugar", 30.0, UnitCode.GRAM),
        ri("butter", 25.0, UnitCode.GRAM)
      ),
      listOf(
        "Rozetrzyj twaróg widelcem z jajkiem i cukrem na jednolitą masę.",
        "Wsyp {q:35 g} mąki i wymieszaj; resztę mąki rozsyp na stolnicy do formowania.",
        "Formuj krążki grubości 1,5 cm, obtocz je w mące i otrzep nadmiar.",
        "Smaż na maśle po 3 minuty z każdej strony na małym ogniu — na dużym przypalą się, zostając surowe w środku."
      ),
      listOf(
        "Розітріть сир виделкою з яйцем і цукром до однорідної маси.",
        "Всипте {q:35 g} борошна і перемішайте; решту борошна насипте на дошку для формування.",
        "Формуйте кружальця товщиною 1,5 см, обкачайте в борошні і струсіть надлишок.",
        "Смажте на маслі по 3 хвилини з кожного боку на малому вогні — на сильному підгорять, залишившись сирими всередині."
      )
    ),
    r(
      "rec_eh_lazy_dumplings",
      "Kluski leniwe z masłem",
      "Ліниві вареники з маслом",
      RecipeCategory.LUNCH_DINNER, 25, 3, "rec_eh_lazy_dumplings.webp",
      listOf(
        ri("twarog", 350.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("flour", 90.0, UnitCode.GRAM),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      listOf(
        "Rozetrzyj twaróg z jajkiem i solą, dodaj mąkę i zagnieć miękkie, lekko klejące ciasto.",
        "Podziel je na dwa walce, spłaszcz je i pokrój na ukos w romby wielkości kęsa.",
        "Wrzucaj kluski na osolony wrzątek i gotuj 3 minuty od wypłynięcia na powierzchnię.",
        "Odcedź i od razu przełóż na patelnię z rozpuszczonym masłem, delikatnie przewracając."
      ),
      listOf(
        "Розітріть сир з яйцем і сіллю, додайте борошно і замісіть м'яке, трохи липке тісто.",
        "Поділіть його на два валики, приплющіть і наріжте навскіс ромбиками на один укус.",
        "Вкидайте вареники в підсолений окріп і варіть 3 хвилини з моменту, коли вони випливуть.",
        "Зцідіть і відразу перекладіть на пательню з розтопленим маслом, обережно перевертаючи."
      )
    ),
    r(
      "rec_eh_cheese_toast_pan",
      "Chrupiące tosty z żółtym serem z patelni",
      "Хрусткі тости з твердим сиром на маслі",
      RecipeCategory.BREAKFAST, 8, 2, "rec_eh_cheese_toast_pan.webp",
      listOf(
        ri("bread", 4.0, UnitCode.SLICE),
        ri("hard_cheese", 100.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("black_pepper", 1.0, UnitCode.GRAM)
      ),
      listOf(
        "Zetrzyj ser na grubych oczkach i posmaruj masłem jedną stronę każdej kromki.",
        "Ułóż połowę kromek na patelni masłem do dołu, nasyp ser, oprósz pieprzem i przykryj pozostałymi kromkami.",
        "Smaż 3 minuty na małym ogniu, przyciskając łopatką — przy większym ogniu chleb przypali się, zanim ser się rozpuści.",
        "Przewróć i smaż jeszcze 3 minuty, aż ser pociągnie się przy przekrojeniu."
      ),
      listOf(
        "Натріть сир на великій тертці і намажте маслом один бік кожної скибки.",
        "Викладіть половину скибок на пательню маслом донизу, насипте сир, поперчіть і накрийте рештою скибок.",
        "Смажте 3 хвилини на малому вогні, притискаючи лопаткою — на сильному хліб підгорить раніше, ніж розтане сир.",
        "Переверніть і смажте ще 3 хвилини, доки сир не почне тягнутися при розрізанні."
      )
    ),
    r(
      "rec_eh_pierogi_butter_fried",
      "Pierogi podsmażane na złoto na maśle",
      "Вареники, підсмажені на вершковому маслі",
      RecipeCategory.LUNCH_DINNER, 25, 2, "rec_eh_pierogi_butter_fried.webp",
      listOf(
        ri("pierogi_frozen", 400.0, UnitCode.GRAM),
        ri("butter", 35.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      listOf(
        "Wrzuć mrożone pierogi na osolony wrzątek i gotuj 5 minut od wypłynięcia.",
        "Odcedź je i odstaw na 2 minuty, żeby obeschły — mokre nie zrumienią się nigdy.",
        "Rozpuść masło na patelni i rozłóż pierogi w jednej warstwie.",
        "Smaż po 3 minuty z każdej strony na średnim ogniu, aż boki będą złote i chrupiące."
      ),
      listOf(
        "Вкиньте заморожені вареники в підсолений окріп і варіть 5 хвилин з моменту, коли випливуть.",
        "Зцідіть і дайте постояти 2 хвилини, щоб обсохли — мокрі ніколи не зарум'яняться.",
        "Розтопіть масло на пательні і розкладіть вареники одним шаром.",
        "Смажте по 3 хвилини з кожного боку на середньому вогні, доки боки не стануть золотими і хрусткими."
      )
    ),
    r(
      "rec_eh_tomato_egg_salad",
      "Szybka sałatka z pomidorów, jajka i mixu sałat",
      "Швидкий салат із помідорів, яйця та салатного міксу",
      RecipeCategory.SNACK, 18, 2, "rec_eh_tomato_egg_salad.webp",
      listOf(
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("salad_mix", 100.0, UnitCode.GRAM),
        ri("mayo", 35.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      listOf(
        "Zalej jajka wrzątkiem i gotuj 9 minut, potem ostudź pod zimną wodą i obierz.",
        "Pokrój pomidory w ósemki, a jajka w ćwiartki.",
        "Wymieszaj mix sałat z pomidorami w misce i posól.",
        "Rozprowadź majonez łyżką wody, polej sałatkę i ułóż na wierzchu jajka."
      ),
      listOf(
        "Залийте яйця окропом і варіть 9 хвилин, потім остудіть під холодною водою і почистіть.",
        "Наріжте помідори часточками, а яйця — четвертинками.",
        "Перемішайте салатний мікс із помідорами в мисці і посоліть.",
        "Розведіть майонез ложкою води, полийте салат і викладіть згори яйця."
      ),
      emoji = "🥗"
    ),
    r(
      "rec_eh_banana_milkshake",
      "Koktajl bananowo-mleczny",
      "Домашній бананово-молочний коктейль",
      RecipeCategory.SNACK, 5, 2, "rec_eh_banana_milkshake.webp",
      listOf(
        ri("banana", 2.0, UnitCode.PCS),
        ri("milk", 350.0, UnitCode.MILLILITER),
        ri("sugar", 10.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz banany, połam je na kawałki i włóż do blendera — najlepsze są te z brązowymi plamkami.",
        "Wlej dobrze zimne mleko i dodaj cukier.",
        "Miksuj 40 sekund na najwyższych obrotach, aż koktajl się spieni.",
        "Rozlej od razu do szklanek — po kilku minutach piana opada."
      ),
      listOf(
        "Почистіть банани, поламайте на шматки і покладіть у блендер — найкращі ті, що з коричневими крапками.",
        "Влийте добре охолоджене молоко і додайте цукор.",
        "Збивайте 40 секунд на найвищих обертах, доки коктейль не запіниться.",
        "Розлийте відразу по склянках — за кілька хвилин піна осідає."
      ),
      emoji = "🥤"
    ),
    r(
      "rec_eh_fried_fish_potatoes",
      "Smażona ryba w jajku i mące z ziemniakami",
      "Смажена риба в яйці та борошні з картоплею",
      RecipeCategory.LUNCH_DINNER, 35, 3, "rec_eh_fried_fish_potatoes.webp",
      listOf(
        ri("salmon_fish", 400.0, UnitCode.GRAM),
        ri("potatoes", 600.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("flour", 40.0, UnitCode.GRAM),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      listOf(
        "Obierz i umyj ziemniaki, większe przekrój na pół.",
        "Ugotuj ziemniaki w osolonej wodzie 20 minut, aż będą miękkie.",
        "Pokrój rybę na porcje, osusz i posól; obtocz w mące, a potem w roztrzepanym jajku.",
        "Smaż na rozgrzanym oleju po 3–4 minuty z każdej strony na średnim ogniu, nie ruszając w trakcie.",
        "Podaj rybę z ziemniakami polanymi tłuszczem z patelni."
      ),
      listOf(
        "Почистіть і помийте картоплю, більші бульби розріжте навпіл.",
        "Відваріть картоплю в підсоленій воді 20 хвилин до м'якості.",
        "Наріжте рибу порційними шматками, обсушіть і посоліть; обкачайте в борошні, а потім у збитому яйці.",
        "Смажте на розігрітій олії по 3–4 хвилини з кожного боку на середньому вогні, не рухаючи під час смаження.",
        "Подавайте рибу з картоплею, политою жиром із пательні."
      )
    )
  )

  val all: List<Recipe> = (poultry + meat + staples).map(::withAmounts)
}
