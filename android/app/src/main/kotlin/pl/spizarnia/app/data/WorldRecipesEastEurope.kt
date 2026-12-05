package pl.spizarnia.app.data

import pl.spizarnia.app.data.SeedCatalog.ri
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.RecipeCuisine
import pl.spizarnia.app.model.UnitCode

internal object WorldRecipesEastEurope {

  val recipes: List<Recipe> = listOf(
    // ==================== УКРАЇНСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_uk_grechanyky",
      titlePl = "Hreczanyki w sosie śmietanowo-pomidorowym",
      titleUk = "Гречаники у сметанно-томатному соусі",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 40,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_uk_grechanyky.webp",
      ingredients = listOf(
        ri("minced_meat", 450.0, UnitCode.GRAM),
        ri("buckwheat", 160.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("tomato_passata", 250.0, UnitCode.GRAM),
        ri("sour_cream", 120.0, UnitCode.GRAM),
        ri("flour", 40.0, UnitCode.GRAM),
        ri("oil", 30.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj kaszę gryczaną w osolonej wodzie do miękkości (ok. 15 minut) i lekko przestudź.",
        "Drobno posiekaj cebulę i zeszklij na łyżce oleju przez 4 minuty.",
        "Wymieszaj mięso mielone z kaszą, cebulą, jajkiem, solą i pieprzem, uformuj podłużne kotlety i obtocz w mące.",
        "Obsmaż hreczanyki na średnim ogniu po 3 minuty z każdej strony na złoty kolor.",
        "Wymieszaj passatę ze śmietaną oraz 80 ml wody, zalej kotlety i duś pod przykryciem na małym ogniu przez 15 minut."
      ),
      stepsUk = listOf(
        "Відваріть гречку в підсоленій воді до м'якості (близько 15 хвилин) і трохи остудіть.",
        "Дрібно наріжте цибулю та підсмажте на ложці олії 4 хвилини до прозорості.",
        "З'єднайте фарш із гречкою, цибулею, яйцем, сіллю й перцем, сформуйте котлетки та обваляйте в борошні.",
        "Обсмажте гречаники на середньому вогні по 3 хвилини з кожного боку до рум'яної скоринки.",
        "Змішайте томатну пасату зі сметаною та 80 мл води, залийте гречаники й тушкуйте під кришкою на малому вогні 15 хвилин."
      )
    ),
    Recipe(
      id = "rec_uk_kapusniak",
      titlePl = "Domowy kapuśniak z kiszonej kapusty",
      titleUk = "Домашній капусняк із квашеною капустою",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 50,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_uk_kapusniak.webp",
      ingredients = listOf(
        ri("pork_loin", 400.0, UnitCode.GRAM),
        ri("sauerkraut", 400.0, UnitCode.GRAM),
        ri("potatoes", 450.0, UnitCode.GRAM),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tomato_passata", 100.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("herbs", 20.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój wieprzowinę w kostkę, zalej 1,8 l wody i gotuj na małym ogniu przez 20 minut, zbierając szumowiny.",
        "Dodaj pokrojone w kostkę ziemniaki i gotuj przez 10 minut.",
        "Na patelni rozgrzej olej, podsmaż posiekaną cebulę i startą marchewkę przez 5 minut, po czym dodaj passatę.",
        "Do garnka włóż odciśniętą i pokrojoną kapustę kiszoną oraz podsmażone warzywa, gotuj razem na małym ogniu 12 minut.",
        "Dopraw solą i czarnym pieprzem, posyp świeżym koperkiem i odstaw pod przykryciem na 5 minut przed podaniem."
      ),
      stepsUk = listOf(
        "Наріжте свинину невеликими кубиками, залийте 1,8 л води та варіть на малому вогні 20 хвилин, знімаючи піну.",
        "Додайте нарізану кубиками картоплю й варіть 10 хвилин.",
        "На сковороді розігрійте олію, пасеруйте дрібну цибулю і терту моркву 5 хвилин, потім вмішайте томатну пасату.",
        "Перекладіть у каструлю посічену квашену капусту та засмажку, варіть разом на повільному вогні 12 хвилин.",
        "Приправте сіллю й чорним перцем, посипте свіжою зеленню та дайте настоятися під кришкою 5 хвилин."
      )
    ),
    Recipe(
      id = "rec_uk_banosh",
      titlePl = "Karpacki banosz na śmietanie z fetą i skwarkami",
      titleUk = "Карпатський банош на сметані з бринзою та шкварками",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_uk_banosh.webp",
      ingredients = listOf(
        ri("cornmeal", 180.0, UnitCode.GRAM),
        ri("sour_cream", 300.0, UnitCode.GRAM),
        ri("milk", 250.0, UnitCode.MILLILITER),
        ri("bacon_ham", 150.0, UnitCode.GRAM),
        ri("feta_cheese", 120.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój boczek w drobną kostkę i wytop na suchej patelni przez 6–7 minut na chrupiące skwarki.",
        "W garnku z grubym dnem wymieszaj śmietanę z mlekiem oraz szczyptą soli i podgrzej niemal do wrzenia.",
        "Wsypuj kaszę kukurydzianą cienkim strumieniem, stale mieszając drewnianą łyżką w jedną stronę.",
        "Gotuj na bardzo małym ogniu przez 10–12 minut, aż gęsta kasza zacznie odchodzić od ścianek garnka.",
        "Wyłóż gorący banosz na talerze, posyp pokruszonym serem feta i chrupiącymi skwarkami."
      ),
      stepsUk = listOf(
        "Наріжте бекон дрібними кубиками й обсмажте на сухій сковороді 6–7 хвилин до рум'яних шкварок.",
        "У каструлі з товстим дном поєднайте сметану з молоком і дрібкою солі та прогрійте майже до кипіння.",
        "Всипайте кукурудзяну крупу тонкою цівкою, безперервно помішуючи лопаткою в один бік.",
        "Томіть на мінімальному вогні 10–12 хвилин, поки ніжна каша не загусне й не почне відставати від стінок.",
        "Викладіть гарячий банош у глибокі тарілки, щедро посипте розкришеною бринзою (фетою) та шкварками."
      )
    ),
    Recipe(
      id = "rec_uk_nalysnyky_twarog",
      titlePl = "Zapiekane naleśniki ze słodkim twarogiem i masłem",
      titleUk = "Налисники з солодким сиром, запечені у вершковому маслі",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 35,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_uk_nalysnyky_twarog.webp",
      ingredients = listOf(
        ri("flour", 180.0, UnitCode.GRAM),
        ri("milk", 350.0, UnitCode.MILLILITER),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("twarog", 350.0, UnitCode.GRAM),
        ri("sugar", 45.0, UnitCode.GRAM),
        ri("butter", 40.0, UnitCode.GRAM),
        ri("sour_cream", 80.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zmiksuj 2 jajka z mlekiem, mąką i łyżeczką cukru na gładkie, rzadkie ciasto naleśnikowe.",
        "Usmaż cienkie naleśniki na rozgrzanej patelni po 45 sekund z każdej strony.",
        "Rozgnieć twaróg widelcem z pozostałym jajkiem, resztą cukru i łyżką śmietany na kremowe nadzienie.",
        "Nałóż porcję twarogu na każdy naleśnik, zwiń w ciasne ruloniki lub koperty.",
        "Podsmaż naleśniki na roztopionym maśle na małym ogniu pod przykryciem przez 6 minut i podawaj ze śmietaną."
      ),
      stepsUk = listOf(
        "Збийте 2 яйця з молоком, борошном і чайною ложкою цукру до однорідного рідкого тіста без грудочок.",
        "Випікайте тонкі млинці на добре розігрітій сковороді по 45 секунд із кожного боку.",
        "Розітріть кисломолочний сир із третім яйцем, рештою цукру та ложкою сметани до ніжної кремової маси.",
        "Викладіть сирну начинку на край кожного млинця і щільно загорніть трубочками або конвертиками.",
        "Протушкуйте налисники на вершковому маслі під кришкою на слабкому вогні 6 хвилин і подавайте зі сметаною."
      )
    ),
    Recipe(
      id = "rec_uk_chicken_kyiv_cutlets",
      titlePl = "Soczyste siekane kotlety drobiowe z masłem i koperkiem",
      titleUk = "Соковиті січені курячі котлети з маслом і кропом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 30,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_uk_chicken_kyiv_cutlets.webp",
      ingredients = listOf(
        ri("chicken_fillet", 500.0, UnitCode.GRAM),
        ri("butter", 50.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("sour_cream", 50.0, UnitCode.GRAM),
        ri("flour", 45.0, UnitCode.GRAM),
        ri("herbs", 25.0, UnitCode.GRAM),
        ri("oil", 30.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój pierś z kurczaka bardzo drobną kosteczką ostrym nożem i przełóż do miski.",
        "Dodaj drobno posiekany koperek, starte zimne masło, jajko, śmietanę, mąkę, sól oraz pieprz.",
        "Dokładnie wymieszaj masę i odstaw na 5 minut, aby składniki się połączyły.",
        "Nakładaj porcje łyżką na rozgrzany olej i smaż na średnim ogniu po 4 minuty z każdej strony na złoto.",
        "Przykryj patelnię pokrywką i dopiekaj kotlety na małym ogniu jeszcze przez 4 minuty, by pozostały soczyste."
      ),
      stepsUk = listOf(
        "Дуже дрібно посічіть куряче філе гострим ножем на маленькі кубики та перекладіть у миску.",
        "Додайте подрібнену зелень кропу, натерте холодне вершкове масло, яйце, сметану, борошно, сіль і перець.",
        "Ретельно перемішайте масу й залиште на 5 хвилин, щоб вона стала густішою.",
        "Викладайте котлетки ложкою на розігріту з олією сковороду та смажте на середньому вогні по 4 хвилини з кожного боку.",
        "Накрийте кришкою, зменшіть вогонь до мінімуму і доведіть до ніжної соковитості ще 4 хвилини."
      )
    ),
    Recipe(
      id = "rec_uk_stewed_potatoes_pork",
      titlePl = "Domowa pieczeń ziemniaczana z wieprzowiną",
      titleUk = "Домашня печеня (тушкована картопля зі свининою)",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 50,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_uk_stewed_potatoes_pork.webp",
      ingredients = listOf(
        ri("pork_loin", 500.0, UnitCode.GRAM),
        ri("potatoes", 900.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("herbs", 20.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój wieprzowinę w większą kostkę i obsmaż w garnku z grubym dnem na mocnym ogniu przez 7 minut na rumiano.",
        "Dodaj pokrojoną w piórka cebulę oraz plasterki marchewki, smaż razem jeszcze 5 minut.",
        "Wrzuć obrane i pokrojone na większe kawałki ziemniaki, posól, popieprz i zalej gorącą wodą do 2/3 wysokości.",
        "Przykryj pokrywką i duś na małym ogniu przez 30 minut, aż mięso i ziemniaki będą miękkie.",
        "Na koniec dodaj przeciśnięty czosnek oraz posiekaną zieleninę i odstaw na 3 minuty."
      ),
      stepsUk = listOf(
        "Наріжте свинину середніми шматочками й обсмажте у товстостінній каструлі на сильному вогні 7 хвилин до рум'яності.",
        "Додайте півкільця цибулі та кружальця моркви, смажте разом ще 5 хвилин.",
        "Всипте крупно нарізану картоплю, посоліть, поперчіть і влийте гарячу воду приблизно на 2/3 висоти картоплі.",
        "Накрийте кришкою та тушкуйте на повільному вогні 30 хвилин до повної м'якості м'яса й картоплі.",
        "Наприкінці додайте подрібнений часник і свіжу зелень та дайте печені відпочити 3 хвилини."
      )
    ),
    Recipe(
      id = "rec_uk_vinaigrette",
      titlePl = "Klasyczny winegret z burakami, fasolą i kiszonym ogórkiem",
      titleUk = "Класичний вінегрет із квасолею та квашеним огірком",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 25,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_uk_vinaigrette.webp",
      ingredients = listOf(
        ri("beetroot", 2.0, UnitCode.PCS),
        ri("potatoes", 350.0, UnitCode.GRAM),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("pickles", 200.0, UnitCode.GRAM),
        ri("canned_beans", 240.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("oil", 35.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Obierz buraki, ziemniaki i marchew, pokrój w równą kostkę 1 cm (surową kostkę ugotujesz na parze lub w małej ilości wody w 15 minut) i ostudź.",
        "Pokrój buraki w misce i najpierw wymieszaj z połową oleju — dzięki temu nie zabarwią od razu reszty warzyw.",
        "Pokrój ogórki kiszone oraz cebulę w drobną kostkę, opłucz i odsącz fasolę z puszki.",
        "Połącz wszystkie składniki, wlej resztę aromatycznego oleju, dopraw solą oraz pieprzem i delikatnie wymieszaj."
      ),
      stepsUk = listOf(
        "Очистіть буряк, картоплю й моркву, наріжте акуратними кубиками 1 см і відваріть на парі або в невеликій кількості води за 15 хвилин, потім охолодіть.",
        "Спочатку змішайте кубики буряка з половиною олії в окремій мисці, щоб інші овочі зберегли свій колір.",
        "Дрібно наріжте квашені огірки й цибулю, промийте та відцідіть консервовану квасолю.",
        "Об'єднайте всі овочі в салатнику, заправте рештою олії, посоліть за смаком і лагідно перемішайте."
      )
    ),

    // ==================== ПОЛЬСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_pl_zurek",
      titlePl = "Tradycyjny żurek z białą kiełbasą i jajkiem",
      titleUk = "Традиційний польський журек із ковбасою та яйцем",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_pl_zurek.webp",
      ingredients = listOf(
        ri("zurek_starter", 500.0, UnitCode.MILLILITER),
        ri("sausage", 350.0, UnitCode.GRAM),
        ri("bacon_ham", 120.0, UnitCode.GRAM),
        ri("potatoes", 400.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("eggs", 4.0, UnitCode.PCS),
        ri("sour_cream", 80.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj jajka na twardo (9 minut od wrzenia), ostudź w zimnej wodzie, obierz i przekrój na połówki.",
        "W garnku podsmaż pokrojony w kostkę boczek z posiekaną cebulą przez 5 minut, dodaj plasterki kiełbasy i pokrojone ziemniaki.",
        "Wlej 1,2 l gorącej wody i gotuj na średnim ogniu przez 15 minut, aż ziemniaki zmiękną.",
        "Wymieszaj butelkę zakwasu na żurek i wlej do garnka wraz z rozgniecionym czosnkiem, gotuj na małym ogniu 4 minuty.",
        "Zabiel zupę zahartowaną śmietaną, dopraw pieprzem i podawaj gorący żurek z połówkami jajka."
      ),
      stepsUk = listOf(
        "Зваріть яйця круто (9 хвилин після закипання), охолодіть у холодній воді, очистіть і розріжте навпіл.",
        "У каструлі обсмажте кубики бекону з дрібною цибулею 5 хвилин, додайте кружальця ковбаси й кубики картоплі.",
        "Влийте 1,2 л гарячої води та варіть на середньому вогні 15 хвилин до м'якості картоплі.",
        "Збовтайте пляшку закваски на журек, влийте в каструлю разом із подрібненим часником і проваріть на малому вогні 4 хвилини.",
        "Заправте суп сметаною, приправте чорним перцем і подавайте гарячим із половинками вареного яйця."
      )
    ),
    Recipe(
      id = "rec_pl_ogorkowa",
      titlePl = "Domowa zupa ogórkowa ze śmietaną",
      titleUk = "Польський огірковий суп (Zupa ogórkowa) зі сметаною",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_pl_ogorkowa.webp",
      ingredients = listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("pickles", 350.0, UnitCode.GRAM),
        ri("potatoes", 500.0, UnitCode.GRAM),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("sour_cream", 100.0, UnitCode.GRAM),
        ri("herbs", 20.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój kurczaka, ziemniaki i marchewkę w drobną kostkę, zalej 1,5 l wody i gotuj 18 minut do miękkości ziemniaków.",
        "Zetrzyj ogórki kiszone na tarce o grubych oczkach i podduś na patelni na maśle przez 5 minut.",
        "Przełóż podsmażone ogórki wraz z sokiem do garnka (dodajemy je dopiero po ugotowaniu ziemniaków, by nie stwardniały) i gotuj 6 minut.",
        "Zahartuj śmietanę kilkoma łyżkami gorącego wywaru, wlej do zupy i posyp świeżym koperkiem."
      ),
      stepsUk = listOf(
        "Наріжте куряче філе, картоплю й моркву невеликими кубиками, залийте 1,5 л води та варіть 18 хвилин до готовності картоплі.",
        "Натріть квашені огірки на крупній тертці й притушкуйте на вершковому маслі на сковороді 5 хвилин.",
        "Додайте огірки разом із розсолом у каструлю лише після розм'якшення картоплі й проваріть ще 6 хвилин.",
        "Розведіть сметану кількома ложками гарячого бульйону, влийте в суп і щедро посипте кропом."
      )
    ),
    Recipe(
      id = "rec_pl_schabowy",
      titlePl = "Klasyczny kotlet schabowy z ziemniakami z koperkiem",
      titleUk = "Класичний польський схабовий із молодою картоплею та кропом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 30,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_pl_schabowy.webp",
      ingredients = listOf(
        ri("pork_loin", 500.0, UnitCode.GRAM),
        ri("potatoes", 800.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("flour", 40.0, UnitCode.GRAM),
        ri("breadcrumbs", 90.0, UnitCode.GRAM),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("oil", 40.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Obierz ziemniaki i ugotuj w osolonej wodzie do miękkości (ok. 20 minut).",
        "Pokrój schab na 3 plastry i cienko rozbij tłuczkiem przez folię, oprósz solą oraz czarnym pieprzem.",
        "Obtocz każdy kotlet kolejno w mące, roztrzepanym jajku i bułce tartej.",
        "Smaż na dobrze rozgrzanym oleju na średnim ogniu po 3–4 minuty z każdej strony na chrupiący złoty kolor.",
        "Odcedź ziemniaki, okrasz masłem oraz posiekanym koperkiem i podawaj z gorącym schabowym."
      ),
      stepsUk = listOf(
        "Очистіть картоплю та поставте варитися у підсоленій воді до м'якості (близько 20 хвилин).",
        "Наріжте свинячий биток на 3 скибки, тонко відбийте через плівку та приправте сіллю й перцем.",
        "Послідовно запаніруйте кожну відбивну в борошні, збитому яйці та панірувальних сухарях.",
        "Смажте на добре розігрітій олії на середньому вогні по 3–4 хвилини з кожного боку до хрусткої золотистої скоринки.",
        "Злийте воду з картоплі, додайте вершкове масло й посічений кріп та подавайте гарячою зі схабовим."
      )
    ),
    Recipe(
      id = "rec_pl_kopytka",
      titlePl = "Domowe kopytka z masłem i chrupiącą bułką tartą",
      titleUk = "Польські копитка з вершковим маслом і хрусткими сухарями",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_pl_kopytka.webp",
      ingredients = listOf(
        ri("gnocchi", 500.0, UnitCode.GRAM),
        ri("butter", 50.0, UnitCode.GRAM),
        ri("breadcrumbs", 45.0, UnitCode.GRAM),
        ri("sour_cream", 80.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zagotuj garnek osolonej wody i wrzuć kopytka partiami, delikatnie mieszając od dna.",
        "Gotuj przez 2–3 minuty od momentu wypłynięcia na powierzchnię, po czym wyjmij łyżką cedzakową.",
        "Na patelni rozpuść masło, wsyp bułkę tartą i podsmażaj przez 2 minuty na średnim ogniu do złotego koloru i orzechowego aromatu.",
        "Polej gorące kopytka zrumienioną bułką z masłem i podawaj z kleksem śmietany."
      ),
      stepsUk = listOf(
        "Закип'ятіть підсолену воду, опустіть копитка (або ньокі) та акуратно перемішайте знизу.",
        "Варіть 2–3 хвилини після спливання на поверхню та дістаньте шумівкою.",
        "На сковороді розтопіть вершкове масло, всипте панірувальні сухарі й обсмажуйте 2 хвилини на середньому вогні до горіхового аромату.",
        "Полийте гарячі копитка золотистими сухарями на маслі й подавайте зі сметаною."
      )
    ),
    Recipe(
      id = "rec_pl_leczo",
      titlePl = "Domowe leczo z papryką, cukinią i kiełbasą",
      titleUk = "Домашнє польське лечо з перцем, цукіні та ковбасою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_pl_leczo.webp",
      ingredients = listOf(
        ri("sausage", 300.0, UnitCode.GRAM),
        ri("bell_pepper", 2.0, UnitCode.PCS),
        ri("zucchini", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tomato_passata", 400.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 20.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój kiełbasę w półplasterki i wytop na rozgrzanym oleju w głębokiej patelni przez 5 minut.",
        "Dodaj pokrojoną w piórka cebulę oraz posiekany czosnek, smaż przez 3 minuty.",
        "Wrzuć pokrojoną w paski paprykę i półplasterki cukinii, smaż razem na średnim ogniu przez 6 minut.",
        "Wlej passatę pomidorową, dopraw solą i pieprzem, przykryj i duś na małym ogniu przez 12 minut, aby warzywa pozostały jędrne."
      ),
      stepsUk = listOf(
        "Наріжте ковбасу півкружальцями та підсмажте з олією у глибокій пательні 5 хвилин.",
        "Додайте нарізану пір'ям цибулю й подрібнений часник, готуйте ще 3 хвилини.",
        "Всипте смужки солодкого перцю та скибочки кабачка або цукіні, обсмажуйте на середньому вогні 6 хвилин.",
        "Влийте томатну пасату, посоліть і поперчіть та тушкуйте під кришкою на слабкому вогні 12 хвилин."
      )
    ),
    Recipe(
      id = "rec_pl_fasolka",
      titlePl = "Szybka fasolka po bretońsku z boczkiem i kiełbasą",
      titleUk = "Квасоля по-бретонськи з беконом і ковбасою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_pl_fasolka.webp",
      ingredients = listOf(
        ri("canned_beans", 400.0, UnitCode.GRAM),
        ri("sausage", 200.0, UnitCode.GRAM),
        ri("bacon_ham", 120.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tomato_passata", 350.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE)
      ),
      stepsPl = listOf(
        "Pokrój boczek i kiełbasę w kostkę, podsmaż w rondlu na średnim ogniu przez 6 minut, aż wytopi się tłuszcz.",
        "Dodaj drobno posiekaną cebulę oraz czosnek i smaż kolejne 3 minuty do zeszklenia.",
        "Wrzuć odsączoną fasolę z puszki i wlej passatę pomidorową.",
        "Dopraw solą i czarnym pieprzem, duś na małym ogniu bez przykrycia przez 12 minut, aż sos zgęstnieje."
      ),
      stepsUk = listOf(
        "Наріжте бекон і ковбасу кубиками та обсмажте у сотейнику на середньому вогні 6 хвилин до рум'яності.",
        "Додайте подрібнену цибулю й часник і смажте ще 3 хвилини до м'якості.",
        "Всипте промиту консервовану квасолю та влийте томатну пасату.",
        "Приправте сіллю й чорним перцем і тушкуйте на повільному вогні 12 хвилин, поки соус апетитно загусне."
      )
    ),
    Recipe(
      id = "rec_pl_racuchy",
      titlePl = "Puszyste racuchy z jabłkami na kefirze",
      titleUk = "Пухкі польські рацухи (оладки з яблуками на кефірі)",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 20,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_pl_racuchy.webp",
      ingredients = listOf(
        ri("kefir", 300.0, UnitCode.GRAM),
        ri("flour", 220.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("apples", 2.0, UnitCode.PCS),
        ri("sugar", 30.0, UnitCode.GRAM),
        ri("oil", 30.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Wymieszaj trzepaczką kefir o temperaturze pokojowej z jajkami oraz cukrem, po czym wsyp mąkę i wymieszaj na gęste ciasto.",
        "Obierz jabłka, usuń gniazda nasienne, pokrój w cienkie półplasterki i wmieszaj do ciasta.",
        "Rozgrzej olej na patelni i nakładaj porcje ciasta łyżką.",
        "Smaż na średnim ogniu po 3 minuty z każdej strony na puszyste, złociste racuchy."
      ),
      stepsUk = listOf(
        "Змішайте вінчиком кефір кімнатної температури з яйцями й цукром, потім всипте борошно та замісіть густе тісто.",
        "Очистіть яблука, наріжте тонкими скибочками й обережно вмішайте в тісто.",
        "Розігрійте олію на пательні та викладайте тісто столовою ложкою.",
        "Смажте на середньому вогні по 3 хвилини з кожного боку до пухкої золотистої скоринки."
      )
    ),
    Recipe(
      id = "rec_pl_zapiekanka",
      titlePl = "Chrupiąca polska zapiekanka z pieczarkami i serem",
      titleUk = "Хрустка польська запіканка з печерицями та сиром",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 18,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_pl_zapiekanka.webp",
      ingredients = listOf(
        ri("rolls", 2.0, UnitCode.PCS),
        ri("mushrooms", 250.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("hard_cheese", 120.0, UnitCode.GRAM),
        ri("butter", 15.0, UnitCode.GRAM),
        ri("ketchup", 40.0, UnitCode.GRAM),
        ri("herbs", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Rozgrzej piekarnik do 200°C. Drobno posiekaj pieczarki oraz cebulę i smaż na maśle przez 7 minut, aż odparuje cała woda; dopraw solą i pieprzem.",
        "Przekrój podłużne bułki wzdłuż na pół, nałóż gorący farsz pieczarkowy i obficie posyp startym serem żółtym.",
        "Zapiekaj przez 7–8 minut, aż pieczywo stanie się chrupiące, a ser całkowicie się roztopi.",
        "Polej zygzakiem ketchupu i posyp posiekanym szczypiorkiem."
      ),
      stepsUk = listOf(
        "Розігрійте духовку до 200°C. Дрібно наріжте печериці та цибулю й обсмажте на вершковому маслі 7 хвилин до випаровування вологи; посоліть і поперчіть.",
        "Розріжте булочки (або багет) уздовж навпіл, викладіть грибну начинку та щедро засипте тертим твердим сиром.",
        "Запікайте 7–8 хвилин, поки хліб не стане хрустким, а сир не розплавиться.",
        "Прикрасьте сіточкою з кетчупу та дрібно нарізаною зеленою цибулею."
      )
    ),

    // ==================== ГРУЗИНСЬКА ТА СХІДНА КУХНЯ ====================
    Recipe(
      id = "rec_ge_chkmeruli",
      titlePl = "Kurczak Czkmeruli w kremowym sosie czosnkowym",
      titleUk = "Чкмерулі (курка у вершково-часниковому соусі)",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 30,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_ge_chkmeruli.webp",
      ingredients = listOf(
        ri("chicken_fillet", 500.0, UnitCode.GRAM),
        ri("cream_30", 250.0, UnitCode.MILLILITER),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("herbs", 25.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój kurczaka na większe kawałki, oprósz solą i pieprzem.",
        "Rozgrzej masło na patelni i obsmaż mięso na średnio-wysokim ogniu po 5 minut z każdej strony do mocnego zrumienienia.",
        "Zmniejsz ogień, dodaj drobno posiekany czosnek i smaż 45 sekund, aż uwolni aromat (uważaj, by go nie przypalić).",
        "Wlej śmietankę oraz 50 ml gorącej wody, wsyp połowę posiekanej kolendry lub pietruszki i duś 8–10 minut, aż sos zgęstnieje; posyp resztą zieleniny."
      ),
      stepsUk = listOf(
        "Наріжте куряче філе великими шматочками, приправте сіллю та чорним перцем.",
        "Розтопіть вершкове масло на пательні й обсмажте курку на середньо-сильному вогні по 5 хвилин із кожного боку до апетитної скоринки.",
        "Зменшіть вогонь, додайте дрібно посічений часник і прогрійте 45 секунд до яскравого аромату.",
        "Влийте вершки та 50 мл гарячої води, додайте половину зелені й тушкуйте 8–10 хвилин до загустіння соусу; перед подачею посипте свіжою зеленню."
      )
    ),
    Recipe(
      id = "rec_ge_chakhokhbili",
      titlePl = "Czachochbili — kurczak duszony w pomidorach z cebulą i ziołami",
      titleUk = "Чахохбілі (тушкована курка з томатами, цибулею та зеленню)",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 40,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_chakhokhbili.webp",
      ingredients = listOf(
        ri("chicken_fillet", 550.0, UnitCode.GRAM),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("onion", 2.0, UnitCode.PCS),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("butter", 25.0, UnitCode.GRAM),
        ri("herbs", 30.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Obsmaż kawałki kurczaka w głębokiej patelni przez 7 minut na złoty kolor i dodaj masło.",
        "Wsyp pokrojoną w piórka cebulę oraz paski papryki, duś razem z mięsem przez 8 minut na średnim ogniu.",
        "Wlej krojone pomidory z puszki, posól i duś pod przykryciem na małym ogniu przez 18 minut.",
        "Zdejmij z ognia, wmieszaj przeciśnięty czosnek i dużą garść posiekanej świeżej zieleniny; odstaw pod przykryciem na 3 minuty."
      ),
      stepsUk = listOf(
        "Обсмажте шматочки курки у глибокій пательні протягом 7 хвилин до рум'яності й додайте вершкове масло.",
        "Всипте нарізану півкільцями цибулю та смужки солодкого перцю, готуйте разом із куркою 8 хвилин на середньому вогні.",
        "Додайте томати у власному соку, посоліть і тушкуйте під кришкою на малому вогні 18 хвилин.",
        "Вимкніть вогонь, вмішайте подрібнений часник і щедру жменю свіжої зелені та дайте настоятися 3 хвилини."
      )
    ),
    Recipe(
      id = "rec_ge_lazy_khachapuri",
      titlePl = "Szybkie chaczapuri z patelni z ciągnącym się serem",
      titleUk = "Лінивий хачапурі на пательні з тягучим сиром",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_ge_lazy_khachapuri.webp",
      ingredients = listOf(
        ri("mozzarella", 125.0, UnitCode.GRAM),
        ri("hard_cheese", 100.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("milk", 150.0, UnitCode.MILLILITER),
        ri("flour", 110.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zetrzyj mozzarellę i żółty ser na tarce o grubych oczkach.",
        "W misce roztrzep jajko z mlekiem i szczyptą soli, wsyp mąkę, a następnie wmieszaj cały starty ser.",
        "Rozpuść połowę masła na patelni, rozprowadź masę równym plackiem i piecz pod przykryciem na małym ogniu przez 6 minut.",
        "Obróć placek za pomocą talerza, smaż kolejne 4 minuty na złoty kolor i posmaruj z wierzchu resztą masła."
      ),
      stepsUk = listOf(
        "Натріть моцарелу й твердий сир на крупній тертці.",
        "У мисці збийте яйце з молоком і дрібкою солі, додайте борошно, а потім вмішайте весь натертий сир.",
        "Розтопіть половину вершкового масла на пательні, розрівняйте сирне тісто коржем і готуйте під кришкою на малому вогні 6 хвилин.",
        "Переверніть хачапурі за допомогою тарілки, підрум'яньте ще 4 хвилини та змастіть гарячу скоринку рештою масла."
      )
    ),
    Recipe(
      id = "rec_ge_lobio",
      titlePl = "Gruzińskie lobio z czerwonej fasoli z orzechami włoskimi",
      titleUk = "Пряне грузинське лобіо з червоної квасолі та горіхів",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 20,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_ge_lobio.webp",
      ingredients = listOf(
        ri("canned_beans", 400.0, UnitCode.GRAM),
        ri("walnuts", 60.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tomato_passata", 120.0, UnitCode.GRAM),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("herbs", 25.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Drobno posiekaj cebulę i zeszklij na rozgrzanym oleju przez 5 minut na złocisty kolor.",
        "Dodaj passatę pomidorową oraz odsączoną czerwoną fasolę wraz z 60 ml wody i duś 7 minut.",
        "Lekko rozgnieć ok. 1/4 ziaren fasoli tłuczkiem prosto na patelni, aby sos stał się naturalnie gęsty i kremowy.",
        "Posiekaj bardzo drobno orzechy włoskie, czosnek oraz zieleninę, wmieszaj do gorącego lobio i podgrzewaj jeszcze 2 minuty."
      ),
      stepsUk = listOf(
        "Дрібно наріжте цибулю й обсмажте на олії протягом 5 хвилин до м'якого золотистого кольору.",
        "Додайте томатну пасату, промиту червону квасолю та 60 мл води й тушкуйте 7 хвилин.",
        "Злегка розімніть приблизно чверть квасолин лопаткою просто в сотейнику — соус одразу стане густим і оксамитовим.",
        "Дрібно посічіть волоські горіхи, часник і свіжу зелень, вмішайте в гаряче лобіо й прогрійте ще 2 хвилини."
      )
    ),
    Recipe(
      id = "rec_ge_kharcho",
      titlePl = "Rozgrzewająca zupa Charczo z wołowiną, ryżem i orzechami",
      titleUk = "Наваристий суп Харчо з яловичиною, рисом та горіхами",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 55,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_kharcho.webp",
      ingredients = listOf(
        ri("beef_meat", 450.0, UnitCode.GRAM),
        ri("rice", 100.0, UnitCode.GRAM),
        ri("canned_tomatoes", 300.0, UnitCode.GRAM),
        ri("onion", 2.0, UnitCode.PCS),
        ri("walnuts", 50.0, UnitCode.GRAM),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("herbs", 25.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój wołowinę w kostkę, zalej 1,8 l wody i gotuj pod przykryciem na małym ogniu przez 30 minut.",
        "Na patelni zeszklij drobno posiekaną cebulę na oleju, dodaj pomidory z puszki i duś 6 minut.",
        "Wsyp opłukany ryż do wywaru z mięsem, dodaj sos pomidorowy z cebulą i gotuj 15 minut.",
        "Drobno posiekaj lub rozetrzyj orzechy włoskie z czosnkiem, dodaj do garnka razem ze świeżą zieleniną i gotuj ostatnie 3 minuty."
      ),
      stepsUk = listOf(
        "Наріжте яловичину невеликими кубиками, залийте 1,8 л води та варіть під кришкою на малому вогні 30 хвилин.",
        "На сковороді обсмажте дрібну цибулю на олії, додайте томати у власному соку й тушкуйте 6 хвилин.",
        "Всипте промитий рис у бульйон до м'яса, перекладіть томатну засмажку та варіть 15 хвилин.",
        "Дрібно посічіть або розітріть волоські горіхи з часником, додайте в суп разом із зеленню та проваріть останні 3 хвилини."
      )
    ),
    Recipe(
      id = "rec_ge_home_shawarma",
      titlePl = "Domowa soczysta szawarma z kurczakiem i sosem czosnkowym",
      titleUk = "Домашня соковита шаурма з куркою та часниковим соусом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 20,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_ge_home_shawarma.webp",
      ingredients = listOf(
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("chicken_fillet", 300.0, UnitCode.GRAM),
        ri("cabbage", 150.0, UnitCode.GRAM),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("pickles", 80.0, UnitCode.GRAM),
        ri("yogurt", 100.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój kurczaka w cienkie paski, dopraw solą oraz pieprzem i usmaż na mocnym ogniu przez 6 minut na rumiano.",
        "Wymieszaj gęsty jogurt z przeciśniętym czosnkiem i szczyptą soli na lekki sos czosnkowy.",
        "Cienko poszatkuj kapustę, pokrój pomidora i ogórki kiszone w plasterki.",
        "Posmaruj tortille sosem, ułóż gorące mięso i warzywa, ciasno zwiń i opiecz po 1,5 minuty z każdej strony na suchej patelni."
      ),
      stepsUk = listOf(
        "Наріжте куряче філе тонкими смужками, посоліть і поперчіть та обсмажте на сильному вогні 6 хвилин до золотистості.",
        "Змішайте густий йогурт із подрібненим часником і дрібкою солі для ніжного білого соусу.",
        "Тонко нашаткуйте свіжу капусту, наріжте помідор і квашені огірки скибочками.",
        "Змастіть лаваш або тортилью соусом, викладіть курку й овочі, щільно загорніть і підсмажте по 1,5 хвилини з кожного боку на сухій сковороді."
      )
    ),
    Recipe(
      id = "rec_ge_gavazma_salad",
      titlePl = "Sałatka po tbilisku z pomidorów, ogórków i dressingu orzechowego",
      titleUk = "Салат по-тбіліськи з томатами, огірками та горіховою заправкою",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 10,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_ge_gavazma_salad.webp",
      ingredients = listOf(
        ri("tomatoes", 3.0, UnitCode.PCS),
        ri("cucumber", 2.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("walnuts", 50.0, UnitCode.GRAM),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER),
        ri("lemon", 1.0, UnitCode.PCS)
      ),
      stepsPl = listOf(
        "Pokrój dojrzałe pomidory i ogórki na większe cząstki, a cebulę w bardzo cienkie piórka.",
        "Bardzo drobno posiekaj lub zblenduj orzechy włoskie z łyżką soku z cytryny, olejem, łyżką wody i szczyptą soli na gładką pastę.",
        "Wymieszaj warzywa ze świeżą zieleniną oraz dressingiem orzechowym tuż przed podaniem."
      ),
      stepsUk = listOf(
        "Наріжте стиглі помідори та свіжі огірки крупними скибочками, а цибулю — тонкими півкільцями.",
        "Дуже дрібно посічіть або перебийте блендером волоські горіхи з ложкою лимонного соку, олією, ложкою води й сіллю у густу заправку.",
        "Поєднайте овочі зі свіжою зеленню та горіховим соусом безпосередньо перед подачею."
      )
    ),
    Recipe(
      id = "rec_ge_chirbuli",
      titlePl = "Gruzińska jajecznica Czirbuli na pomidorach z orzechami",
      titleUk = "Грузинська яєчня Чірбулі на соковитих томатах із горіхами",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_ge_chirbuli.webp",
      ingredients = listOf(
        ri("eggs", 4.0, UnitCode.PCS),
        ri("tomatoes", 3.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("walnuts", 35.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("herbs", 20.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zeszklij drobno posiekaną cebulę na maśle przez 4 minuty.",
        "Dodaj pokrojone w kostkę pomidory, posiekane orzechy włoskie oraz czosnek i duś razem 5 minut na gęsty sos.",
        "Zrób w sosie 4 zagłębienia, wbij jajka, posól i gotuj pod przykryciem na małym ogniu przez 4 minuty.",
        "Posyp obficie świeżą zieleniną i podawaj prosto z patelni."
      ),
      stepsUk = listOf(
        "Обсмажте дрібно нарізану цибулю на вершковому маслі протягом 4 хвилин до м'якості.",
        "Додайте нарізані кубиками помідори, подрібнені волоські горіхи й часник та тушкуйте 5 хвилин до густого соусу.",
        "Зробіть ложкою 4 заглиблення, вбийте яйця, підсоліть і готуйте під кришкою на слабкому вогні 4 хвилини.",
        "Щедро посипте свіжою зеленню та подавайте гарячою просто з пательні."
      )
    ),

    // ==================== ДОМАШНЯ КЛАСИКА ====================
    Recipe(
      id = "rec_hc_tuna_melt",
      titlePl = "Ciepłe grzanki Tuna Melt z tuńczykiem i roztopionym serem",
      titleUk = "Гарячі сендвічі Tuna Melt із тунцем і розплавленим сиром",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 12,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_hc_tuna_melt.webp",
      ingredients = listOf(
        ri("bread", 4.0, UnitCode.SLICE),
        ri("tuna_canned", 160.0, UnitCode.GRAM),
        ri("hard_cheese", 80.0, UnitCode.GRAM),
        ri("mayo", 30.0, UnitCode.GRAM),
        ri("pickles", 50.0, UnitCode.GRAM),
        ri("butter", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Odsącz tuńczyka z zalewy i wymieszaj widelcem z majonezem oraz drobno pokrojonym ogórkiem kiszonym.",
        "Nałóż pastę z tuńczyka na 2 kromki chleba, przykryj plastrami lub startym serem żółtym i złóż z drugimi kromkami.",
        "Posmaruj wierzch pieczywa cienko masłem i opiecz na średnim ogniu pod przykryciem po 3 minuty z każdej strony na złoty kolor."
      ),
      stepsUk = listOf(
        "Злийте рідину з консервованого тунця й розімніть його виделкою з майонезом і дрібно посіченим квашеним огірком.",
        "Викладіть начинку на 2 скибки хліба, щедро вкрийте тертим твердим сиром і накрийте другими скибками.",
        "Тонко змастіть хліб вершковим маслом зовні та підсмажте на пательні під кришкою по 3 хвилини з кожного боку до хрусткої скоринки."
      )
    ),
    Recipe(
      id = "rec_hc_cottage_bowl",
      titlePl = "Miska śniadaniowa z serkiem wiejskim, rzodkiewką i ogórkiem",
      titleUk = "Білковий сніданок із зернистим сиром, редискою та огірком",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 7,
      baseServings = 1,
      imageUrl = "asset:///recipes/rec_hc_cottage_bowl.webp",
      ingredients = listOf(
        ri("cottage_cheese", 200.0, UnitCode.GRAM),
        ri("radish", 80.0, UnitCode.GRAM),
        ri("cucumber", 1.0, UnitCode.PCS),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("bread", 2.0, UnitCode.SLICE),
        ri("black_pepper", 1.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Przełóż serek wiejski do miseczki.",
        "Pokrój rzodkiewki w cienkie plasterki, ogórka w kostkę i posiekaj szczypiorek lub koperek.",
        "Wymieszaj z serkiem, oprósz świeżo mielonym pieprzem i podawaj z chrupiącym pieczywem."
      ),
      stepsUk = listOf(
        "Викладіть зернистий сир у глибоку піалу.",
        "Наріжте редиску тонкими кружальцями, свіжий огірок кубиками та дрібно посічіть зелень.",
        "З'єднайте овочі з сиром, приправте чорним перцем і подавайте з підсушеним хлібом."
      )
    ),
    Recipe(
      id = "rec_hc_choco_banana_pancakes",
      titlePl = "Puszyste pankejki czekoladowo-bananowe",
      titleUk = "Пухкі шоколадно-бананові панкейки з какао",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 18,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_hc_choco_banana_pancakes.webp",
      ingredients = listOf(
        ri("banana", 2.0, UnitCode.PCS),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("milk", 120.0, UnitCode.MILLILITER),
        ri("flour", 130.0, UnitCode.GRAM),
        ri("cocoa", 20.0, UnitCode.GRAM),
        ri("sugar", 20.0, UnitCode.GRAM),
        ri("butter", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Rozgnieć jednego dojrzałego banana widelcem i wymieszaj z jajkami, mlekiem oraz cukrem.",
        "Wsyp mąkę oraz kakao i wymieszaj na gładkie, gęste ciasto.",
        "Smaż niewielkie pankejki na lekko natłuszczonej masłem patelni na małym ogniu po 2 minuty z każdej strony.",
        "Podawaj ułożone w stosik z plasterkami drugiego banana."
      ),
      stepsUk = listOf(
        "Розімніть один стиглий банан виделкою у пюре та збийте з яйцями, молоком і цукром.",
        "Просійте борошно з какао та замісіть гладке густе тісто.",
        "Випікайте невеликі панкейки на злегка змащеній вершковим маслом сковороді на повільному вогні по 2 хвилини з кожного боку.",
        "Подавайте теплою гіркою зі скибочками другого банана."
      )
    )
  )
}
