package pl.spizarnia.app.data

import pl.spizarnia.app.model.*

object SeedCatalog {

  val stores: List<Store> = listOf(
    Store(
      id = "biedronka",
      name = "Biedronka",
      subtitlePl = "Codziennie niskie ceny · Gazetka tygodnia",
      subtitleUk = "Щоденні низькі ціни · Акції тижня"
    ),
    Store(
      id = "lidl",
      name = "Lidl",
      subtitlePl = "Taniej z Lidl Plus · Oferty tygodniowe",
      subtitleUk = "Вигідніше з Lidl Plus · Пропозиції тижня"
    ),
    Store(
      id = "kaufland",
      name = "Kaufland",
      subtitlePl = "Duży wybór i mocne obniżki",
      subtitleUk = "Великий вибір та знижки тижня"
    ),
    Store(
      id = "auchan",
      name = "Auchan",
      subtitlePl = "Hipermarket · Tanie zakupy rodzinne",
      subtitleUk = "Гіпермаркет · Сімейні закупівлі"
    ),
    Store(
      id = "dino",
      name = "Dino",
      subtitlePl = "Najbliżej domu · Świeże mięso i nabiał",
      subtitleUk = "Поруч із домом · Свіже м'ясо та молочка"
    )
  )

  /** Staples the built-in recipes are written against. Shop-only products live in [ExtendedCatalog]. */
  private val coreIngredients: List<CanonicalIngredient> = listOf(
    // Dairy & Eggs
    CanonicalIngredient("eggs", "Jajka", "Яйця", listOf("jaja", "jajko", "яйце", "курячі яйця", "jaja ściółkowe", "jaja wolny wybieg"), AisleCategory.DAIRY_EGGS, UnitCode.PCS, 10.0, lowStockBaseQty = 3.0, referencePackPricePln = 9.99),
    CanonicalIngredient("milk", "Mleko", "Молоко", listOf("mleko 3.2%", "mleko 2%", "mleko uht", "mleko świeże"), AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, lowStockBaseQty = 350.0, referencePackPricePln = 3.89),
    CanonicalIngredient("butter", "Masło", "Масло вершкове", listOf("masło ekstra", "масло", "вершкове масло", "masło polskie"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, lowStockBaseQty = 60.0, referencePackPricePln = 7.49),
    CanonicalIngredient("twarog", "Twaróg", "Сир кисломолочний", listOf("biały ser", "ser biały", "творог", "білий сир", "twaróg półtłusty", "twaróg chudy"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, lowStockBaseQty = 100.0, referencePackPricePln = 5.29),
    CanonicalIngredient("cottage_cheese", "Serek wiejski", "Зернистий сир", listOf("serek ziarnisty", "cottage cheese", "сир зернистий"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, lowStockBaseQty = 100.0, referencePackPricePln = 3.29),
    CanonicalIngredient("hard_cheese", "Ser żółty", "Сир твердий", listOf("gouda", "ser gouda", "ser edamski", "ser morski", "ser królewski", "ser", "сир"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, lowStockBaseQty = 80.0, referencePackPricePln = 9.99),
    CanonicalIngredient("sour_cream", "Śmietana", "Сметана", listOf("śmietana 18%", "śmietana 12%", "сметана 15%", "сметана 18%"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 330.0, lowStockBaseQty = 100.0, referencePackPricePln = 5.49),
    CanonicalIngredient("cream_30", "Śmietanka 30%", "Вершки", listOf("śmietanka", "śmietanka kremówka", "śmietanka 36%", "вершки"), AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 250.0, lowStockBaseQty = 100.0, referencePackPricePln = 5.99),
    CanonicalIngredient("yogurt", "Jogurt naturalny", "Йогурт", listOf("jogurt", "jogurt grecki", "skyr"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 4.99),
    CanonicalIngredient("kefir", "Kefir / Maślanka", "Кефір", listOf("kefir", "maślanka", "кефір", "маслянка"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 400.0, lowStockBaseQty = 150.0, referencePackPricePln = 3.49),
    CanonicalIngredient("mozzarella", "Mozzarella", "Моцарела", listOf("ser mozzarella"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 125.0, lowStockBaseQty = 60.0, referencePackPricePln = 4.79),
    CanonicalIngredient("parmesan", "Parmezan / Grana Padano", "Пармезан", listOf("parmezan", "grana padano", "parmigiano", "пармезан"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, lowStockBaseQty = 40.0, referencePackPricePln = 11.99),
    CanonicalIngredient("feta_cheese", "Ser feta / sałatkowy", "Сир фета", listOf("feta", "favita", "ser grecki", "ser sałatkowy", "фета", "бринза"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, lowStockBaseQty = 70.0, referencePackPricePln = 6.49),
    CanonicalIngredient("cream_cheese", "Serek śmietankowy", "Крем-сир вершковий", listOf("almette", "philadelphia", "twój smak", "serek kanapkowy", "крем-сир", "філадельфія"), AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, lowStockBaseQty = 50.0, referencePackPricePln = 4.99),

    // Meat, Cold cuts & Fish
    CanonicalIngredient("chicken_fillet", "Pierś z kurczaka", "Куряче філе", listOf("filet z kurczaka", "filet z piersi kurczaka", "kurczak", "філе курки", "курка"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, lowStockBaseQty = 180.0, referencePackPricePln = 13.49),
    CanonicalIngredient("minced_meat", "Mięso mielone", "Фарш", listOf("mielone", "mięso mielone wieprzowe", "фарш свинячо-яловичий"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, lowStockBaseQty = 180.0, referencePackPricePln = 12.49),
    CanonicalIngredient("bacon_ham", "Boczek lub szynka", "Бекон або шинка", listOf("boczek", "szynka", "polędwica", "бекон", "шинка"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 200.0, lowStockBaseQty = 70.0, referencePackPricePln = 8.99),
    CanonicalIngredient("pork_loin", "Schab wieprzowy", "Свинячий биток", listOf("schab", "свинина", "łopatka", "karkówka"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, lowStockBaseQty = 180.0, referencePackPricePln = 13.99),
    CanonicalIngredient("beef_meat", "Wołowina", "Яловичина", listOf("wołowina gulaszowa", "udziec wołowy", "antrykot", "яловичина", "телятина"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, lowStockBaseQty = 180.0, referencePackPricePln = 22.99),
    CanonicalIngredient("sausage", "Kiełbasa", "Ковбаса", listOf("kiełbasa śląska", "biała kiełbasa", "parówki", "kabanosy", "сосиски", "сардельки"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 11.99),
    CanonicalIngredient("salmon_fish", "Łosoś / Ryba", "Лосось / Риба", listOf("łosoś", "filet z dorsza", "ryba", "лосось", "риба"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 250.0, lowStockBaseQty = 100.0, referencePackPricePln = 16.99),
    CanonicalIngredient("tuna_canned", "Tuńczyk w puszce", "Тунець консервований", listOf("tuńczyk", "tuńczyk w sosie własnym", "tuńczyk w oleju", "тунець"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 160.0, lowStockBaseQty = 80.0, referencePackPricePln = 6.99),

    // Veg & Fruit (50+ Polish market coverage)
    CanonicalIngredient("potatoes", "Ziemniaki", "Картопля", listOf("kartofle", "картоплі", "ziemniaki jadalne", "ziemniaki młode"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 1500.0, lowStockBaseQty = 400.0, referencePackPricePln = 5.99),
    CanonicalIngredient("onion", "Cebula", "Цибуля", listOf("cebulka", "цибулина", "cebula żółta", "cebula czerwona"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.99),
    CanonicalIngredient("carrot", "Marchew", "Морква", listOf("marchewka", "морквина"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.79),
    CanonicalIngredient("tomatoes", "Pomidory", "Помідори", listOf("pomidor", "pomidory malinowe", "pomidorki koktajlowe", "помідор", "томати"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 7.99),
    CanonicalIngredient("cucumber", "Ogórki", "Огірки", listOf("ogórek", "ogórek zielony", "ogórki gruntowe", "огірок"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 3.0, lowStockBaseQty = 1.0, referencePackPricePln = 5.99),
    CanonicalIngredient("bell_pepper", "Papryka", "Перець солодкий", listOf("papryka czerwona", "papryka żółta", "болгарський перець", "перець"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 6.99),
    CanonicalIngredient("mushrooms", "Pieczarki", "Печериці", listOf("grzyby", "гриби", "шампіньйони", "гриби печериці"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 7.49),
    CanonicalIngredient("beetroot", "Buraki", "Буряк", listOf("burak", "buraki czerwone"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 3.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.99),
    CanonicalIngredient("cabbage", "Kapusta", "Капуста", listOf("kapusta biała", "kapusta młoda"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 800.0, lowStockBaseQty = 250.0, referencePackPricePln = 5.49),
    CanonicalIngredient("sauerkraut", "Kapusta kiszona", "Квашена капуста", listOf("kiszona kapusta", "квашена капуста"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 4.99),
    CanonicalIngredient("pickles", "Ogórki kiszone", "Квашені огірки", listOf("ogórek kiszony", "солоні огірки", "квашені огірки"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 6.49),
    CanonicalIngredient("garlic", "Czosnek", "Часник", listOf("ząbek czosnku", "główka czosnku"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.49),
    CanonicalIngredient("chili_pepper", "Papryczka chili", "Перець чилі", listOf("chili", "chilli", "papryczka ostra", "чилі", "гострий перець"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.49),
    CanonicalIngredient("herbs", "Zielenina", "Зелень", listOf("koperek", "szczypiorek", "natka", "natka pietruszki", "кріп", "петрушка", "зелена цибуля"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 50.0, lowStockBaseQty = 15.0, referencePackPricePln = 2.99),
    CanonicalIngredient("zucchini", "Cukinia", "Кабачок / Цукіні", listOf("kabaczek", "цукіні", "кабачок"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 5.49),
    CanonicalIngredient("broccoli", "Brokuł", "Броколі", listOf("brokuły", "броколі"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, lowStockBaseQty = 1.0, referencePackPricePln = 5.99),
    CanonicalIngredient("cauliflower", "Kalafior", "Цвітна капуста", listOf("цвітна капуста"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, lowStockBaseQty = 1.0, referencePackPricePln = 6.99),
    CanonicalIngredient("lettuce", "Sałata", "Салат листовий", listOf("sałata masłowa", "sałata lodowa", "rukola", "roszponka", " мікс салату", "рукола"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 150.0, lowStockBaseQty = 50.0, referencePackPricePln = 4.99),
    CanonicalIngredient("spinach", "Szpinak", "Шпинат", listOf("szpinak baby", "шпинат"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 200.0, lowStockBaseQty = 70.0, referencePackPricePln = 5.49),
    CanonicalIngredient("radish", "Rzodkiewka", "Редиска", listOf("rzodkiewki", "редис", "редиска"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 200.0, lowStockBaseQty = 80.0, referencePackPricePln = 2.99),
    CanonicalIngredient("corn", "Kukurydza", "Кукурудза", listOf("kukurydza konserwowa", "kolba kukurydzy", "кукурудза"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 300.0, lowStockBaseQty = 100.0, referencePackPricePln = 4.29),
    CanonicalIngredient("ginger", "Imbir", "Імбир", listOf("korzeń imbiru", "імбир"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 100.0, lowStockBaseQty = 30.0, referencePackPricePln = 3.99),
    CanonicalIngredient("pumpkin", "Dynia", "Гарбуз", listOf("dynia hokkaido", "гарбуз"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 800.0, lowStockBaseQty = 250.0, referencePackPricePln = 5.99),
    CanonicalIngredient("avocado", "Awokado", "Авокадо", listOf("awokado hass"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 5.99),
    CanonicalIngredient("banana", "Banany", "Банани", listOf("banan", "банан"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 6.99),
    CanonicalIngredient("apples", "Jabłka", "Яблука", listOf("jabłko", "яблуко", "jabłka gala", "jabłka ligol", "jabłka szampion"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 5.0, lowStockBaseQty = 2.0, referencePackPricePln = 4.99),
    CanonicalIngredient("pear", "Gruszki", "Груші", listOf("gruszka", "груша", "gruszki konferencja"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 6.49),
    CanonicalIngredient("lemon", "Cytryna", "Лимон", listOf("cytryny", "лимони"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.99),
    CanonicalIngredient("lime", "Limonka", "Лайм", listOf("limonki", "лайм"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 2.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.99),
    CanonicalIngredient("orange", "Pomarańcze", "Апельсини", listOf("pomarańcza", "апельсин"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 6.99),
    CanonicalIngredient("mandarin", "Mandarynki", "Мандарини", listOf("mandarynka", "klementynki", "мандарин"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 6.49),
    CanonicalIngredient("berries", "Borówki / Truskawki", "Лохина або полуниця", listOf("truskawki", "borówki", "borówka amerykańska", "maliny", "полуниця", "ягоди", "лохина", "малини"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 250.0, lowStockBaseQty = 100.0, referencePackPricePln = 11.99),
    CanonicalIngredient("grapes", "Winogrona", "Виноград", listOf("winogrono", "виноград"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 8.99),
    CanonicalIngredient("peach", "Brzoskwinie / Nektarynki", "Персики", listOf("brzoskwinia", "nektarynka", "персик", "нектарин"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 6.99),
    CanonicalIngredient("plum", "Śliwki", "Сливи", listOf("śliwka", "слива"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 5.99),
    CanonicalIngredient("kiwi", "Kiwi", "Ківі", listOf("ківі"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 3.0, lowStockBaseQty = 1.0, referencePackPricePln = 4.99),
    CanonicalIngredient("pineapple", "Ananas", "Ананас", listOf("ананас"), AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, lowStockBaseQty = 1.0, referencePackPricePln = 8.99),
    CanonicalIngredient("watermelon", "Arbuz / Melon", "Кавун / Диня", listOf("arbuz", "melon", "кавун", "диня"), AisleCategory.VEG_FRUIT, UnitCode.GRAM, 1500.0, lowStockBaseQty = 500.0, referencePackPricePln = 9.99),

    // Grains, Pasta & Bakery
    CanonicalIngredient("oatmeal", "Płatki owsiane", "Вівсянка", listOf("owsianka", "вівсяні пластівці", "płatki górskie"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, lowStockBaseQty = 120.0, referencePackPricePln = 4.49),
    CanonicalIngredient("buckwheat", "Kasza gryczana", "Гречка", listOf("gryka", "гречана крупа", "kasza prażona"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 5.99),
    CanonicalIngredient("rice", "Ryż", "Рис", listOf("ryż biały", "ryż basmati", "ryż jaśminowy", "ryż parboiled"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 5.99),
    CanonicalIngredient("pasta", "Makaron", "Макарони", listOf("spaghetti", "świderki", "penne", "спагеті", "паста"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 5.49),
    CanonicalIngredient("flour", "Mąka pszenna", "Борошно", listOf("mąka", "mąka tortowa", "mąka poznańska"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 1000.0, lowStockBaseQty = 250.0, referencePackPricePln = 3.99),
    CanonicalIngredient("bread", "Chleb / Tosty", "Хліб / Тости", listOf("pieczywo", "chleb tostowy", "chleb baltonowski", "chleb żytni", "хліб"), AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0, lowStockBaseQty = 0.25, referencePackPricePln = 4.99),
    CanonicalIngredient("rolls", "Bułki", "Булочки", listOf("kajzerka", "bułka kajzerka", "bułka pszenna", "bułka grahamka", "булка", "кайзерка"), AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, lowStockBaseQty = 1.0, referencePackPricePln = 3.20),
    CanonicalIngredient("pierogi_frozen", "Pierogi", "Вареники", listOf("pierogi ruskie", "вареники заморожені", "pierogi z mięsem"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, lowStockBaseQty = 150.0, referencePackPricePln = 8.99),
    CanonicalIngredient("breadcrumbs", "Bułka tarta", "Панірувальні сухарі", listOf("сухарі"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, lowStockBaseQty = 100.0, referencePackPricePln = 3.99),
    CanonicalIngredient("tortilla", "Tortilla pszenna", "Тортилья / Лаваш", listOf("tortille", "wrap", "лаваш", "тортилья"), AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 6.0, lowStockBaseQty = 2.0, referencePackPricePln = 5.99),
    CanonicalIngredient("rice_noodles", "Makaron ryżowy / azjatycki", "Рисова локшина / Удон", listOf("makaron ryżowy", "udon", "chow mein", "рисова локшина", "локшина удон"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 200.0, lowStockBaseQty = 100.0, referencePackPricePln = 5.99),
    CanonicalIngredient("gnocchi", "Gnocchi / Kopytka", "Ньокі / Копитка", listOf("gnocchi", "kopytka", "ньокі", "копитка"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 5.49),
    CanonicalIngredient("cornmeal", "Kasza kukurydziana", "Кукурудзяна крупа", listOf("polenta", "кукурудзяна крупа", "полента"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 4.29),

    // Pantry & Spices
    CanonicalIngredient("oil", "Olej", "Олія", listOf("olej rzepakowy", "oliwa", "oliwa z oliwek", "olej słonecznikowy", "соняшникова олія"), AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 1000.0, lowStockBaseQty = 200.0, referencePackPricePln = 9.49),
    CanonicalIngredient("salt", "Sól", "Сіль", listOf("sól kuchenna", "sól morska"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 1000.0, lowStockBaseQty = 150.0, referencePackPricePln = 2.49),
    CanonicalIngredient("black_pepper", "Pieprz czarny", "Перець чорний", listOf("pieprz mielony", "pieprz ziarnisty", "чорний перець"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 50.0, lowStockBaseQty = 15.0, referencePackPricePln = 3.49),
    CanonicalIngredient("sugar", "Cukier", "Цукор", listOf("cukier biały", "cukier kryształ"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 1000.0, lowStockBaseQty = 200.0, referencePackPricePln = 4.49),
    CanonicalIngredient("honey", "Miód", "Мед", listOf("miód wielokwiatowy", "miód lipowy"), AisleCategory.PANTRY_SPICES, UnitCode.TBSP, 15.0, lowStockBaseQty = 3.0, referencePackPricePln = 16.99),
    CanonicalIngredient("tomato_passata", "Passata pomidorowa", "Томатна пасата", listOf("passata", "przecier pomidorowy", "томатне пюре"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 500.0, lowStockBaseQty = 150.0, referencePackPricePln = 5.99),
    CanonicalIngredient("canned_tomatoes", "Pomidory krojone w puszce", "Томати у власному соку", listOf("pomidory pelati", "pomidory w puszce", "томати консервовані", "пелаті"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, lowStockBaseQty = 200.0, referencePackPricePln = 4.49),
    CanonicalIngredient("canned_beans", "Fasola konserwowa", "Квасоля консервована", listOf("fasola czerwona", "fasola biała", "червона квасоля", "квасоля"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, lowStockBaseQty = 150.0, referencePackPricePln = 3.99),
    CanonicalIngredient("chickpeas", "Ciecierzyca", "Нут консервований", listOf("ciecierzyca w puszce", "нут"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, lowStockBaseQty = 150.0, referencePackPricePln = 4.29),
    CanonicalIngredient("soy_sauce", "Sos sojowy", "Соєвий соус", listOf("jasny sos sojowy", "соєвий соус"), AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 150.0, lowStockBaseQty = 40.0, referencePackPricePln = 6.99),
    CanonicalIngredient("coconut_milk", "Mleczko kokosowe", "Кокосове молоко", listOf("mleko kokosowe", "кокосове молоко"), AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 400.0, lowStockBaseQty = 150.0, referencePackPricePln = 6.49),
    CanonicalIngredient("pesto", "Sos pesto", "Соус песто", listOf("pesto zielone", "pesto alla genovese", "песто"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 190.0, lowStockBaseQty = 60.0, referencePackPricePln = 6.99),
    CanonicalIngredient("olives", "Oliwki", "Оливки", listOf("oliwki czarne", "oliwki zielone", "оливки", "маслини"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, lowStockBaseQty = 50.0, referencePackPricePln = 5.49),
    CanonicalIngredient("zurek_starter", "Zakwas na żurek", "Закваска на журек", listOf("zakwas żytni", "żurek w butelce", "закваска на журек"), AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 500.0, lowStockBaseQty = 200.0, referencePackPricePln = 3.99),
    CanonicalIngredient("sesame", "Sezam", "Кунжут", listOf("ziarna sezamu", "кунжут"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 100.0, lowStockBaseQty = 25.0, referencePackPricePln = 3.99),
    CanonicalIngredient("walnuts", "Orzechy włoskie", "Волоські горіхи", listOf("orzechy", "горіхи", "грецькі горіхи"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, lowStockBaseQty = 40.0, referencePackPricePln = 8.99),
    CanonicalIngredient("curry_paste_spice", "Przyprawa lub pasta curry", "Карі (спеція або паста)", listOf("curry", "pasta curry", "карі"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 50.0, lowStockBaseQty = 15.0, referencePackPricePln = 4.49),
    CanonicalIngredient("cocoa", "Kakao", "Какао", listOf("kakao ciemne", "какао-порошок"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, lowStockBaseQty = 40.0, referencePackPricePln = 6.99),
    CanonicalIngredient("ketchup", "Ketchup", "Кетчуп", listOf("ketchup łagodny", "ketchup pikantny", "кетчуп"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 450.0, lowStockBaseQty = 120.0, referencePackPricePln = 6.49),
    CanonicalIngredient("mayo", "Majonez", "Майонез", listOf("majonez dekoracyjny", "majonez kielecki", "майонез"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, lowStockBaseQty = 100.0, referencePackPricePln = 8.49),
    CanonicalIngredient("mustard", "Musztarda", "Гірчиця", listOf("musztarda sarepska", "musztarda stołowa", "гірчиця"), AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, lowStockBaseQty = 60.0, referencePackPricePln = 3.49),

    // Drinks
    CanonicalIngredient("coffee", "Kawa mielona / ziarnista", "Кава", listOf("kawa", "espresso", "kawa rozpuszczalna"), AisleCategory.DRINKS, UnitCode.GRAM, 250.0, lowStockBaseQty = 80.0, referencePackPricePln = 18.99),
    CanonicalIngredient("tea", "Herbata", "Чай", listOf("herbata czarna", "herbata zielona", "чай"), AisleCategory.DRINKS, UnitCode.PACK, 1.0, lowStockBaseQty = 1.0, referencePackPricePln = 7.99),
    CanonicalIngredient("water", "Woda mineralna", "Вода мінеральна", listOf("woda niegazowana", "woda gazowana", "woda źródlana", "вода"), AisleCategory.DRINKS, UnitCode.MILLILITER, 1500.0, lowStockBaseQty = 500.0, referencePackPricePln = 2.29),
    CanonicalIngredient("juice", "Sok owocowy", "Сік", listOf("sok jabłkowy", "sok pomarańczowy", "nektar", "сік"), AisleCategory.DRINKS, UnitCode.MILLILITER, 1000.0, lowStockBaseQty = 300.0, referencePackPricePln = 5.49)
  )

  /** The one catalog the whole app reads: recipe staples plus the wider shop assortment. */
  val ingredients: List<CanonicalIngredient> = coreIngredients + ExtendedCatalog.ingredients

  private val byId: Map<String, CanonicalIngredient> =
    HashMap<String, CanonicalIngredient>(ingredients.size * 2).apply { ingredients.forEach { putIfAbsent(it.id, it) } }

  /** The product with this id, without reading through all of [ingredients]. */
  fun ingredient(id: String?): CanonicalIngredient? = id?.let { byId[it] }

  val starterPacks: List<StarterPack> = listOf(
    StarterPack(
      id = "pack_basics",
      titlePl = "Podstawa w domu",
      titleUk = "База вдома",
      subtitlePl = "Jajka, mleko, masło, chleb, olej, mąka, sól, pieprz, cukier",
      subtitleUk = "Яйця, молоко, масло, хліб, олія, борошно, сіль, перець, цукор",
      items = listOf(
        StarterPackEntry("eggs", 10.0, UnitCode.PCS),
        StarterPackEntry("milk", 1000.0, UnitCode.MILLILITER),
        StarterPackEntry("butter", 200.0, UnitCode.GRAM),
        StarterPackEntry("bread", 1.0, UnitCode.PCS),
        StarterPackEntry("oil", 500.0, UnitCode.MILLILITER),
        StarterPackEntry("flour", 1000.0, UnitCode.GRAM),
        StarterPackEntry("salt", 500.0, UnitCode.GRAM),
        StarterPackEntry("black_pepper", 50.0, UnitCode.GRAM),
        StarterPackEntry("sugar", 500.0, UnitCode.GRAM)
      )
    ),
    StarterPack(
      id = "pack_breakfast",
      titlePl = "Zestaw śniadaniowy",
      titleUk = "Для сніданків",
      subtitlePl = "Płatki owsiane, twaróg, śmietana, banany, miód",
      subtitleUk = "Вівсянка, кисломолочний сир, сметана, банани, мед",
      items = listOf(
        StarterPackEntry("oatmeal", 500.0, UnitCode.GRAM),
        StarterPackEntry("twarog", 500.0, UnitCode.GRAM),
        StarterPackEntry("sour_cream", 330.0, UnitCode.GRAM),
        StarterPackEntry("banana", 4.0, UnitCode.PCS),
        StarterPackEntry("honey", 10.0, UnitCode.TBSP),
        StarterPackEntry("yogurt", 400.0, UnitCode.GRAM)
      )
    ),
    StarterPack(
      id = "pack_dinner",
      titlePl = "Zestaw obiadowy",
      titleUk = "Для ситного обіду",
      subtitlePl = "Kurczak, pieczarki, ziemniaki, kasza gryczana, ryż, cebula",
      subtitleUk = "Куряче філе, печериці, картопля, гречка, рис, цибуля",
      items = listOf(
        StarterPackEntry("chicken_fillet", 600.0, UnitCode.GRAM),
        StarterPackEntry("mushrooms", 400.0, UnitCode.GRAM),
        StarterPackEntry("potatoes", 1500.0, UnitCode.GRAM),
        StarterPackEntry("buckwheat", 400.0, UnitCode.GRAM),
        StarterPackEntry("rice", 400.0, UnitCode.GRAM),
        StarterPackEntry("onion", 4.0, UnitCode.PCS),
        StarterPackEntry("carrot", 4.0, UnitCode.PCS),
        StarterPackEntry("tomatoes", 4.0, UnitCode.PCS)
      )
    )
  )

  /**
   * A recipe ingredient named after its catalog product. Built-in recipes live in
   * `content/catalog/` (loaded by [BuiltinRecipeCatalog]); this helper builds ad-hoc ones in tests.
   */
  internal fun ri(id: String, qty: Double, unit: UnitCode): RecipeIngredient {
    val c = ingredients.first { it.id == id }
    return RecipeIngredient(
      ingredientId = c.id,
      namePl = c.namePl,
      nameUk = c.nameUk,
      quantity = qty,
      unitCode = unit.id
    )
  }

  /**
   * One row of Auchan's weekly leaflet. Every Auchan deal shares the same store, the same "Do dd.MM"
   * label and the same canonical studio photo lookup, so only the parts that differ are spelled out.
   */
  private fun auchanPromo(
    idSuffix: String,
    ingredientId: String,
    titlePl: String,
    titleUk: String,
    packQty: Double,
    packUnitCode: String,
    promoPrice: Double,
    regularPrice: Double,
    discountPercent: Int,
    mechanicType: PromoMechanicType = PromoMechanicType.SINGLE_DISCOUNT,
    minBuyQty: Int = 1,
    secondDiscountPercent: Int = 0,
    badgePl: String = "",
    badgeUk: String = "",
    validLabel: String = "Do 09.12",
    loyaltyCard: String = ""
  ) = StorePromo(
    id = "pr_auch_$idSuffix",
    storeId = "auchan",
    ingredientId = ingredientId,
    productTitlePl = titlePl,
    productTitleUk = titleUk,
    packQty = packQty,
    packUnitCode = packUnitCode,
    promoPrice = promoPrice,
    regularPrice = regularPrice,
    discountPercent = discountPercent,
    validLabel = validLabel,
    imageUrl = CanonicalPhotoCatalog.photoUrlFor(ingredientId),
    mechanicType = mechanicType,
    minBuyQty = minBuyQty,
    secondDiscountPercent = secondDiscountPercent,
    promoBadgePl = badgePl,
    promoBadgeUk = badgeUk,
    loyaltyCard = loyaltyCard
  )

  val defaultPromos: List<StorePromo> = listOf(
    // Biedronka
    StorePromo("pr_bied_chicken", "biedronka", "chicken_fillet", "Filet z piersi kurczaka Kraina Mięs 500 g", "Куряче філе Kraina Mięs, 500 г", 500.0, "g", 9.99, 13.49, 26, "Z kartą Moja Biedronka", "https://imgproxy.blix.pl/product_occurrence//173c5164-3081-4810-b48a-d2e3c316ca68.jpg"),
    StorePromo("pr_bied_butter", "biedronka", "butter", "Masło Ekstra Polskie Mlekovita 200 g", "Масло Mlekovita 82%, 200 г", 200.0, "g", 4.99, 7.49, 33, "Z kartą Moja Biedronka", "https://imgproxy.blix.pl/product_occurrence//234dc2c1-9323-4eac-9b2a-0de19e7571f8.jpg", loyaltyCard = "Moja Biedronka"),
    StorePromo("pr_bied_milk_2plus2", "biedronka", "milk", "Mleko UHT 3,2% Łaciate 1 l", "Молоко Łaciate 3,2%, 1 л", 1000.0, "ml", 1.99, 3.99, 50, "Z kartą Moja Biedronka", "https://www.themealdb.com/images/ingredients/Milk.png", PromoMechanicType.BUY_X_GET_Y_FREE, minBuyQty = 4, freeQty = 2, promoBadgePl = "2+2 GRATIS", promoBadgeUk = "2+2 БЕЗКОШТОВНО", loyaltyCard = "Moja Biedronka", limitLabel = "Limit dzienny 6 szt."),
    StorePromo("pr_bied_parowki_drugi70", "biedronka", "sausage", "Parówki drobiowe Berlinki 300 g", "Сосиски Berlinki, 300 г", 300.0, "g", 4.54, 6.99, 35, "Drugi -70%", "https://www.themealdb.com/images/ingredients/Sausage.png", PromoMechanicType.SECOND_PERCENT_OFF, minBuyQty = 2, secondDiscountPercent = 70, promoBadgePl = "Drugi -70%", promoBadgeUk = "Другий -70%", loyaltyCard = "Moja Biedronka", limitLabel = "Limit dzienny 3 szt."),
    StorePromo("pr_bied_twarog", "biedronka", "twarog", "Twaróg półtłusty Delikate 250 g", "Сир кисломолочний Delikate, 250 г", 250.0, "g", 3.99, 5.29, 25, "Gazetka tygodnia", "https://www.themealdb.com/images/ingredients/Ricotta.png"),
    StorePromo("pr_bied_eggs", "biedronka", "eggs", "Jaja z chowu ściółkowego Moja Kurka 10 szt.", "Яйця Moja Kurka, 10 шт", 10.0, "pcs", 7.99, 9.99, 20, "Gazetka tygodnia", "https://www.themealdb.com/images/ingredients/Eggs.png"),
    StorePromo("pr_bied_cheese", "biedronka", "hard_cheese", "Ser Gouda w plastrach Światowid 400 g", "Сир Гауда Światowid, 400 г", 400.0, "g", 9.49, 12.99, 27, "Supercena", "https://www.themealdb.com/images/ingredients/Gouda%20Cheese.png"),
    StorePromo("pr_bied_tomatoes", "biedronka", "tomatoes", "Pomidory malinowe polskie (~4 szt.)", "Помідори малинові (~4 шт)", 4.0, "pcs", 5.99, 8.49, 29, "Świeży targ", "https://www.themealdb.com/images/ingredients/Tomatoes.png"),
    StorePromo("pr_bied_pierogi", "biedronka", "pierogi_frozen", "Pierogi ruskie Nasze Smaki 400 g", "Вареники Nasze Smaki, 400 г", 400.0, "g", 6.49, 8.99, 28, "Gazetka tygodnia", "asset:///recipes/rec_pierogi.webp"),
    StorePromo("pr_bied_banana", "biedronka", "banana", "Banany na wagę (~4 szt.)", "Банани (~4 шт)", 4.0, "pcs", 2.99, 6.99, 57, "Świeży targ", "https://imgproxy.blix.pl/product_occurrence//229531e6-54cd-40d0-a2c9-2f6cbcd591a1.jpg"),

    // Lidl
    StorePromo("pr_lidl_chicken", "lidl", "chicken_fillet", "Rzeźnik Filet z piersi kurczaka XXL 500 g", "Філе куряче Rzeźnik, 500 г", 500.0, "g", 9.79, 13.29, 26, "Lidl Plus", "https://imgproxy.blix.pl/product_occurrence//173c5164-3081-4810-b48a-d2e3c316ca68.jpg"),
    StorePromo("pr_lidl_mushrooms", "lidl", "mushrooms", "Pieczarki świeże polskie 500 g", "Печериці, 500 г", 500.0, "g", 5.49, 7.69, 29, "Ryneczek Lidla", "https://www.themealdb.com/images/ingredients/Mushrooms.png"),
    StorePromo("pr_lidl_avocado", "lidl", "avocado", "Awokado Hass dojrzałe 1 szt.", "Авокадо Hass, стигле", 1.0, "pcs", 3.99, 5.99, 33, "1 szt", "https://www.themealdb.com/images/ingredients/Avocado.png"),
    StorePromo("pr_lidl_milk", "lidl", "milk", "Mleko UHT Pilos 3,2% 1 l", "Молоко Pilos 3,2%, 1 л", 1000.0, "ml", 2.79, 3.69, 24, "Przy zakupie 3 szt.", "https://www.themealdb.com/images/ingredients/Milk.png", PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 3, promoBadgePl = "Przy zakupie 3 szt.", promoBadgeUk = "При купівлі 3 шт", loyaltyCard = "Lidl Plus"),
    StorePromo("pr_lidl_pasta", "lidl", "pasta", "Makaron Combino Spaghetti 500 g", "Спагеті Combino, 500 г", 500.0, "g", 3.49, 4.79, 27, "Lidl Plus", "https://www.themealdb.com/images/ingredients/Spaghetti.png"),
    StorePromo("pr_lidl_minced", "lidl", "minced_meat", "Mięso mielone z łopatki Rzeźnik 500 g", "Фарш свинячий Rzeźnik, 500 г", 500.0, "g", 8.99, 12.49, 28, "Lidl Plus", "https://www.themealdb.com/images/ingredients/Minced%20Pork.png"),
    StorePromo("pr_lidl_berries", "lidl", "berries", "Borówki lub truskawki 250 g", "Лохина або полуниця", 250.0, "g", 7.99, 11.99, 33, "250 г", "https://www.themealdb.com/images/ingredients/Blueberries.png"),

    // Kaufland
    StorePromo("pr_kauf_pasta", "kaufland", "pasta", "Makaron Barilla Spaghetti nr 5 500 g", "Спагеті Barilla, 500 г", 500.0, "g", 4.99, 7.69, 35, "Kaufland Card", "https://www.themealdb.com/images/ingredients/Spaghetti.png"),
    StorePromo("pr_kauf_passata", "kaufland", "tomato_passata", "Passata pomidorowa Łowicz 500 g", "Томатна пасата Łowicz, 500 г", 500.0, "g", 4.49, 6.29, 29, "Hit tygodnia", "https://www.themealdb.com/images/ingredients/Tomato%20Puree.png"),
    StorePromo("pr_kauf_potatoes", "kaufland", "potatoes", "Ziemniaki jadalne myte 1,5 kg", "Картопля мита, 1,5 кг", 1500.0, "g", 3.99, 6.49, 39, "Czwartek–Środa", "https://www.themealdb.com/images/ingredients/Potatoes.png"),
    StorePromo("pr_kauf_bacon", "kaufland", "bacon_ham", "Boczek wędzony Morliny 200 g", "Бекон Morliny, 200 г", 200.0, "g", 6.99, 9.49, 26, "Kaufland Card", "https://www.themealdb.com/images/ingredients/Bacon.png"),
    StorePromo("pr_kauf_sourcream", "kaufland", "sour_cream", "Śmietana Piątnica 18% 330 g", "Сметана Piątnica 18%, 330 г", 330.0, "g", 4.69, 6.19, 24, "Hit tygodnia", "https://www.themealdb.com/images/ingredients/Sour%20Cream.png"),
    StorePromo("pr_kauf_coffee", "kaufland", "coffee", "Kawa mielona Jacobs 250 g", "Кава мелена Jacobs, 250 г", 250.0, "g", 13.99, 19.99, 30, "Supercena", "https://www.themealdb.com/images/ingredients/Coffee.png"),

    // Auchan — the 22 deals of the December 2026 national leaflet (2617_INTERNET.pdf, "Do 09.12").
    // Blix serves `window.offers = []` for every Auchan leaflet, so until the server-side PDF OCR
    // lands a feed these are what the store shows, and four stale pantry items was not enough.
    auchanPromo("cream", "cream_30", "Śmietana 30% Mlekovita lub 36% Piątnica 200 g", "Вершки 30% Mlekovita / 36% Piątnica, 200 г", 200.0, "g", 3.13, 4.48, 30, PromoMechanicType.SECOND_PERCENT_OFF, minBuyQty = 2, secondDiscountPercent = 60, badgePl = "Drugi -60%", badgeUk = "Другий -60%"),
    auchanPromo("ribs", "pork_ribs", "Żeberka wieprzowe paski 1 kg", "Свинячі реберця смужки, 1 кг", 1000.0, "g", 17.89, 23.98, 25),
    auchanPromo("avocado", "avocado", "Awokado w siatce 700 g", "Авокадо в сітці, 700 г", 700.0, "g", 9.79, 12.99, 24),
    auchanPromo("apples", "apples", "Jabłka Red Prince polskie 1 kg", "Яблука Red Prince польські, 1 кг", 1000.0, "g", 2.95, 5.75, 48),
    auchanPromo("tomatoes", "tomatoes", "Pomidory podłużne Roma 500 g", "Помідори Roma, 500 г", 500.0, "g", 4.99, 7.98, 37, PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 2, badgePl = "Przy zakupie 2 opak.", badgeUk = "При купівлі 2 упак."),
    auchanPromo("pomelo", "pomelo_fruit", "Pomelo białe 1 kg", "Помело біле, 1 кг", 1000.0, "g", 5.49, 7.99, 31),
    auchanPromo("lettuce", "lettuce", "Sałata rzymska mini 2 szt.", "Салат романо міні, 2 шт", 2.0, "pcs", 3.95, 5.98, 33),
    auchanPromo("saladmix", "salad_mix", "Mix sałat z rukolą lub roszponką Auchan 140 g", "Мікс салатів з рукколою Auchan, 140 г", 140.0, "g", 3.99, 5.29, 25),
    auchanPromo("beetroot", "beetroot", "Buraki gotowane Auchan 500 g", "Буряк варений Auchan, 500 г", 500.0, "g", 3.49, 4.19, 16),
    auchanPromo("sauerkraut", "sauerkraut", "Bio kapusta kiszona Sątyrz 450 g", "Біо капуста квашена Sątyrz, 450 г", 450.0, "g", 7.99, 9.99, 20, validLabel = "Skarbonka", loyaltyCard = "Skarbonka"),
    auchanPromo("pickles", "pickles", "Ogórki kiszone Stefanek 600 g", "Огірки квашені Stefanek, 600 г", 600.0, "g", 3.74, 4.99, 25, PromoMechanicType.SECOND_PERCENT_OFF, minBuyQty = 2, secondDiscountPercent = 50, badgePl = "Drugi -50%", badgeUk = "Другий -50%"),
    auchanPromo("juice", "juice", "Wszystkie soki tłoczone Cymes 1 l", "Усі соки прямого віджиму Cymes, 1 л", 1000.0, "ml", 4.49, 5.99, 25, PromoMechanicType.SECOND_PERCENT_OFF, minBuyQty = 2, secondDiscountPercent = 50, badgePl = "Drugi -50%", badgeUk = "Другий -50%"),
    auchanPromo("salmonfresh", "fresh_salmon", "Polędwica z łososia świeża 100 g", "Філе лосося свіже, 100 г", 100.0, "g", 9.99, 11.99, 16),
    auchanPromo("salmonsmoked", "smoked_salmon", "Łosoś porcja wędzona na gorąco Auchan 100 g", "Лосось гарячого копчення Auchan, 100 г", 100.0, "g", 13.99, 16.49, 15),
    auchanPromo("herring", "herring_fish", "Filety śledziowe litewskie Dese 700 g", "Філе оселедця литовське Dese, 700 г", 700.0, "g", 19.99, 24.99, 20),
    auchanPromo("shrimp", "shrimp_seafood", "Krewetki parzone średnie 100 g", "Креветки варені середні, 100 г", 100.0, "g", 4.99, 6.59, 24),
    auchanPromo("poppy", "poppy_seeds", "Mak niebieski mielony Auchan 500 g", "Мак синій мелений Auchan, 500 г", 500.0, "g", 11.99, 13.49, 11),
    auchanPromo("almonds", "almonds", "Migdały w płatkach lub mąka migdałowa Auchan 125 g", "Мигдаль пластівцями Auchan, 125 г", 125.0, "g", 7.99, 8.99, 11),
    auchanPromo("apricots", "dried_apricots", "Morele suszone bez pestek Auchan 250 g", "Абрикоси сушені без кісточок Auchan, 250 г", 250.0, "g", 15.99, 17.99, 11),
    auchanPromo("toiletpaper", "toilet_paper", "Papier toaletowy rumiankowy 3-warstwowy Auchan 10 rolek", "Туалетний папір 3-шаровий Auchan, 10 рулонів", 10.0, "pcs", 11.99, 13.98, 14),
    auchanPromo("papertowels", "paper_towels", "Ręcznik kuchenny Regina 2 rolki", "Рушник кухонний Regina, 2 рулони", 2.0, "pcs", 4.89, 6.49, 25),
    auchanPromo("laundry", "laundry_capsules", "Kapsułki lub płyn do prania Ariel 50 szt.", "Капсули або гель для прання Ariel, 50 шт", 50.0, "pcs", 59.98, 99.98, 40, validLabel = "Skarbonka", loyaltyCard = "Skarbonka"),

    // Dino
    StorePromo("pr_dino_chicken", "dino", "chicken_fillet", "Pierś z kurczaka świeża Agro-Rydzyna 500 g", "Куряче філе свіже, 500 г", 500.0, "g", 9.89, 12.99, 24, "Lada mięsna Dino", "https://imgproxy.blix.pl/product_occurrence//173c5164-3081-4810-b48a-d2e3c316ca68.jpg"),
    StorePromo("pr_dino_pork", "dino", "pork_loin", "Schab wieprzowy bez kości 500 g", "Свинячий биток, 500 г", 500.0, "g", 10.49, 13.99, 25, "Lada mięsna Dino", "https://www.themealdb.com/images/ingredients/Pork.png"),
    StorePromo("pr_dino_sourcream", "dino", "sour_cream", "Śmietana Krasnystaw 18% 400 g", "Сметана Krasnystaw 18%, 400 г", 400.0, "g", 4.49, 5.89, 24, "Oferta tygodnia", "https://www.themealdb.com/images/ingredients/Sour%20Cream.png"),
    StorePromo("pr_dino_butter", "dino", "butter", "Masło Ekstra Łaciate 200 g", "Масло Łaciate, 200 г", 200.0, "g", 5.29, 7.49, 29, "Oferta tygodnia", "https://imgproxy.blix.pl/product_occurrence//234dc2c1-9323-4eac-9b2a-0de19e7571f8.jpg"),
    StorePromo("pr_dino_cucumber", "dino", "cucumber", "Ogórki gruntowe świeże (~3 szt.)", "Огірки ґрунтові (~3 шт)", 3.0, "pcs", 4.29, 5.99, 28, "Warzywniak", "https://www.themealdb.com/images/ingredients/Cucumber.png")
  )
}
