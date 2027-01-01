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
  const val REVISION = 6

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
        "Przekrój pierś z kurczaka wzdłuż na dwa cieńsze płaty, żeby usmażyły się równo. Osusz mięso ręcznikiem papierowym i obficie dopraw solą oraz czarnym pieprzem z obu stron.",
        "Postaw patelnię na średnio-wysokim ogniu i roztop masło. Połóż filety i smaż 4–5 minut z jednej strony bez ruszania, aż spód będzie złoty.",
        "Przewróć mięso i zmniejsz ogień do średniego. Smaż kolejne 4–5 minut, od czasu do czasu polewając kurczaka roztopionym masłem z patelni. Natnij najgrubszy kawałek, żeby sprawdzić, czy jest gotowy: mięso w środku musi być białe i już nie różowe, a sok przezroczysty.",
        "Zdejmij patelnię z ognia i przykryj pokrywką. Odstaw mięso na 3 minuty, dzięki czemu sok zostanie w środku, a kurczak będzie soczysty."
      ),
      listOf(
        "Розріжте куряче філе вздовж на два тонші шматки, щоб вони рівномірно просмажилися. Промокніть м'ясо паперовим рушником і щедро приправте сіллю та чорним перцем з обох боків.",
        "Поставте пательню на середньо-сильний вогонь і розтопіть масло. Покладіть філе й смажте 4–5 хвилин з одного боку, не рухаючи його, поки низ не стане золотистим.",
        "Переверніть м'ясо й зменште вогонь до середнього. Смажте ще 4–5 хвилин, час від часу поливаючи філе розтопленим маслом із пательні. Надріжте найтовщий шматок, щоб перевірити готовність: усередині м'ясо має бути білим і вже не рожевим, а сік прозорим.",
        "Зніміть пательню з вогню й накрийте кришкою. Дайте м'ясу постояти 3 хвилини, щоб сік залишився всередині й філе вийшло соковитим."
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
        "Osusz pierś z kurczaka ręcznikiem papierowym i pokrój ją w plastry grubości około 1 cm. Lekko rozbij je tłuczkiem i dopraw solą z obu stron.",
        "Wbij jajka do jednej miski i roztrzep je widelcem, aż żółtka połączą się z białkami. Do drugiej miski wsyp mąkę.",
        "Obtocz każdy kawałek mięsa najpierw z obu stron w mące, a potem zanurz go w roztrzepanym jajku.",
        "Wlej olej na patelnię i rozgrzej go na średnim ogniu.",
        "Połóż kotlety na rozgrzanej patelni i smaż na średnim ogniu po 3–4 minuty z każdej strony. Są gotowe, gdy panierka zrobi się równo złota, a mięso w środku będzie białe i nie będzie już różowe.",
        "Przełóż gotowe kotlety na talerz wyłożony ręcznikiem papierowym, żeby odsączyć nadmiar tłuszczu."
      ),
      listOf(
        "Обсушіть куряче філе паперовим рушником і наріжте пластами завтовшки близько 1 см. Злегка відбийте їх кухонним молоточком і приправте сіллю з обох боків.",
        "Розбийте яйця в одну миску й збийте їх виделкою, поки жовтки й білки не змішаються. В іншу миску насипте борошно.",
        "Обваляйте кожен шматок філе спочатку в борошні з обох боків, а потім занурте у збиті яйця.",
        "Налийте олію на пательню й розігрійте її на середньому вогні.",
        "Викладіть котлети на гарячу пательню та смажте на середньому вогні по 3–4 хвилини з кожного боку. Вони готові, коли скоринка стане рівномірно золотистою, а м'ясо всередині буде білим і вже не рожевим.",
        "Перекладіть готові котлети на тарілку з паперовим рушником, щоб увібрався зайвий жир."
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
        "Obierz i umyj ziemniaki. Pokrój je w cienkie półplasterki.",
        "Pokrój pierś z kurczaka w kostkę wielkości około 2 cm.",
        "Postaw dużą patelnię na dużym ogniu i rozpuść masło. Wrzuć kurczaka i smaż 5 minut, od czasu do czasu mieszając, aż kawałki się zrumienią.",
        "Przełóż zrumienionego kurczaka na talerz, żeby się nie przesuszył, gdy będą się smażyć ziemniaki.",
        "Na tę samą patelnię wsyp ziemniaki, zmniejsz ogień do średniego i przykryj pokrywką. Smaż 12 minut, mieszając łopatką co 4 minuty, aż ziemniaki zmiękną w środku.",
        "Wrzuć kurczaka z powrotem na patelnię, dodaj sól i wymieszaj. Smaż razem bez pokrywki jeszcze 4 minuty, aż ziemniaki będą złociste i chrupiące, a mięso w środku nie będzie już różowe."
      ),
      listOf(
        "Почистіть і помийте картоплю. Наріжте її тонкими півкружальцями.",
        "Наріжте куряче філе кубиками приблизно по 2 см.",
        "Поставте велику пательню на сильний вогонь і розтопіть вершкове масло. Викладіть курку і смажте 5 хвилин, час від часу перемішуючи, поки шматочки не стануть рум'яними.",
        "Перекладіть підрум'янену курку на тарілку, щоб вона не пересохла, поки смажитиметься картопля.",
        "На ту саму пательню висипте картоплю, зменште вогонь до середнього і накрийте кришкою. Смажте 12 хвилин, перемішуючи лопаткою кожні 4 хвилини, поки картопля не стане м'якою всередині.",
        "Поверніть курку на пательню, додайте сіль і перемішайте. Смажте разом без кришки ще 4 хвилини, поки картопля не стане золотистою і хрусткою, а м'ясо всередині вже не буде рожевим."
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
        "Obierz ziemniaki, umyj je i pokrój na równe kawałki wielkości około 3 cm, dzięki czemu ugotują się równomiernie.",
        "Pokrój pierś z kurczaka w paski szerokości około 1 cm i dopraw solą.",
        "Przełóż ziemniaki do garnka, zalej zimną wodą tak, aby całkowicie je przykryła, i lekko posól wodę. Zagotuj na dużym ogniu, zmniejsz ogień na średni i gotuj 18–20 minut, aż ziemniaki będą zupełnie miękkie i widelec łatwo w nie wejdzie.",
        "Gdy ziemniaki się gotują, rozpuść na patelni {q:15 g} masła na średnio-wysokim ogniu. Wrzuć kurczaka i smaż 8 minut, co jakiś czas mieszając, aż paski będą złociste, a mięso w środku całkowicie białe, bez różowych miejsc. Następnie wyłącz ogień.",
        "Zdejmij garnek z ognia i odcedź ugotowane ziemniaki. Lekko podgrzej mleko, wlej je do garnka z ziemniakami i dodaj resztę masła.",
        "Rozgnieć ziemniaki tłuczkiem na gładkie, kremowe purée bez grudek.",
        "Nałóż purée na talerze, a na wierzchu ułóż gorące paski kurczaka razem z masłem z patelni."
      ),
      listOf(
        "Почистіть картоплю, помийте її та наріжте однаковими шматками приблизно по 3 см, щоб вона зварилася рівномірно.",
        "Наріжте куряче філе смужками завширшки приблизно 1 см і приправте сіллю.",
        "Перекладіть картоплю в каструлю, залийте холодною водою, щоб вона повністю покрила шматки, і трохи посоліть воду. Доведіть до кипіння на сильному вогні, зменште вогонь до середнього і варіть 18–20 хвилин, поки картопля не стане зовсім м'якою і виделка легко входитиме в неї.",
        "Поки вариться картопля, розтопіть на пательні {q:15 g} масла на середньо-сильному вогні. Викладіть курку і смажте 8 хвилин, періодично перемішуючи, поки смужки не стануть золотистими, а м'ясо всередині не стане повністю білим, без рожевих місць. Потім вимкніть вогонь.",
        "Зніміть каструлю з вогню і злийте воду з готової картоплі. Злегка підігрійте молоко, влийте його до картоплі та додайте решту масла.",
        "Розімніть картоплю товкачкою до однорідного гладкого пюре без грудочок.",
        "Викладіть пюре на тарілки, а зверху покладіть гарячі смужки курки разом із маслом із пательні."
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
        "Pokrój pierś z kurczaka w kostkę wielkości około 2 cm, posyp solą i wymieszaj.",
        "Zagotuj wodę w dużym garnku, lekko ją posól i wrzuć makaron. Gotuj zgodnie z czasem na opakowaniu, zwykle 9 minut, aż będzie miękki, ale jeszcze sprężysty.",
        "Odcedź makaron na sitku i odstaw na bok.",
        "Roztop masło na patelni na średnio-wysokim ogniu. Wrzuć kurczaka i smaż 7 minut, od czasu do czasu mieszając, aż kawałki się zarumienią, a mięso w środku będzie białe i już nie różowe.",
        "Posyp mięso mąką, wymieszaj łopatką i podsmażaj pół minuty, aż mąka równomiernie oblepi kawałki i straci surowy smak.",
        "Zmniejsz ogień do małego i wlej mleko. Dokładnie wymieszaj i gotuj 3 minuty, ciągle mieszając, aż sos zgęstnieje i będzie gładki, bez grudek.",
        "Przełóż ugotowany makaron na patelnię z sosem. Mieszaj wszystko razem przez minutę, aż sos dokładnie oblepi makaron, wyłącz ogień i od razu podawaj."
      ),
      listOf(
        "Наріжте куряче філе кубиками приблизно по 2 см, посипте сіллю й перемішайте.",
        "Закип'ятіть воду у великій каструлі, трохи посоліть її й опустіть макарони. Варіть за інструкцією на упаковці, зазвичай 9 хвилин, поки вони не стануть м'якими, але ще пружними.",
        "Злийте воду через сито й відставте макарони вбік.",
        "Розтопіть масло на пательні на середньо-сильному вогні. Викладіть куряче філе й смажте 7 хвилин, час від часу помішуючи, поки шматочки не стануть золотистими, а м'ясо всередині не буде білим і вже не рожевим.",
        "Посипте м'ясо борошном, перемішайте лопаткою й прогрійте півхвилини, щоб борошно рівномірно покрило шматочки й зник його сирий присмак.",
        "Зменште вогонь до малого й влийте молоко. Добре перемішайте й варіть 3 хвилини, постійно помішуючи, поки соус не загусне й не стане гладким без грудочок.",
        "Викладіть відварені макарони на пательню із соусом. Перемішуйте все разом протягом хвилини, щоб соус рівномірно покрив макарони, вимкніть вогонь і відразу подавайте."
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
        "Osusz pierś z kurczaka ręcznikiem papierowym i pokrój ją w niedużą kostkę wielkości około 2 cm.",
        "Zagotuj wodę w dużym garnku i lekko ją posól. Wrzuć makaron do wrzącej wody i gotuj według czasu na opakowaniu, aż będzie miękki, ale jeszcze sprężysty.",
        "Zanim odcedzisz makaron, nabierz pół szklanki wody z gotowania i odstaw ją na bok. Potem odcedź makaron na sicie.",
        "Rozgrzej olej na dużej patelni na dużym ogniu. Wrzuć kurczaka i smaż 6 minut, mieszając od czasu do czasu, aż kawałki się zrumienią ze wszystkich stron.",
        "Zmniejsz ogień na mały, wlej passatę pomidorową i dodaj sól. Duś 6 minut, aż sos lekko zgęstnieje, a mięso w środku będzie białe i nie będzie już różowe.",
        "Jeśli sos jest zbyt gęsty, dolej trochę odstawionej wody z gotowania makaronu i wymieszaj łyżką.",
        "Przełóż makaron na patelnię do sosu i delikatnie wymieszaj. Podgrzewaj wszystko razem jeszcze minutę na małym ogniu, aż sos równomiernie oblepi makaron."
      ),
      listOf(
        "Обсушіть куряче філе паперовим рушником і наріжте невеликими кубиками приблизно по 2 см.",
        "Закип'ятіть воду у великій каструлі й трохи посоліть її. Опустіть макарони в киплячу воду й варіть за часом на упаковці, поки вони не стануть м'якими, але ще пружними.",
        "Перед тим як зливати воду, зачерпніть половину склянки води з каструлі й відставте вбік. Потім злийте решту води з макаронів через сито.",
        "Розігрійте олію на великій пательні на сильному вогні. Викладіть куряче філе й смажте 6 хвилин, час від часу помішуючи, поки шматочки не підрум'яняться з усіх боків.",
        "Зменште вогонь до малого, влийте томатну пасату й додайте сіль. Тушкуйте 6 хвилин, щоб соус трохи загус, а м'ясо всередині стало білим і вже не рожевим.",
        "Якщо соус видається надто густим, влийте трохи відставленої води від макаронів і перемішайте ложкою.",
        "Перекладіть макарони на пательню до соусу й обережно перемішайте. Прогрійте все разом ще хвилину на малому вогні, щоб соус рівномірно покрив макарони."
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
        "Pokrój pierś z kurczaka w kostkę wielkości około 2 cm. Wbij jajka do małej miski i lekko roztrzep widelcem.",
        "Zagotuj wodę w garnku i lekko ją posól. Wsyp ryż i gotuj 12 minut na średnim ogniu, aż ziarna będą miękkie.",
        "Odlej wodę z ryżu przez sitko i rozłóż go cienką warstwą na talerzu. Dzięki temu odparuje nadmiar wilgoci i ryż nie poskleja się na patelni.",
        "Postaw dużą patelnię na dużym ogniu i rozpuść połowę masła. Wrzuć kurczaka i smaż 6 minut, od czasu do czasu mieszając, aż kawałki się zrumienią, a mięso w środku nie będzie już różowe.",
        "Odsuń kurczaka na jedną stronę patelni, a na wolne miejsce wlej roztrzepane jajka. Szybko mieszaj jajka łopatką przez 1 minutę, aż zamienią się w miękkie grudki i przestaną być płynne.",
        "Wsyp na patelnię ryż, dodaj resztę masła i sól. Wymieszaj wszystko razem z kurczakiem i jajkami.",
        "Smaż wszystko razem na dużym ogniu przez 4 minuty, cały czas mieszając łopatką, aż ryż dobrze się nagrzeje i lekko się zrumieni."
      ),
      listOf(
        "Наріжте куряче філе кубиками приблизно по 2 см. Розбийте яйця в невелику миску і злегка збийте виделкою.",
        "Закип'ятіть воду в каструлі й трохи посоліть її. Всипте рис і варіть 12 хвилин на середньому вогні, поки зерна не стануть м'якими.",
        "Злийте воду з рису через сито і розкладіть його тонким шаром на тарілці. Так зайва волога випарується, і рис не злипнеться на пательні.",
        "Поставте велику пательню на сильний вогонь і розтопіть половину вершкового масла. Викладіть курку і смажте 6 хвилин, час від часу перемішуючи, поки шматочки не стануть рум'яними, а м'ясо всередині вже не буде рожевим.",
        "Відсуньте курку на один бік пательні, а на вільне місце влийте збиті яйця. Швидко мішайте яйця лопаткою 1 хвилину, поки вони не стануть м'якими грудочками і не перестануть бути рідкими.",
        "Висипте на пательню рис, додайте решту масла і сіль. Перемішайте все разом із куркою та яйцями.",
        "Смажте все разом на сильному вогні 4 хвилини, постійно помішуючи лопаткою, поки рис не прогріється і не стане злегка золотистим."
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
        "Obierz ziemniaki, umyj je i pokrój w niedużą kostkę wielkości około 2 cm.",
        "Pokrój pierś z kurczaka w taką samą kostkę wielkości około 2 cm.",
        "Włóż kurczaka do garnka i zalej {q:1800 ml} zimnej wody. Zagotuj na dużym ogniu, a potem zbierz łyżką białą pianę, która pojawi się na wierzchu.",
        "Wrzuć ziemniaki do garnka i dodaj sól. Zmniejsz ogień na mały, przykryj garnek lekko uchyloną pokrywką i gotuj 12 minut, aż ziemniaki będą prawie miękkie.",
        "Wsyp makaron, zamieszaj i gotuj na małym ogniu jeszcze 8 minut. Sprawdź, czy makaron i ziemniaki są już miękkie, a kawałki kurczaka w środku całkowicie białe, bez różowego koloru.",
        "Zdejmij garnek z ognia. Dodaj masło i czarny pieprz, spróbuj zupy i w razie potrzeby jeszcze lekko dosól.",
        "Przykryj garnek pokrywką i odstaw zupę na 5 minut, żeby masło całkiem się rozpuściło, a smaki połączyły."
      ),
      listOf(
        "Почистіть картоплю, помийте її та наріжте невеликими кубиками приблизно по 2 см.",
        "Наріжте куряче філе такими самими кубиками приблизно по 2 см.",
        "Покладіть курку в каструлю і залийте {q:1800 ml} холодної води. Доведіть до кипіння на сильному вогні та зніміть ложкою білу піну, яка збереться зверху.",
        "Додайте в каструлю картоплю і сіль. Зменште вогонь до малого, нещільно накрийте кришкою і варіть 12 хвилин, поки картопля не стане майже м'якою.",
        "Всипте макарони, перемішайте і варіть на малому вогні ще 8 хвилин. Перевірте, щоб макарони й картопля стали м'якими, а шматочки курки всередині були білими й уже не рожевими.",
        "Зніміть каструлю з вогню. Додайте масло і чорний перець, спробуйте суп і за потреби ще трохи досоліть.",
        "Накрийте каструлю кришкою і залиште суп на 5 хвилин, щоб масло повністю розтопилося, а смаки поєдналися."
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
        "Obierz i umyj ziemniaki. Pokrój je w niewielką kostkę wielkości około 2 cm.",
        "Pokrój pierś z kurczaka w podobną kostkę. Przepłucz ryż na sitku pod zimną bieżącą wodą, aż woda będzie prawie czysta.",
        "Włóż kurczaka do garnka i zalej {q:1800 ml} wody. Zagotuj na dużym ogniu, zbierz łyżką pianę z wierzchu, zmniejsz ogień do małego i gotuj 10 minut.",
        "Dodaj do garnka opłukany ryż, ziemniaki oraz sól. Gotuj na małym ogniu 15 minut, aż ryż i ziemniaki zmiękną, a mięso w środku będzie całkowicie białe i już nie różowe.",
        "Dodaj do zupy masło i zamieszaj, aż się rozpuści. Gotuj zupę jeszcze 2 minuty na małym ogniu.",
        "Spróbuj zupy, dodaj czarny pieprz i w razie potrzeby jeszcze lekko dosól. Wyłącz ogień, przykryj garnek pokrywką i odstaw na 5 minut przed podaniem."
      ),
      listOf(
        "Почистіть і помийте картоплю. Наріжте її невеликими кубиками приблизно по 2 см.",
        "Наріжте куряче філе такими самими кубиками. Промийте рис у ситі під холодною проточною водою, поки вода не стане майже прозорою.",
        "Покладіть куряче філе в каструлю й залийте {q:1800 ml} води. Доведіть до кипіння на сильному вогні, зніміть ложкою піну з поверхні, зменште вогонь до малого й варіть 10 хвилин.",
        "Додайте в каструлю промитий рис, картоплю та сіль. Варіть на малому вогні 15 хвилин, поки рис і картопля не стануть м'якими, а м'ясо всередині не буде повністю білим і вже не рожевим.",
        "Додайте в суп масло й перемішайте, щоб воно розтопилося. Проваріть суп ще 2 хвилини на малому вогні.",
        "Скуштуйте суп, додайте чорний перець і за потреби ще трохи досоліть. Вимкніть вогонь, накрийте каструлю кришкою й дайте супу постояти 5 хвилин перед подачею."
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
        "Osusz pierś z kurczaka ręcznikiem papierowym i pokrój ją ostrym nożem w drobną kostkę wielkości około 5 mm. Nie miel mięsa, bo dzięki krojeniu placuszki będą soczyste.",
        "Przełóż pokrojonego kurczaka do miski i wbij jajka. Dodaj majonez oraz sól i dokładnie wymieszaj łyżką.",
        "Wsyp do miski mąkę i ponownie wymieszaj łyżką, aż masa będzie gęsta i bez suchych grudek. Odstaw ją na 10 minut, żeby składniki dobrze się połączyły.",
        "Wlej olej na patelnię i dobrze go rozgrzej na średnim ogniu.",
        "Nakładaj masę mięsną na patelnię łyżką, formując małe, płaskie placuszki. Zostaw między nimi trochę miejsca, żeby łatwo było je przewracać.",
        "Smaż placuszki na średnim ogniu po 3–4 minuty z każdej strony, a po przewróceniu lekko dociśnij je łopatką. Są gotowe, gdy zrumienią się z obu stron na złoto, a mięso w środku będzie białe i nie będzie już różowe."
      ),
      listOf(
        "Обсушіть куряче філе паперовим рушником і наріжте гострим ножем на дрібні кубики приблизно по 5 мм. Не перемелюйте м'ясо, бо саме завдяки нарізанню котлетки залишаться соковитими.",
        "Перекладіть нарізане куряче філе в миску й розбийте туди яйця. Додайте майонез і сіль та добре перемішайте ложкою.",
        "Всипте в миску борошно й ще раз перемішайте ложкою, поки маса не стане густою і без сухих грудочок. Залиште її постояти на 10 хвилин, щоб інгредієнти краще трималися купи.",
        "Налийте олію на пательню й добре розігрійте її на середньому вогні.",
        "Викладайте м'ясну масу на пательню ложкою, формуючи невеликі пласкі оладки. Залишайте між ними трохи місця, щоб їх було зручно перевертати.",
        "Смажте котлетки на середньому вогні по 3–4 хвилини з кожного боку, а коли перевернете, злегка притисніть їх лопаткою. Вони готові, коли стануть золотистими з обох боків, а м'ясо всередині буде білим і вже не рожевим."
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
        "Umyj pomidory i pokrój je w cząstki. Pierś z kurczaka pokrój w paski grubości około 2 cm i dopraw solą.",
        "Włóż jajka do małego garnka, zalej zimną wodą i postaw na dużym ogniu. Gdy woda się zagotuje, zmniejsz ogień do średniego i gotuj jajka na twardo 9 minut.",
        "Odlej gorącą wodę i zalej jajka zimną wodą, żeby szybko ostygły i łatwo się obierały.",
        "Dobrze rozgrzej suchą patelnię na średnio-wysokim ogniu. Połóż na niej paski kurczaka i smaż 8 minut, od czasu do czasu obracając, aż mięso się zrumieni, a w środku nie będzie już różowe.",
        "Obierz ostudzone jajka ze skorupki i pokrój każde na ćwiartki.",
        "W małej miseczce wymieszaj majonez z łyżką wody, aż sos stanie się gładki i nieco rzadszy.",
        "Rozłóż na talerzach mix sałat, cząstki pomidorów i ćwiartki jajek. Na wierzchu ułóż ciepłego kurczaka i polej sosem z majonezu."
      ),
      listOf(
        "Помийте помідори і наріжте їх часточками. Куряче філе наріжте смужками завтовшки приблизно 2 см і приправте сіллю.",
        "Покладіть яйця в невелику каструлю, залийте холодною водою і поставте на сильний вогонь. Коли вода закипить, зменште вогонь до середнього і варіть яйця вкруту 9 хвилин.",
        "Злийте гарячу воду і залийте яйця холодною водою, щоб вони швидко охололи і легко чистилися.",
        "Добре розігрійте суху пательню на середньо-сильному вогні. Викладіть смужки курки і смажте 8 хвилин, час від часу перевертаючи, поки м'ясо не зарум'яниться, а всередині вже не буде рожевим.",
        "Почистіть охолоджені яйця від шкаралупи і розріжте кожне на четвертинки.",
        "У невеликій мисці перемішайте майонез зі столовою ложкою води, поки соус не стане однорідним і трохи рідшим.",
        "Розкладіть по тарілках салатний мікс, часточки помідорів і четвертинки яєць. Зверху викладіть теплу курку і полийте соусом із майонезу."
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
        "Umyj pomidora i pokrój go w cienkie plasterki.",
        "Pokrój pierś z kurczaka w cienkie paski szerokości około 1 cm i dopraw solą.",
        "Rozpuść masło na patelni na średnio-wysokim ogniu. Wrzuć kurczaka i smaż 7 minut, mieszając, aż paski się zarumienią, a mięso w środku będzie całkowicie białe, bez różowych miejsc. Przełóż kurczaka na talerz.",
        "Na tej samej patelni podsmaż kromki chleba na średnim ogniu po minucie z każdej strony, aż będą złociste i chrupiące. Zdejmij chleb z patelni i wyłącz ogień.",
        "Posmaruj podsmażone kromki chleba majonezem. Na połowie kromek ułóż plasterki pomidora.",
        "Na plasterkach pomidora połóż gorącego kurczaka i przykryj pozostałymi kromkami chleba stroną z majonezem do środka. Przekrój tosty na pół i podaj na ciepło."
      ),
      listOf(
        "Помийте помідор і наріжте його тонкими кружальцями.",
        "Наріжте куряче філе тонкими смужками завширшки приблизно 1 см і приправте сіллю.",
        "Розтопіть масло на пательні на середньо-сильному вогні. Викладіть курку і смажте 7 хвилин, перемішуючи, поки смужки не зарум'яняться, а м'ясо всередині не стане повністю білим, без рожевих місць. Перекладіть курку на тарілку.",
        "На тій самій пательні підсмажте скибки хліба на середньому вогні по хвилині з кожного боку, поки вони не стануть золотистими й хрусткими. Зніміть хліб із пательні й вимкніть вогонь.",
        "Змастіть підсмажені скибки хліба майонезом. На половину скибок викладіть кружальця помідора.",
        "Зверху на кружальця помідора покладіть гарячу курку і накрийте рештою скибок хліба майонезом усередину. Розріжте тости навпіл і подавайте гарячими."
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
        "Pokrój pierś z kurczaka w drobną kostkę wielkości około 1 cm. Umyj pomidory i również pokrój je w niewielką kostkę.",
        "Roztop masło na patelni na średnim ogniu. Wrzuć kurczaka i smaż 6 minut, mieszając, aż kawałki się zarumienią, a mięso w środku będzie białe i już nie różowe.",
        "Dodaj na patelnię pokrojone pomidory i smaż 2 minuty na średnim ogniu, mieszając, aż nadmiar soku odparuje.",
        "Wbij jajka do miski, wlej mleko i dodaj sól. Roztrzep wszystko widelcem lub trzepaczką na jednolitą masę.",
        "Wlej równomiernie masę jajeczną na patelnię do kurczaka z pomidorami i zmniejsz ogień do małego.",
        "Przykryj patelnię pokrywką i smaż 5 minut, a potem wyłącz ogień. Omlet jest gotowy, gdy wierzch nie jest już płynny, ale środek pozostaje delikatny i lekko wilgotny."
      ),
      listOf(
        "Наріжте куряче філе дрібними кубиками приблизно по 1 см. Помийте помідори й також наріжте невеликими кубиками.",
        "Розтопіть масло на пательні на середньому вогні. Викладіть куряче філе й смажте 6 хвилин, помішуючи, поки шматочки не підрум'яняться, а м'ясо всередині не стане білим і вже не рожевим.",
        "Додайте на пательню нарізані помідори й смажте 2 хвилини на середньому вогні, помішуючи, поки зайвий сік не випарується.",
        "Розбийте яйця в миску, влийте молоко й додайте сіль. Збийте все виделкою або вінчиком до однорідного кольору.",
        "Рівномірно влийте яєчну суміш на пательню до курки з помідорами й зменште вогонь до малого.",
        "Накрийте пательню кришкою й готуйте 5 хвилин, потім вимкніть вогонь. Омлет готовий, коли верх перестане бути рідким, але середина залишиться ніжною і злегка вологою."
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
        "Osusz pierś z kurczaka ręcznikiem papierowym i pokrój ją w kostkę wielkości około 2 cm.",
        "Obierz cebulę, przekrój ją na pół i pokrój w cienkie piórka.",
        "Rozpuść masło na patelni na dużym ogniu. Wrzuć kurczaka i smaż 6 minut, mieszając od czasu do czasu, aż kawałki się zrumienią na złoto.",
        "Zmniejsz ogień na średni i dodaj cebulę. Smaż 5 minut, mieszając łopatką, aż cebula zmięknie i stanie się szklista.",
        "Zdejmij patelnię z ognia, żeby w śmietanie nie zrobiły się grudki. Dodaj śmietanę oraz sól i dokładnie wymieszaj łyżką.",
        "Postaw patelnię z powrotem na małym ogniu i duś 8 minut bez przykrycia, mieszając od czasu do czasu. Danie jest gotowe, gdy sos zgęstnieje, a mięso w środku będzie białe i nie będzie już różowe."
      ),
      listOf(
        "Обсушіть куряче філе паперовим рушником і наріжте кубиками приблизно по 2 см.",
        "Почистіть цибулю, розріжте її навпіл і наріжте тонкими смужками.",
        "Розтопіть вершкове масло на пательні на сильному вогні. Викладіть куряче філе й смажте 6 хвилин, час від часу помішуючи, поки шматочки не стануть золотистими.",
        "Зменште вогонь до середнього й додайте цибулю. Смажте 5 хвилин, помішуючи лопаткою, поки цибуля не стане м'якою та напівпрозорою.",
        "Зніміть пательню з вогню, щоб сметана не взялася грудочками. Додайте сметану й сіль та добре перемішайте ложкою.",
        "Поверніть пательню на малий вогонь і тушкуйте 8 хвилин без кришки, іноді помішуючи. Страва готова, коли соус загусне, а м'ясо всередині буде білим і вже не рожевим."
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
        "Włącz piekarnik, żeby rozgrzał się do 200 °C.",
        "Obierz i umyj ziemniaki. Pokrój je w duże ćwiartki.",
        "Przełóż ziemniaki do dużej miski, polej olejem, lekko posól i popieprz. Wymieszaj rękami lub łyżką i rozłóż ziemniaki na blasze w jednej warstwie.",
        "Natrzyj udka z kurczaka solą i czarnym pieprzem ze wszystkich stron. Ułóż je na ziemniakach skórą do góry.",
        "Wstaw blachę do nagrzanego piekarnika i piecz 35 minut w temperaturze 200 °C.",
        "Zwiększ temperaturę do 220 °C i piecz jeszcze 10 minut, aż skórka będzie złocista i chrupiąca. Nakłuj udko nożem przy kości: sok powinien być przezroczysty, a mięso w środku nie może być już różowe. Ziemniaki powinny być miękkie po nakłuciu widelcem."
      ),
      listOf(
        "Увімкніть духовку розігріватися до 200 °C.",
        "Почистіть і помийте картоплю. Наріжте її великими четвертинками.",
        "Перекладіть картоплю у велику миску, полийте олією, трохи посоліть і поперчіть. Перемішайте руками або ложкою і розкладіть картоплю на деку в один шар.",
        "Натріть курячі стегна сіллю та чорним перцем з усіх боків. Покладіть їх зверху на картоплю шкірою догори.",
        "Поставте деко в розігріту духовку і запікайте 35 хвилин при 200 °C.",
        "Збільште температуру до 220 °C і запікайте ще 10 хвилин, поки шкірка не стане золотистою і хрусткою. Проколіть стегно ножем біля кістки: сік має бути прозорим, а м'ясо всередині вже не рожевим. Картопля має легко проколюватися виделкою."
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
        "Dokładnie osusz pałki z kurczaka ręcznikiem papierowym, bo mokra skórka się nie zarumieni. Natrzyj je solą ze wszystkich stron.",
        "Obierz czosnek i lekko rozgnieć go płaską stroną noża, żeby lepiej oddał aromat.",
        "Wlej olej na dużą patelnię i rozgrzej go na średnio-wysokim ogniu. Ułóż pałki w jednej warstwie i smaż 10 minut, obracając je co 2–3 minuty, aż skórka będzie złocista ze wszystkich stron.",
        "Zmniejsz ogień na mały i dorzuć na patelnię czosnek. Przykryj pokrywką i duś 18 minut, aż mięso będzie miękkie przy kości.",
        "Zdejmij pokrywkę, zwiększ ogień na średni i podsmaż pałki jeszcze 4 minuty, żeby skórka znów stała się chrupiąca. Nakłuj mięso nożem lub widelcem przy kości. Sok ma być przezroczysty, a mięso w środku nie może być różowe."
      ),
      listOf(
        "Ретельно обсушіть курячі гомілки паперовим рушником, бо мокра шкірка не підрум'яниться. Натріть їх сіллю з усіх боків.",
        "Почистіть часник і злегка роздушіть його пласким боком ножа, щоб він краще віддав аромат.",
        "Влийте олію у велику пательню й розігрійте її на середньо-сильному вогні. Викладіть гомілки в один шар і смажте 10 хвилин, перевертаючи кожні 2–3 хвилини, поки шкірка не стане золотистою з усіх боків.",
        "Зменште вогонь до малого й покладіть у пательню часник. Накрийте кришкою й тушкуйте 18 хвилин, щоб м'ясо стало м'яким біля кістки.",
        "Зніміть кришку, збільште вогонь до середнього й підсмажте гомілки ще 4 хвилини, щоб шкірка знову стала хрусткою. Проколіть м'ясо ножем або виделкою біля кістки. Сік має бути прозорим, а м'ясо всередині вже не рожевим."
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
        "Włącz piekarnik na 210 °C, aby zdążył się dobrze nagrzać. Wyłóż blachę papierem do pieczenia, dzięki czemu sos nie przywrze.",
        "W dużej misce połącz olej, sos sojowy, ketchup i czarny pieprz. Dokładnie wymieszaj łyżką, aż powstanie jednolity sos.",
        "Dokładnie osusz skrzydełka z kurczaka ręcznikiem papierowym, żeby skórka była chrupiąca. Włóż skrzydełka do miski z sosem i dokładnie wymieszaj rękami lub łyżką, aby każde było pokryte sosem z każdej strony.",
        "Rozłóż skrzydełka na blasze w jednej warstwie z małymi odstępami. Jeśli będą stłoczone, zaczną się dusić zamiast piec.",
        "Wstaw blachę do nagrzanego piekarnika i piecz 20 minut. Następnie wyjmij blachę, przewróć skrzydełka szczypcami lub widelcem i polej sosem, który zebrał się na dole.",
        "Wstaw blachę z powrotem do piekarnika i piecz jeszcze 10 minut, aż sos zgęstnieje i zacznie lepko błyszczeć. Wyjmij blachę i nakłuj najgrubsze skrzydełko wykałaczką lub nożem: wypływający sok powinien być przezroczysty, a mięso w środku już nie różowe."
      ),
      listOf(
        "Увімкніть духовку на 210 °C, щоб вона встигла добре прогрітися. Застеліть деко папером для випікання, тоді соус не прилипне до металу.",
        "У великій мисці змішайте олію, соєвий соус, кетчуп і чорний перець. Добре перемішайте ложкою до однорідного соусу.",
        "Добре обсушіть курячі крильця паперовим рушником, щоб шкірка стала хрусткою. Покладіть крильця в миску з соусом і добре перемішайте руками або ложкою, щоб кожне вкрилося соусом з усіх боків.",
        "Розкладіть крильця на деку в один шар із невеликими проміжками. Якщо покласти їх впритул, вони тушкуватимуться, а не запікатимуться.",
        "Поставте деко в розігріту духовку і запікайте 20 хвилин. Потім дістаньте деко, переверніть крильця щипцями або виделкою і полийте соусом, що зібрався знизу.",
        "Поверніть деко в духовку і запікайте ще 10 хвилин, поки соус не стане густим, липким і блискучим. Дістаньте деко й проколіть найтовще крильце зубочисткою або ножем: сік має бути прозорим, а м'ясо всередині вже не рожевим."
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
        "Obierz cebulę, przekrój ją na pół i pokrój w cienkie piórka.",
        "Wytnij nożem białe błony z wątróbki drobiowej i osusz kawałki ręcznikiem papierowym. Wsyp mąkę na talerz i obtocz w niej każdy kawałek, dzięki czemu sok zostanie w środku.",
        "Rozgrzej olej na patelni na dużym ogniu. Ułóż wątróbkę w jednej warstwie i smaż po 3 minuty z każdej strony, aż się zarumieni, a potem przełóż ją na czysty talerz.",
        "Na tę samą patelnię wrzuć cebulę i zmniejsz ogień do średniego. Smaż ją 6 minut, mieszając, aż zmięknie, lekko się zrumieni i zrobi się słodka.",
        "Przełóż wątróbkę z powrotem na patelnię do cebuli, dodaj sól i smaż razem 2 minuty, delikatnie mieszając. Posól dopiero teraz, bo posolona wcześniej wątróbka stwardnieje. Przed podaniem przekrój największy kawałek: w środku nie może być już różowy."
      ),
      listOf(
        "Почистіть цибулю, розріжте навпіл і наріжте тонкими півкільцями.",
        "Зріжте ножем білі плівки з курячої печінки й промокніть шматочки паперовим рушником. Насипте борошно на тарілку й обваляйте в ньому кожен шматочок, бо борошно втримає сік усередині.",
        "Розігрійте олію на пательні на сильному вогні. Викладіть печінку в один шар і смажте по 3 хвилини з кожного боку до рум'яної скоринки, а потім перекладіть на чисту тарілку.",
        "На ту саму пательню викладіть цибулю й зменште вогонь до середнього. Смажте її 6 хвилин, помішуючи, поки вона не стане м'якою, золотистою й солодкою.",
        "Поверніть печінку на пательню до цибулі, додайте сіль і смажте все разом 2 хвилини, обережно перемішуючи. Соліть саме зараз, бо посолена раніше печінка стане твердою. Перед подачею розріжте найбільший шматочок: усередині він уже не має бути рожевим."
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
        "Osusz schab ręcznikiem papierowym i pokrój go w plastry grubości około 1,5 cm. Rozbij każdy plaster tłuczkiem na grubość około 7 mm i dopraw solą z obu stron.",
        "Ustaw obok siebie trzy miski: do pierwszej wsyp mąkę, do drugiej wbij jajka i roztrzep je widelcem, a do trzeciej wsyp bułkę tartą.",
        "Obtocz każdego kotleta najpierw w mące, potem zanurz w jajku, a na koniec dokładnie obtocz w bułce tartej. Lekko strzep nadmiar bułki, żeby nie przypalała się na patelni.",
        "Wlej olej na dużą patelnię i dobrze go rozgrzej na średnio-wysokim ogniu.",
        "Połóż kotlety na gorącej patelni i smaż na średnio-wysokim ogniu po 3–4 minuty z każdej strony. Są gotowe, gdy panierka będzie złota i chrupiąca, a mięso w środku nie będzie już różowe.",
        "Przełóż gotowe kotlety na kratkę, a nie na talerz, dzięki czemu panierka pozostanie chrupiąca także od spodu."
      ),
      listOf(
        "Обсушіть свинячий биток паперовим рушником і наріжте його скибками завтовшки приблизно 1,5 см. Відбийте кожну скибку кухонним молоточком до товщини близько 7 мм і приправте сіллю з обох боків.",
        "Поставте поруч три миски: в першу насипте борошно, у другу розбийте яйця й збийте їх виделкою, а в третю насипте панірувальні сухарі.",
        "Обваляйте кожну відбивну спочатку в борошні, потім занурте в яйця, а наприкінці щільно обваляйте в панірувальних сухарях. Злегка струсіть зайві сухарі, щоб вони не горіли на пательні.",
        "Налийте олію на велику пательню й добре розігрійте її на середньо-сильному вогні.",
        "Викладіть відбивні на гарячу пательню та смажте на середньо-сильному вогні по 3–4 хвилини з кожного боку. Вони готові, коли панірування стане золотистим і хрустким, а м'ясо всередині вже не буде рожевим.",
        "Перекладіть готові відбивні на металеву решітку, а не на тарілку, щоб панірування залишилося хрустким і знизу."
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
        "Obierz i umyj ziemniaki, a następnie pokrój je w półplasterki. Obierz cebulę, przekrój ją na pół i pokrój w cienkie paski.",
        "Pokrój schab wieprzowy w kostkę wielkości około 2 cm.",
        "Rozgrzej olej na dużej patelni na dużym ogniu. Rozłóż mięso w jednej warstwie i smaż 8 minut, nie mieszając zbyt często, żeby kawałki dobrze się zrumieniły.",
        "Dodaj cebulę do mięsa i smaż 4 minuty, mieszając co jakiś czas łopatką, aż cebula zmięknie i stanie się przezroczysta.",
        "Wsyp na patelnię ziemniaki, zmniejsz ogień do średniego i przykryj pokrywką. Smaż 12 minut, mieszając dwa razy w trakcie, aż ziemniaki zmiękną.",
        "Zdejmij pokrywkę, dodaj sól i wymieszaj. Zwiększ ogień do dużego i smaż jeszcze 4 minuty, aż ziemniaki się zrumienią. Sprawdź, czy wieprzowina w środku nie jest już różowa."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її півкружальцями. Почистіть цибулю, розріжте навпіл і наріжте тонкими смужками.",
        "Наріжте свинячий биток кубиками приблизно по 2 см.",
        "Розігрійте олію на великій пательні на сильному вогні. Викладіть м'ясо в один шар і смажте 8 хвилин, не перемішуючи занадто часто, щоб шматочки добре підрум'янилися.",
        "Додайте цибулю до м'яса і смажте 4 хвилини, періодично помішуючи лопаткою, поки цибуля не стане м'якою і прозорою.",
        "Висипте на пательню картоплю, зменште вогонь до середнього і накрийте кришкою. Смажте 12 хвилин, перемішавши двічі за цей час, поки картопля не стане м'якою.",
        "Зніміть кришку, додайте сіль і перемішайте. Збільште вогонь до сильного і смажте ще 4 хвилини, поки картопля не підрум'яниться. Перевірте, щоб свинина всередині вже не була рожевою."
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
        "Obierz cebulę i pokrój ją w drobną kostkę.",
        "Schab wieprzowy pokrój w cienkie paski szerokości około 1 cm.",
        "Rozgrzej olej na głębokiej patelni na dużym ogniu. Wrzuć mięso i smaż 7 minut, mieszając, aż paski wyraźnie się zarumienią ze wszystkich stron.",
        "Zmniejsz ogień do średniego, dodaj cebulę i smaż 4 minuty, aż zmięknie i stanie się lekko przezroczysta. Oprósz wszystko mąką i dokładnie wymieszaj łopatką, żeby wchłonęła tłuszcz i nie zostały suche grudki.",
        "Powoli wlej {q:300 ml} wrzątku, cały czas mieszając, aby sos był gładki. Dodaj sól, przykryj pokrywką, zmniejsz ogień do małego i duś 18 minut, aż sos zgęstnieje, a mięso będzie miękkie i bez różowego koloru w środku, a potem wyłącz ogień.",
        "Gdy mięso się dusi, zagotuj wodę w dużym garnku i lekko ją posól. Ugotuj makaron według instrukcji na opakowaniu, aż będzie miękki, a potem odcedź go na sitku.",
        "Nałóż gorący makaron na talerze i polej go gorącym sosem z wieprzowiną."
      ),
      listOf(
        "Почистіть цибулю і наріжте її дрібними кубиками.",
        "Свинячий биток наріжте тонкими смужками завширшки приблизно 1 см.",
        "Розігрійте олію на глибокій пательні на сильному вогні. Викладіть свинину і смажте 7 хвилин, перемішуючи, поки шматочки не підрум'яняться з усіх боків.",
        "Зменште вогонь до середнього, додайте цибулю і смажте 4 хвилини, поки вона не стане м'якою і злегка прозорою. Посипте все борошном і добре перемішайте лопаткою, щоб воно ввібрало жир і не залишилося сухих грудочок.",
        "Повільно влийте {q:300 ml} киплячої води, постійно помішуючи, щоб підлива стала гладкою. Додайте сіль, накрийте кришкою, зменште вогонь до малого і тушкуйте 18 хвилин, поки підлива не загусне, а свинина не стане м'якою і вже не рожевою всередині, потім вимкніть вогонь.",
        "Поки м'ясо тушкується, закип'ятіть воду у великій каструлі й трохи посоліть її. Зваріть макарони за інструкцією на упаковці, поки вони не стануть м'якими, а потім злийте воду через сито.",
        "Викладіть гарячі макарони на тарілки і полийте їх гарячою підливою зі свининою."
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
        "Obierz cebulę, przekrój na pół i pokrój w cienkie piórka.",
        "Pokrój karkówkę w plastry grubości około 1,5 cm. Osusz mięso ręcznikiem papierowym, a potem dopraw solą i czarnym pieprzem z obu stron.",
        "Rozgrzej olej na patelni na dużym ogniu, aż zacznie lekko dymić. Połóż mięso i smaż 4 minuty z jednej strony bez ruszania, żeby ładnie się zarumieniło.",
        "Przewróć mięso i zmniejsz ogień do średniego. Dorzuć obok pokrojoną cebulę i smaż wszystko razem 6 minut, co jakiś czas mieszając cebulę, żeby się nie przypaliła.",
        "Przykryj patelnię pokrywką i zmniejsz ogień do małego. Duś jeszcze 5 minut, żeby karkówka doszła w środku i została soczysta. Przed podaniem natnij kawałek: mięso w środku nie może być już różowe, a sok powinien być przejrzysty."
      ),
      listOf(
        "Почистіть цибулю, розріжте навпіл і наріжте тонкими півкільцями.",
        "Наріжте свинячу шию скибками завтовшки приблизно 1,5 см. Промокніть м'ясо паперовим рушником, а потім приправте сіллю та чорним перцем з обох боків.",
        "Розігрійте олію на пательні на сильному вогні, поки над нею не з'явиться легкий димок. Покладіть м'ясо й смажте 4 хвилини з одного боку, не рухаючи його, щоб утворилася рум'яна скоринка.",
        "Переверніть м'ясо й зменште вогонь до середнього. Викладіть поруч нарізану цибулю й смажте все разом 6 хвилин, час від часу помішуючи цибулю, щоб вона не підгоріла.",
        "Накрийте пательню кришкою й зменште вогонь до малого. Готуйте ще 5 хвилин, щоб свиняча шия просмажилася всередині й залишилася соковитою. Перед подачею надріжте шматок: усередині м'ясо вже не має бути рожевим, а сік має бути прозорим."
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
        "Rozgrzej piekarnik do 175 °C.",
        "Obierz czosnek i drobno go posiekaj albo przeciśnij przez praskę. Osusz żeberka wieprzowe ręcznikiem papierowym.",
        "Natrzyj żeberka solą i czosnkiem ze wszystkich stron. Włóż mięso do naczynia do pieczenia i szczelnie przykryj folią aluminiową, żeby nie wyschło.",
        "Wstaw naczynie do piekarnika rozgrzanego do 175 °C i piecz 90 minut. Pod folią mięso stanie się bardzo miękkie i będzie łatwo odchodzić od kości.",
        "Ostrożnie zdejmij folię, żeby nie poparzyć się parą, i zwiększ temperaturę piekarnika do 220 °C. Posmaruj żeberka z wierzchu połową ketchupu łyżką lub pędzelkiem.",
        "Dopiekaj żeberka bez folii jeszcze 15 minut, a w połowie tego czasu posmaruj je resztą ketchupu. Są gotowe, gdy glazura zrobi się ciemna, błyszcząca i lepka."
      ),
      listOf(
        "Увімкніть духовку розігріватися до 175 °C.",
        "Почистіть часник і дрібно наріжте його ножем або пропустіть через прес для часнику. Обсушіть свинячі реберця паперовим рушником.",
        "Натріть реберця сіллю та часником з усіх боків. Викладіть м'ясо у форму для запікання й щільно накрийте фольгою, щоб воно не пересохло.",
        "Поставте форму в розігріту до 175 °C духовку й запікайте 90 хвилин. Під фольгою м'ясо стане дуже м'яким і легко відходитиме від кістки.",
        "Обережно зніміть фольгу, щоб не обпектися парою, і збільште температуру в духовці до 220 °C. Змастіть реберця зверху половиною кетчупу ложкою або пензликом.",
        "Запікайте реберця без фольги ще 15 хвилин, а посередині цього часу змастіть їх рештою кетчупу. Вони готові, коли глазур стане темною, блискучою й липкою."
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
        "Włóż kromki chleba do miski, zalej mlekiem i odstaw na 5 minut, żeby chleb zmiękł. Potem rozgnieć go widelcem na jednolitą masę.",
        "Do dużej miski przełóż mięso mielone i namoczony chleb. Wbij jajko i dodaj sól.",
        "Dokładnie wyrabiaj masę rękami przez 2 minuty, aż stanie się jednolita i lekko kleista. Dzięki temu kotlety nie rozpadną się na patelni.",
        "Zwilż ręce zimną wodą, żeby mięso nie kleiło się do dłoni, i uformuj płaskie owalne kotlety grubości około 2 cm.",
        "Rozgrzej olej na patelni na średnim ogniu. Połóż kotlety i smaż po 4 minuty z każdej strony, aż nabiorą złocistego koloru.",
        "Wlej na patelnię {q:50 ml} wody, zmniejsz ogień do małego i przykryj pokrywką. Duś 6 minut, żeby kotlety były puszyste i doszły w środku. Przekrój jednego kotleta: mięso w środku nie może być już różowe, a sok powinien być przezroczysty."
      ),
      listOf(
        "Покладіть скибки хліба в миску, залийте молоком і залиште на 5 хвилин, щоб хліб розм'як. Потім розімніть його виделкою в однорідну кашку.",
        "Покладіть фарш у велику миску разом із розмоченим хлібом. Розбийте туди яйце і додайте сіль.",
        "Ретельно вимішуйте масу руками 2 хвилини, поки вона не стане однорідною і злегка липкою. Завдяки цьому котлети не розваляться на пательні.",
        "Змочіть руки холодною водою, щоб фарш не лип до долонь, і сформуйте плоскі овальні котлети завтовшки приблизно 2 см.",
        "Розігрійте олію на пательні на середньому вогні. Викладіть котлети і смажте по 4 хвилини з кожного боку до рум'яної золотистої скоринки.",
        "Влийте на пательню {q:50 ml} води, зменште вогонь до малого і накрийте кришкою. Тушкуйте 6 хвилин, щоб котлети стали пишними й приготувалися всередині. Розріжте одну котлету: м'ясо всередині вже не має бути рожевим, а сік повинен бути прозорим."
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
        "Zagotuj wodę w dużym garnku i lekko ją posól. Ugotuj makaron według instrukcji na opakowaniu, aż będzie miękki.",
        "Zanim odcedzisz makaron, nabierz pół szklanki wody z garnka i odstaw ją na bok. Następnie odcedź makaron na sitku.",
        "Rozpuść masło na dużej patelni na dużym ogniu. Wrzuć mięso mielone i smaż 10 minut, cały czas rozdrabniając je drewnianą łyżką lub łopatką na drobne kawałki.",
        "Dodaj do mięsa sól, wymieszaj i smaż jeszcze 3 minuty, co jakiś czas mieszając. Gotowe mięso powinno się wyraźnie zarumienić i nie mieć już żadnych różowych kawałków.",
        "Przełóż makaron na patelnię do mięsa i wlej jedną łyżkę zachowanej wody z gotowania, żeby danie było soczyste. Dokładnie wymieszaj i podgrzewaj razem na średnim ogniu 2 minuty, wyłącz ogień i podaj na gorąco."
      ),
      listOf(
        "Закип'ятіть воду у великій каструлі й трохи посоліть її. Зваріть макарони за інструкцією на упаковці, поки вони не стануть м'якими.",
        "Перед тим як злити воду, наберіть половину склянки води з каструлі й відставте. Потім злийте решту води з макаронів через сито.",
        "Розтопіть масло на великій пательні на сильному вогні. Викладіть фарш і смажте 10 хвилин, постійно розбиваючи його дерев'яною ложкою або лопаткою на дрібні шматочки.",
        "Додайте до фаршу сіль, перемішайте і смажте ще 3 хвилини, періодично помішуючи. Готовий фарш має добре зарум'янитися, а всередині не повинно залишитися рожевих шматочків.",
        "Перекладіть макарони на пательню до фаршу і влийте одну столову ложку води, яку ви залишили, щоб страва була соковитою. Добре перемішайте і прогрійте все разом на середньому вогні 2 хвилини, вимкніть вогонь і подавайте гарячим."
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
        "Zagotuj wodę w dużym garnku, lekko ją posól i wrzuć makaron. Gotuj zgodnie z czasem na opakowaniu, zwykle 9 minut, aż będzie miękki, ale jeszcze sprężysty.",
        "Odcedź makaron na sitku i odstaw na bok.",
        "Rozgrzej olej na patelni na dużym ogniu. Wrzuć mięso mielone i smaż 8 minut, cały czas rozdrabniając je łopatką na małe kawałki, aż całkowicie zbrązowieje i nie będzie już różowe.",
        "Wlej do mięsa passatę pomidorową, dodaj sól i wymieszaj. Zmniejsz ogień do małego i duś 8 minut, co jakiś czas mieszając, aż sos zgęstnieje i przestanie być wodnisty.",
        "Przełóż ugotowany makaron na patelnię z sosem. Mieszaj i podgrzewaj wszystko razem minutę na małym ogniu, żeby sos równomiernie oblepił makaron."
      ),
      listOf(
        "Закип'ятіть воду у великій каструлі, трохи посоліть її й опустіть макарони. Варіть за інструкцією на упаковці, зазвичай 9 хвилин, поки вони не стануть м'якими, але ще пружними.",
        "Злийте воду через сито й відставте макарони вбік.",
        "Розігрійте олію на пательні на сильному вогні. Викладіть фарш і смажте 8 хвилин, постійно розбиваючи його лопаткою на дрібні шматочки, поки м'ясо повністю не стане коричневим і вже не буде рожевим.",
        "Влийте до фаршу томатну пасату, додайте сіль і перемішайте. Зменште вогонь до малого й тушкуйте 8 хвилин, час від часу помішуючи, поки соус не загусне й не перестане бути водянистим.",
        "Додайте відварені макарони на пательню із соусом. Перемішуйте й прогрівайте все разом хвилину на малому вогні, щоб соус рівномірно покрив макарони."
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
        "Obierz cebulę i pokrój ją w drobną kostkę.",
        "Przebierz kaszę gryczaną, żeby usunąć ciemne ziarenka, przepłucz ją w zimnej wodzie na sicie i odstaw do odsączenia. Przy okazji zagotuj wodę w czajniku.",
        "Rozgrzej olej na głębokiej patelni na dużym ogniu. Wrzuć mięso mielone, rozdrobnij je łopatką i smaż 8 minut, mieszając, aż płyn odparuje. Mięso powinno być całkowicie brązowe i w środku już nie różowe.",
        "Zmniejsz ogień na średni i dodaj pokrojoną cebulę. Smaż 4 minuty, mieszając, aż cebula zmięknie i lekko się zrumieni.",
        "Wsyp kaszę gryczaną na patelnię do mięsa, dodaj sól i wlej {q:500 ml} wrzątku. Wymieszaj raz łyżką i zagotuj na dużym ogniu.",
        "Zmniejsz ogień do minimum, przykryj patelnię pokrywką i gotuj 18 minut, nie mieszając. Kasza jest gotowa, gdy będzie miękka, sypka i wchłonie całą wodę."
      ),
      listOf(
        "Почистіть цибулю й наріжте її дрібними кубиками.",
        "Переберіть гречку, щоб прибрати темні зернятка, промийте її в холодній воді через сито й дайте воді стекти. Також поставте кип'ятитися воду в чайнику.",
        "Розігрійте олію на глибокій пательні на сильному вогні. Викладіть фарш, розбийте грудочки лопаткою й смажте 8 хвилин, помішуючи, поки не випарується рідина. М'ясо має стати повністю коричневим і всередині вже не рожевим.",
        "Зменште вогонь до середнього й додайте нарізану цибулю. Смажте 4 хвилини, помішуючи, поки цибуля не стане м'якою й злегка золотистою.",
        "Всипте гречку на пательню до фаршу, додайте сіль і влийте {q:500 ml} киплячої води. Перемішайте один раз ложкою й доведіть до кипіння на сильному вогні.",
        "Зменште вогонь до найменшого, накрийте пательню кришкою й варіть 18 хвилин, не перемішуючи. Гречка готова, коли вона стане м'якою та розсипчастою і вбере всю воду."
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
        "Zagotuj wodę w garnku, lekko ją posól i wsyp {q:270 g} ryżu. Zmniejsz ogień na mały i gotuj, aż ziarna będą miękkie. Odcedź ryż na sitku i zostaw w garnku pod przykryciem, żeby nie wystygł.",
        "Przełóż mięso mielone do dużej miski i wbij jajko. Dodaj sól i dokładnie wymieszaj dłońmi lub łyżką.",
        "Wsyp do mięsa resztę surowego ryżu i jeszcze raz dobrze wyrób dłońmi, żeby ryż równomiernie się rozłożył.",
        "Zwilż dłonie zimną wodą, żeby mięso się nie kleiło, i uformuj kulki wielkości orzecha włoskiego.",
        "Rozgrzej suchą patelnię na średnim ogniu i ułóż na niej pulpeciki. Obsmażaj je 5 minut, ostrożnie obracając łopatką, aż lekko się zarumienią ze wszystkich stron.",
        "W misce lub kubku wymieszaj łyżką passatę pomidorową z {q:300 ml} wody. Zalej tym sosem pulpeciki na patelni i zagotuj sos na średnim ogniu.",
        "Zmniejsz ogień na mały, przykryj patelnię pokrywką i duś pulpeciki 30 minut. Żeby sprawdzić, czy są gotowe, przekrój jeden pulpecik na pół. Mięso w środku nie może już być różowe, a ryż powinien być miękki.",
        "Nałóż ugotowany ryż na talerze, a na wierzch połóż pulpeciki i polej je sosem pomidorowym z patelni."
      ),
      listOf(
        "Закип'ятіть воду в каструлі, трохи посоліть її й всипте {q:270 g} рису. Зменште вогонь до малого й варіть, поки зерна не стануть м'якими. Злийте воду через сито й залиште рис у каструлі під кришкою, щоб він не охолов.",
        "Викладіть фарш у велику миску й розбийте туди яйце. Додайте сіль і добре перемішайте руками або ложкою.",
        "Всипте у фарш решту сирого рису й ще раз ретельно вимішайте руками, щоб рис рівномірно розподілився.",
        "Змочіть руки холодною водою, щоб фарш не лип, і скачайте кульки розміром із волоський горіх.",
        "Розігрійте суху пательню на середньому вогні й викладіть тефтельки. Обсмажуйте їх 5 хвилин, обережно перевертаючи лопаткою, поки вони злегка не підрум'яняться з усіх боків.",
        "У мисці або чашці змішайте ложкою томатну пасату з {q:300 ml} води. Залийте цим соусом тефтельки в пательні й доведіть соус до кипіння на середньому вогні.",
        "Зменште вогонь до малого, накрийте пательню кришкою й тушкуйте тефтельки 30 хвилин. Щоб перевірити, чи вони готові, розріжте одну тефтельку навпіл. М'ясо всередині вже не має бути рожевим, а рис у ньому повинен стати м'яким.",
        "Викладіть відварений рис на тарілки, а зверху покладіть тефтельки й полийте томатним соусом із пательні."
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
        "Obierz i umyj ziemniaki oraz marchewkę. Ziemniaki pokrój w niedużą kostkę około 2 cm, a marchewkę zetrzyj na tarce o grubych oczkach.",
        "Wsyp ryż na sitko i opłucz pod zimną wodą, aż woda będzie czysta.",
        "Przełóż mięso mielone do miski, lekko posól i dokładnie wymieszaj. Zwilż dłonie wodą i uformuj małe klopsiki wielkości mniej więcej orzecha włoskiego.",
        "Wlej do garnka {q:1800 ml} wody i zagotuj na dużym ogniu. Wsyp opłukany ryż, ziemniaki i marchewkę.",
        "Gdy woda ponownie się zagotuje, ostrożnie wrzucaj klopsiki pojedynczo do wrzątku.",
        "Zmniejsz ogień do małego i gotuj zupę 15 minut, zbierając łyżką pianę z powierzchni. Ziemniaki powinny być miękkie, a klopsik po przekrojeniu nie może być już różowy w środku.",
        "Spróbuj zupy i dopraw solą do smaku. Wyłącz ogień, przykryj garnek pokrywką i odstaw zupę na 5 minut."
      ),
      listOf(
        "Почистіть і помийте картоплю та моркву. Картоплю наріжте невеликими кубиками приблизно по 2 см, а моркву натріть на великій тертці.",
        "Насипте рис у сито і промийте під холодною водою, поки вода не стане прозорою.",
        "Перекладіть фарш у миску, трохи посоліть і добре перемішайте. Змочіть руки водою і сформуйте маленькі фрикадельки розміром приблизно з волоський горіх.",
        "Налийте в каструлю {q:1800 ml} води і доведіть до кипіння на сильному вогні. Всипте промитий рис, картоплю та моркву.",
        "Коли вода знову закипить, обережно опустіть фрикадельки по одній у киплячу воду.",
        "Зменште вогонь до малого і варіть суп 15 хвилин, знімаючи ложкою піну з поверхні. Картопля має стати м'якою, а фрикаделька на розрізі вже не має бути рожевою всередині.",
        "Скуштуйте суп і приправте сіллю до смаку. Вимкніть вогонь, накрийте каструлю кришкою і дайте супу настоятися 5 хвилин."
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
        "Włącz piekarnik na 190 °C, żeby zdążył się dobrze nagrzać.",
        "Obierz ziemniaki, umyj je i pokrój na równe kawałki wielkości około 3 cm, aby ugotowały się równomiernie.",
        "Przełóż ziemniaki do garnka, zalej zimną wodą tak, aby całkowicie je przykryła, i lekko posól wodę. Zagotuj, zmniejsz ogień na średni i gotuj 18 minut, aż ziemniaki będą miękkie i widelec łatwo w nie wejdzie.",
        "Gdy ziemniaki się gotują, rozgrzej suchą patelnię na dużym ogniu. Wrzuć mięso mielone i smaż 8 minut, rozdrabniając je łopatką na małe kawałki, aż odparuje nadmiar płynu, a mięso całkowicie straci różowy kolor. Na koniec dodaj sól i wymieszaj.",
        "Odcedź ugotowane ziemniaki. Dodaj masło oraz mleko i rozgnieć wszystko tłuczkiem na gładkie purée bez grudek.",
        "Wyłóż połowę purée do formy do zapiekania i wyrównaj łyżką. Na wierzchu rozłóż równomiernie podsmażone mięso, przykryj resztą purée i ponownie wygładź powierzchnię.",
        "Wbij jajka do małej miski i roztrzep je widelcem. Posmaruj wierzch zapiekanki jajkami za pomocą pędzelka kuchennego lub łyżki.",
        "Wstaw formę do nagrzanego piekarnika i piecz 20 minut, aż wierzch będzie ładnie złocisty i lekko chrupiący."
      ),
      listOf(
        "Увімкніть духовку на 190 °C, щоб вона встигла добре прогрітися.",
        "Почистіть картоплю, помийте її та наріжте однаковими шматками приблизно по 3 см, щоб вона зварилася рівномірно.",
        "Перекладіть картоплю в каструлю, залийте холодною водою, щоб вона повністю покрила шматки, і трохи посоліть воду. Доведіть до кипіння, зменште вогонь до середнього й варіть 18 хвилин, поки картопля не стане м'якою і не почне легко протикатися виделкою.",
        "Поки вариться картопля, розігрійте суху пательню на сильному вогні. Викладіть фарш і смажте 8 хвилин, розбиваючи його лопаткою на дрібні шматочки, поки не випарується зайва рідина, а м'ясо повністю не потемніє і вже не буде рожевим. Наприкінці додайте сіль і перемішайте.",
        "Злийте воду з готової картоплі. Додайте вершкове масло й молоко та розімніть картоплю товкачкою до гладкого пюре без грудочок.",
        "Викладіть половину пюре у форму для запікання і розрівняйте ложкою. Зверху рівномірно розподіліть обсмажений фарш, накрийте рештою пюре і знову розрівняйте поверхню.",
        "Розбийте яйця в невелику миску і збийте їх виделкою до однорідності. Змастіть верх запіканки збитими яйцями за допомогою кулінарного пензлика або ложки.",
        "Поставте форму в розігріту духовку і запікайте 20 хвилин, поки зверху не з'явиться рум'яна золотава скоринка."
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
        "Obierz i umyj ziemniaki, pokrój je w kostkę wielkości około 3 cm i zalej zimną wodą w misce, żeby nie ściemniały. Obierz cebulę i pokrój ją w drobną kostkę.",
        "Pokrój wołowinę w kostkę wielkości 3 cm. Osusz mięso ręcznikiem papierowym, dzięki czemu dobrze się zarumieni zamiast się gotować.",
        "Rozgrzej olej w dużym garnku z grubym dnem na dużym ogniu. Obsmaż wołowinę partiami po 3 minuty, obracając, aż zarumieni się ze wszystkich stron, i przekładaj obsmażone kawałki na talerz.",
        "Zmniejsz ogień do średniego, wrzuć do tego samego garnka cebulę i smaż ją 5 minut, mieszając, aż zmięknie i lekko się zrumieni. W tym czasie zagotuj wodę w czajniku.",
        "Włóż wołowinę z powrotem do garnka, wlej passatę pomidorową oraz {q:400 ml} wrzątku. Dokładnie wymieszaj i doprowadź do lekkiego wrzenia.",
        "Przykryj garnek pokrywką, zmniejsz ogień do małego i duś 90 minut. Mięso jest gotowe, gdy łatwo rozpada się pod widelcem. Jeśli płynu będzie za mało, dolej trochę wody.",
        "Odlej wodę z ziemniaków, wrzuć je do garnka i dodaj sól. Zamieszaj, przykryj pokrywką i gotuj jeszcze 15 minut na małym ogniu, aż ziemniaki zmiękną i łatwo wejdzie w nie widelec."
      ),
      listOf(
        "Почистіть і помийте картоплю, наріжте її кубиками приблизно по 3 см і залийте холодною водою в мисці, щоб вона не потемніла. Почистіть цибулю й наріжте її дрібними кубиками.",
        "Наріжте яловичину кубиками по 3 см. Промокніть м'ясо паперовим рушником, щоб воно підрум'янилося, а не варилося.",
        "Розігрійте олію у великій каструлі з товстим дном на сильному вогні. Обсмажте яловичину невеликими порціями по 3 хвилини, перевертаючи, до рум'яної скоринки з усіх боків, і перекладайте обсмажені шматочки на тарілку.",
        "Зменште вогонь до середнього, висипте в ту саму каструлю цибулю й смажте її 5 хвилин, помішуючи, поки вона не стане м'якою та золотистою. Тим часом закип'ятіть воду в чайнику.",
        "Поверніть яловичину в каструлю, влийте томатну пасату й {q:400 ml} киплячої води. Добре перемішайте й доведіть до легкого кипіння.",
        "Накрийте каструлю кришкою, зменште вогонь до малого й тушкуйте 90 хвилин. М'ясо готове, коли воно легко розпадається під виделкою. Якщо рідини стане замало, долийте трохи води.",
        "Злийте воду з картоплі, перекладіть її в каструлю й додайте сіль. Перемішайте, накрийте кришкою й варіть ще 15 хвилин на малому вогні, поки картопля не стане м'якою й не буде легко проколюватися виделкою."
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
        "Obierz i umyj ziemniaki, następnie przekrój każdy na pół i pokrój w półplasterki grubości około pół centymetra.",
        "Pokrój kiełbasę w grube plasterki o grubości około 1 cm.",
        "Wlej olej na dużą patelnię i rozgrzej go na średnim ogniu.",
        "Wsyp ziemniaki na patelnię, przykryj pokrywką i smaż 14 minut na średnim ogniu. W tym czasie zamieszaj je dwa razy łopatką, żeby równo się zrumieniły i nie przypaliły.",
        "Zdejmij pokrywkę, dodaj kiełbasę i smaż razem jeszcze 6 minut na średnim ogniu, mieszając od czasu do czasu. Danie jest gotowe, gdy plasterki kiełbasy się zrumienią i lekko wygną, a ziemniaki będą miękkie po wbiciu widelca.",
        "Zdejmij patelnię z ognia i ostrożnie dodaj sól, bo kiełbasa jest już słona. Wymieszaj i podaj od razu na gorąco."
      ),
      listOf(
        "Почистіть і помийте картоплю, потім розріжте кожну картоплину навпіл і наріжте півкружальцями завтовшки приблизно пів сантиметра.",
        "Наріжте ковбасу товстими кружальцями завтовшки близько 1 см.",
        "Налийте олію на велику пательню й розігрійте її на середньому вогні.",
        "Викладіть картоплю на пательню, накрийте кришкою й смажте 14 хвилин на середньому вогні. За цей час двічі перемішайте її лопаткою, щоб картопля підрум'янилася рівномірно і не пригоріла.",
        "Зніміть кришку, додайте ковбасу й смажте разом ще 6 хвилин на середньому вогні, час від часу помішуючи. Страва готова, коли кружальця ковбаси зарум'яняться й злегка вигнуться, а картопля стане м'якою й легко проколюватиметься виделкою.",
        "Зніміть пательню з вогню й обережно додайте сіль, бо ковбаса вже солона. Перемішайте й подавайте страву відразу гарячою."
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
        "Natnij kiełbaski płytko po skosie, żeby równomiernie się usmażyły. Wbij jajka do miski i lekko roztrzep widelcem.",
        "Postaw suchą patelnię na średnim ogniu. Połóż kromki chleba i podpiecz po minucie z każdej strony, aż lekko się zrumienią, potem odłóż je na talerz.",
        "Na tej samej patelni rozpuść masło na średnim ogniu. Połóż kiełbaski i smaż 5 minut, od czasu do czasu obracając, aż zrumienią się ze wszystkich stron.",
        "Odsuń kiełbaski na jedną stronę patelni. Na wolne miejsce wlej roztrzepane jajka i zmniejsz ogień do małego.",
        "Mieszaj jajka łopatką przez 2 minuty, aż będą miękkie, ale jeszcze lekko wilgotne. Zdejmij patelnię z ognia, dopraw jajka solą i od razu podaj z kiełbaskami i ciepłymi tostami."
      ),
      listOf(
        "Зробіть на ковбасках неглибокі надрізи навскіс, щоб вони рівномірно просмажилися. Розбийте яйця в миску і злегка збийте виделкою.",
        "Поставте суху пательню на середній вогонь. Викладіть скибки хліба і підсмажте по хвилині з кожного боку до легкої золотистої скоринки, потім перекладіть на тарілку.",
        "На тій самій пательні розтопіть масло на середньому вогні. Викладіть ковбаски і смажте 5 хвилин, час від часу перевертаючи, поки вони не підрум'яняться з усіх боків.",
        "Відсуньте ковбаски на один бік пательні. На вільне місце влийте збиті яйця і зменште вогонь до малого.",
        "Постійно перемішуйте яйця лопаткою 2 хвилини, поки вони не стануть м'якими, але ще трохи вологими. Зніміть пательню з вогню, приправте яйця сіллю і відразу подавайте з ковбасками та теплими тостами."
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
        "Pokrój boczek w małe słupki lub paski.",
        "Zagotuj wodę w dużym garnku i dodaj sól. Ugotuj makaron według instrukcji na opakowaniu, aż będzie miękki. Zanim go odcedzisz, nabierz pół szklanki wody z garnka, a potem odcedź makaron przez sitko.",
        "Gdy makaron się gotuje, rozpuść masło na patelni na średnim ogniu. Wrzuć boczek i smaż 6 minut, mieszając, aż się zarumieni i będzie chrupiący.",
        "Wbij jajka do miski, dodaj czarny pieprz i wlej wodę z gotowania makaronu: po jednej łyżce na każde jajko. Dokładnie roztrzep wszystko widelcem lub trzepaczką.",
        "Zdejmij patelnię z boczkiem z ognia, żeby jajka nie zamieniły się w jajecznicę. Przełóż gorący makaron na patelnię, wlej mieszankę jajeczną i energicznie mieszaj 30 sekund, aż sos stanie się kremowy. Jajka ogrzewa tu tylko ciepło makaronu, więc dla małych dzieci, kobiet w ciąży i osób starszych użyj jajek pasteryzowanych."
      ),
      listOf(
        "Наріжте бекон невеликими брусочками або смужками.",
        "Закип'ятіть воду у великій каструлі й додайте сіль. Зваріть макарони за інструкцією на упаковці, поки вони не стануть м'якими. Перед тим як злити воду, наберіть половину склянки води з каструлі, а решту злийте через сито.",
        "Поки варяться макарони, розтопіть вершкове масло на пательні на середньому вогні. Викладіть бекон і смажте 6 хвилин, помішуючи, поки він не стане рум'яним і хрустким.",
        "Розбийте яйця в миску, додайте чорний перець і влийте воду, в якій варилися макарони: по одній столовій ложці на кожне яйце. Добре збийте все виделкою або вінчиком.",
        "Зніміть пательню з беконом із вогню, щоб яйця не згорнулися грудочками. Перекладіть гарячі макарони на пательню, влийте яєчну суміш і швидко перемішуйте 30 секунд, поки соус не стане кремовим. Яйця тут прогріваються лише від тепла макаронів, тому для маленьких дітей, вагітних і літніх людей беріть пастеризовані."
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
        "Pokrój boczek w niewielką kostkę. Umyj pomidory i również pokrój je w kostkę.",
        "Wbij jajka do miski i lekko roztrzep widelcem, aż białka i żółtka się połączą.",
        "Rozgrzej suchą patelnię na średnim ogniu. Wrzuć boczek i smaż 4 minuty, mieszając, aż wytopi się tłuszcz i kawałki się zarumienią.",
        "Dodaj na patelnię pokrojone pomidory i smaż 2 minuty na średnim ogniu, mieszając, aż część soku odparuje.",
        "Wlej na patelnię roztrzepane jajka i od razu zmniejsz ogień do małego. Mieszaj powoli łopatką przez 2 minuty, aż jajka utworzą miękkie grudki, ale wciąż będą lekko wilgotne.",
        "Zdejmij patelnię z ognia, gdy jajecznica jest jeszcze delikatna i niewysuszona. Dopraw czarnym pieprzem i od razu podawaj."
      ),
      listOf(
        "Наріжте бекон невеликими кубиками. Помийте помідори й також наріжте кубиками.",
        "Розбийте яйця в миску й злегка збийте виделкою, поки білок і жовток не змішаються.",
        "Розігрійте суху пательню на середньому вогні. Викладіть бекон і смажте 4 хвилини, помішуючи, поки не витопиться жир і шматочки не підрум'яняться.",
        "Додайте на пательню нарізані помідори й смажте 2 хвилини на середньому вогні, помішуючи, поки частина соку не випарується.",
        "Влийте на пательню збиті яйця й відразу зменште вогонь до малого. Повільно перемішуйте лопаткою 2 хвилини, поки яйця не зберуться в м'які грудочки, але ще залишаться злегка вологими.",
        "Зніміть пательню з вогню, поки яєчня ще ніжна й не пересушена. Приправте чорним перцем і відразу подавайте."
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
        "Pokrój boczek w niedużą kostkę wielkości około 1 cm.",
        "Wbij jajka do miski i roztrzep je widelcem, aż żółtka połączą się z białkami.",
        "Zagotuj wodę w garnku, lekko ją posól i wsyp ryż. Gotuj 12 minut na średnim ogniu, aż ziarenka będą miękkie, ale zachowają kształt.",
        "Odcedź ryż na sitku i rozłóż go cienką warstwą na dużym talerzu. Pozwól mu lekko przestygnąć i odparować, wtedy nie będzie się sklejać na patelni.",
        "Rozpuść masło na dużej patelni na średnio-wysokim ogniu. Dodaj boczek i smaż 5 minut, mieszając, aż kawałki się zrumienią.",
        "Odsuń boczek łopatką na jedną stronę patelni, a na wolne miejsce wlej roztrzepane jajka. Szybko je mieszaj przez minutę, aż przestaną być płynne i podzielą się na małe, miękkie kawałki.",
        "Zwiększ ogień na duży, wsyp na patelnię ryż i dodaj sól. Smaż wszystko razem 4 minuty, cały czas mieszając łopatką, aż ryż dobrze się nagrzeje i lekko się zrumieni."
      ),
      listOf(
        "Наріжте бекон невеликими кубиками приблизно по 1 см.",
        "Розбийте яйця в миску й збийте їх виделкою, поки жовтки й білки не змішаються.",
        "Закип'ятіть воду в каструлі, трохи посоліть її й всипте рис. Варіть 12 хвилин на середньому вогні, поки зерна не стануть м'якими, але ще триматимуть форму.",
        "Злийте воду з рису через сито й розкладіть його тонким шаром на великій тарілці. Дайте рису трохи охолонути й підсохнути, тоді він не злипатиметься на пательні.",
        "Розтопіть масло на великій пательні на середньо-сильному вогні. Додайте бекон і смажте 5 хвилин, помішуючи, поки шматочки не підрум'яняться.",
        "Відсуньте бекон лопаткою до одного краю пательні, а на вільне місце влийте збиті яйця. Швидко помішуйте їх хвилину, поки яйця не перестануть бути рідкими й не розпадуться на дрібні м'які шматочки.",
        "Збільште вогонь до сильного, всипте на пательню рис і додайте сіль. Смажте все разом 4 хвилини, постійно помішуючи лопаткою, поки рис не прогріється й злегка не підрум'яниться."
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
        "Obierz i umyj ziemniaki. Pokrój je w półplasterki grubości około 5 mm.",
        "Opłucz pokrojone ziemniaki na sitku pod zimną wodą, żeby zmyć nadmiar skrobi. Dokładnie osusz kawałki ręcznikiem papierowym lub czystą ściereczką, dzięki temu ziemniaki ładnie się zrumienią i nie posklejają.",
        "Rozpuść masło na dużej patelni na średnim ogniu. Rozłóż ziemniaki cienką warstwą i smaż 6 minut bez mieszania, żeby od spodu zrobiła się złocista skórka. Jeśli ziemniaki nie mieszczą się cienką warstwą, użyj dwóch patelni.",
        "Przewróć ziemniaki łopatką i przykryj patelnię pokrywką. Smaż na średnim ogniu 10 minut, mieszając raz w połowie czasu, aż ziemniaki zmiękną.",
        "Zdejmij pokrywkę, dopraw ziemniaki solą i czarnym pieprzem oraz zwiększ ogień do dużego. Smaż jeszcze 5 minut, aż brzegi będą złociste i chrupiące, a środek miękki, a potem wyłącz ogień."
      ),
      listOf(
        "Почистіть і помийте картоплю. Наріжте її півкружальцями товщиною приблизно 5 мм.",
        "Промийте нарізану картоплю в ситі під холодною водою, щоб змити зайвий крохмаль. Добре обсушіть шматочки паперовим або чистим кухонним рушником, тоді картопля підрум'яниться, а не злипнеться.",
        "Розтопіть масло на великій пательні на середньому вогні. Розкладіть картоплю тонким шаром і смажте 6 хвилин, не перемішуючи, щоб знизу утворилася золотиста скоринка. Якщо вся картопля не вміщується в тонкий шар, візьміть дві пательні.",
        "Переверніть картоплю лопаткою і накрийте пательню кришкою. Смажте на середньому вогні 10 хвилин, перемішавши один раз посередині, поки картопля не стане м'якою.",
        "Зніміть кришку, приправте картоплю сіллю та чорним перцем і збільште вогонь до сильного. Смажте ще 5 хвилин, поки краї не стануть золотистими й хрусткими, а всередині картопля не буде м'якою, потім вимкніть вогонь."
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
        "Obierz ziemniaki, umyj je i pokrój w równą kostkę o wielkości około 1,5 cm.",
        "Rozpuść masło na dużej patelni na średnim ogniu. Wsyp ziemniaki, przykryj pokrywką i smaż 14 minut, co jakiś czas mieszając, aż kostki zmiękną w środku.",
        "Zdejmij pokrywkę, dodaj sól i zwiększ ogień na duży. Smaż jeszcze 4 minuty, co jakiś czas mieszając, aż kostki będą złociste i chrupiące.",
        "Zmniejsz ogień na mały. Łyżką zrób w ziemniakach tyle małych wgłębień, ile masz jajek, i ostrożnie wbij do każdego po jednym jajku, starając się nie uszkodzić żółtka.",
        "Przykryj patelnię pokrywką i smaż na małym ogniu 3 minuty, aż białko będzie całkowicie białe i ścięte, a żółtko zostanie płynne. Wyłącz ogień i podaj danie od razu, póki jest gorące."
      ),
      listOf(
        "Почистіть картоплю, помийте її та наріжте однаковими кубиками приблизно по 1,5 см.",
        "Розтопіть вершкове масло на великій пательні на середньому вогні. Викладіть картоплю, накрийте кришкою і смажте 14 хвилин, час від часу перемішуючи, поки кубики не стануть м'якими всередині.",
        "Зніміть кришку, додайте сіль і збільште вогонь до сильного. Смажте ще 4 хвилини, іноді перемішуючи, поки кубики не стануть золотистими й хрусткими.",
        "Зменште вогонь до малого. Ложкою зробіть у картоплі стільки невеликих ямок, скільки маєте яєць, і обережно розбийте в кожну ямку по одному яйцю, намагаючись не пошкодити жовток.",
        "Накрийте пательню кришкою і готуйте на малому вогні 3 хвилини, поки білок не стане повністю білим і щільним, а жовток залишиться рідким. Вимкніть вогонь і подавайте страву відразу гарячою."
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
        "Obierz i umyj ziemniaki. Pokrój je na równe kawałki wielkości około 4 cm, żeby wszystkie ugotowały się w tym samym czasie.",
        "Włóż ziemniaki do garnka, zalej zimną wodą tak, żeby całkiem je przykryła, i dodaj sól. Zagotuj na dużym ogniu, potem zmniejsz ogień do średniego i gotuj 20 minut, aż ziemniaki będą miękkie i łatwo wejdzie w nie nóż.",
        "Odcedź ziemniaki na sitku i przełóż z powrotem do gorącego garnka. Trzymaj je na małym ogniu przez 1 minutę bez pokrywki, żeby odparowała resztka wody, bo z mokrych ziemniaków nie wyjdzie gładkie purée.",
        "Zdejmij garnek z ognia, dodaj masło i dokładnie rozgnieć ziemniaki tłuczkiem, aż znikną większe grudki. Osobno lekko podgrzej mleko, ale go nie zagotuj.",
        "Wlewaj stopniowo ciepłe mleko do ziemniaków i mieszaj łyżką lub tłuczkiem, aż masa będzie jednolita.",
        "Spróbuj purée, w razie potrzeby jeszcze je dosól i energicznie mieszaj łyżką lub trzepaczką jeszcze pół minuty, aż stanie się gładkie i puszyste."
      ),
      listOf(
        "Почистіть і помийте картоплю. Наріжте її однаковими шматками приблизно по 4 см, щоб усі вони зварилися одночасно.",
        "Складіть картоплю в каструлю, залийте холодною водою так, щоб вона повністю її покрила, і додайте сіль. Доведіть до кипіння на сильному вогні, потім зменште вогонь до середнього й варіть 20 хвилин, поки картопля не стане м'якою й не буде легко проколюватися ножем.",
        "Злийте воду через сито й поверніть картоплю в ту саму гарячу каструлю. Потримайте її на малому вогні 1 хвилину без кришки, щоб випарувалася зайва волога, бо з мокрої картоплі пюре не вийде гладким.",
        "Зніміть каструлю з вогню, додайте вершкове масло й ретельно розімніть картоплю товкачем, поки не зникнуть великі грудочки. Окремо злегка підігрійте молоко, але не доводьте його до кипіння.",
        "Поступово вливайте тепле молоко до картоплі й перемішуйте ложкою або товкачем, поки маса не стане однорідною.",
        "Скуштуйте пюре, за потреби ще досоліть і енергійно перемішуйте ложкою або вінчиком ще півхвилини, поки воно не стане гладким і пишним."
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
        "Obierz ziemniaki i dokładnie je umyj pod zimną wodą.",
        "Zetrzyj ziemniaki na drobnej tarce do miski. Potem nabieraj masę garściami i dokładnie odciśnij dłońmi nadmiar soku, bo to przez niego placki stają się gumowate.",
        "Przełóż odciśnięte ziemniaki do czystej miski, wbij jajko i dodaj sól. Wymieszaj wszystko łyżką.",
        "Wsyp mąkę i jeszcze raz dobrze wymieszaj łyżką, żeby nie zostało suchych grudek. Zacznij smażyć od razu, bo starte ziemniaki szybko ciemnieją.",
        "Wlej olej na patelnię i dobrze go rozgrzej na średnio-wysokim ogniu. Nakładaj masę ziemniaczaną łyżką i lekko ją spłaszczaj, żeby placki były cienkie.",
        "Smaż placki na średnio-wysokim ogniu po 3 minuty z każdej strony. Są gotowe, gdy zrobią się złote, a brzegi będą zrumienione i chrupiące.",
        "Przekładaj gotowe placki na talerz z ręcznikiem papierowym, żeby odsączyć nadmiar tłuszczu. Podawaj je od razu na gorąco, dopóki brzegi są chrupiące."
      ),
      listOf(
        "Почистіть картоплю й добре промийте її під холодною водою.",
        "Натріть картоплю на дрібній тертці в миску. Потім набирайте масу жменями й добре відтискайте руками зайвий сік, бо через нього деруни стають гумовими.",
        "Перекладіть відтиснуту картоплю в чисту миску, розбийте туди яйце й додайте сіль. Перемішайте все ложкою.",
        "Всипте борошно й ще раз добре перемішайте ложкою, щоб не залишилося сухих грудочок. Починайте смажити відразу, бо натерта картопля швидко темніє.",
        "Налийте олію на пательню й добре розігрійте її на середньо-сильному вогні. Викладайте картопляну масу ложкою й злегка розрівнюйте її, щоб деруни вийшли тонкими.",
        "Смажте деруни на середньо-сильному вогні по 3 хвилини з кожного боку. Вони готові, коли стануть золотистими, а краї будуть підрум'яненими й хрусткими.",
        "Перекладайте готові деруни на тарілку з паперовим рушником, щоб увібрався зайвий жир. Подавайте їх відразу гарячими, поки краї залишаються хрусткими."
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
        "Wbij jajka do miski, wlej mleko i dodaj sól.",
        "Roztrzep jajka z mlekiem widelcem przez pełną minutę, aż na wierzchu pojawi się lekka piana.",
        "Postaw patelnię na średnim ogniu i rozpuść masło. Pilnuj, żeby nie zaczęło brązowieć.",
        "Wlej masę jajeczną na patelnię, policz do dziesięciu i zmniejsz ogień do najmniejszego.",
        "Przykryj patelnię pokrywką i smaż 6 minut bez mieszania, żeby omlet wyrósł i był puszysty. Jest gotowy, gdy wierzch będzie miękki, sprężysty i przestanie być płynny, wtedy wyłącz ogień."
      ),
      listOf(
        "Розбийте яйця в миску, влийте молоко й додайте сіль.",
        "Збийте яйця з молоком виделкою цілу хвилину, поки на поверхні не з'явиться легка піна.",
        "Поставте пательню на середній вогонь і розтопіть масло. Стежте, щоб воно не почало темніти.",
        "Влийте яєчну суміш на пательню, порахуйте до десяти і зменште вогонь до найменшого.",
        "Накрийте пательню кришкою і готуйте 6 хвилин, не перемішуючи, щоб омлет піднявся і став пишним. Він готовий, коли верх стане м'яким і пружним та перестане бути рідким, тоді вимкніть вогонь."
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
        "Umyj pomidory i pokrój je w grubą kostkę wielkości około 2 cm.",
        "Wbij jajka do miski i roztrzep je widelcem, aż żółtka i białka się połączą.",
        "Rozpuść masło na patelni na średnio-wysokim ogniu. Wrzuć pomidory i smaż 3 minuty, mieszając, aż zmiękną, a nadmiar soku odparuje.",
        "Zmniejsz ogień na mały i wlej roztrzepane jajka do pomidorów. Delikatnie mieszaj łopatką 2 minuty, zgarniając jajka od brzegów patelni do środka.",
        "Gdy jajka będą już miękkie, ale wciąż lekko wilgotne i błyszczące, zdejmij patelnię z ognia. Dodaj sól, wymieszaj i od razu przełóż jajecznicę na talerze, żeby nie wyschła."
      ),
      listOf(
        "Помийте помідори і наріжте їх великими кубиками приблизно по 2 см.",
        "Розбийте яйця в миску і збийте їх виделкою, поки жовтки й білки не перемішаються.",
        "Розтопіть вершкове масло на пательні на середньо-сильному вогні. Викладіть помідори і смажте 3 хвилини, помішуючи, поки вони не стануть м'якими, а зайвий сік не випарується.",
        "Зменште вогонь до малого і влийте збиті яйця до помідорів. Обережно перемішуйте лопаткою 2 хвилини, згортаючи яйця від країв пательні до середини.",
        "Коли яйця стануть м'якими, але залишаться трохи вологими й блискучими, зніміть пательню з вогню. Додайте сіль, перемішайте і відразу перекладіть яєчню на тарілки, щоб вона не пересушилася."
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
        "Wbij jajka do szerokiego, głębokiego talerza, żeby łatwo zmieściła się w nim kromka chleba. Wlej mleko, dodaj sól i roztrzep wszystko widelcem na jednolitą masę.",
        "Zanurz każdą kromkę chleba w masie jajecznej na 10 sekund z każdej strony. Nie trzymaj jej dłużej, bo chleb za mocno nasiąknie i zacznie się rozpadać.",
        "Postaw patelnię na średnim ogniu i rozpuść na niej masło, żeby równomiernie pokryło dno.",
        "Ułóż kromki chleba na patelni i smaż po 2 minuty z każdej strony na średnim ogniu, aż będą równo złote. Podawaj tosty od razu, póki są ciepłe."
      ),
      listOf(
        "Розбийте яйця в широку глибоку тарілку, щоб у неї легко помістилася скибка хліба. Влийте молоко, додайте сіль і збийте все виделкою до однорідності.",
        "Умочіть кожну скибку хліба в яєчну суміш на 10 секунд з кожного боку. Не тримайте довше, бо хліб надто розмокне й почне розпадатися.",
        "Поставте пательню на середній вогонь і розтопіть на ній вершкове масло, щоб воно рівномірно покрило дно.",
        "Викладіть скибки хліба на пательню й смажте по 2 хвилини з кожного боку на середньому вогні, поки вони не стануть рівномірно золотистими. Подавайте грінки відразу, поки вони гарячі."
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
        "Rozpuść masło w małym garnku na małym ogniu lub w mikrofalówce i odstaw, żeby lekko przestygło.",
        "Wbij jajka do dużej miski. Dodaj cukier i sól i roztrzep trzepaczką.",
        "Wlej połowę mleka i wsyp mąkę. Mieszaj trzepaczką, aż znikną grudki.",
        "Dolej resztę mleka oraz rozpuszczone masło i dokładnie wymieszaj trzepaczką. Ciasto powinno być gładkie i płynne jak śmietanka.",
        "Odstaw ciasto na 10 minut. W tym czasie mąka wchłonie płyn i naleśniki nie będą się rwać.",
        "Dobrze rozgrzej suchą patelnię na średnim ogniu. Wlej trochę ciasta na środek i szybko zakręć patelnią, żeby rozlało się cienką warstwą. Smaż 60 sekund, aż góra przestanie być mokra, a brzegi lekko się zarumienią.",
        "Ostrożnie podważ naleśnik łopatką i przewróć go na drugą stronę. Smaż jeszcze 30 sekund, aż od spodu pojawią się lekkie rumiane plamki. W ten sam sposób usmaż resztę ciasta, układając gotowe naleśniki na talerzu."
      ),
      listOf(
        "Розтопіть масло в маленькій каструлі на малому вогні або в мікрохвильовці й відставте, щоб воно трохи охололо.",
        "Розбийте яйця у велику миску. Додайте цукор і сіль та збийте вінчиком.",
        "Влийте половину молока й всипте борошно. Мішайте вінчиком, поки не зникнуть грудочки.",
        "Долийте решту молока й розтоплене масло та добре перемішайте вінчиком. Тісто має вийти гладким і рідким, як вершки.",
        "Залиште тісто постояти 10 хвилин. За цей час борошно вбере рідину, і тоді млинці не будуть рватися.",
        "Добре розігрійте суху пательню на середньому вогні. Налийте трохи тіста в центр і швидко покрутіть пательню, щоб воно розтеклося тонким шаром. Смажте 60 секунд, поки верх не перестане бути вологим, а краї злегка не підрум'яняться.",
        "Обережно підчепіть млинець лопаткою й переверніть. Смажте ще 30 секунд, поки знизу не з'являться легкі рум'яні плямки. Так само посмажте решту тіста, складаючи готові млинці на тарілку."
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
        "Obierz bardzo dojrzałe banany ze skórki, włóż do dużej miski i rozgnieć widelcem, aż nie będzie dużych kawałków. Dojrzałe banany są naturalnie słodkie, więc placuszki będą smaczne same w sobie.",
        "Wbij do bananów jajka, wlej mleko i dodaj sól. Wymieszaj wszystko trzepaczką albo widelcem.",
        "Wsyp mąkę z proszkiem do pieczenia i krótko wymieszaj łyżką, tylko do połączenia składników. Małe grudki w cieście są w porządku, bo dzięki temu placuszki będą bardziej puszyste.",
        "Rozpuść masło na patelni na średnim ogniu. Nakładaj ciasto łyżką, formując małe okrągłe placuszki z niewielkimi odstępami.",
        "Smaż placuszki 2–3 minuty na średnim ogniu. Gdy na wierzchu pojawią się pęcherzyki, a spód zrobi się złoty, możesz je przewrócić.",
        "Ostrożnie przewróć placuszki łopatką i dosmaż jeszcze 2 minuty na średnim ogniu. Są gotowe, gdy będą puszyste i złote z obu stron."
      ),
      listOf(
        "Почистіть дуже стиглі банани від шкірки, покладіть у велику миску й розімніть виделкою, щоб не залишилося великих шматочків. Стиглі банани природно солодкі, тому оладки будуть смачними самі по собі.",
        "Розбийте до бананів яйця, влийте молоко й додайте сіль. Перемішайте все вінчиком або виделкою.",
        "Всипте борошно та розпушувач і недовго перемішайте ложкою, поки сухе борошно не змішається з рідиною. Маленькі грудочки в тісті можна залишити, тоді оладки будуть пишнішими.",
        "Розтопіть масло на пательні на середньому вогні. Викладайте тісто ложкою, формуючи невеликі круглі оладки й залишаючи між ними трохи місця.",
        "Смажте оладки 2–3 хвилини на середньому вогні. Коли на поверхні з'являться бульбашки, а низ стане золотистим, їх можна перевертати.",
        "Обережно переверніть оладки лопаткою й досмажте ще 2 хвилини на середньому вогні. Вони готові, коли стануть пишними й золотистими з обох боків."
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
        "Przesiej mąkę razem z kakao przez sitko do miski. Dzięki temu w cieście nie zostaną ciemne grudki kakao.",
        "Rozpuść masło na małym ogniu w małym garnku lub na patelni i odstaw, żeby lekko przestygło.",
        "Do dużej miski wbij jajka, dodaj cukier i roztrzep trzepaczką do połączenia składników.",
        "Wlej do miski mleko i wymieszaj. Stopniowo wsypuj przesianą mąkę z kakao, cały czas mieszając trzepaczką, aż znikną wszystkie grudki.",
        "Wlej rozpuszczone masło, wymieszaj ciasto trzepaczką i odstaw je na 10 minut. Dzięki temu naleśniki nie będą się rwać przy przewracaniu.",
        "Dobrze rozgrzej patelnię na średnim ogniu. Wlej porcję ciasta, obracając patelnię, żeby rozlało się cienką warstwą, i smaż po 60 sekund z każdej strony. Pilnuj ognia, bo kakaowe ciasto rumieni się szybciej: przewróć naleśnik, gdy brzegi lekko podeschną, a powierzchnia stanie się matowa."
      ),
      listOf(
        "Просійте борошно разом із какао через сито в миску. Так у тісті не залишиться темних грудочок какао.",
        "Розтопіть вершкове масло на малому вогні в невеликій каструлі або на пательні та відставте, щоб трохи охололо.",
        "У велику миску розбийте яйця, додайте цукор і збийте вінчиком до однорідності.",
        "Влийте в миску молоко й перемішайте. Поступово всипайте просіяне борошно з какао, постійно мішаючи вінчиком, поки не зникнуть усі грудочки.",
        "Влийте розтоплене масло, перемішайте тісто вінчиком і залиште його постояти 10 хвилин. Тоді млинці не будуть рватися під час перевертання.",
        "Добре розігрійте пательню на середньому вогні. Налийте трохи тіста, повертаючи пательню, щоб воно розтеклося тонким шаром, і смажте по 60 секунд з кожного боку. Пильнуйте вогонь, бо тісто з какао темніє швидше: перевертайте млинець, коли краї підсохнуть, а поверхня перестане блищати."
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
        "Wsyp ryż na sitko i opłucz pod bieżącą zimną wodą, aż woda będzie prawie przezroczysta.",
        "Przełóż opłukany ryż do garnka, zalej {q:200 ml} wody i zagotuj. Zmniejsz ogień na mały i gotuj 7 minut, aż ryż wchłonie całą wodę.",
        "Wlej mleko, dodaj cukier i sól, a potem wymieszaj łyżką. Zagotuj całość na średnim ogniu, pilnując, żeby mleko nie wykipiało, i od razu zmniejsz ogień do najmniejszego.",
        "Gotuj ryż na najmniejszym ogniu 12 minut, mieszając łyżką co 2–3 minuty, żeby mleko nie przypaliło się na dnie. Gdy ziarna będą miękkie, a całość wyraźnie zgęstnieje, zdejmij garnek z ognia.",
        "Dodaj masło i wymieszaj, aż się rozpuści. Przykryj garnek pokrywką i odstaw na 5 minut, żeby ryż jeszcze bardziej zgęstniał i stał się kremowy."
      ),
      listOf(
        "Висипте рис у сито і промийте під проточною холодною водою, поки вода не стане майже прозорою.",
        "Перекладіть промитий рис у каструлю, залийте {q:200 ml} води і доведіть до кипіння. Зменште вогонь до малого і варіть 7 хвилин, поки рис не вбере всю воду.",
        "Влийте молоко, додайте цукор і сіль, потім перемішайте ложкою. Доведіть кашу до кипіння на середньому вогні, стежачи, щоб молоко не втекло, і відразу зменште вогонь до найменшого.",
        "Варіть кашу на найменшому вогні 12 хвилин, помішуючи ложкою кожні 2–3 хвилини, щоб молоко не пригоріло до дна. Коли рис стане м'яким, а каша помітно загусне, зніміть каструлю з вогню.",
        "Додайте вершкове масло і перемішайте, поки воно не розтопиться. Накрийте каструлю кришкою і залиште кашу на 5 хвилин, щоб вона стала ще густішою й ніжнішою."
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
        "Pokrój zimne masło w małe kawałki i włóż z powrotem do lodówki, żeby zostało zimne do końca gotowania.",
        "Zagotuj wodę w dużym garnku, lekko ją posól i wrzuć makaron. Gotuj zgodnie z czasem na opakowaniu, aż będzie miękki, ale jeszcze sprężysty.",
        "Zanim odcedzisz makaron, odlej trochę wody z garnka do kubka. Następnie odcedź makaron na sitku.",
        "Wlej passatę pomidorową na patelnię i zagotuj na średnim ogniu. Gotuj 6 minut, co jakiś czas mieszając, aż sos wyraźnie zgęstnieje.",
        "Zdejmij patelnię z ognia i dodaj kawałki zimnego masła. Mieszaj powoli łyżką, aż masło całkowicie się rozpuści, a sos będzie gładki i kremowy.",
        "Przełóż ugotowany makaron do sosu, dolej trochę odlanej wody z gotowania i dodaj sól. Mieszaj wszystko razem przez minutę, aż sos dokładnie oblepi makaron, i od razu podawaj."
      ),
      listOf(
        "Наріжте холодне масло невеликими шматочками й покладіть назад у холодильник, щоб воно залишилося холодним до кінця готування.",
        "Закип'ятіть воду у великій каструлі, трохи посоліть її й всипте макарони. Варіть за часом на упаковці, поки вони не стануть м'якими, але ще пружними.",
        "Перед тим як зливати воду, відлийте трохи гарячої води з каструлі в чашку. Потім злийте решту води через сито.",
        "Вилийте томатну пасату на пательню й доведіть до кипіння на середньому вогні. Варіть 6 хвилин, час від часу помішуючи, поки соус не стане помітно густішим.",
        "Зніміть пательню з вогню й додайте шматочки холодного масла. Повільно перемішуйте ложкою, поки масло повністю не розтопиться й соус не стане гладким і ніжним.",
        "Викладіть відварені макарони в соус, влийте трохи залишеної води з каструлі й додайте сіль. Перемішуйте все разом протягом хвилини, щоб соус рівномірно покрив макарони, і відразу подавайте."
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
        "Wbij jajka do miski, dodaj sól i roztrzep je widelcem, aż żółtka połączą się z białkami.",
        "Zagotuj wodę w dużym garnku i lekko ją posól. Wrzuć makaron do wrzącej wody i gotuj według czasu na opakowaniu, aż będzie miękki, ale jeszcze sprężysty.",
        "Odcedź makaron na sitku i dokładnie go odsącz, żeby na patelni nie było nadmiaru wody.",
        "Rozpuść masło na dużej patelni na średnio-wysokim ogniu. Wrzuć makaron i podsmażaj 4 minuty, mieszając co jakiś czas łopatką, aż gdzieniegdzie lekko się zrumieni.",
        "Wlej do makaronu roztrzepane jajka i cały czas mieszaj łopatką przez 1,5 minuty, żeby jajka równomiernie oblepiły cały makaron.",
        "Zdejmij patelnię z ognia od razu, gdy jajka przestaną być płynne, bo przesmażone staną się suche."
      ),
      listOf(
        "Розбийте яйця в миску, додайте сіль і збийте їх виделкою, поки жовтки й білки не змішаються.",
        "Закип'ятіть воду у великій каструлі й трохи посоліть її. Опустіть макарони в киплячу воду й варіть за часом на упаковці, поки вони не стануть м'якими, але ще пружними.",
        "Злийте воду з макаронів через сито й дайте їм добре стекти, щоб макарони не були мокрими на пательні.",
        "Розтопіть масло на великій пательні на середньо-сильному вогні. Викладіть макарони й підсмажуйте 4 хвилини, періодично помішуючи лопаткою, поки вони місцями не підрум'яняться.",
        "Влийте до макаронів збиті яйця й постійно помішуйте лопаткою 1,5 хвилини, щоб яйця рівномірно покрили всі макарони.",
        "Зніміть пательню з вогню одразу, як яйця перестануть бути рідкими, бо пересмажені вони стануть сухими."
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
        "Przełóż twaróg do miski, wbij jajko i dodaj cukier. Dokładnie rozetrzyj wszystko widelcem na gładką, miękką masę bez dużych grudek.",
        "Wsyp do miski {q:35 g} mąki i wymieszaj łyżką. Resztę mąki rozsyp cienką warstwą na desce do formowania placuszków.",
        "Nabieraj dłońmi niewielkie porcje masy twarogowej i formuj okrągłe placuszki grubości około 1,5 cm. Obtocz każdy w mące na desce i delikatnie strzep nadmiar.",
        "Postaw patelnię na małym ogniu i rozpuść masło.",
        "Ułóż placuszki na patelni i smaż na małym ogniu po 3 minuty z każdej strony, aż się zrumienią na złoto. Nie zwiększaj ognia, bo inaczej przypalą się z zewnątrz, a w środku zostaną surowe."
      ),
      listOf(
        "Викладіть кисломолочний сир у миску, розбийте туди яйце і додайте цукор. Ретельно розітріть усе виделкою до однорідної м'якої маси без великих грудочок.",
        "Всипте в миску {q:35 g} борошна й перемішайте ложкою. Решту борошна розсипте тонким шаром на дошці для формування сирників.",
        "Беріть руками невеликі порції сирної маси і формуйте круглі сирники завтовшки приблизно 1,5 см. Обваляйте кожен у борошні на дошці й легенько струсіть зайве.",
        "Поставте пательню на малий вогонь і розтопіть вершкове масло.",
        "Викладіть сирники на пательню і смажте на малому вогні по 3 хвилини з кожного боку до золотистої скоринки. Не збільшуйте вогонь, бо інакше сирники підгорять зовні, але залишаться сирими всередині."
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
        "Włóż twaróg do miski, wbij jajko i dodaj sól. Dokładnie rozgnieć wszystko widelcem, żeby nie było dużych grudek.",
        "Wsyp prawie całą mąkę, zostawiając trochę do podsypania blatu, i zagnieć rękami miękkie, lekko klejące ciasto.",
        "Posyp blat resztą mąki, podziel ciasto na pół i uformuj dwa wałki grubości około 2 cm. Lekko spłaszcz je dłonią i pokrój nożem na ukos w nieduże kawałki wielkości kęsa.",
        "Zagotuj wodę w dużym garnku na dużym ogniu i lekko ją posól.",
        "Ostrożnie wrzuć kluski do gotującej się wody i raz zamieszaj łyżką, żeby nie przywarły do dna.",
        "Zmniejsz ogień na średni. Gdy kluski wypłyną na powierzchnię, gotuj je jeszcze 3 minuty, aż będą miękkie i puszyste.",
        "Odcedź kluski na sitku. Na patelni rozpuść masło na małym ogniu, przełóż gorące kluski i delikatnie wymieszaj, żeby masło pokryło każdą z nich."
      ),
      listOf(
        "Викладіть кисломолочний сир у миску, розбийте до нього яйце і додайте сіль. Добре розімніть усе виделкою, щоб не залишилося великих грудочок.",
        "Всипте майже все борошно, залишивши трохи для посипання столу, і замісіть руками м'яке, злегка липке тісто.",
        "Посипте стіл рештою борошна, поділіть тісто навпіл і сформуйте два валики завтовшки приблизно 2 см. Злегка притисніть їх долонею і наріжте ножем навскіс на невеликі шматочки на один укус.",
        "Закип'ятіть воду у великій каструлі на сильному вогні й трохи посоліть її.",
        "Обережно опустіть вареники в киплячу воду й один раз перемішайте ложкою, щоб вони не прилипли до дна.",
        "Зменште вогонь до середнього. Коли вареники спливуть на поверхню, варіть їх ще 3 хвилини, поки вони не стануть м'якими й пухкими.",
        "Злийте воду через сито. На пательні розтопіть вершкове масло на малому вогні, викладіть гарячі вареники й обережно перемішайте, щоб масло вкрило кожен шматочок."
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
        "Zetrzyj żółty ser na tarce o grubych oczkach. Posmaruj masłem jedną stronę każdej kromki chleba.",
        "Ułóż połowę kromek masłem do dołu na desce lub talerzu. Rozłóż na nich starty ser, posyp czarnym pieprzem i przykryj pozostałymi kromkami masłem do góry.",
        "Przełóż tosty na suchą patelnię i smaż 3 minuty na małym ogniu, lekko przyciskając łopatką. Ważne, żeby ogień był mały, bo na dużym chleb przypali się, zanim ser się rozpuści.",
        "Ostrożnie przewróć tosty łopatką i smaż jeszcze 3 minuty na małym ogniu, aż chleb z obu stron będzie złoty i chrupiący, a ser w środku całkiem się rozpuści i zacznie się ciągnąć po przekrojeniu."
      ),
      listOf(
        "Натріть твердий сир на великій тертці. Змастіть кожну скибку хліба маслом з одного боку.",
        "Покладіть половину скибок маслом донизу на дошку або тарілку. Зверху викладіть натертий сир, посипте чорним перцем і накрийте рештою хліба маслом догори.",
        "Перекладіть тости на суху пательню й смажте 3 хвилини на малому вогні, злегка притискаючи лопаткою. Важливо тримати саме малий вогонь, бо на сильному хліб підгорить раніше, ніж сир розплавиться.",
        "Обережно переверніть тости лопаткою й смажте ще 3 хвилини на малому вогні, поки хліб з обох боків не стане хрустким і золотистим, а сир усередині повністю не розплавиться й не почне тягнутися при розрізанні."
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
        "Zagotuj wodę w dużym garnku i dodaj sól.",
        "Ostrożnie wrzuć mrożone pierogi do wrzącej wody i raz zamieszaj łyżką, żeby nie przywarły do dna.",
        "Gdy pierogi wypłyną na powierzchnię, zmniejsz ogień do średniego i gotuj je jeszcze 5 minut, aż ciasto będzie miękkie.",
        "Odcedź pierogi na sitku i zostaw je na 2 minuty, żeby obeschły. Mokre pierogi nie zrumienią się dobrze na patelni.",
        "Rozpuść masło na dużej patelni na średnim ogniu. Ułóż pierogi w jednej warstwie tak, żeby się ze sobą nie stykały.",
        "Smaż pierogi na średnim ogniu po 3 minuty z każdej strony, ostrożnie przewracając je łopatką. Są gotowe, gdy z obu stron będą złote i chrupiące, wtedy wyłącz ogień."
      ),
      listOf(
        "Закип'ятіть воду у великій каструлі й додайте сіль.",
        "Обережно опустіть заморожені вареники в киплячу воду й один раз перемішайте ложкою, щоб вони не прилипли до дна.",
        "Коли вареники спливуть на поверхню, зменште вогонь до середнього й варіть їх ще 5 хвилин, поки тісто не стане м'яким.",
        "Злийте воду через сито й залиште вареники в ньому на 2 хвилини, щоб вони обсохли. Якщо вареники будуть мокрими, на пательні вони не зарум'яняться.",
        "Розтопіть масло на великій пательні на середньому вогні. Викладіть вареники в один шар так, щоб вони не торкалися один одного.",
        "Смажте вареники на середньому вогні по 3 хвилини з кожного боку, обережно перевертаючи лопаткою. Вони готові, коли обидва боки стануть золотистими й хрусткими, тоді вимкніть вогонь."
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
        "Umyj pomidory i pokrój je w cząstki.",
        "Włóż jajka do małego garnka, zalej wrzątkiem i gotuj na twardo 9 minut na średnim ogniu.",
        "Odlej gorącą wodę i zalej jajka zimną wodą, żeby ostygły. Potem obierz je ze skorupki i pokrój każde na ćwiartki.",
        "Włóż do miski mix sałat i pokrojone pomidory. Dodaj sól i delikatnie wymieszaj łyżką.",
        "W małej miseczce wymieszaj majonez z łyżką wody, aż sos stanie się gładki i nieco rzadszy.",
        "Polej sałatkę sosem z majonezu, a na wierzchu ułóż ćwiartki jajek."
      ),
      listOf(
        "Помийте помідори і наріжте їх часточками.",
        "Покладіть яйця в невелику каструлю, залийте киплячою водою і варіть вкруту 9 хвилин на середньому вогні.",
        "Злийте гарячу воду і залийте яйця холодною водою, щоб вони охололи. Потім почистіть їх від шкаралупи і розріжте кожне на четвертинки.",
        "Викладіть у миску салатний мікс і нарізані помідори. Додайте сіль і обережно перемішайте ложкою.",
        "У невеликій мисці розмішайте майонез зі столовою ложкою води, поки соус не стане однорідним і трохи рідшим.",
        "Полийте салат соусом із майонезу, а зверху викладіть четвертинки яєць."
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
        "Obierz banany, połam je na kawałki i włóż do blendera. Najlepsze są dojrzałe banany z brązowymi plamkami na skórce.",
        "Wlej dobrze schłodzone mleko i wsyp cukier.",
        "Miksuj wszystko na najwyższych obrotach przez 40 sekund, aż napój będzie zupełnie gładki, a na wierzchu pojawi się lekka piana.",
        "Od razu rozlej koktajl do szklanek i podawaj, bo piana szybko opada."
      ),
      listOf(
        "Почистіть банани, поламайте їх на шматки і покладіть у блендер. Найсмачніше виходить зі стиглих бананів із коричневими крапками на шкірці.",
        "Влийте добре охолоджене молоко і всипте цукор.",
        "Збивайте все на найвищій швидкості 40 секунд, поки напій не стане однорідним, а зверху не з'явиться легка піна.",
        "Відразу розлийте коктейль по склянках і подавайте, тому що піна швидко осідає."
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
        "Obierz i umyj ziemniaki. Większe przekrój na pół, żeby wszystkie kawałki były podobnej wielkości.",
        "Pokrój rybę na równe porcje szerokości około 5 cm. Osusz ją ręcznikiem papierowym i posyp solą z obu stron.",
        "Włóż ziemniaki do garnka, zalej zimną wodą tak, żeby całkiem je przykryła, i lekko posól wodę. Zagotuj na dużym ogniu, zmniejsz ogień do średniego i gotuj 20 minut, aż ziemniaki zmiękną i łatwo wejdzie w nie widelec. Zdejmij garnek z ognia i odcedź ziemniaki na sitku.",
        "Wsyp mąkę na płaski talerz. Do osobnej miski wbij jajko i roztrzep je widelcem. Obtocz każdy kawałek ryby najpierw w mące, a potem zanurz w roztrzepanym jajku.",
        "Rozgrzej olej na patelni na średnim ogniu. Połóż rybę i smaż po 3–4 minuty z każdej strony bez ruszania w trakcie, aż panierka będzie złota. Mięso ryby w środku powinno się rozjaśnić i łatwo dzielić widelcem.",
        "Wyłóż gorące ziemniaki na talerze, polej je odrobiną ciepłego oleju z patelni i podawaj razem ze smażoną rybą."
      ),
      listOf(
        "Почистіть і помийте картоплю. Більші картоплини розріжте навпіл, щоб усі шматки були приблизно однакового розміру.",
        "Наріжте рибу однаковими порційними шматками завширшки приблизно 5 см. Промокніть її паперовим рушником і посипте сіллю з обох боків.",
        "Покладіть картоплю в каструлю, залийте холодною водою, щоб вона повністю її покрила, і трохи посоліть воду. Доведіть до кипіння на сильному вогні, зменште вогонь до середнього й варіть 20 хвилин, поки картопля не стане м'якою і виделка легко входитиме в неї. Зніміть каструлю з вогню й злийте воду через сито.",
        "Насипте борошно на плоску тарілку. В окрему миску розбийте яйце й збийте його виделкою до однорідності. Обваляйте кожен шматок риби спочатку в борошні, а потім умочіть у збите яйце.",
        "Розігрійте олію на пательні на середньому вогні. Викладіть рибу й смажте по 3–4 хвилини з кожного боку, не рухаючи її під час смаження, поки скоринка не стане золотистою. Риба всередині має посвітлішати й легко розділятися виделкою.",
        "Викладіть гарячу картоплю на тарілки, трохи полийте її теплою олією з пательні й подавайте разом зі смаженою рибою."
      )
    )
  )

  val all: List<Recipe> = (poultry + meat + staples).map(::withAmounts)
}
