package pl.spizarnia.app.data

import pl.spizarnia.app.model.*

object SeedCatalog {

  val stores: List<Store> = listOf(
    Store(
      id = "biedronka",
      name = "Biedronka",
      subtitlePl = "Codziennie niskie ceny · Gazetka tygodnia",
      subtitleUk = "Щоденні низькі ціни · Акції тижня",
      subtitleEn = "Everyday low prices · Weekly leaflet",
      subtitleRu = "Ежедневные низкие цены · Акции недели"
    ),
    Store(
      id = "lidl",
      name = "Lidl",
      subtitlePl = "Taniej z Lidl Plus · Oferty tygodniowe",
      subtitleUk = "Вигідніше з Lidl Plus · Пропозиції тижня",
      subtitleEn = "Cheaper with Lidl Plus · Weekly offers",
      subtitleRu = "Выгоднее с Lidl Plus · Предложения недели"
    ),
    Store(
      id = "kaufland",
      name = "Kaufland",
      subtitlePl = "Duży wybór i mocne obniżki",
      subtitleUk = "Великий вибір та знижки тижня",
      subtitleEn = "Wide selection and weekly deals",
      subtitleRu = "Большой выбор и скидки недели"
    ),
    Store(
      id = "auchan",
      name = "Auchan",
      subtitlePl = "Hipermarket · Tanie zakupy rodzinne",
      subtitleUk = "Гіпермаркет · Сімейні закупівлі",
      subtitleEn = "Hypermarket · Family shopping",
      subtitleRu = "Гипермаркет · Семейные закупки"
    ),
    Store(
      id = "dino",
      name = "Dino",
      subtitlePl = "Najbliżej domu · Świeże mięso i nabiał",
      subtitleUk = "Поруч із домом · Свіже м'ясо та молочка",
      subtitleEn = "Close to home · Fresh meat and dairy",
      subtitleRu = "Рядом с домом · Свежее мясо и молочка"
    ),
    Store(
      id = "netto",
      name = "Netto",
      subtitlePl = "Duński dyskont · Nowa gazetka co tydzień",
      subtitleUk = "Данський дискаунтер · Нова газетка щотижня",
      subtitleEn = "Danish discounter · New leaflet weekly",
      subtitleRu = "Датский дискаунтер · Новый каталог еженедельно"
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
    CanonicalIngredient("pork_loin", "Schab wieprzowy", "Свинячий биток", listOf("schab", "свинина"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, lowStockBaseQty = 180.0, referencePackPricePln = 13.99),
    CanonicalIngredient("beef_meat", "Wołowina", "Яловичина", listOf("wołowina gulaszowa", "udziec wołowy", "antrykot", "яловичина", "телятина"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, lowStockBaseQty = 180.0, referencePackPricePln = 22.99),
    CanonicalIngredient("sausage", "Kiełbasa", "Ковбаса", listOf("kiełbasa śląska", "biała kiełbasa", "parówki", "kabanosy", "сосиски", "сардельки"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, lowStockBaseQty = 120.0, referencePackPricePln = 11.99),
    CanonicalIngredient("salmon_fish", "Łosoś / Ryba", "Лосось / Риба", listOf("łosoś", "ryba", "лосось", "риба"), AisleCategory.MEAT_FISH, UnitCode.GRAM, 250.0, lowStockBaseQty = 100.0, referencePackPricePln = 16.99),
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
    CanonicalIngredient("rice_noodles", "Makaron ryżowy / azjatycki", "Рисова локшина", listOf("makaron ryżowy", "рисова локшина"), AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 200.0, lowStockBaseQty = 100.0, referencePackPricePln = 5.99),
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
  val ingredients: List<CanonicalIngredient> = (coreIngredients + ExtendedCatalog.ingredients).map { ing ->
    val tr = CatalogTranslations.enRu[ing.id]
    val extra = CatalogTranslations.extraAliases[ing.id]
    if (tr == null && extra == null) ing else ing.copy(
      nameEn = ing.nameEn.ifBlank { tr?.first.orEmpty() },
      nameRu = ing.nameRu.ifBlank { tr?.second.orEmpty() },
      aliases = if (extra == null) ing.aliases else (ing.aliases + extra).distinct()
    )
  }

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
}
