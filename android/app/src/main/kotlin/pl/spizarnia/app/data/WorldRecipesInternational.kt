package pl.spizarnia.app.data

import pl.spizarnia.app.data.SeedCatalog.ri
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.RecipeCuisine
import pl.spizarnia.app.model.UnitCode

internal object WorldRecipesInternational {

  val recipes: List<Recipe> = listOf(
    // ==================== ІТАЛІЙСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_it_pasta_alfredo",
      titlePl = "Makaron Alfredo z kurczakiem i pieczarkami w sosie śmietanowym",
      titleUk = "Паста Альфредо з куркою, печерицями та пармезаном",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_it_pasta_alfredo.webp",
      ingredients = listOf(
        ri("pasta", 300.0, UnitCode.GRAM),
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("mushrooms", 250.0, UnitCode.GRAM),
        ri("cream_30", 250.0, UnitCode.MILLILITER),
        ri("parmesan", 60.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("butter", 25.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj makaron al dente w dobrze osolonej wodzie, zachowując przed odcedzeniem pół szklanki wody z gotowania.",
        "Pokrój pierś z kurczaka w paski, obsmaż na maśle przez 5 minut na złoto i dodaj plasterki pieczarek oraz posiekany czosnek.",
        "Smaż kolejne 5 minut do odparowania wody, po czym wlej śmietankę i duś na małym ogniu przez 3 minuty.",
        "Wsyp starty parmezan, dodaj ugotowany makaron oraz odrobinę wody z makaronu i mieszaj przez minutę na jedwabisty sos."
      ),
      stepsUk = listOf(
        "Відваріть пасту до стану al dente у підсоленій воді, зберігши пів склянки води від варіння.",
        "Наріжте куряче філе смужками, обсмажте на вершковому маслі 5 хвилин до золотистості й додайте пластинки печериць та часник.",
        "Готуйте ще 5 хвилин до випаровування вологи, потім влийте вершки та прогрійте на слабкому вогні 3 хвилини.",
        "Всипте тертий пармезан, перекладіть пасту з кількома ложками води від варіння та перемішайте до шовковистого соусу."
      )
    ),
    Recipe(
      id = "rec_it_arrabbiata",
      titlePl = "Penne all'Arrabbiata w pikantnym sosie pomidorowym",
      titleUk = "Пенне Арраббіата в пікантному томатно-часниковому соусі",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 18,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_it_arrabbiata.webp",
      ingredients = listOf(
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("parmesan", 40.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("herbs", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Wstaw wodę na makaron i ugotuj penne na minutę krócej niż na opakowaniu.",
        "Na chłodną patelnię wlej oliwę lub olej, dodaj cienkie plasterki czosnku oraz posiekaną papryczkę chili i podgrzewaj powoli 2 minuty, aż uwolnią aromat.",
        "Wlej krojone pomidory z puszki, posól i gotuj na średnim ogniu przez 8 minut, aż sos zgęstnieje.",
        "Przełóż makaron prosto do sosu, wymieszaj z natką pietruszki i podawaj ze startym parmezanem."
      ),
      stepsUk = listOf(
        "Поставте варитися пасту у підсоленій воді на 1 хвилину менше, ніж зазначено на пакуванні.",
        "На холодну сковороду влийте олію, покладіть тонкі пластинки часнику й подрібнений перець чилі та прогрівайте на малому вогні 2 хвилини до аромату.",
        "Влийте консервовані томати у власному соку, підсоліть і уварюйте на середньому вогні 8 хвилин до густоти.",
        "Перекладіть гарячу пасту прямо в соус, перемішайте зі свіжою петрушкою та посипте пармезаном."
      )
    ),
    Recipe(
      id = "rec_it_pasta_pesto",
      titlePl = "Szybki makaron z zielonym pesto, pomidorami i mozzarellą",
      titleUk = "Швидка паста з зеленим песто, томатами та моцарелою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_it_pasta_pesto.webp",
      ingredients = listOf(
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("pesto", 95.0, UnitCode.GRAM),
        ri("mozzarella", 125.0, UnitCode.GRAM),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("parmesan", 30.0, UnitCode.GRAM),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj makaron al dente w osolonej wodzie; przed odcedzeniem odlej 4 łyżki gorącej wody.",
        "Pokrój pomidory oraz odsączoną mozzarellę w niewielką kostkę.",
        "W misce rozprowadź sos pesto z gorącą wodą z makaronu na gładką emulsję (nie podgrzewaj pesto na ogniu, by nie ściemniało).",
        "Wymieszaj gorący makaron z sosem pesto, dodaj pomidory i mozzarellę oraz posyp parmezanem."
      ),
      stepsUk = listOf(
        "Відваріть пасту до стану al dente у підсоленій воді; перед зливанням відберіть 4 столові ложки гарячої води.",
        "Наріжте стиглі помідори та кульку моцарели невеликими кубиками.",
        "У глибокій мисці розведіть соус песто гарячою водою від пасти до кремової емульсії (без кип'ятіння, щоб зберегти яскравий колір базиліку).",
        "Змішайте гарячу пасту з песто, додайте томати й моцарелу та подавайте з пармезаном."
      )
    ),
    Recipe(
      id = "rec_it_risotto_mushrooms",
      titlePl = "Kremowe włoskie risotto z pieczarkami i parmezanem",
      titleUk = "Вершкове італійське різотто з печерицями та пармезаном",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 30,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_it_risotto_mushrooms.webp",
      ingredients = listOf(
        ri("rice", 250.0, UnitCode.GRAM),
        ri("mushrooms", 300.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("butter", 40.0, UnitCode.GRAM),
        ri("parmesan", 60.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Podsmaż pokrojone w plasterki pieczarki na łyżce masła przez 6 minut na złoto i przełóż na talerz.",
        "W tym samym rondlu zeszklij drobną cebulę i czosnek na oleju, wsyp suchy ryż i praż przez 1,5 minuty, aż ziarna staną się szkliste.",
        "Wlewaj partiami ok. 750 ml gorącej osolonej wody (po jednej chochli, gdy poprzednia się wchłonie), mieszając przez 17–18 minut.",
        "Zdejmij z ognia, wmieszaj zimne masło, starty parmezan oraz usmażone pieczarki, przykryj na 2 minuty i podawaj kremowe risotto."
      ),
      stepsUk = listOf(
        "Обсмажте нарізані пластинками печериці на ложці вершкового масла 6 хвилин до рум'яності й відкладіть на тарілку.",
        "У тому ж сотейнику пасеруйте дрібну цибулю і часник на олії, всипте сухий рис і прогрійте 1,5 хвилини до напівпрозорості зерен.",
        "Підливайте гарячу підсолену воду (загалом ~750 мл) невеликими порціями в міру вбирання, помішуючи протягом 17–18 хвилин.",
        "Зніміть із вогню, енергійно вмішайте холодне вершкове масло, пармезан і гриби та дайте відпочити під кришкою 2 хвилини."
      )
    ),
    Recipe(
      id = "rec_it_gnocchi_tomato",
      titlePl = "Gnocchi alla Sorrentina w sosie pomidorowym z mozzarellą",
      titleUk = "Ньокі алла Соррентіна в томатному соусі з моцарелою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 15,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_it_gnocchi_tomato.webp",
      ingredients = listOf(
        ri("gnocchi", 500.0, UnitCode.GRAM),
        ri("tomato_passata", 400.0, UnitCode.GRAM),
        ri("mozzarella", 125.0, UnitCode.GRAM),
        ri("parmesan", 40.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Na głębokiej patelni podsmaż posiekany czosnek na oliwie przez minutę, wlej passatę pomidorową, posól i gotuj 6 minut.",
        "W międzyczasie wrzuć gnocchi na osolony wrzątek i wyjmij łyżką cedzakową od razu po wypłynięciu (ok. 2 minuty).",
        "Przełóż gnocchi do sosu pomidorowego, rozłóż na wierzchu kawałki mozzarelli i posyp parmezanem.",
        "Przykryj patelnię pokrywką na 2 minuty na małym ogniu, aż mozzarella apetycznie się roztopi."
      ),
      stepsUk = listOf(
        "У глибокій пательні прогрійте подрібнений часник на олії 1 хвилину, влийте томатну пасату, посоліть і готуйте 6 хвилин.",
        "Паралельно опустіть ньокі в киплячу підсолену воду й дістаньте шумівкою одразу після спливання (близько 2 хвилин).",
        "Перекладіть ньокі в томатний соус, розкладіть зверху шматочки моцарели та посипте пармезаном.",
        "Накрийте пательню кришкою на слабкому вогні на 2 хвилини, щоб моцарела ніжно розплавилася."
      )
    ),
    Recipe(
      id = "rec_it_caprese",
      titlePl = "Sałatka Caprese z mozzarellą, pomidorami i sosem pesto",
      titleUk = "Салат Капрезе з моцарелою, стиглими томатами та песто",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 8,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_it_caprese.webp",
      ingredients = listOf(
        ri("tomatoes", 3.0, UnitCode.PCS),
        ri("mozzarella", 125.0, UnitCode.GRAM),
        ri("pesto", 35.0, UnitCode.GRAM),
        ri("oil", 10.0, UnitCode.MILLILITER),
        ri("black_pepper", 1.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój pomidory oraz odsączoną kulkę mozzarelli w równe plastry grubości ok. 7 mm.",
        "Ułóż plastry naprzemiennie na talerzu.",
        "Skrop sosem pesto oraz oliwą, oprósz świeżo mielonym pieprzem i szczyptą soli tuż przed podaniem."
      ),
      stepsUk = listOf(
        "Наріжте стиглі помідори та кульку моцарели рівними кружальцями завтовшки близько 7 мм.",
        "Викладіть скибочки томатів і сиру по черзі на широку тарілку.",
        "Полийте ароматним соусом песто й олією та приправте свіжомеленим чорним перцем перед подачею."
      )
    ),
    Recipe(
      id = "rec_it_bruschetta",
      titlePl = "Chrupiące włoskie bruschetty z pomidorami, czosnkiem i mozzarellą",
      titleUk = "Хрусткі італійські брускети з томатами, часником та моцарелою",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 12,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_it_bruschetta.webp",
      ingredients = listOf(
        ri("bread", 4.0, UnitCode.SLICE),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("mozzarella", 100.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("herbs", 10.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Pokrój pomidory i mozzarellę w drobną kostkę, wymieszaj z połową oliwy, posiekaną zieleniną i szczyptą soli.",
        "Opiecz kromki pieczywa na suchej patelni lub w tosterze na złocistą chrupkość.",
        "Potrzyj gorące grzanki przekrojonym ząbkiem czosnku i nałóż obficie mieszankę pomidorów z mozzarellą."
      ),
      stepsUk = listOf(
        "Наріжте помідори (без зайвого насіння) та моцарелу дрібними кубиками, заправте олією, зеленню та дрібкою солі.",
        "Підсушіть скибки хліба на сухій розігрітій пательні або в тостері до хрусткої скоринки.",
        "Натріть гарячі грінки розрізаним зубчиком часнику та щедро викладіть зверху соковиті томати з моцарелою."
      )
    ),
    Recipe(
      id = "rec_it_frittata",
      titlePl = "Włoska frittata ze szpinakiem, pomidorami i serem",
      titleUk = "Італійська фрітата зі шпинатом, томатами та сиром",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_it_frittata.webp",
      ingredients = listOf(
        ri("eggs", 4.0, UnitCode.PCS),
        ri("spinach", 100.0, UnitCode.GRAM),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("hard_cheese", 60.0, UnitCode.GRAM),
        ri("milk", 40.0, UnitCode.MILLILITER),
        ri("butter", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Roztrzep jajka z mlekiem, szczyptą soli i połową startego sera.",
        "Rozpuść masło na patelni, wrzuć liście szpinaku i podduś przez 1 minutę, aż zwiędną.",
        "Wlej masę jajeczną, ułóż na wierzchu plasterki pomidora i posyp resztą sera.",
        "Smaż pod przykryciem na małym ogniu przez 7–8 minut, aż frittata wyrośnie i całkowicie się zetnie."
      ),
      stepsUk = listOf(
        "Збийте яйця з молоком, дрібкою солі та половиною натертого сиру.",
        "Розтопіть вершкове масло на сковороді, додайте свіжий шпинат і припустіть 1 хвилину.",
        "Влийте яєчну суміш, розкладіть зверху кружальця помідора та посипте рештою сиру.",
        "Готуйте під кришкою на слабкому вогні 7–8 хвилин, поки пухка фрітата повністю не схопиться."
      )
    ),
    Recipe(
      id = "rec_it_minestrone",
      titlePl = "Włoska zupa jarzynowa Minestrone z fasolą i makaronem",
      titleUk = "Італійський овочевий суп Мінестроне з квасолею та пастою",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_it_minestrone.webp",
      ingredients = listOf(
        ri("zucchini", 1.0, UnitCode.PCS),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("canned_beans", 240.0, UnitCode.GRAM),
        ri("pasta", 100.0, UnitCode.GRAM),
        ri("parmesan", 40.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój cebulę i marchew w drobną kostkę, podsmaż w garnku na oliwie przez 5 minut.",
        "Dodaj pokrojoną w kostkę cukinię, krojone pomidory z puszki oraz 1,2 l gorącej wody i gotuj 12 minut.",
        "Wsyp drobny makaron oraz odsączoną fasolę, posól i gotuj kolejne 9–10 minut al dente.",
        "Rozlej gorącą zupę do misek i posyp startym parmezanem."
      ),
      stepsUk = listOf(
        "Наріжте цибулю та моркву дрібними кубиками й пасеруйте у каструлі на олії 5 хвилин.",
        "Додайте кубики цукіні, консервовані томати та 1,2 л гарячої води і варіть 12 хвилин.",
        "Всипте дрібну пасту і промиту консервовану квасолю, посоліть та варіть ще 9–10 хвилин до готовності пасти.",
        "Подавайте гарячий наваристий мінестроне, посипавши тертим пармезаном."
      )
    ),
    Recipe(
      id = "rec_it_lasagna_skillet",
      titlePl = "Szybka lasagne z patelni z mięsem mielonym i mozzarellą",
      titleUk = "Швидка лінива лазанья на пательні з фаршем і моцарелою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ITALIAN.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_it_lasagna_skillet.webp",
      ingredients = listOf(
        ri("minced_meat", 450.0, UnitCode.GRAM),
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("tomato_passata", 500.0, UnitCode.GRAM),
        ri("mozzarella", 125.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("cream_cheese", 80.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "W głębokiej patelni obsmaż mięso mielone z posiekaną cebulą i czosnkiem przez 7 minut na średnio-wysokim ogniu.",
        "Wlej passatę pomidorową oraz 350 ml gorącej wody, wsyp suchy makaron, posól i dokładnie wymieszaj.",
        "Duś pod przykryciem na średnim ogniu przez 13–15 minut, mieszając dwukrotnie, aż makaron wchłonie sos i zmięknie.",
        "Nałóż kleksy serka śmietankowego oraz plastry mozzarelli, przykryj na 2 minuty do roztopienia sera i podawaj."
      ),
      stepsUk = listOf(
        "У глибокій пательні обсмажте фарш із дрібною цибулею та часником протягом 7 хвилин на середньо-сильному вогні.",
        "Влийте томатну пасату й 350 мл гарячої води, всипте суху пасту, підсоліть і перемішайте.",
        "Тушкуйте під кришкою на середньому вогні 13–15 хвилин, двічі перемішавши, до м'якості пасти й густого соусу.",
        "Викладіть зверху ложечки вершкового крем-сиру та шматочки моцарели, накрийте на 2 хвилини до розплавлення і подавайте."
      )
    ),

    // ==================== АЗІЙСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_as_chicken_teriyaki",
      titlePl = "Kurczak Teriyaki z sezamem i puszystym ryżem",
      titleUk = "Курка Теріякі з кунжутом та розсипчастим рисом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_as_chicken_teriyaki.webp",
      ingredients = listOf(
        ri("chicken_fillet", 450.0, UnitCode.GRAM),
        ri("rice", 240.0, UnitCode.GRAM),
        ri("soy_sauce", 60.0, UnitCode.MILLILITER),
        ri("honey", 2.0, UnitCode.TBSP),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("sesame", 15.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Wypłucz ryż w zimnej wodzie i ugotuj pod przykryciem w lekko osolonej wodzie (ok. 15 minut).",
        "Wymieszaj w kubeczku sos sojowy, miód, 40 ml wody, starty imbir oraz przeciśnięty czosnek.",
        "Pokrój kurczaka w kawałki na jeden kęs i obsmaż na dobrze rozgrzanym oleju przez 6 minut na złoto.",
        "Wlej przygotowany sos na patelnię i gotuj na średnim ogniu 3–4 minuty, aż zgęstnieje w lśniącą glazurę; podawaj na ryżu z sezamem."
      ),
      stepsUk = listOf(
        "Промийте рис до прозорої води й відваріть під кришкою на малому вогні 15 хвилин.",
        "Змішайте в чашці соєвий соус, мед, 40 мл води, натертий свіжий імбир і часник.",
        "Наріжте куряче філе зручними шматочками й обсмажте на добре розігрітій олії 6 хвилин до золотистої скоринки.",
        "Влийте соус на пательню й уварюйте 3–4 хвилини до блискучої карамельної глазурі; подавайте на подушці з рису, посипавши кунжутом."
      )
    ),
    Recipe(
      id = "rec_as_fried_rice",
      titlePl = "Smażony ryż po azjatycku z jajkiem, warzywami i sosem sojowym",
      titleUk = "Смажений рис по-азійськи з яйцем, овочами та соєвим соусом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 18,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_fried_rice.webp",
      ingredients = listOf(
        ri("rice", 200.0, UnitCode.GRAM),
        ri("eggs", 3.0, UnitCode.PCS),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("corn", 100.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("soy_sauce", 35.0, UnitCode.MILLILITER),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj ryż na sypko (lub wykorzystaj ugotowany dzień wcześniej chłodny ryż — daje najlepszą teksturę).",
        "Na mocnym ogniu podsmaż drobną kostkę marchewki, kukurydzę i czosnek przez 4 minuty, po czym przesuń warzywa na bok patelni.",
        "Wbij w wolne miejsce roztrzepane jajka, usmaż w minutę na miękką jajecznicę i wymieszaj z warzywami.",
        "Wsyp ryż, wlej sos sojowy, smaż dynamicznie 2 minuty na dużym ogniu i posyp dymką."
      ),
      stepsUk = listOf(
        "Відваріть рис розсипчастим (або використайте охолоджений вчорашній рис — він ідеальний для смаження).",
        "На сильному вогні обсмажте дрібні кубики моркви, кукурудзу й часник 4 хвилини, потім зсуньте овочі на край пательні.",
        "Влийте у вільне місце збиті яйця, за 1 хвилину перемішайте у м'який скрембл і з'єднайте з овочами.",
        "Додайте рис і соєвий соус, прогрійте на сильному вогні 2 хвилини та щедро посипте зеленою цибулею."
      )
    ),
    Recipe(
      id = "rec_as_wok_noodles",
      titlePl = "Makaron Wok z kurczakiem, papryką i imbirem",
      titleUk = "Локшина Wok із куркою, солодким перцем та імбиром",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 20,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_wok_noodles.webp",
      ingredients = listOf(
        ri("rice_noodles", 200.0, UnitCode.GRAM),
        ri("chicken_fillet", 300.0, UnitCode.GRAM),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("soy_sauce", 45.0, UnitCode.MILLILITER),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("sesame", 10.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Przygotuj makaron ryżowy lub udon zgodnie z instrukcją na opakowaniu (ok. 4–5 minut) i przepłucz zimną wodą.",
        "Pokrój kurczaka, paprykę oraz marchewkę w cienkie paski.",
        "Rozgrzej mocno olej na dużej patelni, smaż mięso przez 4 minuty, dodaj warzywa, starty imbir i czosnek i smaż kolejne 3 minuty.",
        "Wrzuć makaron, wlej sos sojowy z 2 łyżkami wody, wymieszaj na dużym ogniu przez minutę i posyp sezamem."
      ),
      stepsUk = listOf(
        "Запарте або відваріть рисову локшину чи удон за інструкцією (4–5 хвилин) і сполосніть холодною водою.",
        "Наріжте куряче філе, солодкий перець і моркву тонкою соломкою.",
        "Добре розжарте олію у великій пательні, обсмажте курку 4 хвилини, додайте овочі, тертий імбир і часник та смажте ще 3 хвилини.",
        "Додайте локшину, влийте соєвий соус із 2 ложками води, перемішайте на сильному вогні 1 хвилину й посипте кунжутом."
      )
    ),
    Recipe(
      id = "rec_as_thai_curry",
      titlePl = "Tajskie kokosowe curry z kurczakiem i papryką",
      titleUk = "Тайське кокосове карі з куркою, солодким перцем і рисом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_as_thai_curry.webp",
      ingredients = listOf(
        ri("chicken_fillet", 450.0, UnitCode.GRAM),
        ri("coconut_milk", 400.0, UnitCode.MILLILITER),
        ri("curry_paste_spice", 20.0, UnitCode.GRAM),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("rice", 240.0, UnitCode.GRAM),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("lime", 1.0, UnitCode.PCS),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Wstaw ryż do gotowania w osolonej wodzie (ok. 15 minut).",
        "Na głębokiej patelni podsmaż pastę lub przyprawę curry ze startym imbirem na oleju przez 1 minutę, aż uwolni aromat.",
        "Dodaj pokrojonego w kostkę kurczaka i paski papryki, smaż przez 4 minuty.",
        "Wlej mleczko kokosowe, gotuj na małym ogniu przez 8–10 minut, a na koniec dopraw świeżym sokiem z limonki i szczyptą soli."
      ),
      stepsUk = listOf(
        "Поставте варитися рис у підсоленій воді (близько 15 хвилин).",
        "У глибокій пательні прогрійте пасту або спецію карі з натертим імбиром на олії протягом 1 хвилини до насиченого аромату.",
        "Додайте кубики курячого філе та смужки солодкого перцю, обсмажте 4 хвилини.",
        "Влийте кокосове молоко, тушкуйте на слабкому вогні 8–10 хвилин, а в кінці збалансуйте смак свіжим соком лайма й дрібкою солі."
      )
    ),
    Recipe(
      id = "rec_as_quick_ramen",
      titlePl = "Domowy szybki ramen z kurczakiem, jajkiem i pieczarkami",
      titleUk = "Домашній швидкий рамен із куркою, яйцем і грибами",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 25,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_quick_ramen.webp",
      ingredients = listOf(
        ri("chicken_fillet", 250.0, UnitCode.GRAM),
        ri("rice_noodles", 180.0, UnitCode.GRAM),
        ri("mushrooms", 150.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("soy_sauce", 45.0, UnitCode.MILLILITER),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("sesame", 10.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj jajka przez dokładnie 6,5 minuty od wrzenia na półmiękko, schłodź w zimnej wodzie i obierz.",
        "W garnku podsmaż na oleju plasterki kurczaka i pieczarek przez 5 minut, dodaj starty imbir oraz czosnek.",
        "Wlej 900 ml gorącej wody oraz sos sojowy, gotuj pod przykryciem przez 8 minut.",
        "Ugotuj makaron w wywarze przez 3–4 minuty, rozlej do misek, ułóż przekrojone jajka i posyp sezamem."
      ),
      stepsUk = listOf(
        "Відваріть яйця рівно 6,5 хвилини у киплячій воді для ніжного кремового жовтка, охолодіть у крижаній воді й очистіть.",
        "У каструлі обсмажте тонкі скибочки курки та печериць на олії 5 хвилин, додайте тертий імбир і часник.",
        "Влийте 900 мл гарячої води та соєвий соус і варіть бульйон на малому вогні 8 хвилин.",
        "Зваріть локшину прямо в бульйоні за 3–4 хвилини, розлийте в глибокі піали, викладіть половинки яєць і посипте кунжутом."
      )
    ),
    Recipe(
      id = "rec_as_tom_kha",
      titlePl = "Aromatyczna tajska zupa Tom Kha z kurczakiem i mleczkiem kokosowym",
      titleUk = "Ароматний тайський суп Том Кха з куркою, печерицями та лаймом",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_as_tom_kha.webp",
      ingredients = listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("coconut_milk", 400.0, UnitCode.MILLILITER),
        ri("mushrooms", 250.0, UnitCode.GRAM),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("ginger", 25.0, UnitCode.GRAM),
        ri("lime", 1.0, UnitCode.PCS),
        ri("soy_sauce", 25.0, UnitCode.MILLILITER),
        ri("chili_pepper", 1.0, UnitCode.PCS)
      ),
      stepsPl = listOf(
        "W garnku zagotuj 500 ml wody z cienkimi plasterkami świeżego imbiru oraz krążkami chili przez 5 minut.",
        "Dodaj cienko pokrojonego kurczaka oraz ćwiartki pieczarek i gotuj na małym ogniu przez 8 minut.",
        "Wlej mleczko kokosowe, sos sojowy i dodaj cząstki pomidorów, podgrzewaj 4 minuty bez gwałtownego wrzenia.",
        "Zdejmij z ognia i wyciśnij sok z całej limonki — to on nadaje zupie charakterystyczną świeżość."
      ),
      stepsUk = listOf(
        "Закип'ятіть у каструлі 500 мл води з тонкими пластинками свіжого імбиру та кружальцями чилі протягом 5 хвилин.",
        "Додайте тонкі скибочки курячого філе й четвертинки печериць та варіть на помірному вогні 8 хвилин.",
        "Влийте кокосове молоко, соєвий соус і додайте часточки помідорів, прогрійте 4 хвилини без бурхливого кипіння.",
        "Зніміть каструлю з плити і влийте свіжовичавлений сік цілого лайма для фірмового балансу смаку."
      )
    ),
    Recipe(
      id = "rec_as_cucumber_salad",
      titlePl = "Rozgniecione ogórki po azjatycku z czosnkiem i sezamem",
      titleUk = "Биті огірки по-азійськи з часником, соєвим соусом і кунжутом",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 10,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_cucumber_salad.webp",
      ingredients = listOf(
        ri("cucumber", 3.0, UnitCode.PCS),
        ri("soy_sauce", 25.0, UnitCode.MILLILITER),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("sesame", 12.0, UnitCode.GRAM),
        ri("lime", 1.0, UnitCode.PCS),
        ri("oil", 10.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ułóż ogórki na desce, przyciśnij płaską stroną szerokiego noża, aż lekko pękną, i pokrój ukośnie na kawałki — chropowate brzegi świetnie chłoną sos.",
        "Wymieszaj sos sojowy, sok z połowy limonki, olej oraz drobno posiekany czosnek.",
        "Polej ogórki marynatą, posyp podprażonym na suchej patelni sezamem i podawaj od razu chrupiące."
      ),
      stepsUk = listOf(
        "Покладіть огірки на дошку, злегка притисніть пласким боком широкого ножа до тріщинок і наріжте навскоси — нерівні краї вберуть максимум соусу.",
        "Змішайте соєвий соус, сік половини лайма, олію та дрібно натертий часник.",
        "Заправте огірки маринадом, посипте підсушеним на сухій сковороді кунжутом і подавайте хрусткими."
      )
    ),
    Recipe(
      id = "rec_as_honey_garlic_salmon",
      titlePl = "Łosoś w glazurze miodowo-sojowej z ryżem i brokułem",
      titleUk = "Лосось у медово-соєвій глазурі з рисом і броколі",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 22,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_honey_garlic_salmon.webp",
      ingredients = listOf(
        ri("salmon_fish", 300.0, UnitCode.GRAM),
        ri("rice", 160.0, UnitCode.GRAM),
        ri("broccoli", 1.0, UnitCode.PCS),
        ri("soy_sauce", 40.0, UnitCode.MILLILITER),
        ri("honey", 1.5, UnitCode.TBSP),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("sesame", 10.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj ryż na sypko; na ostatnie 4 minuty gotowania ułóż na wierzchu różyczki brokułu pod przykryciem, by ugotowały się na parze.",
        "Wymieszaj sos sojowy z miodem i przeciśniętym czosnkiem.",
        "Obsmaż filety z łososia na rozgrzanym oleju po 3 minuty z każdej strony.",
        "Wlej glazurę miodowo-sojową na patelnię, polewaj rybę łyżką przez 1,5 minuty i podawaj z ryżem, brokułem oraz sezamem."
      ),
      stepsUk = listOf(
        "Відваріть рис; за 4 хвилини до готовності викладіть зверху суцвіття броколі під кришку, щоб вони приготувалися на парі та лишились яскраво-зеленими.",
        "Змішайте соєвий соус із медом і подрібненим часником.",
        "Обсмажте порційні шматочки лосося (або морської риби) на сковороді по 3 хвилини з кожного боку.",
        "Влийте глазур на пательню, поливайте рибу ложкою 1,5 хвилини до карамельного блиску та подавайте з рисом, броколі й кунжутом."
      )
    ),
    Recipe(
      id = "rec_as_beef_broccoli",
      titlePl = "Wołowina z brokułem w sosie sojowo-imbirowym",
      titleUk = "Яловичина з броколі в соєво-імбирному соусі",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_as_beef_broccoli.webp",
      ingredients = listOf(
        ri("beef_meat", 400.0, UnitCode.GRAM),
        ri("broccoli", 1.0, UnitCode.PCS),
        ri("rice", 220.0, UnitCode.GRAM),
        ri("soy_sauce", 50.0, UnitCode.MILLILITER),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("sugar", 10.0, UnitCode.GRAM),
        ri("oil", 25.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj ryż. Pokrój wołowinę w poprzek włókien w bardzo cienkie paski.",
        "Podziel brokuł na małe różyczki i zblanszuj we wrzątku przez 2 minuty, po czym odcedź.",
        "Na mocno rozgrzanym oleju obsmaż paski wołowiny przez 3–4 minuty na dużym ogniu, dodaj czosnek oraz imbir.",
        "Dorzuć brokuł, wlej sos sojowy wymieszany z cukrem i 50 ml wody, gotuj minutę i podawaj z ryżem."
      ),
      stepsUk = listOf(
        "Зваріть рис. Наріжте яловичину впоперек волокон дуже тонкими смужками.",
        "Розберіть броколі на невеликі суцвіття та бланшуйте в окропі 2 хвилини, потім відцідіть.",
        "На сильно розігрітій пательні обсмажте смужки яловичини 3–4 хвилини на великому вогні, додайте тертий імбир і часник.",
        "Всипте броколі, влийте соєвий соус із цукром і 50 мл води, прогрійте 1 хвилину до блискучого соусу й подавайте з рисом."
      )
    ),
    Recipe(
      id = "rec_as_tamagoyaki",
      titlePl = "Japoński rolowany omlet Tamagoyaki z sosem sojowym",
      titleUk = "Японський ніжний омлет-рулет Тамагоякі",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 12,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_as_tamagoyaki.webp",
      ingredients = listOf(
        ri("eggs", 4.0, UnitCode.PCS),
        ri("soy_sauce", 15.0, UnitCode.MILLILITER),
        ri("sugar", 8.0, UnitCode.GRAM),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("oil", 10.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Roztrzep jajka z sosem sojowym, cukrem, łyżką wody i drobno posiekanym szczypiorkiem bez spieniania.",
        "Posmaruj nieprzywierającą patelnię cienką warstwą oleju, wlej 1/3 masy na mały ogień i gdy spód się zetnie, zwiń w rulonik na brzeg patelni.",
        "Dolej kolejną 1/3 masy tak, by wpłynęła pod rulonik, zwiń ponownie i powtórz z resztą jajek.",
        "Pokrój puszysty omlet w grube plastry."
      ),
      stepsUk = listOf(
        "Плавно розмішайте яйця з соєвим соусом, цукром, ложкою води та дрібно нарізаною зеленою цибулею без зайвої піни.",
        "Змастіть антипригарну сковороду краплею олії, на малому вогні влийте третину суміші й коли низ схопиться — згорніть рулетиком до краю.",
        "Підлийте наступну третину суміші, злегка піднявши рулет, знову накрутіть шар на шар і повторіть утретє.",
        "Наріжте ніжний багатошаровий омлет порційними шматочками."
      )
    ),
    Recipe(
      id = "rec_as_crispy_pork_rice",
      titlePl = "Wieprzowina po koreańsku w słodko-pikantnej glazurze z ryżem",
      titleUk = "Свинина по-корейськи в пряно-солодкій глазурі з рисом",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.ASIAN.id,
      timeMinutes = 25,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_as_crispy_pork_rice.webp",
      ingredients = listOf(
        ri("pork_loin", 450.0, UnitCode.GRAM),
        ri("rice", 240.0, UnitCode.GRAM),
        ri("soy_sauce", 50.0, UnitCode.MILLILITER),
        ri("honey", 1.5, UnitCode.TBSP),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("sesame", 12.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj ryż na sypko. Pokrój wieprzowinę w bardzo cienkie plasterki.",
        "Wymieszaj sos sojowy, miód, przeciśnięty czosnek, starty imbir i drobno posiekaną papryczkę chili.",
        "Obsmaż mięso na mocno rozgrzanej patelni przez 5–6 minut na rumiano.",
        "Wlej marynatę, karmelizuj mięso przez 2 minuty i podawaj na ciepłym ryżu posypane sezamem."
      ),
      stepsUk = listOf(
        "Зваріть розсипчастий рис. Наріжте свинину тонкими пластинками.",
        "Змішайте соєвий соус, мед, тертий імбир, подрібнений часник і дрібно посічений чилі.",
        "Обсмажте свинину на добре розжареній пательні 5–6 хвилин до апетитної скоринки.",
        "Влийте соус, карамелізуйте м'ясо на середньому вогні 2 хвилини та подавайте на теплому рисі з кунжутом."
      )
    ),

    // ==================== МЕКСИКАНСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_mx_quesadilla_chicken",
      titlePl = "Chrupiąca quesadilla z kurczakiem, kukurydzą i ciągnącym serem",
      titleUk = "Хрустка кесадилья з куркою, кукурудзою та сиром",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_mx_quesadilla_chicken.webp",
      ingredients = listOf(
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("chicken_fillet", 250.0, UnitCode.GRAM),
        ri("hard_cheese", 120.0, UnitCode.GRAM),
        ri("corn", 80.0, UnitCode.GRAM),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("sour_cream", 60.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój kurczaka i paprykę w drobną kostkę, usmaż na rozgrzanym oleju przez 6 minut ze szczyptą soli i pieprzu.",
        "Połóż tortillę na suchej, czystej patelni, na jednej połowie ułóż warstwę startego sera, kurczaka z papryką, kukurydzę i znów ser.",
        "Złóż tortillę na pół i opiekaj na średnim ogniu po 2 minuty z każdej strony na złoto.",
        "Pokrój w trójkąty i podawaj ze śmietaną."
      ),
      stepsUk = listOf(
        "Наріжте куряче філе й солодкий перець дрібними кубиками та обсмажте на олії 6 хвилин із сіллю й перцем.",
        "Покладіть тортилью на суху сковороду, на одну половину насипте шар тертого сиру, викладіть курку з перцем, кукурудзу і ще трохи сиру.",
        "Складіть тортилью навпіл і підрум'яньте на середньому вогні по 2 хвилини з кожного боку до хрускоту.",
        "Розріжте гарячу кесадилью на трикутники та подавайте зі сметаною."
      )
    ),
    Recipe(
      id = "rec_mx_tacos_beef",
      titlePl = "Meksykańskie tacos z mięsem mielonym, pomidorem i śmietaną",
      titleUk = "Мексиканські тако з пряним фаршем, томатами й сметаною",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 20,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_mx_tacos_beef.webp",
      ingredients = listOf(
        ri("tortilla", 4.0, UnitCode.PCS),
        ri("minced_meat", 400.0, UnitCode.GRAM),
        ri("tomato_passata", 100.0, UnitCode.GRAM),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("lettuce", 80.0, UnitCode.GRAM),
        ri("hard_cheese", 80.0, UnitCode.GRAM),
        ri("sour_cream", 80.0, UnitCode.GRAM),
        ri("lime", 1.0, UnitCode.PCS)
      ),
      stepsPl = listOf(
        "Podsmaż mięso mielone z posiekaną cebulą przez 7 minut, wlej passatę pomidorową, posól, popieprz i duś 4 minuty, aż odparuje nadmiar płynu.",
        "Pokrój świeże pomidory w kostkę, a sałatę w cienkie paski.",
        "Podgrzej krótko tortille na suchej patelni (po 20 sekund), aby były elastyczne i ciepłe.",
        "Napełnij tortille sałatą, soczystym mięsem, pomidorami, startym serem oraz kleksem śmietany i skrop limonką."
      ),
      stepsUk = listOf(
        "Обсмажте фарш із дрібною цибулею 7 хвилин, додайте томатну пасату, сіль і перець та готуйте ще 4 хвилини до соковитої густоти.",
        "Наріжте свіжі помідори кубиками, а хрусткий салат — тонкою соломкою.",
        "Прогрійте тортильї на сухій сковороді по 20 секунд, щоб вони стали теплими й еластичними.",
        "Наповніть тортильї салатом, гарячим фаршем, томатами, тертим сиром і сметаною та збризніть соком лайма."
      )
    ),
    Recipe(
      id = "rec_mx_chili_con_carne",
      titlePl = "Gęste Chili con carne z czerwoną fasolą i kukurydzą",
      titleUk = "Насичене Чілі кон карне з червоною квасолею та кукурудзою",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 35,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_mx_chili_con_carne.webp",
      ingredients = listOf(
        ri("minced_meat", 500.0, UnitCode.GRAM),
        ri("canned_beans", 400.0, UnitCode.GRAM),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("corn", 150.0, UnitCode.GRAM),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("chili_pepper", 1.0, UnitCode.PCS),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "W garnku z grubym dnem obsmaż mięso mielone z posiekaną cebulą na oleju przez 7 minut.",
        "Dodaj kostkę papryki, czosnek oraz drobno posiekaną papryczkę chili i smaż jeszcze 3 minuty.",
        "Wlej pomidory z puszki oraz 100 ml wody, wsyp odsączoną fasolę i kukurydzę.",
        "Duś pod przykryciem na małym ogniu przez 20 minut, aż chili stanie się gęste i aromatyczne."
      ),
      stepsUk = listOf(
        "У каструлі з товстим дном обсмажте фарш із нарізаною цибулею на олії протягом 7 хвилин.",
        "Додайте кубики солодкого перцю, часник і дрібно посічений чилі та обсмажте ще 3 хвилини.",
        "Влийте консервовані томати й 100 мл води, додайте промиту квасолю та кукурудзу.",
        "Тушкуйте на малому вогні 20 хвилин до густої, насиченої консистенції."
      )
    ),
    Recipe(
      id = "rec_mx_burrito_bowl",
      titlePl = "Meksykański Burrito Bowl z ryżem, kurczakiem, fasolą i awokado",
      titleUk = "Ситний буріто-боул із рисом, куркою, квасолею та авокадо",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 25,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_mx_burrito_bowl.webp",
      ingredients = listOf(
        ri("rice", 160.0, UnitCode.GRAM),
        ri("chicken_fillet", 300.0, UnitCode.GRAM),
        ri("canned_beans", 200.0, UnitCode.GRAM),
        ri("corn", 100.0, UnitCode.GRAM),
        ri("avocado", 1.0, UnitCode.PCS),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("sour_cream", 60.0, UnitCode.GRAM),
        ri("lime", 1.0, UnitCode.PCS),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Ugotuj ryż i po odcedzeniu wymieszaj z sokiem z połowy limonki.",
        "Pokrój kurczaka w kostkę, oprósz solą i pieprzem i usmaż na złoto przez 6–7 minut.",
        "Pokrój awokado w plasterki, a pomidora w kostkę; opłucz fasolę i kukurydzę.",
        "Ułóż w miskach ciepły ryż, a na nim sekcjami kurczaka, fasolę, kukurydzę, awokado, pomidora i kleks śmietany."
      ),
      stepsUk = listOf(
        "Відваріть рис і заправте його соком половини лайма.",
        "Наріжте куряче філе кубиками, приправте сіллю й перцем та обсмажте до золотистості 6–7 хвилин.",
        "Наріжте стигле авокадо скибочками, а помідор — кубиками; промийте квасолю й кукурудзу.",
        "Викладіть у глибокі миски теплий рис, а зверху секторами — курку, квасолю, кукурудзу, авокадо, томати й ложку сметани."
      )
    ),
    Recipe(
      id = "rec_mx_fajitas",
      titlePl = "Soczyste fajitas z kurczakiem i kolorową papryką w tortilli",
      titleUk = "Курячі фахітас із солодким перцем і цибулею в тортильї",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 22,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_mx_fajitas.webp",
      ingredients = listOf(
        ri("chicken_fillet", 450.0, UnitCode.GRAM),
        ri("bell_pepper", 2.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("tortilla", 4.0, UnitCode.PCS),
        ri("sour_cream", 80.0, UnitCode.GRAM),
        ri("lime", 1.0, UnitCode.PCS),
        ri("oil", 25.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój pierś z kurczaka, papryki oraz cebulę w równe podłużne paski.",
        "Rozgrzej mocno olej na szerokiej patelni i smaż kurczaka przez 5 minut na dużym ogniu.",
        "Dorzuć paski papryki i cebuli, posól, popieprz i smaż razem jeszcze 5 minut, by warzywa lekko się przypiekły, ale zostały chrupiące.",
        "Skrop sokiem z limonki i zawijaj gorący farsz w ciepłe tortille z dodatkiem śmietany."
      ),
      stepsUk = listOf(
        "Наріжте куряче філе, солодкий перець і цибулю довгими смужками однакової товщини.",
        "Добре розігрійте олію на широкій пательні й обсмажте курку на сильному вогні 5 хвилин.",
        "Додайте перець і цибулю, посоліть, поперчіть та смажте ще 5 хвилин, щоб овочі підрум'янилися, але зберегли легкий хрускіт.",
        "Збризніть соком лайма й подавайте гарячими в теплих тортильях зі сметаною."
      )
    ),
    Recipe(
      id = "rec_mx_huevos_rancheros",
      titlePl = "Meksykańskie śniadanie Huevos Rancheros na tortilli z fasolą",
      titleUk = "Мексиканський сніданок Уевос Ранчерос на тортильї з квасолею",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_mx_huevos_rancheros.webp",
      ingredients = listOf(
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("eggs", 4.0, UnitCode.PCS),
        ri("canned_beans", 200.0, UnitCode.GRAM),
        ri("tomato_passata", 150.0, UnitCode.GRAM),
        ri("avocado", 1.0, UnitCode.PCS),
        ri("hard_cheese", 40.0, UnitCode.GRAM),
        ri("oil", 15.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Podgrzej na małej patelni passatę pomidorową z odsączoną fasolą przez 4 minuty, doprawiając solą i pieprzem.",
        "Opiecz krótko tortille na suchej patelni, a następnie usmaż na oleju 4 jajka sadzone z płynnym żółtkiem.",
        "Ułóż na ciepłych tortillach porcję gorącej fasoli w sosie, jajka sadzone, plasterki awokado i starty ser."
      ),
      stepsUk = listOf(
        "Прогрійте на сковороді томатну пасату з промитою червоною квасолею 4 хвилини, приправивши сіллю та перцем.",
        "Підрум'яньте тортильї на сухій сковороді, а потім підсмажте на олії 4 яйця з рідким жовтком.",
        "Викладіть на теплі тортильї гарячу квасолю в томатному соусі, зверху яйця, скибочки авокадо та тертий сир."
      )
    ),
    Recipe(
      id = "rec_mx_guacamole_toast",
      titlePl = "Domowe guacamole z limonką i pomidorem na chrupiących grzankach",
      titleUk = "Справжній гуакамоле з лаймом і томатами на хрустких тостах",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 10,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_mx_guacamole_toast.webp",
      ingredients = listOf(
        ri("avocado", 2.0, UnitCode.PCS),
        ri("tomatoes", 1.0, UnitCode.PCS),
        ri("lime", 1.0, UnitCode.PCS),
        ri("onion", 0.5, UnitCode.PCS),
        ri("herbs", 15.0, UnitCode.GRAM),
        ri("bread", 4.0, UnitCode.SLICE),
        ri("salt", 2.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Przekrój dojrzałe awokado, wyjmij miąższ do miski i rozgnieć widelcem z sokiem z limonki oraz solą.",
        "Dodaj bardzo drobno pokrojonego pomidora, posiekaną cebulę oraz świeżą kolendrę lub natkę.",
        "Podawaj od razu na świeżo opieczonych, chrupiących grzankach."
      ),
      stepsUk = listOf(
        "Розріжте стиглі авокадо, вийміть м'якоть у миску й розімніть виделкою зі свіжим соком лайма та сіллю.",
        "Вмішайте дрібно нарізаний помідор, посічену цибулю та зелень кінзи або петрушки.",
        "Подавайте одразу на гарячих хрустких грінках."
      )
    ),
    Recipe(
      id = "rec_mx_tortilla_soup",
      titlePl = "Rozgrzewająca meksykańska zupa pomidorowa z kurczakiem i paskami tortilli",
      titleUk = "Пряний мексиканський томатний суп із куркою та хрусткою тортильєю",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_mx_tortilla_soup.webp",
      ingredients = listOf(
        ri("chicken_fillet", 350.0, UnitCode.GRAM),
        ri("tomato_passata", 450.0, UnitCode.GRAM),
        ri("canned_beans", 240.0, UnitCode.GRAM),
        ri("corn", 150.0, UnitCode.GRAM),
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("avocado", 1.0, UnitCode.PCS),
        ri("oil", 20.0, UnitCode.MILLILITER)
      ),
      stepsPl = listOf(
        "Pokrój tortille w cienkie paski i opiecz na łyżce oleju przez 3 minuty na chrupiące chipsy; odłóż na talerz.",
        "W garnku podsmaż pokrojonego w kostkę kurczaka z cebulą przez 6 minut.",
        "Wlej passatę pomidorową oraz 800 ml gorącej wody, dodaj fasolę i kukurydzę, gotuj 12 minut.",
        "Podawaj zupę z kostką świeżego awokado i chrupiącymi paskami tortilli na wierzchu."
      ),
      stepsUk = listOf(
        "Наріжте тортильї тонкими смужками й підсмажте з краплею олії 3 хвилини до золотистого хрускоту; відкладіть.",
        "У каструлі обсмажте кубики курячого філе з цибулею протягом 6 хвилин.",
        "Влийте томатну пасату та 800 мл гарячої води, додайте промиту квасолю й кукурудзу та варіть 12 хвилин.",
        "Розлийте суп по тарілках і прикрасьте кубиками авокадо та хрусткими смужками тортильї."
      )
    ),
    Recipe(
      id = "rec_mx_breakfast_burrito",
      titlePl = "Śniadaniowe burrito z jajecznicą, boczkiem, serem i awokado",
      titleUk = "Ситне сніданкове буріто з яєчнею, беконом, сиром і авокадо",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 15,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_mx_breakfast_burrito.webp",
      ingredients = listOf(
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("eggs", 4.0, UnitCode.PCS),
        ri("bacon_ham", 100.0, UnitCode.GRAM),
        ri("hard_cheese", 60.0, UnitCode.GRAM),
        ri("avocado", 1.0, UnitCode.PCS),
        ri("tomatoes", 1.0, UnitCode.PCS)
      ),
      stepsPl = listOf(
        "Podsmaż pokrojony boczek na chrupko, zmniejsz ogień, wbij roztrzepane jajka i usmaż kremową jajecznicę.",
        "Na środku każdej tortilli ułóż jajecznicę z boczkiem, starty ser, plasterki awokado oraz kostkę pomidora.",
        "Zwiń ciasno boki do środka w burrito i opiecz przez 2 minuty złączeniem do dołu na suchej patelni."
      ),
      stepsUk = listOf(
        "Підсмажте нарізаний бекон до хрускоту, зменшіть вогонь, влийте збиті яйця та приготуйте ніжний скрембл.",
        "По центру кожної тортильї викладіть гарячу яєчню з беконом, тертий сир, скибочки авокадо й кубики томатів.",
        "Щільно підгорніть краї конвертом у буріто та підрум'яньте на сухій сковороді 2 хвилини швом донизу."
      )
    ),
    Recipe(
      id = "rec_mx_corn_bean_salad",
      titlePl = "Kolorowa sałatka meksykańska z kukurydzą, fasolą, papryką i limonką",
      titleUk = "Яскравий мексиканський салат із кукурудзою, квасолею та лаймом",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.MEXICAN.id,
      timeMinutes = 10,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_mx_corn_bean_salad.webp",
      ingredients = listOf(
        ri("canned_beans", 240.0, UnitCode.GRAM),
        ri("corn", 200.0, UnitCode.GRAM),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("avocado", 1.0, UnitCode.PCS),
        ri("lime", 1.0, UnitCode.PCS),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("herbs", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Opłucz na sitku czerwoną fasolę oraz kukurydzę i dokładnie odsącz.",
        "Pokrój paprykę, pomidory i awokado w równą kostkę.",
        "Wymieszaj wszystkie składniki z sokiem z limonki, oliwą, posiekaną zieleniną i szczyptą soli."
      ),
      stepsUk = listOf(
        "Промийте на ситі консервовану квасолю й кукурудзу та дайте стекти рідині.",
        "Наріжте солодкий перець, помідори та авокадо охайними кубиками.",
        "Заправте салат свіжим соком лайма, олією, дрібно посіченою зеленню та сіллю."
      )
    ),

    // ==================== СЕРЕДЗЕМНОМОРСЬКА КУХНЯ ====================
    Recipe(
      id = "rec_md_greek_salad",
      titlePl = "Klasyczna sałatka grecka Horiatiki z fetą i oliwkami",
      titleUk = "Класичний грецький салат Хоріатікі з фетою та оливками",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 10,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_md_greek_salad.webp",
      ingredients = listOf(
        ri("tomatoes", 3.0, UnitCode.PCS),
        ri("cucumber", 2.0, UnitCode.PCS),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("feta_cheese", 150.0, UnitCode.GRAM),
        ri("olives", 80.0, UnitCode.GRAM),
        ri("onion", 0.5, UnitCode.PCS),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("lemon", 0.5, UnitCode.PCS)
      ),
      stepsPl = listOf(
        "Pokrój pomidory, ogórki i paprykę w większą kostkę, a cebulę w bardzo cienkie półplasterki.",
        "Przełóż warzywa do miski, dorzuć całe oliwki i skrop oliwą wymieszaną z sokiem z cytryny.",
        "Na wierzchu ułóż gruby plaster lub większe kostki sera feta i oprósz czarnym pieprzem."
      ),
      stepsUk = listOf(
        "Наріжте помідори, огірки й солодкий перець крупними шматочками, а цибулю — тонкими півкільцями.",
        "Складіть овочі в салатник, додайте оливки та полийте олією з лимонним соком.",
        "Зверху викладіть великі кубики або цілу скибку сиру фета та приправте чорним перцем."
      )
    ),
    Recipe(
      id = "rec_md_shakshuka",
      titlePl = "Aromatyczna szakszuka — jajka w sosie z pomidorów i papryki",
      titleUk = "Ароматна шакшука (яйця в соусі зі стиглих томатів і перцю)",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 20,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_md_shakshuka.webp",
      ingredients = listOf(
        ri("eggs", 4.0, UnitCode.PCS),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("bell_pepper", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("feta_cheese", 60.0, UnitCode.GRAM),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("herbs", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Na średniej patelni zeszklij pokrojoną w kostkę cebulę oraz paprykę na oliwie przez 6 minut, dodaj posiekany czosnek.",
        "Wlej krojone pomidory z puszki, posól i gotuj bez przykrycia przez 6 minut, aż sos zgęstnieje.",
        "Zrób łyżką 4 wgłębienia, wbij jajka, posyp pokruszoną fetą i duś pod przykryciem 4–5 minut do ścięcia białek.",
        "Posyp świeżą natką pietruszki i podawaj z pieczywem."
      ),
      stepsUk = listOf(
        "На пательні обсмажте дрібні кубики цибулі й солодкого перцю на олії протягом 6 хвилин, додайте подрібнений часник.",
        "Влийте консервовані томати у власному соку, підсоліть і уваріть без кришки 6 хвилин до густого соусу.",
        "Зробіть ложкою 4 лунки, акуратно вбийте яйця, посипте крихтами фети й накрийте кришкою на 4–5 хвилин (білок схопиться, а жовток лишиться ніжним).",
        "Посипте свіжою зеленню та подавайте гарячою."
      )
    ),
    Recipe(
      id = "rec_md_baked_salmon",
      titlePl = "Pieczony łosoś śródziemnomorski z cytryną, cukinią i pomidorami",
      titleUk = "Запечений лосось по-середземноморськи з лимоном і цукіні",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 25,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_md_baked_salmon.webp",
      ingredients = listOf(
        ri("salmon_fish", 300.0, UnitCode.GRAM),
        ri("zucchini", 1.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 25.0, UnitCode.MILLILITER),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Rozgrzej piekarnik do 200°C. Pokrój cukinię w półplasterki, a pomidory w ćwiartki i wymieszaj w naczyniu żaroodpornym z oliwą, czosnkiem i solą.",
        "Ułóż na warzywach porcje łososia, skrop sokiem z połowy cytryny i obłóż plasterkami drugiej połowy.",
        "Piecz bez przykrycia przez 16–18 minut, aż ryba będzie soczysta i delikatna."
      ),
      stepsUk = listOf(
        "Розігрійте духовку до 200°C. Наріжте цукіні півкружальцями, а помідори часточками та перемішайте у формі з олією, часником і сіллю.",
        "Викладіть зверху філе лосося, збризніть соком половини лимона та прикрасьте тонкими кружальцями другої половини.",
        "Запікайте 16–18 хвилин до ніжної та соковитої текстури риби."
      )
    ),
    Recipe(
      id = "rec_md_chickpea_bowl",
      titlePl = "Śródziemnomorska miska z ciecierzycą, fetą, ogórkiem i cytryną",
      titleUk = "Середземноморський боул із нутом, фетою, огірком і лимоном",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 10,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_md_chickpea_bowl.webp",
      ingredients = listOf(
        ri("chickpeas", 400.0, UnitCode.GRAM),
        ri("feta_cheese", 100.0, UnitCode.GRAM),
        ri("cucumber", 1.0, UnitCode.PCS),
        ri("tomatoes", 2.0, UnitCode.PCS),
        ri("olives", 60.0, UnitCode.GRAM),
        ri("lemon", 0.5, UnitCode.PCS),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("herbs", 20.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Opłucz ciecierzycę z puszki pod zimną wodą i dokładnie odsącz.",
        "Pokrój ogórka i pomidory w kostkę, posiekaj świeżą natkę pietruszki.",
        "Połącz wszystko w misce z oliwkami, pokruszoną fetą, oliwą i sokiem z cytryny."
      ),
      stepsUk = listOf(
        "Промийте консервований нут холодною водою на ситі та дайте стекти.",
        "Наріжте свіжий огірок і помідори кубиками, посічіть пучок петрушки.",
        "Змішайте у великій мисці нут, овочі, оливки й розкришену фету та заправте олією і лимонним соком."
      )
    ),
    Recipe(
      id = "rec_md_tuna_pasta",
      titlePl = "Makaron śródziemnomorski z tuńczykiem, oliwkami i pomidorami",
      titleUk = "Середземноморська паста з тунцем, оливками та томатами",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 18,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_md_tuna_pasta.webp",
      ingredients = listOf(
        ri("pasta", 250.0, UnitCode.GRAM),
        ri("tuna_canned", 160.0, UnitCode.GRAM),
        ri("canned_tomatoes", 400.0, UnitCode.GRAM),
        ri("olives", 70.0, UnitCode.GRAM),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 20.0, UnitCode.MILLILITER),
        ri("herbs", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Ugotuj makaron al dente w osolonej wodzie.",
        "Na patelni podsmaż czosnek na oliwie przez minutę, wlej krojone pomidory oraz przekrojone oliwki i duś 7 minut.",
        "Dodaj odsączonego tuńczyka w kawałkach, podgrzej minutę, wymieszaj z makaronem i posyp natką pietruszki."
      ),
      stepsUk = listOf(
        "Відваріть пасту до стану al dente у підсоленій воді.",
        "На сковороді прогрійте часник на олії 1 хвилину, додайте томати у власному соку й половинки оливок і тушкуйте 7 хвилин.",
        "Додайте шматочки консервованого тунця, прогрійте 1 хвилину, з'єднайте з гарячою пастою та посипте петрушкою."
      )
    ),
    Recipe(
      id = "rec_md_lemon_herb_chicken",
      titlePl = "Soczysty kurczak cytrynowo-czosnkowy z pieczonymi ziemniakami",
      titleUk = "Соковита лимонно-часникова курка із запеченою картоплею",
      categoryId = RecipeCategory.LUNCH_DINNER.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 40,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_md_lemon_herb_chicken.webp",
      ingredients = listOf(
        ri("chicken_fillet", 500.0, UnitCode.GRAM),
        ri("potatoes", 750.0, UnitCode.GRAM),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("garlic", 2.0, UnitCode.CLOVE),
        ri("oil", 35.0, UnitCode.MILLILITER),
        ri("herbs", 20.0, UnitCode.GRAM),
        ri("salt", 5.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Rozgrzej piekarnik do 200°C. Pokrój ziemniaki w łódeczki, wymieszaj na blasze z połową oliwy i solą i piecz najpierw same ziemniaki przez 15 minut.",
        "Wymieszaj resztę oliwy z sokiem z cytryny, przeciśniętym czosnkiem, solą oraz pieprzem i obtocz w marynacie filety z kurczaka.",
        "Ułóż kurczaka obok podpieczonych ziemniaków i piecz razem jeszcze przez 20 minut na złoty kolor; posyp zieleniną."
      ),
      stepsUk = listOf(
        "Розігрійте духовку до 200°C. Наріжте картоплю часточками, змішайте з половиною олії та сіллю і запікайте спочатку саму картоплю 15 хвилин.",
        "Змішайте решту олії з лимонним соком, подрібненим часником, сіллю й перцем та замаринуйте куряче філе.",
        "Викладіть філе на деко поруч із картоплею та запікайте разом ще 20 хвилин до рум'яної скоринки; перед подачею посипте зеленню."
      )
    ),
    Recipe(
      id = "rec_md_hummus_plate",
      titlePl = "Domowy aksamitny hummus z ciecierzycy ze świeżymi warzywami",
      titleUk = "Домашній оксамитовий хумус із нуту зі свіжими овочами",
      categoryId = RecipeCategory.SNACK.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 10,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_md_hummus_plate.webp",
      ingredients = listOf(
        ri("chickpeas", 400.0, UnitCode.GRAM),
        ri("lemon", 1.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("oil", 40.0, UnitCode.MILLILITER),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("cucumber", 1.0, UnitCode.PCS),
        ri("salt", 3.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Odsącz ciecierzycę z puszki, zachowując 4 łyżki zalewy (aquafaby).",
        "Zblenduj ciecierzycę z sokiem z cytryny, czosnkiem, 3 łyżkami oliwy, solą oraz zachowaną zalewą przez 2 minuty na puszysty krem.",
        "Wyłóż na talerz, skrop pozostałą oliwą i podawaj ze słupkami chrupiącej marchewki i ogórka."
      ),
      stepsUk = listOf(
        "Відцідіть консервований нут, зберігши 4 столові ложки рідини з банки.",
        "Збийте блендером нут із лимонним соком, зубчиком часнику, 3 ложками олії, сіллю та збереженою рідиною протягом 2 хвилин у повітряний крем.",
        "Викладіть хумус хвилями на тарілку, полийте краплею олії та подавайте з хрусткими паличками моркви й огірка."
      )
    ),
    Recipe(
      id = "rec_md_spanish_tortilla",
      titlePl = "Hiszpańska Tortilla de patatas (omlet z ziemniakami i cebulą)",
      titleUk = "Іспанська тортилья де пататас (омлет із картоплею та цибулею)",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 30,
      baseServings = 3,
      imageUrl = "asset:///recipes/rec_md_spanish_tortilla.webp",
      ingredients = listOf(
        ri("potatoes", 500.0, UnitCode.GRAM),
        ri("eggs", 5.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("oil", 50.0, UnitCode.MILLILITER),
        ri("salt", 4.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Obierz ziemniaki i pokrój w cienkie plasterki (3 mm), a cebulę w piórka.",
        "Duś ziemniaki z cebulą w oleju na średnio-małym ogniu pod przykryciem przez 15 minut, aż zmiękną bez mocnego brązowienia.",
        "Przełóż ciepłe warzywa łyżką cedzakową do miski z roztrzepanymi i osolonymi jajkami, wymieszaj.",
        "Wylej masę z powrotem na małą patelnię, smaż 5 minut na małym ogniu, odwróć za pomocą talerza i dopiecz drugie 3 minuty."
      ),
      stepsUk = listOf(
        "Очистіть картоплю та наріжте тонкими скибочками (близько 3 мм), а цибулю — півкільцями.",
        "Томіть картоплю з цибулею в олії на помірно-слабкому вогні під кришкою 15 хвилин до м'якості (без сильного засмажування).",
        "Перекладіть теплі овочі шумівкою у миску до збитих підсолених яєць і перемішайте.",
        "Вилийте суміш на сковороду, готуйте на малому вогні 5 хвилин, переверніть за допомогою пласкої тарілки й підрум'яньте ще 3 хвилини."
      )
    ),
    Recipe(
      id = "rec_md_pumpkin_cream_soup",
      titlePl = "Aksamitna zupa krem z dyni ze śmietanką i imbirem",
      titleUk = "Оксамитовий крем-суп із гарбуза з вершками та імбиром",
      categoryId = RecipeCategory.SOUP.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 30,
      baseServings = 4,
      imageUrl = "asset:///recipes/rec_md_pumpkin_cream_soup.webp",
      ingredients = listOf(
        ri("pumpkin", 600.0, UnitCode.GRAM),
        ri("potatoes", 250.0, UnitCode.GRAM),
        ri("carrot", 1.0, UnitCode.PCS),
        ri("onion", 1.0, UnitCode.PCS),
        ri("ginger", 15.0, UnitCode.GRAM),
        ri("cream_30", 120.0, UnitCode.MILLILITER),
        ri("butter", 25.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "W garnku zeszklij posiekaną cebulę oraz starty imbir na maśle przez 4 minuty.",
        "Wrzuć pokrojoną w kostkę dynię, ziemniaki oraz marchewkę, wlej 700 ml gorącej osolonej wody.",
        "Gotuj pod przykryciem przez 18–20 minut, aż wszystkie warzywa będą miękkie.",
        "Zblenduj zupę na idealnie gładki krem, wlej śmietankę i podgrzej przez minutę."
      ),
      stepsUk = listOf(
        "У каструлі пасеруйте дрібну цибулю та натертий імбир на вершковому маслі протягом 4 хвилин.",
        "Додайте нарізані кубиками гарбуз, картоплю й моркву та залийте 700 мл гарячої підсоленої води.",
        "Варіть під кришкою 18–20 хвилин до повної м'якості овочів.",
        "Перебийте блендером у шовковистий крем, влийте теплі вершки та прогрійте ще 1 хвилину."
      )
    ),
    Recipe(
      id = "rec_md_spinach_feta_wrap",
      titlePl = "Chrupiący placek z patelni ze szpinakiem, fetą i jajkiem",
      titleUk = "Хрусткий конвертик на пательні зі шпинатом, фетою та яйцем",
      categoryId = RecipeCategory.BREAKFAST.id,
      cuisineId = RecipeCuisine.MEDITERRANEAN.id,
      timeMinutes = 12,
      baseServings = 2,
      imageUrl = "asset:///recipes/rec_md_spinach_feta_wrap.webp",
      ingredients = listOf(
        ri("tortilla", 2.0, UnitCode.PCS),
        ri("spinach", 120.0, UnitCode.GRAM),
        ri("feta_cheese", 100.0, UnitCode.GRAM),
        ri("eggs", 2.0, UnitCode.PCS),
        ri("garlic", 1.0, UnitCode.CLOVE),
        ri("butter", 15.0, UnitCode.GRAM)
      ),
      stepsPl = listOf(
        "Na maśle podduś liście szpinaku z posiekanym czosnkiem przez 1,5 minuty, wbij jajka, wymieszaj i zdejmij z ognia, gdy lekko się zetną.",
        "Wymieszaj ciepły szpinak z pokruszoną fetą.",
        "Nałóż nadzienie na środek tortilli, złóż w kwadratowe koperty i opiecz na suchej patelni po 2 minuty z każdej strony na chrupko."
      ),
      stepsUk = listOf(
        "На вершковому маслі припустіть листя шпинату з часником 1,5 хвилини, вбийте яйця, перемішайте й зніміть із вогню, щойно вони ніжно схопляться.",
        "Додайте до теплого шпинату розкришений сир фета.",
        "Викладіть начинку на центр тортильї або лаваша, складіть конвертиками й обсмажте на сухій сковороді по 2 хвилини з кожного боку до золотистого хрускоту."
      )
    )
  )
}
