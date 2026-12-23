package pl.spizarnia.app.data

import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode

/**
 * Fresh produce, sweets/snacks, drinks and household essentials that round out the full Polish
 * supermarket assortment. Split from [ExtendedCatalogFood] purely for readability; both are merged
 * into [ExtendedCatalog.ingredients], which in turn feeds [SeedCatalog.ingredients].
 *
 * This object must never read [SeedCatalog] or [ExtendedCatalog]: it only supplies data to them.
 */
object ExtendedCatalogHome {

  val ingredients: List<CanonicalIngredient> = listOf(
    // VEG_FRUIT
    CanonicalIngredient(
      "sweet_potato", "Bataty", "Батат",
      listOf("batat słodki ziemniak", "батат"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 800.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "cherry_tomatoes", "Pomidorki koktajlowe", "Помідори чері",
      listOf("pomidory cherry", "pomidorki cherry", "чері помідори", "томати чері"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 250.0, referencePackPricePln = 7.49
    ),
    CanonicalIngredient(
      "shallots", "Szalotka", "Шалот",
      listOf("szalotki cebulki", "шалот"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "spring_onion", "Dymka (cebula szczypiorkowa)", "Зелена цибуля (димка)",
      listOf("cebula dymka pęczek", "пучок зеленої цибулі"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 5.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "sorrel", "Szczaw", "Щавель",
      listOf("szczaw świeży", "liście szczawiu", "щавель свіжий"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 100.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "beet_greens", "Botwina", "Бурячиння",
      listOf("botwinka", "młode buraki z liśćmi", "бадилля буряка", "молодий буряк з бадиллям"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "chinese_cabbage", "Kapusta pekińska", "Пекінська капуста",
      listOf("kapusta pekińska", "pekinka", "kapusta chińska", "пекінка"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 1000.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "leek_vegetable", "Por", "Порей",
      listOf("por warzywny pęczek", "цибуля-порей"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "celery_stalk", "Seler naciowy", "Селера черешкова",
      listOf("seler naciowy pęczek", "селера черешкова"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 400.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "celeriac", "Seler korzeniowy", "Коренева селера",
      listOf("bulwa selera korzeniowego", "коренева селера"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "parsley_root", "Pietruszka korzeń", "Корінь петрушки",
      listOf("korzeń pietruszki pęczek", "корінь петрушки"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 150.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "parsnip_root", "Pasternak", "Пастернак",
      listOf("pasternak korzeń", "пастернак"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 300.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "eggplant_vegetable", "Bakłażan", "Баклажан",
      listOf("bakłażan fioletowy", "баклажан"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "squash_pattypan", "Patison (kabaczek patison)", "Патисон",
      listOf("patison warzywny", "патисон"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "asparagus_vegetable", "Szparagi", "Спаржа",
      listOf("szparagi zielone pęczek", "спаржа зелена"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "green_beans_fresh", "Fasolka szparagowa świeża", "Свіжа стручкова квасоля",
      listOf("fasolka szparagowa zielona świeża", "свіжа стручкова квасоля"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 400.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "brussels_sprouts", "Brukselka", "Брюссельська капуста",
      listOf("brukselka świeża", "брюссельська капуста"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 400.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "red_cabbage", "Kapusta czerwona", "Червона капуста",
      listOf("kapusta czerwona głowa", "червона капуста"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "savoy_cabbage", "Kapusta włoska (savoy)", "Савойська капуста",
      listOf("kapusta włoska głowa", "савойська капуста"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "romaine_lettuce", "Sałata rzymska", "Салат ромен",
      listOf("sałata rzymska głowa", "салат ромен"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "salad_mix", "Mix sałat", "Салатний мікс",
      listOf("mieszanka sałat mix", "салатний мікс"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 150.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "pickled_gherkins", "Korniszony", "Корнішони",
      listOf("korniszony małe ogórki", "корнішони"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 300.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "fresh_basil_plant", "Bazylia świeża", "Свіжий базилік",
      listOf("bazylia świeża doniczka", "свіжий базилік"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 20.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "fresh_cilantro", "Kolendra świeża", "Свіжа кінза",
      listOf("kolendra świeża pęczek", "свіжа кінза"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 20.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "fresh_mint", "Mięta świeża", "Свіжа м'ята",
      listOf("mięta świeża pęczek", "свіжа м'ята"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 20.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "brown_champignons", "Pieczarki brązowe (Portobello)", "Коричневі печериці",
      listOf("pieczarki brązowe portobello", "коричневі печериці портобело"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 400.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "oyster_mushrooms", "Boczniaki", "Гливи",
      listOf("boczniaki świeże", "гливи"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 300.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "chanterelle_mushrooms", "Kurki (grzyby)", "Лисички",
      listOf("kurki leśne świeże", "лисички"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 250.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "dried_forest_mushrooms", "Grzyby suszone leśne", "Сушені лісові гриби",
      listOf("grzyby suszone borowiki", "сушені лісові гриби"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 50.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "fennel_bulb", "Fenkuł", "Фенхель",
      listOf("fenkuł bulwa", "фенхель"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "artichoke_vegetable", "Karczoch", "Артишок",
      listOf("karczoch świeży", "артишок"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "mango_fruit", "Mango", "Манго",
      listOf("mango dojrzałe", "манго"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "pomegranate_fruit", "Granat", "Гранат",
      listOf("owoc granatu", "гранат"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "grapefruit_fruit", "Grejpfrut", "Грейпфрут",
      listOf("grejpfrut różowy", "грейпфрут"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "pomelo_fruit", "Pomelo", "Помело",
      listOf("pomelo owoc", "помело"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "apricot_fresh", "Morele świeże", "Свіжі абрикоси",
      listOf("morele świeże dojrzałe", "свіжі абрикоси"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "sweet_cherries", "Czereśnie", "Черешня",
      listOf("czereśnie świeże", "черешня"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "sour_cherries", "Wiśnie", "Вишня",
      listOf("wiśnie świeże", "вишня"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "blackberries_fresh", "Jeżyny", "Ожина",
      listOf("jeżyny świeże", "ожина"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 200.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "currants_fruit", "Porzeczki", "Смородина",
      listOf("czerwone porzeczki świeże", "смородина"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 300.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "papaya_fruit", "Papaja", "Папая",
      listOf("papaja dojrzała", "папая"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "persimmon_fruit", "Kaki (persymona)", "Хурма",
      listOf("owoc kaki", "хурма"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 3.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "figs_fresh", "Figi świeże", "Свіжий інжир",
      listOf("figi świeże dojrzałe", "свіжий інжир"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 250.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "green_grapes", "Winogrona białe/zielone", "Білий/зелений виноград",
      listOf("winogrona białe bezpestkowe", "білий виноград без кісточок"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "red_grapes", "Winogrona czerwone", "Червоний виноград",
      listOf("winogrona czerwone bezpestkowe", "червоний виноград без кісточок"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 9.99
    ),
    // SWEETS_SNACKS
    CanonicalIngredient(
      "milk_chocolate", "Czekolada mleczna", "Молочний шоколад",
      listOf("tabliczka czekolady mlecznej", "молочний шоколад"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 100.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "dark_chocolate", "Czekolada gorzka", "Чорний шоколад",
      listOf("tabliczka czekolady gorzkiej", "чорний шоколад"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 100.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "white_chocolate", "Czekolada biała", "Білий шоколад",
      listOf("tabliczka czekolady białej", "білий шоколад"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 100.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "chocolate_with_nuts", "Czekolada z orzechami", "Шоколад з горіхами",
      listOf("czekolada mleczna z orzechami", "шоколад з горіхами"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 100.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "chocolate_bar_snack", "Baton czekoladowy", "Шоколадний батончик",
      listOf("baton czekoladowy nadziewany", "шоколадний батончик"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 50.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "protein_bar", "Baton proteinowy", "Протеїновий батончик",
      listOf("baton proteinowy wysokobiałkowy", "протеїновий батончик"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 50.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "muesli_bar", "Baton musli", "Мюслі батончик",
      listOf("baton zbożowy musli", "мюслі батончик"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 35.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "lady_fingers", "Biszkopty", "Печиво савоярді",
      listOf("biszkopty podłużne", "savoiardi", "савоярді", "бісквітне печиво"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "chocolate_wafers", "Wafelki w czekoladzie", "Вафлі в шоколаді",
      listOf("wafelki czekoladowe nadziewane", "вафлі в шоколаді"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 46.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "butter_biscuits", "Herbatniki maślane", "Вершкове печиво",
      listOf("herbatniki maślane kruche", "вершкове печиво"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "chocolate_chip_cookies", "Ciastka z kawałkami czekolady", "Печиво з шоколадною крихтою",
      listOf("ciastka czekoladowe kruche", "печиво з шоколадною крихтою"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "sandwich_cookies", "Ciastka z kremem", "Печиво з кремом",
      listOf("ciastka kakaowe z kremem", "печиво з кремом"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 176.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "jaffa_cakes", "Delicje (herbatniki w polewie)", "Делісьє (бісквіт у желе й шоколаді)",
      listOf("herbatniki w czekoladzie z galaretką", "делісьє бісквіти"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 147.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "gingerbread_cookies", "Pierniki", "Пряники",
      listOf("pierniki z nadzieniem", "пряники"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "ptasie_mleczko", "Ptasie mleczko", "Пташине молоко",
      listOf("cukierki ptasie mleczko", "цукерки пташине молоко"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 380.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "pralines_boxed", "Bombonierka / praliny", "Асорті цукерок (бонбоньєрка)",
      listOf("praliny w pudełku", "асорті цукерок бонбоньєрка"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "gummy_bears", "Żelki", "Желейні цукерки",
      listOf("żelki owocowe miśki", "желейні цукерки-ведмедики"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "marshmallows_sweet", "Pianki marshmallow", "Маршмелоу",
      listOf("pianki cukrowe marshmallow", "маршмелоу"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "hard_candies", "Cukierki twarde / lizaki", "Тверді цукерки / льодяники",
      listOf("cukierki owocowe twarde", "тверді цукерки"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "chewing_gum", "Guma do żucia", "Жувальна гумка",
      listOf("guma do żucia miętowa", "жувальна гумка"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 15.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "halva_sweet", "Chałwa", "Халва",
      listOf("chałwa waniliowa", "халва"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "sesame_snaps", "Sezamki", "Сезамки",
      listOf("sezamki chrupiące", "сезамки"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 50.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "potato_chips_salted", "Chipsy solone", "Солоні чіпси",
      listOf("chipsy ziemniaczane solone", "солоні чіпси"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "potato_chips_paprika", "Chipsy paprykowe/serowe", "Чіпси паприка/сир",
      listOf("chipsy o smaku paprykowym", "чіпси зі смаком паприки"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "tortilla_chips", "Nachosy (chipsy tortilla)", "Начос (тортилья чіпси)",
      listOf("chipsy tortilla nachos", "начос чіпси"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "corn_puffs", "Chrupki kukurydziane", "Кукурудзяні палички",
      listOf("chrupki kukurydziane solone", "кукурудзяні палички"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 110.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "popcorn_snack", "Popcorn", "Попкорн",
      listOf("popcorn słodki/solony", "попкорн"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 100.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "salted_sticks", "Paluszki słone", "Солоні палички",
      listOf("paluszki słone z makiem", "солоні палички"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "pretzels_snack", "Precelki", "Кренделики",
      listOf("precelki solone chrupkie", "кренделики солоні"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 150.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "rice_crisps", "Chrupki ryżowe", "Рисові чіпси",
      listOf("chrupki ryżowe lekkie", "рисові чіпси"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 100.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "crackers", "Krakersy", "Крекери",
      listOf("krakersy solone", "крекери солоні"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 180.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "roasted_peanuts_salted", "Orzeszki ziemne solone prażone", "Солоний смажений арахіс",
      listOf("orzeszki ziemne prażone solone", "солоний смажений арахіс"),
      AisleCategory.SWEETS_SNACKS, UnitCode.GRAM, 200.0, referencePackPricePln = 5.99
    ),
    // DRINKS
    CanonicalIngredient(
      "water_5l", "Woda 5L (baniak)", "Вода 5Л (бутель)",
      listOf("woda źródlana baniak 5l", "вода 5л бутель"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 5000.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "cola_drink", "Cola", "Кола",
      listOf("napój typu cola", "кола"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "cola_zero", "Cola zero / light", "Кола зеро / лайт",
      listOf("cola bez cukru", "кола без цукру"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "orange_soda", "Napój gazowany pomarańczowy", "Апельсиновий газований напій",
      listOf("oranżada pomarańczowa gazowana", "апельсиновий газований напій"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "lemon_lime_soda", "Napój gazowany cytrynowo-limonkowy", "Лимонно-лаймовий газований напій",
      listOf("lemoniada gazowana", "лимонно-лаймовий газований напій"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "tonic_water", "Tonik", "Тонік",
      listOf("woda tonikowa", "тонік"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "iced_tea_drink", "Ice tea", "Айс-ті",
      listOf("herbata mrożona w butelce", "айс-ті напій"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 500.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "tomato_juice", "Sok pomidorowy", "Томатний сік",
      listOf("sok pomidorowy 100%", "томатний сік"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "grapefruit_juice", "Sok grejpfrutowy", "Грейпфрутовий сік",
      listOf("sok grejpfrutowy 100%", "грейпфрутовий сік"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "multivitamin_juice", "Sok multiwitamina", "Мультивітамінний сік",
      listOf("sok wielowitaminowy", "мультивітамінний сік"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "blackcurrant_nectar", "Nektar czarna porzeczka", "Нектар чорна смородина",
      listOf("nektar z czarnej porzeczki", "нектар чорна смородина"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "kids_fruit_drink", "Napój dla dzieci (owocowy)", "Дитячий фруктовий напій",
      listOf("napój owocowy dla dzieci w kartoniku", "дитячий фруктовий напій"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 200.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "smoothie_drink", "Smoothie owocowe", "Фруктове смузі",
      listOf("smoothie owocowo-warzywne", "фруктове смузі"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 250.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "energy_drink", "Napój energetyczny", "Енергетичний напій",
      listOf("energetyk w puszce", "енергетичний напій"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 250.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "isotonic_drink", "Napój izotoniczny", "Ізотонічний напій",
      listOf("izotonik sportowy", "ізотонічний напій"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 750.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "whole_bean_coffee", "Kawa ziarnista", "Кава в зернах",
      listOf("kawa w ziarnach paczka", "кава в зернах"),
      AisleCategory.DRINKS, UnitCode.GRAM, 1000.0, referencePackPricePln = 34.99
    ),
    CanonicalIngredient(
      "coffee_capsules", "Kapsułki do kawy", "Кавові капсули",
      listOf("kapsułki kawowe do ekspresu", "кавові капсули"),
      AisleCategory.DRINKS, UnitCode.PCS, 10.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "grain_coffee", "Kawa zbożowa (Inka)", "Злакова кава",
      listOf("kawa zbożowa rozpuszczalna", "злакова кава"),
      AisleCategory.DRINKS, UnitCode.GRAM, 150.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "earl_grey_tea", "Herbata Earl Grey", "Чай Earl Grey",
      listOf("herbata czarna earl grey", "чай ерл грей"),
      AisleCategory.DRINKS, UnitCode.PCS, 20.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "fruit_tea", "Herbata owocowa", "Фруктовий чай",
      listOf("herbata owocowa ekspresowa", "фруктовий чай"),
      AisleCategory.DRINKS, UnitCode.PCS, 20.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "herbal_tea", "Herbata ziołowa (rumianek/mięta)", "Трав'яний чай",
      listOf("herbata ziołowa rumiankowa", "трав'яний чай"),
      AisleCategory.DRINKS, UnitCode.PCS, 20.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "yerba_mate", "Yerba mate", "Йерба мате",
      listOf("yerba mate suszona", "йерба мате"),
      AisleCategory.DRINKS, UnitCode.GRAM, 250.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "hot_chocolate_drink", "Kakao do picia / gorąca czekolada", "Какао для пиття / гарячий шоколад",
      listOf("kakao do picia słodkie", "какао для пиття"),
      AisleCategory.DRINKS, UnitCode.GRAM, 200.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "kvass_drink", "Kwas chlebowy", "Хлібний квас",
      listOf("kwas chlebowy napój", "хлібний квас"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "non_alcoholic_beer", "Piwo bezalkoholowe 0%", "Безалкогольне пиво 0%",
      listOf("piwo 0% bezalkoholowe", "безалкогольне пиво"),
      AisleCategory.DRINKS, UnitCode.MILLILITER, 500.0, referencePackPricePln = 3.99
    ),
    // HOUSEHOLD
    CanonicalIngredient(
      "toilet_paper", "Papier toaletowy", "Туалетний папір",
      listOf("papier toaletowy 8 rolek", "туалетний папір"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 8.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "moist_toilet_paper", "Papier toaletowy nawilżany", "Вологий туалетний папір",
      listOf("nawilżany papier toaletowy", "вологий туалетний папір"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 42.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "paper_towels", "Ręcznik papierowy", "Паперові рушники",
      listOf("ręczniki papierowe kuchenne", "паперові рушники"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 2.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "facial_tissues", "Chusteczki higieniczne", "Паперові серветки (носові)",
      listOf("chusteczki higieniczne w pudełku", "паперові носові серветки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "wet_wipes", "Chusteczki nawilżane", "Вологі серветки",
      listOf("chusteczki nawilżane uniwersalne", "вологі серветки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 72.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "table_napkins", "Serwetki papierowe", "Паперові серветки столові",
      listOf("serwetki papierowe stołowe", "столові серветки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "aluminum_foil", "Folia aluminiowa", "Алюмінієва фольга",
      listOf("folia aluminiowa w rolce", "алюмінієва фольга"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "baking_parchment", "Papier do pieczenia", "Папір для випічки",
      listOf("papier do pieczenia w rolce", "папір для випічки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "cling_wrap", "Folia spożywcza", "Харчова плівка",
      listOf("folia spożywcza w rolce", "харчова плівка"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "roasting_sleeve", "Rękaw do pieczenia", "Рукав для запікання",
      listOf("rękaw foliowy do pieczenia", "рукав для запікання"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "food_storage_bags", "Woreczki strunowe / śniadaniowe", "Пакети для їжі (зіп-лок)",
      listOf("woreczki strunowe do żywności", "пакети зіп-лок"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "ice_cube_bags", "Torebki do lodu", "Пакети для льоду",
      listOf("torebki na kostki lodu", "пакети для льоду"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "trash_bags_35l", "Worki na śmieci 35L", "Пакети для сміття 35л",
      listOf("worki na śmieci 35 litrów", "пакети для сміття 35л"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "trash_bags_60l", "Worki na śmieci 60L/120L", "Пакети для сміття 60л/120л",
      listOf("worki na śmieci 60 litrów", "пакети для сміття 60л"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "dish_soap", "Płyn do naczyń", "Засіб для миття посуду",
      listOf("płyn do mycia naczyń", "засіб для миття посуду"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 900.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "dishwasher_tablets", "Kapsułki do zmywarki", "Капсули для посудомийки",
      listOf("tabletki do zmywarki", "капсули для посудомийки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "dishwasher_salt", "Sól do zmywarki", "Сіль для посудомийної машини",
      listOf("sól regeneracyjna do zmywarki", "сіль для посудомийки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "dishwasher_rinse_aid", "Nabłyszczacz do zmywarki", "Засіб для полоскання посудомийки",
      listOf("płyn nabłyszczający do zmywarki", "засіб для полоскання посудомийки"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 500.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "kitchen_sponges", "Gąbki do naczyń", "Губки для посуду",
      listOf("gąbki kuchenne do mycia naczyń", "губки для посуду"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "cleaning_cloths", "Ściereczki do czyszczenia", "Серветки для прибирання",
      listOf("ściereczki z mikrofibry", "серветки для прибирання"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "laundry_capsules", "Kapsułki do prania", "Капсули для прання",
      listOf("kapsułki żelowe do prania", "капсули для прання"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 29.99
    ),
    CanonicalIngredient(
      "laundry_liquid", "Płyn do prania", "Гель для прання",
      listOf("żel do prania", "гель для прання"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 1500.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "washing_powder", "Proszek do prania", "Пральний порошок",
      listOf("proszek do prania uniwersalny", "пральний порошок"),
      AisleCategory.HOUSEHOLD, UnitCode.GRAM, 1500.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "fabric_softener", "Płyn do płukania", "Кондиціонер для білизни",
      listOf("płyn do płukania tkanin", "кондиціонер для білизни"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "stain_remover", "Odplamiacz", "Засіб для видалення плям",
      listOf("odplamiacz w płynie", "засіб для видалення плям"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 500.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "colour_catcher_sheets", "Chusteczki łapiące kolor", "Серветки-ловці кольору",
      listOf("chusteczki do prania koloru", "серветки-ловці кольору"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "toilet_cleaner_gel", "Żel do WC", "Гель для унітаза",
      listOf("żel sanitarny do toalety", "гель для унітаза"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 750.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "toilet_rim_block", "Kostka do WC", "Таблетка для унітазу",
      listOf("kostka zawieszka do WC", "таблетка для унітазу"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "bathroom_cleaner", "Płyn do łazienki (odkamieniacz)", "Засіб для ванної (від накипу)",
      listOf("płyn do czyszczenia łazienki", "засіб для ванної кімнати"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 500.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "glass_cleaner", "Płyn do szyb", "Засіб для миття скла",
      listOf("płyn do mycia okien i szyb", "засіб для миття скла"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 500.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "floor_cleaner", "Płyn do podłóg", "Засіб для миття підлоги",
      listOf("płyn do mycia podłóg", "засіб для миття підлоги"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "all_purpose_cleaner", "Płyn uniwersalny do czyszczenia", "Універсальний засіб для чищення",
      listOf("spray uniwersalny do czyszczenia", "універсальний засіб для чищення"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 750.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "hand_soap_liquid", "Mydło w płynie", "Рідке мило",
      listOf("mydło w płynie do rąk", "рідке мило для рук"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 500.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "bar_soap", "Mydło w kostce", "Тверде мило",
      listOf("mydło toaletowe w kostce", "тверде мило"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "shower_gel", "Żel pod prysznic", "Гель для душу",
      listOf("żel pod prysznic nawilżający", "гель для душу"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 400.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "shampoo_bottle", "Szampon do włosów", "Шампунь для волосся",
      listOf("szampon do włosów normalnych", "шампунь для волосся"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 400.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "hair_conditioner", "Odżywka do włosów", "Кондиціонер для волосся",
      listOf("odżywka do włosów nawilżająca", "кондиціонер для волосся"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 400.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "deodorant_stick", "Dezodorant", "Дезодорант",
      listOf("dezodorant antyperspirant", "дезодорант"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 150.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "toothpaste_tube", "Pasta do zębów", "Зубна паста",
      listOf("pasta do zębów z fluorem", "зубна паста"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 75.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "toothbrush_item", "Szczoteczka do zębów", "Зубна щітка",
      listOf("szczoteczka do zębów miękka", "зубна щітка"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "mouthwash", "Płyn do płukania jamy ustnej", "Рідина для полоскання рота",
      listOf("płyn do płukania ust antybakteryjny", "рідина для полоскання рота"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 500.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "cotton_pads", "Płatki kosmetyczne", "Косметичні ватні диски",
      listOf("płatki kosmetyczne okrągłe", "косметичні ватні диски"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "cotton_buds", "Patyczki higieniczne", "Ватні палички",
      listOf("patyczki kosmetyczne higieniczne", "ватні палички"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "shaving_foam", "Pianka do golenia", "Піна для гоління",
      listOf("pianka do golenia męska", "піна для гоління"),
      AisleCategory.HOUSEHOLD, UnitCode.MILLILITER, 250.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "diapers_pack", "Pieluszki jednorazowe", "Одноразові підгузки",
      listOf("pieluchy jednorazowe paczka", "одноразові підгузки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 39.99
    ),
    CanonicalIngredient(
      "sanitary_pads", "Podpaski higieniczne", "Гігієнічні прокладки",
      listOf("podpaski higieniczne nocne", "гігієнічні прокладки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "cat_wet_food", "Karma mokra dla kota", "Вологий корм для кота",
      listOf("karma mokra dla kota w saszetce", "вологий корм для кота"),
      AisleCategory.HOUSEHOLD, UnitCode.GRAM, 85.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "cat_dry_food", "Karma sucha dla kota", "Сухий корм для кота",
      listOf("karma sucha dla kota worek", "сухий корм для кота"),
      AisleCategory.HOUSEHOLD, UnitCode.GRAM, 1500.0, referencePackPricePln = 34.99
    ),
    CanonicalIngredient(
      "cat_litter", "Żwirek dla kota", "Котячий наповнювач",
      listOf("żwirek bentonitowy dla kota", "котячий наповнювач"),
      AisleCategory.HOUSEHOLD, UnitCode.GRAM, 5000.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "dog_food", "Karma dla psa", "Корм для собаки",
      listOf("karma sucha dla psa worek", "корм для собаки"),
      AisleCategory.HOUSEHOLD, UnitCode.GRAM, 3000.0, referencePackPricePln = 29.99
    ),
    CanonicalIngredient(
      "batteries_aa", "Baterie AA/AAA", "Батарейки АА/ААА",
      listOf("baterie alkaliczne AA", "батарейки АА"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 4.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "tealights_matches", "Podgrzewacze / zapałki", "Свічки-таблетки / сірники",
      listOf("podgrzewacze do potraw tealight", "свічки-таблетки"),
      AisleCategory.HOUSEHOLD, UnitCode.PCS, 1.0, referencePackPricePln = 5.99
    ),
  )
}
