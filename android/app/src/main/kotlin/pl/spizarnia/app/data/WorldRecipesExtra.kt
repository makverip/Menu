package pl.spizarnia.app.data

import pl.spizarnia.app.data.SeedCatalog.ri
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.RecipeCuisine
import pl.spizarnia.app.model.UnitCode

/**
 * Recipes that even out the catalog: with them every cuisine has 14 dishes and each cuisine covers
 * breakfast, lunch, soup and salad/snack (see RecipeCatalogIntegrityTest).
 */
internal object WorldRecipesExtra {

  val recipes: List<Recipe> = listOf(
    // ==================== АЗІЙСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_as_chicken_congee",
      titlePl = "Congee — kleik ryżowy z kurczakiem i imbirem",
      titleUk = "Конджі — рисова каша з куркою та імбиром",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 40,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_as_chicken_congee.jpg",
      ingredients = listOf(
        ri("rice", 150.0, UnitCode.GRAM),
        ri("chicken_fillet", 250.0, UnitCode.GRAM),
        ri("ginger", 20.0, UnitCode.GRAM),
        ri("soy_sauce", 2.0, UnitCode.TBSP),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Przepłucz ryż, zalej 1,5 l wody, dodaj plasterki imbiru i doprowadź do wrzenia.",
        "Włóż w całości pierś z kurczaka, zmniejsz ogień i gotuj pod uchyloną pokrywką 30 minut, co kilka minut mieszając, aż ryż rozpadnie się w gęsty kleik.",
        "Wyjmij kurczaka, rozdrobnij go widelcem i wmieszaj z powrotem; dopraw solą.",
        "Nakładaj do misek, skrop sosem sojowym i posyp posiekaną dymką lub szczypiorkiem."
      ),
      stepsUk = listOf(
        "Промийте рис, залийте 1,5 л води, додайте пластинки імбиру й доведіть до кипіння.",
        "Покладіть ціле куряче філе, зменште вогонь і варіть під прочиненою кришкою 30 хвилин, час від часу помішуючи, доки рис не розвариться в густу кашу.",
        "Вийміть курку, розберіть виделкою на волокна й поверніть у каструлю; посоліть.",
        "Розкладіть по мисках, полийте соєвим соусом і посипте зеленою цибулею."
      )
    ),
    Recipe(
      id = "rec_as_gilgeori_toast",
      titlePl = "Koreański tost uliczny z omletem warzywnym",
      titleUk = "Корейський вуличний тост з овочевим омлетом",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_gilgeori_toast.jpg",
      ingredients = listOf(
        ri("bread", 4.0, UnitCode.SLICE),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("cabbage", 80.0, UnitCode.GRAM),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("herbs", 10.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("hard_cheese", 40.0, UnitCode.GRAM),
        ri("ketchup", 20.0, UnitCode.GRAM),
        ri("sugar", 5.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Drobno poszatkuj kapustę, zetrzyj marchew i posiekaj szczypiorek; wymieszaj z jajkami i szczyptą soli.",
        "Na połowie masła usmaż z masy dwa płaskie omlety wielkości kromki chleba, po 2 minuty z każdej strony.",
        "Na reszcie masła zrumień kromki chleba z obu stron.",
        "Na kromkę połóż omlet i plaster sera, oprósz cukrem, polej ketchupem i przykryj drugą kromką."
      ),
      stepsUk = listOf(
        "Дрібно нашаткуйте капусту, натріть моркву й посічіть зелену цибулю; змішайте з яйцями та дрібкою солі.",
        "На половині вершкового масла засмажте два пласкі омлети розміром зі скибку хліба, по 2 хвилини з кожного боку.",
        "На решті масла підрум'яньте скибки хліба з обох боків.",
        "Покладіть на скибку омлет і скибочку сиру, присипте цукром, полийте кетчупом і накрийте другою скибкою."
      )
    ),
    Recipe(
      id = "rec_as_scallion_pancakes",
      titlePl = "Chińskie placki z dymką",
      titleUk = "Китайські коржики із зеленою цибулею",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_as_scallion_pancakes.jpg",
      ingredients = listOf(
        ri("flour", 300.0, UnitCode.GRAM),
        ri("herbs", 40.0, UnitCode.GRAM),
        ri("oil", 60.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM),
        ri("sesame", 10.0, UnitCode.GRAM),
        ri("soy_sauce", 3.0, UnitCode.TBSP)
      ),
      stepsPl = listOf(
        "Wymieszaj mąkę ze 180 ml gorącej wody i szczyptą soli, zagnieć gładkie ciasto i odstaw pod ściereczką na 15 minut.",
        "Podziel ciasto na 4 części, każdą rozwałkuj cienko, posmaruj olejem, posyp solą i posiekaną dymką.",
        "Zwiń każdy placek w rulon, rulon zwiń w ślimaka i ponownie rozwałkuj na placek grubości ok. 5 mm.",
        "Smaż na rozgrzanym oleju po 2–3 minuty z każdej strony na złoto.",
        "Pokrój w trójkąty, posyp sezamem i podawaj z sosem sojowym do maczania."
      ),
      stepsUk = listOf(
        "Змішайте борошно зі 180 мл гарячої води та дрібкою солі, замісіть гладке тісто й залиште під рушником на 15 хвилин.",
        "Поділіть тісто на 4 частини, кожну тонко розкачайте, змастіть олією, посоліть і посипте зеленою цибулею.",
        "Скрутіть кожен корж у рулет, рулет — у равлика, і знову розкачайте в корж завтовшки близько 5 мм.",
        "Смажте на розігрітій олії по 2–3 хвилини з кожного боку до золотистого кольору.",
        "Наріжте трикутниками, посипте кунжутом і подавайте із соєвим соусом для вмочування."
      )
    ),

    // ==================== ГРУЗИНСЬКА ТА СХІДНА КУХНЯ ====================
    Recipe(
      id = "rec_ge_chvishtari",
      titlePl = "Czwisztari — gruzińskie placki kukurydziane z serem",
      titleUk = "Чвіштарі — грузинські кукурудзяні коржики з сиром",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_ge_chvishtari.jpg",
      ingredients = listOf(
        ri("cornmeal", 250.0, UnitCode.GRAM),
        ri("mozzarella", 125.0, UnitCode.GRAM),
        ri("feta_cheese", 80.0, UnitCode.GRAM),
        ri("milk", 150.0, UnitCode.MILLILITER),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zetrzyj mozzarellę, rozkrusz fetę i wymieszaj z kaszą kukurydzianą (najlepiej drobno mieloną) oraz szczyptą soli.",
        "Podgrzej mleko z masłem i wlej do suchych składników; zagnieć miękkie, lepkie ciasto.",
        "Mokrymi dłońmi formuj owalne placki grubości 1 cm.",
        "Smaż na suchej lub lekko natłuszczonej patelni na średnim ogniu po 4–5 minut z każdej strony, aż ser zacznie się topić, a placki zrumienią się."
      ),
      stepsUk = listOf(
        "Натріть моцарелу, розкришіть фету й змішайте з кукурудзяною крупою (краще дрібного помелу) та дрібкою солі.",
        "Підігрійте молоко з вершковим маслом і влийте до сухих інгредієнтів; замісіть м'яке, липке тісто.",
        "Мокрими руками сформуйте овальні коржики завтовшки 1 см.",
        "Смажте на сухій або злегка змащеній пательні на середньому вогні по 4–5 хвилин з кожного боку, доки сир не почне плавитися, а коржики не підрум'яняться."
      )
    ),
    Recipe(
      id = "rec_ge_ojakhuri",
      titlePl = "Odżachuri — wieprzowina smażona z ziemniakami po gruzińsku",
      titleUk = "Оджахурі — смажена свинина з картоплею по-грузинськи",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 40,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_ojakhuri.jpg",
      ingredients = listOf(
        ri("pork_loin", 500.0, UnitCode.GRAM),
        ri("potatoes", 700.0, UnitCode.GRAM),
        ri("onion", 2.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("oil", 40.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój wieprzowinę w kostkę 3 cm, a ziemniaki w ćwiartki lub grube słupki.",
        "Obsmaż mięso na połowie oleju na mocnym ogniu przez 6–7 minut, dopraw solą i pieprzem, przełóż na talerz.",
        "Na tej samej patelni z resztą oleju smaż ziemniaki 12–15 minut, aż będą złote i miękkie w środku.",
        "Dodaj cebulę pokrojoną w półplasterki i mięso; smaż razem 5 minut.",
        "Na koniec wmieszaj przeciśnięty czosnek i posiekaną kolendrę lub pietruszkę, podgrzewaj 1 minutę."
      ),
      stepsUk = listOf(
        "Наріжте свинину кубиками по 3 см, а картоплю — четвертинками або товстими брусочками.",
        "Обсмажте м'ясо на половині олії на сильному вогні 6–7 хвилин, посоліть, поперчіть і перекладіть на тарілку.",
        "На тій самій пательні з рештою олії смажте картоплю 12–15 хвилин до золотистої скоринки й м'якості всередині.",
        "Додайте цибулю півкільцями та м'ясо; смажте разом 5 хвилин.",
        "Наостанок вмішайте видавлений часник і посічену кінзу чи петрушку, прогрійте 1 хвилину."
      )
    ),
    Recipe(
      id = "rec_ge_chashushuli",
      titlePl = "Czaszuszuli — pikantny gulasz wołowy z pomidorami i papryką",
      titleUk = "Чашушулі — пікантне рагу з яловичини з томатами та перцем",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 70,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_chashushuli.jpg",
      ingredients = listOf(
        ri("beef_meat", 600.0, UnitCode.GRAM),
        ri("tomatoes", 4.0, UnitCode.PCS),
        ri("bell_pepper", 2.0, UnitCode.PCS),
        ri("onion", 2.0, UnitCode.PCS),
        ri("garlic", 3.0, UnitCode.CLOVE),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("herbs", 25.0, UnitCode.GRAM),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój wołowinę w kostkę 2–3 cm i obsmaż partiami na oleju na mocnym ogniu do zrumienienia.",
        "Dodaj posiekaną cebulę i smaż 5 minut, następnie wlej 200 ml gorącej wody i duś pod przykryciem 30 minut.",
        "Wrzuć paprykę pokrojoną w paski i pokrojone pomidory, dopraw solą; duś kolejne 25 minut, aż mięso zmięknie.",
        "Pod koniec dodaj przeciśnięty czosnek i drobno posiekaną papryczkę chili.",
        "Zdejmij z ognia, wmieszaj posiekaną kolendrę lub pietruszkę i odstaw na 5 minut przed podaniem."
      ),
      stepsUk = listOf(
        "Наріжте яловичину кубиками по 2–3 см і обсмажте порціями на олії на сильному вогні до рум'яності.",
        "Додайте посічену цибулю, смажте 5 хвилин, потім влийте 200 мл гарячої води й тушкуйте під кришкою 30 хвилин.",
        "Додайте перець соломкою та нарізані помідори, посоліть; тушкуйте ще 25 хвилин, доки м'ясо не стане м'яким.",
        "Наприкінці покладіть видавлений часник і дрібно посічений перець чилі.",
        "Зніміть з вогню, вмішайте посічену кінзу чи петрушку й дайте настоятися 5 хвилин перед подачею."
      )
    ),
    Recipe(
      id = "rec_ge_lula_kebab",
      titlePl = "Lula kebab z patelni w lawaszu z pomidorami i cebulą",
      titleUk = "Люля-кебаб на пательні в лаваші з томатами та цибулею",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_lula_kebab.jpg",
      ingredients = listOf(
        ri("minced_meat", 600.0, UnitCode.GRAM),
        ri("onion", 2.0, UnitCode.PCS),
        ri("herbs", 25.0, UnitCode.GRAM),
        ri("tortilla", 4.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("oil", 15.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Jedną cebulę zetrzyj, odciśnij sok i dodaj do mięsa razem z solą, pieprzem i połową posiekanej zieleniny; wyrabiaj masę 3–4 minuty, aż będzie lepka.",
        "Mokrymi dłońmi formuj podłużne kebaby długości ok. 12 cm.",
        "Smaż na lekko natłuszczonej patelni grillowej po 4–5 minut z każdej strony, aż będą upieczone w środku.",
        "Podawaj w lawaszu lub tortilli z plasterkami pomidora, drugą cebulą pokrojoną w cienkie piórka i resztą zieleniny."
      ),
      stepsUk = listOf(
        "Одну цибулину натріть, відіжміть сік і додайте до фаршу разом із сіллю, перцем і половиною посіченої зелені; вимішуйте фарш 3–4 хвилини, доки він не стане липким.",
        "Мокрими руками сформуйте видовжені кебаби завдовжки близько 12 см.",
        "Смажте на злегка змащеній пательні-гриль по 4–5 хвилин із кожного боку, доки вони не пропечуться всередині.",
        "Подавайте в лаваші чи тортильї зі скибочками помідора, другою цибулею тонкими півкільцями та рештою зелені."
      )
    ),
    Recipe(
      id = "rec_ge_chikhirtma",
      titlePl = "Czichirtma — gruzińska zupa z kurczaka zagęszczana jajkiem",
      titleUk = "Чихиртма — грузинський курячий суп з яйцем",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 45,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_chikhirtma.jpg",
      ingredients = listOf(
        ri("chicken_fillet", 400.0, UnitCode.GRAM),
        ri("onion", 2.0, UnitCode.PCS),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("flour", 20.0, UnitCode.GRAM),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("butter", 20.0, UnitCode.GRAM),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zalej kurczaka 1,5 l zimnej wody, posól i gotuj na małym ogniu 25 minut, zbierając szumowiny; wyjmij mięso i rozdrobnij.",
        "Na maśle zeszklij drobno posiekaną cebulę, oprósz mąką i smaż jeszcze minutę.",
        "Dodaj cebulę do wrzącego bulionu, wymieszaj i gotuj 5 minut; włóż z powrotem mięso.",
        "Roztrzep jajka z sokiem z cytryny, a potem cienkim strumieniem wlej do nich chochlę gorącego bulionu, cały czas mieszając.",
        "Zdejmij zupę z ognia, wlej masę jajeczną, mieszając, i nie dopuść już do wrzenia; posyp posiekaną zieleniną."
      ),
      stepsUk = listOf(
        "Залийте курку 1,5 л холодної води, посоліть і варіть на малому вогні 25 хвилин, знімаючи піну; вийміть м'ясо й розберіть на волокна.",
        "На вершковому маслі спасеруйте дрібно посічену цибулю, присипте борошном і смажте ще хвилину.",
        "Додайте цибулю до киплячого бульйону, перемішайте й варіть 5 хвилин; поверніть м'ясо.",
        "Збийте яйця з лимонним соком, потім тонкою цівкою влийте до них ополоник гарячого бульйону, постійно помішуючи.",
        "Зніміть суп з вогню, влийте яєчну суміш, помішуючи, і більше не доводьте до кипіння; посипте посіченою зеленню."
      )
    ),
    Recipe(
      id = "rec_ge_pkhali",
      titlePl = "Pchali — przystawka ze szpinaku i orzechów włoskich",
      titleUk = "Пхалі — закуска зі шпинату та волоських горіхів",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.GEORGIAN.id,
      timeMinutes = 20,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_ge_pkhali.jpg",
      ingredients = listOf(
        ri("spinach", 400.0, UnitCode.GRAM),
        ri("walnuts", 100.0, UnitCode.GRAM),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("onion", 1.0, UnitCode.PCS),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Wrzuć szpinak na 1 minutę do wrzącej wody, przelej zimną wodą i bardzo mocno odciśnij.",
        "Zmiel lub drobno posiekaj orzechy razem z czosnkiem, cebulą i zieleniną.",
        "Posiekaj szpinak, połącz z masą orzechową, dopraw solą i sokiem z połowy cytryny.",
        "Uformuj małe kulki, lekko je spłaszcz, schłódź 10 minut i podawaj z chlebem lub lawaszem."
      ),
      stepsUk = listOf(
        "Опустіть шпинат на 1 хвилину в окріп, облийте холодною водою та дуже добре відіжміть.",
        "Подрібніть горіхи разом із часником, цибулею та зеленню (блендером або ножем).",
        "Посічіть шпинат, з'єднайте з горіховою масою, посоліть і додайте сік половини лимона.",
        "Сформуйте невеликі кульки, злегка сплющте, охолодіть 10 хвилин і подавайте з хлібом або лавашем."
      )
    ),

    // ==================== ДОМАШНЯ КЛАСИКА ====================
    Recipe(
      id = "rec_hc_mac_cheese",
      titlePl = "Makaron z serem zapiekany (mac and cheese)",
      titleUk = "Макарони із сирним соусом (мак-н-чіз)",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_hc_mac_cheese.jpg",
      ingredients = listOf(
        ri("pasta", 350.0, UnitCode.GRAM),
        ri("milk", 500.0, UnitCode.MILLILITER),
        ri("butter", 40.0, UnitCode.GRAM),
        ri("flour", 35.0, UnitCode.GRAM),
        ri("hard_cheese", 200.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM),
        ri("black_pepper", 1.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj makaron (najlepiej kolanka lub świderki) al dente w osolonej wodzie i odcedź.",
        "W garnku roztop masło, wsyp mąkę i smaż 1 minutę, a potem stopniowo wlewaj mleko, mieszając trzepaczką, aż sos zgęstnieje (3–4 minuty).",
        "Zdejmij z ognia, wmieszaj 3/4 startego sera, dopraw solą i pieprzem.",
        "Połącz makaron z sosem, przełóż do naczynia, posyp resztą sera i zapiekaj 10 minut w 220°C z grillem, aż się zrumieni."
      ),
      stepsUk = listOf(
        "Відваріть макарони (ріжки або спіральки) до стану al dente в підсоленій воді й відкиньте на друшляк.",
        "У каструлі розтопіть вершкове масло, всипте борошно, смажте 1 хвилину, а тоді поступово вливайте молоко, помішуючи вінчиком, доки соус не загусне (3–4 хвилини).",
        "Зніміть з вогню, вмішайте 3/4 тертого сиру, посоліть і поперчіть.",
        "З'єднайте макарони із соусом, перекладіть у форму, посипте рештою сиру й запікайте 10 хвилин при 220°C із грилем до рум'яної скоринки."
      )
    ),
    Recipe(
      id = "rec_hc_oven_chicken_veg",
      titlePl = "Kurczak pieczony z warzywami na jednej blasze",
      titleUk = "Курка, запечена з овочами на одному деку",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 50,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_hc_oven_chicken_veg.jpg",
      ingredients = listOf(
        ri("chicken_fillet", 600.0, UnitCode.GRAM),
        ri("potatoes", 800.0, UnitCode.GRAM),
        ri("carrot", 2.0, UnitCode.PCS),
        ri("zucchini", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("oil", 45.0, UnitCode.MILLILITER),
        ri("salt", 7.0, UnitCode.GRAM),
        ri("black_pepper", 2.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Rozgrzej piekarnik do 210°C. Pokrój ziemniaki w ćwiartki, marchew w grube plastry, a cebulę w ósemki.",
        "Wymieszaj warzywa z 2/3 oleju, solą i pieprzem, rozłóż na blasze i piecz 20 minut.",
        "Pokrój kurczaka na duże kawałki, natrzyj resztą oleju, przeciśniętym czosnkiem, solą i pieprzem; dołóż na blachę razem z cukinią pokrojoną w półplastry.",
        "Piecz jeszcze 20–25 minut, aż kurczak będzie upieczony, a ziemniaki rumiane; w połowie przemieszaj."
      ),
      stepsUk = listOf(
        "Розігрійте духовку до 210°C. Наріжте картоплю четвертинками, моркву — товстими кружальцями, цибулю — на 8 частин.",
        "Змішайте овочі з 2/3 олії, сіллю й перцем, викладіть на деко й запікайте 20 хвилин.",
        "Наріжте курку великими шматками, натріть рештою олії, видавленим часником, сіллю й перцем; викладіть на деко разом із цукіні півкружальцями.",
        "Запікайте ще 20–25 хвилин, доки курка не пропечеться, а картопля не підрум'яниться; посередині перемішайте."
      )
    ),
    Recipe(
      id = "rec_hc_fish_mash",
      titlePl = "Ryba w panierce z puree ziemniaczanym",
      titleUk = "Риба в паніровці з картопляним пюре",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 35,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_hc_fish_mash.jpg",
      ingredients = listOf(
        ri("salmon_fish", 450.0, UnitCode.GRAM),
        ri("eggs", 1.0, UnitCode.PCS),
        ri("flour", 40.0, UnitCode.GRAM),
        ri("breadcrumbs", 80.0, UnitCode.GRAM),
        ri("potatoes", 800.0, UnitCode.GRAM),
        ri("milk", 120.0, UnitCode.MILLILITER),
        ri("butter", 30.0, UnitCode.GRAM),
        ri("oil", 50.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Obierz ziemniaki i ugotuj w osolonej wodzie do miękkości (ok. 20 minut).",
        "Filet rybny (np. dorsz lub mintaj) pokrój na porcje, osusz i posól.",
        "Obtocz kawałki ryby kolejno w mące, roztrzepanym jajku i bułce tartej.",
        "Smaż na rozgrzanym oleju po 3–4 minuty z każdej strony na złoto.",
        "Odcedź ziemniaki, utłucz z masłem i ciepłym mlekiem na gładkie puree; podawaj z rybą."
      ),
      stepsUk = listOf(
        "Почистіть картоплю й відваріть у підсоленій воді до м'якості (близько 20 хвилин).",
        "Рибне філе (наприклад, тріску чи минтай) наріжте порціями, обсушіть і посоліть.",
        "Обваляйте шматочки риби послідовно в борошні, збитому яйці та сухарях.",
        "Смажте на розігрітій олії по 3–4 хвилини з кожного боку до золотистого кольору.",
        "Злийте воду з картоплі, розімніть із вершковим маслом і теплим молоком у ніжне пюре; подавайте з рибою."
      )
    ),
    Recipe(
      id = "rec_hc_chicken_noodle_soup",
      titlePl = "Domowa zupa z kurczakiem i makaronem",
      titleUk = "Домашній курячий суп із локшиною",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.HOME_CLASSIC.id,
      timeMinutes = 45,
      baseServings = 5,
      imageUrl = "asset:///recipes/rec_hc_chicken_noodle_soup.jpg",
      ingredients = listOf(
        ri("chicken_fillet", 400.0, UnitCode.GRAM),
        ri("carrot", 2.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("potatoes", 300.0, UnitCode.GRAM),
        ri("pasta", 120.0, UnitCode.GRAM),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("salt", 8.0, UnitCode.GRAM),
        ri("black_pepper", 1.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Zalej kurczaka 2 l zimnej wody, zagotuj, zbierz szumowiny i gotuj na małym ogniu 20 minut z całą cebulą.",
        "Wyjmij kurczaka i cebulę; do bulionu wrzuć marchew w plasterkach i ziemniaki w kostkę, gotuj 10 minut.",
        "Dodaj drobny makaron (nitki lub kokardki) i gotuj 6–7 minut; mięso pokrój i włóż z powrotem.",
        "Dopraw solą i pieprzem, podawaj posypaną świeżym koperkiem lub natką."
      ),
      stepsUk = listOf(
        "Залийте курку 2 л холодної води, доведіть до кипіння, зніміть піну й варіть на малому вогні 20 хвилин із цілою цибулиною.",
        "Вийміть курку й цибулю; до бульйону покладіть моркву кружальцями та картоплю кубиками, варіть 10 хвилин.",
        "Додайте дрібну локшину (вермішель чи метелики) й варіть 6–7 хвилин; м'ясо наріжте й поверніть у суп.",
        "Посоліть, поперчіть і подавайте зі свіжим кропом або петрушкою."
      )
    ),

    // ==================== ІТАЛІЙСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_it_pappa_pomodoro",
      titlePl = "Pappa al pomodoro — toskańska zupa pomidorowa z chlebem",
      titleUk = "Паппа аль помодоро — тосканський томатний суп із хлібом",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_it_pappa_pomodoro.jpg",
      ingredients = listOf(
        ri("canned_tomatoes", 800.0, UnitCode.GRAM),
        ri("bread", 4.0, UnitCode.SLICE),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("onion", 1.0, UnitCode.PCS),
        ri("oil", 45.0, UnitCode.MILLILITER),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("parmesan", 30.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Na oliwie zeszklij posiekaną cebulę i czosnek (4–5 minut).",
        "Dodaj pomidory z puszki i 500 ml wody, dopraw solą i gotuj 15 minut.",
        "Wrzuć czerstwy chleb porwany na kawałki i gotuj 5–7 minut, mieszając, aż zupa zgęstnieje.",
        "Wmieszaj porwaną bazylię; podawaj skropioną oliwą i posypaną parmezanem."
      ),
      stepsUk = listOf(
        "На оливковій олії спасеруйте посічені цибулю й часник (4–5 хвилин).",
        "Додайте консервовані томати та 500 мл води, посоліть і варіть 15 хвилин.",
        "Покладіть черствий хліб, порваний на шматочки, і варіть 5–7 хвилин, помішуючи, доки суп не загусне.",
        "Вмішайте порваний базилік; подавайте, збризнувши олією та посипавши пармезаном."
      )
    ),
    Recipe(
      id = "rec_it_panzanella",
      titlePl = "Panzanella — toskańska sałatka z chlebem i pomidorami",
      titleUk = "Панцанела — тосканський салат із хлібом і томатами",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 20,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_it_panzanella.jpg",
      ingredients = listOf(
        ri("bread", 4.0, UnitCode.SLICE),
        ri("tomatoes", 4.0, UnitCode.PCS),
        ri("cucumber", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("olives", 50.0, UnitCode.GRAM),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("oil", 45.0, UnitCode.MILLILITER),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój chleb w kostkę i podpiecz na suchej patelni lub w piekarniku 5–7 minut, aż będzie chrupiący.",
        "Pokrój pomidory w kostkę, ogórek w półplasterki, a czerwoną cebulę w cienkie piórka; posól.",
        "Wymieszaj warzywa z oliwą, oliwkami i porwaną bazylią, odstaw na 5 minut, by puściły sok.",
        "Tuż przed podaniem dodaj grzanki i wymieszaj, by nasiąkły sokiem z pomidorów."
      ),
      stepsUk = listOf(
        "Наріжте хліб кубиками й підсушіть на сухій пательні або в духовці 5–7 хвилин до хрусткості.",
        "Наріжте помідори кубиками, огірок — півкружальцями, червону цибулю — тонкими півкільцями; посоліть.",
        "Змішайте овочі з оливковою олією, оливками та порваним базиліком, залиште на 5 хвилин, щоб пустили сік.",
        "Безпосередньо перед подачею додайте грінки й перемішайте, щоб вони просочилися томатним соком."
      )
    ),

    // ==================== СЕРЕДЗЕМНОМОРСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_md_souvlaki_tzatziki",
      titlePl = "Souvlaki z kurczaka z tzatziki w picie",
      titleUk = "Сувлакі з курки з дзадзикі в піті",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_md_souvlaki_tzatziki.jpg",
      ingredients = listOf(
        ri("chicken_fillet", 600.0, UnitCode.GRAM),
        ri("yogurt", 250.0, UnitCode.GRAM),
        ri("cucumber", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("tortilla", 4.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("oil", 30.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój kurczaka w kostkę 3 cm i zamarynuj w oliwie z sokiem z połowy cytryny, jednym przeciśniętym ząbkiem czosnku i solą na 15 minut.",
        "Na tzatziki zetrzyj ogórek, odciśnij sok i wymieszaj z jogurtem, drugim ząbkiem czosnku i szczyptą soli.",
        "Nadziej mięso na szpikulce i smaż na patelni grillowej 8–10 minut, obracając, aż się zrumieni.",
        "Podgrzej pity lub tortille na suchej patelni.",
        "Podawaj kurczaka w picie z plasterkami pomidora i tzatziki."
      ),
      stepsUk = listOf(
        "Наріжте курку кубиками по 3 см і замаринуйте в олії з соком половини лимона, одним видавленим зубчиком часнику та сіллю на 15 хвилин.",
        "Для дзадзикі натріть огірок, відіжміть сік і змішайте з йогуртом, другим зубчиком часнику та дрібкою солі.",
        "Нанижіть м'ясо на шпажки й смажте на пательні-гриль 8–10 хвилин, перевертаючи, до рум'яності.",
        "Прогрійте піти або тортильї на сухій пательні.",
        "Подавайте курку в піті зі скибочками помідора та дзадзикі."
      )
    ),
    Recipe(
      id = "rec_md_gemista",
      titlePl = "Gemista — greckie papryki faszerowane ryżem i pomidorami",
      titleUk = "Геміста — грецький фарширований перець із рисом і томатами",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 65,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_md_gemista.jpg",
      ingredients = listOf(
        ri("bell_pepper", 4.0, UnitCode.PCS),
        ri("rice", 150.0, UnitCode.GRAM),
        ri("tomatoes", 4.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("oil", 50.0, UnitCode.MILLILITER),
        ri("feta_cheese", 100.0, UnitCode.GRAM),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Rozgrzej piekarnik do 190°C. Odetnij paprykom wierzchy i usuń gniazda nasienne.",
        "Zetrzyj 3 pomidory, a czwarty pokrój w plastry. Na połowie oliwy zeszklij posiekaną cebulę i czosnek.",
        "Dodaj suchy ryż, starte pomidory, posiekane zioła i sól; duś 5 minut, aż ryż wchłonie część soku.",
        "Napełnij papryki farszem do 3/4 wysokości, przykryj plastrem pomidora i wierzchem papryki, ustaw w naczyniu, podlej 150 ml wody i skrop resztą oliwy.",
        "Piecz 40–45 minut, aż ryż będzie miękki; podawaj z pokruszoną fetą."
      ),
      stepsUk = listOf(
        "Розігрійте духовку до 190°C. Зріжте з перців верхівки й видаліть насіння.",
        "Натріть 3 помідори, а четвертий наріжте кружальцями. На половині олії спасеруйте посічені цибулю й часник.",
        "Додайте сухий рис, натерті помідори, посічену зелень і сіль; тушкуйте 5 хвилин, доки рис не вбере частину соку.",
        "Наповніть перці начинкою на 3/4, накрийте кружальцем помідора та верхівкою, поставте у форму, підлийте 150 мл води й збризніть рештою олії.",
        "Запікайте 40–45 хвилин до м'якості рису; подавайте з розкришеною фетою."
      )
    ),
    Recipe(
      id = "rec_md_chicken_paella",
      titlePl = "Hiszpański ryż z kurczakiem i papryką w stylu paelli",
      titleUk = "Іспанський рис із куркою та перцем у стилі паельї",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 45,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_md_chicken_paella.jpg",
      ingredients = listOf(
        ri("rice", 300.0, UnitCode.GRAM),
        ri("chicken_fillet", 500.0, UnitCode.GRAM),
        ri("bell_pepper", 2.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 3.0, UnitCode.CLOVE),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("oil", 45.0, UnitCode.MILLILITER),
        ri("salt", 7.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój kurczaka w kostkę, posól i obsmaż na oliwie na dużej patelni 5–6 minut; przełóż na talerz.",
        "Na tej samej patelni podsmaż posiekaną cebulę, czosnek i paprykę w paskach (5 minut), potem dodaj starte pomidory i smaż 3 minuty.",
        "Wsyp ryż, wymieszaj, by pokrył się tłuszczem, wlej 750 ml gorącej wody i dopraw solą.",
        "Ułóż kurczaka na wierzchu i gotuj na małym ogniu bez mieszania 18–20 minut, aż ryż wchłonie płyn.",
        "Przykryj ściereczką na 5 minut; podawaj z ćwiartkami cytryny."
      ),
      stepsUk = listOf(
        "Наріжте курку кубиками, посоліть і обсмажте на олії у великій пательні 5–6 хвилин; перекладіть на тарілку.",
        "На тій самій пательні підсмажте посічені цибулю, часник і перець соломкою (5 хвилин), потім додайте натерті помідори й смажте 3 хвилини.",
        "Всипте рис, перемішайте, щоб він укрився олією, влийте 750 мл гарячої води й посоліть.",
        "Викладіть курку зверху й готуйте на малому вогні без помішування 18–20 хвилин, доки рис не вбере рідину.",
        "Накрийте рушником на 5 хвилин; подавайте з часточками лимона."
      )
    ),
    Recipe(
      id = "rec_md_gazpacho",
      titlePl = "Gazpacho — hiszpański chłodnik pomidorowy",
      titleUk = "Гаспачо — іспанський холодний томатний суп",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 15,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_md_gazpacho.jpg",
      ingredients = listOf(
        ri("tomatoes", 6.0, UnitCode.PCS),
        ri("cucumber", 1.0, UnitCode.PCS),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("onion", 1.0, UnitCode.PCS),
        ri("bread", 1.0, UnitCode.SLICE),
        ri("oil", 50.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój pomidory, ogórek, paprykę i cebulę na kawałki; kromkę chleba namocz w odrobinie wody.",
        "Zmiksuj warzywa z chlebem, czosnkiem, oliwą i solą na gładki krem; w razie potrzeby rozrzedź zimną wodą.",
        "Schłódź w lodówce (najlepiej 30 minut) albo podawaj od razu z kostkami lodu.",
        "Podawaj z drobno pokrojonym ogórkiem i papryką oraz kroplą oliwy."
      ),
      stepsUk = listOf(
        "Наріжте помідори, огірок, перець і цибулю шматочками; скибку хліба замочіть у невеликій кількості води.",
        "Збийте овочі блендером із хлібом, часником, олією та сіллю до гладкого крему; за потреби розведіть холодною водою.",
        "Охолодіть у холодильнику (краще 30 хвилин) або подавайте одразу з кубиками льоду.",
        "Подавайте з дрібно нарізаними огірком і перцем та краплею оливкової олії."
      )
    ),

    // ==================== МЕКСИКАНСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_mx_chilaquiles",
      titlePl = "Chilaquiles — tortille w sosie pomidorowym z jajkiem sadzonym",
      titleUk = "Чилакілес — тортильї в томатному соусі з яйцем",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 25,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_mx_chilaquiles.jpg",
      ingredients = listOf(
        ri("tortilla", 4.0, UnitCode.PCS),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("hard_cheese", 60.0, UnitCode.GRAM),
        ri("sour_cream", 60.0, UnitCode.GRAM),
        ri("oil", 40.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój tortille w trójkąty i podsmaż partiami na oleju na chrupko (2–3 minuty); odsącz na ręczniku papierowym.",
        "Zmiksuj pomidory z połową cebuli, czosnkiem i papryczką chili, wlej na patelnię i gotuj 6–8 minut, aż sos zgęstnieje; posól.",
        "Wrzuć chipsy z tortilli do sosu i wymieszaj, by się nim pokryły, ale nie rozmiękły całkiem.",
        "Osobno usmaż jajka sadzone.",
        "Nałóż chilaquiles na talerze, połóż jajka, posyp startym serem i resztą cebuli, dodaj łyżkę śmietany."
      ),
      stepsUk = listOf(
        "Наріжте тортильї трикутниками й підсмажте порціями на олії до хрусткості (2–3 хвилини); викладіть на паперовий рушник.",
        "Збийте томати з половиною цибулі, часником і перцем чилі, вилийте на пательню й варіть 6–8 хвилин до загустіння; посоліть.",
        "Вкиньте чипси з тортильї в соус і перемішайте, щоб вони вкрилися ним, але не розм'якли повністю.",
        "Окремо посмажте яйця-глазунью.",
        "Розкладіть чилакілес по тарілках, зверху — яйця, посипте тертим сиром і рештою цибулі, додайте ложку сметани."
      )
    ),
    Recipe(
      id = "rec_mx_enchiladas",
      titlePl = "Enchiladas z kurczakiem zapiekane w sosie pomidorowym",
      titleUk = "Енчилади з куркою, запечені в томатному соусі",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 40,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_mx_enchiladas.jpg",
      ingredients = listOf(
        ri("tortilla", 6.0, UnitCode.PCS),
        ri("chicken_fillet", 500.0, UnitCode.GRAM),
        ri("tomato_passata", 500.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("hard_cheese", 150.0, UnitCode.GRAM),
        ri("sour_cream", 100.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj kurczaka w osolonej wodzie (15 minut) lub wykorzystaj pieczonego; rozdrobnij widelcem.",
        "Na oleju zeszklij cebulę z czosnkiem i chili, wlej passatę i gotuj 5 minut; posól.",
        "Połowę sosu wymieszaj z kurczakiem i 1/3 sera. Rozgrzej piekarnik do 200°C.",
        "Nałóż farsz na tortille, zwiń ciasno i ułóż w naczyniu łączeniem do dołu; zalej resztą sosu i posyp pozostałym serem.",
        "Zapiekaj 15 minut, aż ser się roztopi; podawaj ze śmietaną."
      ),
      stepsUk = listOf(
        "Відваріть курку в підсоленій воді (15 хвилин) або візьміть запечену; розберіть виделкою на волокна.",
        "На олії спасеруйте цибулю з часником і чилі, влийте пасату й варіть 5 хвилин; посоліть.",
        "Половину соусу змішайте з куркою та 1/3 сиру. Розігрійте духовку до 200°C.",
        "Викладіть начинку на тортильї, щільно згорніть і покладіть у форму швом донизу; залийте рештою соусу й посипте сиром, що лишився.",
        "Запікайте 15 хвилин, доки сир не розплавиться; подавайте зі сметаною."
      )
    ),
    Recipe(
      id = "rec_mx_picadillo",
      titlePl = "Picadillo — meksykańskie mięso mielone z ziemniakami i marchewką",
      titleUk = "Пікадільо — мексиканський фарш із картоплею та морквою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_mx_picadillo.jpg",
      ingredients = listOf(
        ri("minced_meat", 500.0, UnitCode.GRAM),
        ri("potatoes", 400.0, UnitCode.GRAM),
        ri("carrot", 2.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("tomato_passata", 300.0, UnitCode.GRAM),
        ri("rice", 250.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 6.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Nastaw ryż do ugotowania w osolonej wodzie (ok. 15 minut).",
        "Na oleju obsmaż mięso mielone, rozbijając grudki, 6–7 minut, aż się zrumieni.",
        "Dodaj posiekaną cebulę i czosnek, smaż 2 minuty, a następnie ziemniaki i marchew pokrojone w drobną kostkę (1 cm).",
        "Wlej passatę i 150 ml wody, dopraw solą i duś pod przykryciem 15 minut, aż warzywa zmiękną.",
        "Podawaj z ryżem, opcjonalnie z ostrym sosem lub chili."
      ),
      stepsUk = listOf(
        "Поставте варитися рис у підсоленій воді (близько 15 хвилин).",
        "На олії обсмажте фарш, розбиваючи грудочки, 6–7 хвилин до рум'яності.",
        "Додайте посічені цибулю й часник, смажте 2 хвилини, потім покладіть картоплю та моркву дрібними кубиками (1 см).",
        "Влийте пасату й 150 мл води, посоліть і тушкуйте під кришкою 15 хвилин, доки овочі не зм'якнуть.",
        "Подавайте з рисом, за бажанням — із гострим соусом чи чилі."
      )
    ),
    Recipe(
      id = "rec_mx_bean_soup",
      titlePl = "Meksykańska zupa z czerwonej fasoli",
      titleUk = "Мексиканський суп із червоної квасолі",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_mx_bean_soup.jpg",
      ingredients = listOf(
        ri("canned_beans", 800.0, UnitCode.GRAM),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("sour_cream", 80.0, UnitCode.GRAM),
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("herbs", 10.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Na oleju zeszklij posiekaną cebulę, czosnek i chili (4–5 minut).",
        "Dodaj odsączoną fasolę, pomidory z puszki i 600 ml wody; gotuj 15 minut.",
        "Zmiksuj połowę zupy na gładko i połącz z resztą, by była kremowa, ale z całymi ziarnami; dopraw solą.",
        "Tortille pokrój w paski i podpiecz na suchej patelni na chrupko.",
        "Podawaj ze śmietaną, chrupiącymi paskami tortilli i posiekaną kolendrą."
      ),
      stepsUk = listOf(
        "На олії спасеруйте посічені цибулю, часник і чилі (4–5 хвилин).",
        "Додайте квасолю без рідини, консервовані томати та 600 мл води; варіть 15 хвилин.",
        "Збийте блендером половину супу й з'єднайте з рештою, щоб він був кремовим, але з цілими квасолинами; посоліть.",
        "Наріжте тортильї смужками й підсушіть на сухій пательні до хрусткості.",
        "Подавайте зі сметаною, хрусткими смужками тортильї та посіченою кінзою."
      )
    ),

    // ==================== ПОЛЬСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_pl_jajecznica_boczek",
      titlePl = "Jajecznica na boczku ze szczypiorkiem",
      titleUk = "Яєчня на беконі із зеленою цибулею",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.POLISH.id,
      timeMinutes = 12,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_pl_jajecznica_boczek.jpg",
      ingredients = listOf(
        ri("eggs", 5.0, UnitCode.PCS),
        ri("bacon_ham", 100.0, UnitCode.GRAM),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("butter", 10.0, UnitCode.GRAM),
        ri("bread", 4.0, UnitCode.SLICE),
        ri("salt", 2.0, UnitCode.GRAM),
        ri("black_pepper", 1.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój boczek w drobną kostkę i wytop go na patelni na średnim ogniu (4–5 minut), aż będzie chrupiący.",
        "Dodaj masło, wbij jajka, lekko posól i delikatnie mieszaj szpatułką na małym ogniu 2–3 minuty — jajecznica ma pozostać kremowa.",
        "Zdejmij z ognia, dopraw pieprzem i posyp posiekanym szczypiorkiem.",
        "Podawaj od razu z pieczywem."
      ),
      stepsUk = listOf(
        "Наріжте бекон дрібними кубиками й витопіть на пательні на середньому вогні (4–5 хвилин) до хрусткості.",
        "Додайте вершкове масло, вбийте яйця, трохи посоліть і обережно помішуйте лопаткою на малому вогні 2–3 хвилини — яєчня має лишитися кремовою.",
        "Зніміть з вогню, поперчіть і посипте посіченою зеленою цибулею.",
        "Подавайте одразу з хлібом."
      )
    ),

    // ==================== УКРАЇНСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_uk_olivier",
      titlePl = "Sałatka Olivier po ukraińsku",
      titleUk = "Салат Олів'є",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.UKRAINIAN.id,
      timeMinutes = 40,
      baseServings = 6,
      imageUrl = "asset:///recipes/rec_uk_olivier.jpg",
      ingredients = listOf(
        ri("potatoes", 500.0, UnitCode.GRAM),
        ri("carrot", 2.0, UnitCode.PCS),
        ri("eggs", 4.0, UnitCode.PCS),
        ri("pickles", 200.0, UnitCode.GRAM),
        ri("sausage", 300.0, UnitCode.GRAM),
        ri("mayo", 200.0, UnitCode.GRAM),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj ziemniaki i marchew w mundurkach (ok. 25 minut), a jajka na twardo (10 minut); ostudź i obierz.",
        "Pokrój ziemniaki, marchew, jajka, ogórki kiszone i kiełbasę (najlepiej szynkową lub parówkową) w drobną, równą kostkę.",
        "Przełóż do miski, dodaj odsączony zielony groszek z puszki, jeśli masz, i posiekany koperek.",
        "Wymieszaj z majonezem, dopraw solą i schłódź w lodówce przed podaniem."
      ),
      stepsUk = listOf(
        "Відваріть картоплю й моркву в шкірці (близько 25 хвилин), а яйця — круто (10 хвилин); остудіть і почистіть.",
        "Наріжте картоплю, моркву, яйця, квашені огірки та ковбасу (краще варену або лікарську) дрібними рівними кубиками.",
        "Перекладіть у миску, додайте консервований зелений горошок без рідини, якщо маєте, і посічений кріп.",
        "Заправте майонезом, посоліть і охолодіть у холодильнику перед подачею."
      )
    )
  )
}
