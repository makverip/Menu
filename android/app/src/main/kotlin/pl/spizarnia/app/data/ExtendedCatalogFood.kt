package pl.spizarnia.app.data

import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode

/**
 * Bakery/grains, pantry/sauces/spices, dairy, meat/fish and frozen products that round out the
 * full Polish supermarket assortment. Split from [ExtendedCatalogHome] purely for readability; both
 * are merged into [ExtendedCatalog.ingredients], which in turn feeds [SeedCatalog.ingredients].
 *
 * This object must never read [SeedCatalog] or [ExtendedCatalog]: it only supplies data to them.
 */
object ExtendedCatalogFood {

  val ingredients: List<CanonicalIngredient> = listOf(
    // GRAINS_BAKERY
    CanonicalIngredient(
      "brioche_buns", "Bułki brioche", "Булочки бріош",
      listOf("bułka brioche", "булочка бріош"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "croissant", "Croissant (rogalik maślany)", "Круасан",
      listOf("rogalik maślany", "croissanty", "круасани"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 2.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "baguette", "Bagietka", "Багет",
      listOf("bagietka pszenna", "багет французький"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "garlic_baguette", "Bagietka czosnkowa", "Багет часниковий",
      listOf("bagietka z czosnkiem", "часниковий багет"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "ciabatta", "Ciabatta", "Чабата",
      listOf("bułka ciabatta", "чіабата"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 2.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "pita_bread", "Pita", "Піта",
      listOf("chlebki pita", "піта хлібці"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "graham_rolls", "Bułki grahamki", "Булочки грагам",
      listOf("grahamki", "булочки грагамки"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "rye_bread", "Chleb żytni", "Хліб житній",
      listOf("chleb żytni na miodzie", "житній хліб"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "sourdough_bread", "Chleb na zakwasie", "Хліб на заквасці",
      listOf("chleb żytni na zakwasie", "хліб на заквасці"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "sweet_bun", "Drożdżówka", "Здобна булочка",
      listOf("drożdżówka z owocami", "здобна булочка з начинкою"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 1.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "paczek_donut", "Pączek", "Пончик",
      listOf("pączki z różą", "пончик з начинкою"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 2.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "puff_pastry", "Ciasto francuskie", "Листкове тісто",
      listOf("ciasto francuskie mrożone", "листкове тісто заморожене"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 275.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "pizza_dough", "Ciasto na pizzę", "Тісто для піци",
      listOf("ciasto do pizzy", "тісто для піци"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 300.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "filo_dough", "Ciasto filo", "Тісто філо",
      listOf("ciasto jufka", "тісто філо"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "croutons", "Grzanki", "Грінки сухі",
      listOf("grzanki chrupkie", "грінки до салату"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 100.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "rice_cakes", "Wafle ryżowe", "Рисові вафлі",
      listOf("chrupki ryżowe wafle", "рисові коржики"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 130.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "crispbread", "Pieczywo chrupkie", "Хлібці хрусткі",
      listOf("chrupkie pieczywo żytnie", "хлібці житні"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 200.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "couscous", "Kasza kuskus", "Кус-кус",
      listOf("kuskus", "кускус"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "bulgur", "Kasza bulgur", "Булгур",
      listOf("bulgur pełne zboże", "булгур"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "pearl_barley", "Kasza pęczak", "Перлова крупа",
      listOf("pęczak jęczmienny", "перлова крупа"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "millet_groats", "Kasza jaglana", "Пшоняна крупа",
      listOf("kasza jaglana bio", "пшоно"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "granola", "Granola", "Гранола",
      listOf("musli", "müsli", "granola orzechowa", "мюслі", "гранола"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 350.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "semolina", "Kasza manna", "Манна крупа",
      listOf("mąka manna", "манна каша"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "quinoa", "Quinoa", "Квіноа",
      listOf("kasza quinoa", "кіноа"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 300.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "lentils_red", "Soczewica czerwona", "Сочевиця червона",
      listOf("czerwona soczewica", "червона сочевиця"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "lentils_green", "Soczewica zielona", "Сочевиця зелена",
      listOf("zielona soczewica", "зелена сочевиця"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "dry_peas", "Groch suszony", "Горох сушений",
      listOf("groch połówki", "лущений горох"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "dry_beans", "Fasola sucha", "Квасоля суха",
      listOf("fasola jaś", "fasola biała sucha", "fasola czerwona sucha", "квасоля біла суха", "квасоля червона суха"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "tomato_paste", "Koncentrat pomidorowy", "Томатна паста",
      listOf("koncentrat pomidorowy 30%", "przecier pomidorowy skoncentrowany", "томатна паста 25%"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "nori", "Nori", "Норі",
      listOf("glony nori", "arkusze nori do sushi", "водорості норі"),
      AisleCategory.PANTRY_SPICES, UnitCode.PCS, 5.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "miso_paste", "Pasta miso", "Паста місо",
      listOf("miso jasne", "pasta sojowa miso", "місо паста"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "tofu", "Tofu naturalne", "Тофу",
      listOf("tofu kostka", "tofu twarde", "сир тофу"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 180.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "beef_tripe", "Flaki wołowe", "Яловичий рубець",
      listOf("flaki krojone", "flaki wołowe gotowane", "рубець яловичий"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "cod_liver", "Wątróbka z dorsza", "Печінка тріски",
      listOf("wątróbki dorsza w oleju", "wątroba dorsza w puszce", "печінка тріски консервована"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 120.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "squid", "Kalmary", "Кальмари",
      listOf("kalmary mrożone", "tuby kalmara", "кальмари заморожені"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "kale", "Jarmuż", "Капуста кейл",
      listOf("jarmuż świeży", "liście jarmużu", "кейл"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 200.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "salo", "Słonina", "Сало",
      listOf("słonina solona", "słonina wędzona", "сало солоне", "копчене сало"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "lard", "Smalec", "Смалець",
      listOf("smalec wieprzowy", "smalec ze skwarkami", "смалець свинячий"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "lavash", "Lawasz", "Лаваш",
      listOf("lawasz ormiański", "chlebek lawasz", "вірменський лаваш", "тонкий лаваш"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 3.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "rhubarb", "Rabarbar", "Ревінь",
      listOf("łodygi rabarbaru", "rabarbar świeży", "стебла ревеню"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 500.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "kohlrabi", "Kalarepa", "Кольрабі",
      listOf("kalarepka", "kalarepa biała", "капуста кольрабі"),
      AisleCategory.VEG_FRUIT, UnitCode.PCS, 1.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "arugula", "Rukola", "Рукола",
      listOf("rukola baby", "rokietta", "руккола"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 100.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "tortellini", "Tortellini", "Тортеліні",
      listOf("tortellini z mięsem", "tortellini z serem", "тортеліні з м'ясом", "тортеліні з сиром"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 250.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "sprats_in_oil", "Szproty w oleju", "Шпроти в олії",
      listOf("szprotki wędzone w oleju", "szproty bałtyckie w oleju", "шпроти копчені в олії"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 160.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "red_caviar", "Kawior łososiowy", "Червона ікра",
      listOf("kawior z łososia", "ikra łososiowa", "ікра лосося", "ікра горбуші"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 100.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "cranberries", "Żurawina", "Журавлина",
      listOf("żurawina świeża", "żurawina mrożona", "журавлина свіжа", "журавлина заморожена"),
      AisleCategory.VEG_FRUIT, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "cranberry_sauce", "Żurawina do mięs", "Журавлиний соус",
      listOf("żurawina do serów", "konfitura żurawinowa", "соус журавлиний"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "jelly_powder", "Galaretka owocowa", "Желе в пакетику",
      listOf("galaretka w proszku", "galaretka truskawkowa", "galaretka cytrynowa", "желе в пакетиках"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 75.0, referencePackPricePln = 1.99
    ),
    CanonicalIngredient(
      "wheat_grain", "Pszenica na kutię", "Пшениця для куті",
      listOf("pszenica obłuszczona", "ziarno pszenicy", "пшениця шліфована"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "lasagna_sheets", "Makaron lasagne", "Листи для лазаньї",
      listOf("płyty lasagne", "лазанья листи"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "tagliatelle", "Makaron tagliatelle", "Тальятелле",
      listOf("tagliatelle jajeczne", "тальятелле"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "fusilli", "Makaron fusilli", "Фузіллі",
      listOf("fusilli", "фузіллі"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 500.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "egg_noodles", "Kluski jajeczne", "Яєчна локшина",
      listOf("makaron jajeczny", "makaron jajeczny domowy", "яєчна локшина", "chow mein"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 250.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "ramen_noodles", "Makaron ramen", "Локшина рамен",
      listOf("makaron instant ramen", "рамен локшина", "udon", "удон", "локшина удон"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 85.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "instant_soup", "Zupka błyskawiczna", "Суп швидкого приготування",
      listOf("zupa w torebce", "zupka chińska", "мівіна", "локшина швидкого приготування"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 70.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "wholewheat_flour", "Mąka pełnoziarnista", "Борошно цільнозернове",
      listOf("mąka graham pełnoziarnista", "цільнозернове борошно"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 1000.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "rye_flour", "Mąka żytnia", "Борошно житнє",
      listOf("mąka żytnia typ 720", "житнє борошно"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 1000.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "potato_starch", "Mąka ziemniaczana", "Картопляний крохмаль",
      listOf("skrobia ziemniaczana", "картопляний крохмаль"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "cornstarch", "Skrobia kukurydziana", "Кукурудзяний крохмаль",
      listOf("mąka kukurydziana skrobia", "кукурудзяний крохмаль"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 400.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "corn_tortilla", "Tortilla kukurydziana", "Кукурудзяна тортилья",
      listOf("tortilla kukurydziana mini", "кукурудзяна тортилья"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 8.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "bagel_roll", "Bajgiel", "Бейгл",
      listOf("bajgle pszenne", "бейгли"),
      AisleCategory.GRAINS_BAKERY, UnitCode.PCS, 4.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "bread_rusks", "Sucharki", "Сухарики хлібні",
      listOf("sucharki pszenne", "сухарі хлібні солодкі"),
      AisleCategory.GRAINS_BAKERY, UnitCode.GRAM, 180.0, referencePackPricePln = 4.49
    ),
    // PANTRY_SPICES
    CanonicalIngredient(
      "cheese_sauce", "Sos serowy", "Сирний соус",
      listOf("sos cheddar w słoiku", "сирний соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 250.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "tartar_sauce", "Sos tatarski", "Соус тартар",
      listOf("sos tatar", "соус тартар"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 250.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "sweet_chili_sauce", "Sos sweet chili", "Соус світ чилі",
      listOf("sos chili słodki", "солодкий чилі соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "sriracha_sauce", "Sos sriracha", "Соус шрірача",
      listOf("sos sriracha ostry", "шрірача соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 230.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "teriyaki_sauce", "Sos teriyaki", "Соус теріякі",
      listOf("sos teriyaki japoński", "теріякі соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 8.49
    ),
    CanonicalIngredient(
      "worcestershire_sauce", "Sos Worcestershire", "Вустерський соус",
      listOf("sos angielski worcestershire", "вустерський соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 150.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "oyster_sauce", "Sos ostrygowy", "Устричний соус",
      listOf("sos z ostryg", "устричний соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "caesar_dressing", "Sos caesar", "Соус цезар",
      listOf("dressing caesar", "соус цезар"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 7.49
    ),
    CanonicalIngredient(
      "thousand_island_sauce", "Sos tysiąca wysp", "Соус тисяча островів",
      listOf("sos tysiąca wysp pikantny", "соус тисяча островів"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 250.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "kebab_sauce", "Sos do kebaba", "Соус для кебабу",
      listOf("sos kebab czosnkowy", "кебаб соус"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 250.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "remoulade_sauce", "Sos remoulade", "Соус ремулад",
      listOf("remoulade", "ремулад"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "french_mustard", "Musztarda francuska", "Французька гірчиця",
      listOf("musztarda francuska łagodna", "французька гірчиця"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 185.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "dijon_mustard", "Musztarda Dijon", "Діжонська гірчиця",
      listOf("musztarda dijon", "діжонська гірчиця"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 185.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "honey_mustard", "Musztarda miodowa", "Медова гірчиця",
      listOf("musztarda miodowo-chrzanowa", "медова гірчиця"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 185.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "horseradish", "Chrzan", "Хрін",
      listOf("chrzan tarty", "тертий хрін"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 170.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "adjika", "Adżyka", "Аджика",
      listOf("pasta adżyka", "аджика"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 180.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "sun_dried_tomatoes", "Pomidory suszone", "Сушені томати",
      listOf("pomidory suszone w oleju", "сушені томати в олії"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 180.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "capers", "Kapary", "Капери",
      listOf("kapary w zalewie", "капери в розсолі"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 100.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "pickled_jalapenos", "Papryczki jalapeño marynowane", "Мариновані халапеньо",
      listOf("jalapeño w zalewie", "мариновані перці халапеньо"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 215.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "marinated_mushrooms", "Pieczarki marynowane", "Мариновані печериці",
      listOf("pieczarki w zalewie", "мариновані гриби"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "pickled_bell_pepper", "Papryka marynowana", "Маринований перець",
      listOf("papryka konserwowa w zalewie", "маринований перець"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "canned_green_peas", "Groszek konserwowy", "Горошок консервований",
      listOf("zielony groszek w puszce", "горошок консервований"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "baked_beans", "Fasolka w sosie pomidorowym", "Квасоля в томатному соусі",
      listOf("fasola po bretońsku", "квасоля в томатному соусі"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "hummus", "Hummus", "Хумус",
      listOf("pasta hummus klasyczny", "хумус класичний"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "peanut_butter", "Masło orzechowe", "Арахісова паста",
      listOf("masło orzechowe crunchy", "арахісове масло"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 350.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "chocolate_hazelnut_spread", "Krem czekoladowo-orzechowy", "Шоколадно-горіхова паста",
      listOf("krem czekoladowy do smarowania", "шоколадно-горіхова паста"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 350.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "strawberry_jam", "Dżem truskawkowy", "Джем з суниці",
      listOf("dżem truskawkowy niskosłodzony", "джем суничний"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 280.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "raspberry_jam", "Dżem malinowy", "Малиновий джем",
      listOf("dżem malinowy", "малиновий джем"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 280.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "plum_butter", "Powidła śliwkowe", "Сливове повидло",
      listOf("powidła śliwkowe tradycyjne", "сливове повидло"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "maple_syrup", "Syrop klonowy", "Кленовий сироп",
      listOf("syrop klonowy kanadyjski", "кленовий сироп"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "apple_cider_vinegar", "Ocet jabłkowy", "Яблучний оцет",
      listOf("ocet jabłkowy niefiltrowany", "яблучний оцет"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 500.0, referencePackPricePln = 7.49
    ),
    CanonicalIngredient(
      "balsamic_vinegar", "Ocet balsamiczny", "Бальзамічний оцет",
      listOf("ocet balsamiczny z Modeny", "бальзамічний оцет"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "spirit_vinegar", "Ocet spirytusowy", "Спиртовий оцет",
      listOf("ocet spirytusowy 10%", "спиртовий оцет"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 500.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "rice_vinegar", "Ocet ryżowy", "Рисовий оцет",
      listOf("ocet ryżowy do sushi", "рисовий оцет"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "coconut_oil", "Olej kokosowy", "Кокосова олія",
      listOf("olej kokosowy rafinowany", "кокосова олія"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 400.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "sesame_oil", "Olej sezamowy", "Кунжутна олія",
      listOf("olej sezamowy prażony", "кунжутна олія"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "linseed_oil", "Olej lniany", "Лляна олія",
      listOf("olej lniany tłoczony na zimno", "лляна олія"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 250.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "baking_powder", "Proszek do pieczenia", "Розпушувач тіста",
      listOf("proszek do pieczenia w saszetkach", "розпушувач для тіста"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 30.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "baking_soda", "Soda oczyszczona", "Харчова сода",
      listOf("soda oczyszczona spożywcza", "харчова сода"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 80.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "dry_yeast", "Drożdże suszone", "Сухі дріжджі",
      listOf("drożdże instant", "сухі дріжджі"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 7.0, referencePackPricePln = 1.99
    ),
    CanonicalIngredient(
      "vanilla_sugar", "Cukier wanilinowy", "Ванільний цукор",
      listOf("cukier wanilinowy z prawdziwą wanilią", "ванільний цукор"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 32.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "powdered_sugar", "Cukier puder", "Цукрова пудра",
      listOf("cukier puder gruboziarnisty", "цукрова пудра"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "brown_sugar", "Cukier brązowy", "Коричневий цукор",
      listOf("cukier brązowy trzcinowy", "коричневий цукор"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 500.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "cane_sugar", "Cukier trzcinowy", "Тростинний цукор",
      listOf("cukier trzcinowy nierafinowany", "тростинний цукор"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 1000.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "sweetener_erythritol", "Erytrytol / Ksylitol", "Еритрит / Ксиліт",
      listOf("słodzik erytrytol", "ксиліт замінник цукру"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 400.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "gelatin", "Żelatyna", "Желатин",
      listOf("żelatyna wieprzowa w listkach", "желатин листовий"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "agar_agar", "Agar agar", "Агар-агар",
      listOf("agar agar roślinny żelujący", "агар-агар"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 25.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "citric_acid", "Kwasek cytrynowy", "Лимонна кислота",
      listOf("kwasek cytrynowy spożywczy", "лимонна кислота"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 25.0, referencePackPricePln = 1.99
    ),
    CanonicalIngredient(
      "poppy_seeds", "Mak", "Мак",
      listOf("mak niebieski do strucli", "мак харчовий"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "coconut_flakes", "Wiórki kokosowe", "Кокосова стружка",
      listOf("wiórki kokosowe wiórkowane", "кокосова стружка"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 100.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "almonds", "Migdały", "Мигдаль",
      listOf("migdały bez skórki łuskane", "лущений мигдаль"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "cashews", "Nerkowce", "Кешью",
      listOf("orzechy nerkowca", "кеш'ю"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "pistachios", "Pistacje", "Фісташки",
      listOf("pistacje solone w łupince", "солоні фісташки"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 16.99
    ),
    CanonicalIngredient(
      "hazelnuts", "Orzechy laskowe", "Фундук",
      listOf("orzechy laskowe łuskane", "фундук лущений"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "peanuts_raw", "Orzeszki ziemne łuskane", "Лущений арахіс",
      listOf("orzeszki arachidowe surowe", "лущений арахіс"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "pumpkin_seeds", "Pestki dyni", "Насіння гарбуза",
      listOf("pestki dyni łuskane", "гарбузове насіння"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "sunflower_seeds", "Pestki słonecznika", "Насіння соняшнику",
      listOf("słonecznik łuskany jadalny", "соняшникове насіння"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "chia_seeds", "Siemię chia", "Насіння чіа",
      listOf("ziarna chia", "чіа насіння"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "flaxseed", "Siemię lniane", "Лляне насіння",
      listOf("len siemię mielone", "лляне насіння"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 300.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "raisins", "Rodzynki", "Родзинки",
      listOf("rodzynki sułtańskie", "золотисті родзинки"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "dried_dates", "Daktyle suszone", "Сушені фініки",
      listOf("daktyle bez pestek", "фініки сушені"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "prunes", "Śliwki suszone", "Чорнослив",
      listOf("suszone śliwki bez pestek", "чорнослив"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "dried_apples", "Jabłka suszone", "Сушені яблука",
      listOf("suszone jabłka", "krążki jabłkowe suszone", "сушені яблука"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 100.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "dried_pears", "Gruszki suszone", "Сушені груші",
      listOf("suszone gruszki", "сушені груші"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "dried_apricots", "Morele suszone", "Курага",
      listOf("suszone morele", "курага"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 200.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "dried_cranberries", "Żurawina suszona", "Сушена журавлина",
      listOf("żurawina suszona słodzona", "сушена журавлина"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 150.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "paprika_sweet", "Papryka słodka mielona", "Мелена солодка паприка",
      listOf("papryka słodka czerwona mielona", "паприка солодка мелена"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "paprika_smoked", "Papryka wędzona", "Копчена паприка",
      listOf("papryka wędzona mielona", "копчена паприка мелена"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "paprika_hot", "Papryka ostra mielona", "Гостра мелена паприка",
      listOf("papryka ostra czerwona mielona", "гостра паприка мелена"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "turmeric", "Kurkuma", "Куркума",
      listOf("kurkuma mielona", "мелена куркума"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "cumin", "Kmin rzymski", "Кумін (зіра)",
      listOf("kmin rzymski mielony", "мелений кумін"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "coriander_seed", "Kolendra mielona", "Мелений коріандр",
      listOf("kolendra ziarna mielone", "мелений коріандр"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 15.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "granulated_garlic", "Czosnek granulowany", "Гранульований часник",
      listOf("czosnek granulowany suszony", "гранульований часник"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 30.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "dried_onion", "Cebula suszona", "Сушена цибуля",
      listOf("cebula suszona granulowana", "сушена цибуля"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 30.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "dried_oregano", "Oregano suszone", "Сушений орегано",
      listOf("oregano suszone liście", "сушений орегано"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "dried_basil", "Bazylia suszona", "Сушений базилік",
      listOf("bazylia suszona liście", "сушений базилік"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "thyme_dried", "Tymianek suszony", "Сушений тим'ян",
      listOf("tymianek suszony liście", "сушений тим'ян"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "rosemary_dried", "Rozmaryn suszony", "Сушений розмарин",
      listOf("rozmaryn suszony liście", "сушений розмарин"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "marjoram", "Majeranek", "Майоран",
      listOf("majeranek suszony", "сушений майоран"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 1.99
    ),
    CanonicalIngredient(
      "herbes_de_provence", "Zioła prowansalskie", "Прованські трави",
      listOf("zioła prowansalskie suszone", "прованські трави сушені"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "bay_leaf", "Liść laurowy", "Лавровий лист",
      listOf("listki laurowe suszone", "сушений лавровий лист"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 5.0, referencePackPricePln = 1.49
    ),
    CanonicalIngredient(
      "allspice", "Ziele angielskie", "Перець душистий",
      listOf("ziele angielskie całe", "душистий перець"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 15.0, referencePackPricePln = 1.99
    ),
    CanonicalIngredient(
      "cinnamon", "Cynamon", "Кориця",
      listOf("cynamon mielony", "мелена кориця"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "cloves_spice", "Goździki", "Гвоздика",
      listOf("goździki całe suszone", "сушена гвоздика"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "nutmeg", "Gałka muszkatołowa", "Мускатний горіх",
      listOf("gałka muszkatołowa mielona", "мелений мускатний горіх"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 15.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "ground_ginger", "Imbir mielony", "Мелений імбир",
      listOf("imbir mielony suszony", "мелений сушений імбир"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 15.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "cardamom", "Kardamon", "Кардамон",
      listOf("kardamon mielony", "мелений кардамон"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 10.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "chicken_seasoning", "Przyprawa do kurczaka", "Приправа для курки",
      listOf("przyprawa do kurczaka ziołowa", "приправа для курки"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "grill_seasoning", "Przyprawa do grilla", "Приправа для гриля",
      listOf("przyprawa grillowa", "приправа для гриля"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "gyros_seasoning", "Przyprawa do gyrosa", "Приправа для гіроса",
      listOf("przyprawa gyros", "приправа для гіроса"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "fish_seasoning", "Przyprawa do ryb", "Приправа для риби",
      listOf("przyprawa do ryb ziołowa", "приправа для риби"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 20.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "stock_cubes", "Kostka rosołowa", "Бульонні кубики",
      listOf("kostki rosołowe drobiowe", "бульонні кубики курячі"),
      AisleCategory.PANTRY_SPICES, UnitCode.GRAM, 60.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "chicken_stock", "Bulion drobiowy", "Курячий бульйон",
      listOf("bulion drobiowy płynny", "рідкий курячий бульйон"),
      AisleCategory.PANTRY_SPICES, UnitCode.MILLILITER, 500.0, referencePackPricePln = 4.49
    ),
    // DAIRY_EGGS
    CanonicalIngredient(
      "maasdam_cheese", "Ser maasdam", "Сир маасдам",
      listOf("maasdam w plastrach", "сир маасдам"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "radamer_cheese", "Ser radamer", "Сир радамер",
      listOf("radamer w plastrach", "сир радамер"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "smoked_cheese", "Ser wędzony (oscypek)", "Копчений сир",
      listOf("ser wędzony oscypek", "копчений овечий сир"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "mozzarella_grated", "Mozzarella tarta", "Терта моцарела",
      listOf("mozzarella tarta do pizzy", "терта моцарела"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "mozzarella_mini", "Mozzarella mini kulki", "Моцарела мінікульки",
      listOf("mozzarella perełki", "моцарела мінікульки"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 100.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "burrata_cheese", "Burrata", "Бурата",
      listOf("burrata kremowa", "бурата"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 125.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "mascarpone", "Mascarpone", "Маскарпоне",
      listOf("mascarpone włoskie", "маскарпоне"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "ricotta_cheese", "Ricotta", "Рікотта",
      listOf("ricotta włoska", "рікотта"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, referencePackPricePln = 8.49
    ),
    CanonicalIngredient(
      "brie_cheese", "Brie", "Брі",
      listOf("ser brie francuski", "сир брі"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "camembert_cheese", "Camembert", "Камамбер",
      listOf("ser camembert", "сир камамбер"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 120.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "blue_cheese", "Ser pleśniowy (gorgonzola)", "Сир з пліснявою",
      listOf("ser gorgonzola", "сир з голубою пліснявою"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 100.0, referencePackPricePln = 13.99
    ),
    CanonicalIngredient(
      "halloumi_cheese", "Halloumi", "Халумі",
      listOf("ser halloumi", "сир халумі"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "processed_cheese", "Ser topiony", "Плавлений сир",
      listOf("ser topiony w trójkątach", "плавлений сир у трикутниках"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 100.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "goat_cheese", "Ser kozi", "Козячий сир",
      listOf("ser kozi w kulkach", "козячий сир"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "lactose_free_milk", "Mleko bez laktozy", "Безлактозне молоко",
      listOf("mleko laktozowolne", "безлактозне молоко"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "condensed_milk", "Mleko skondensowane", "Згущене молоко",
      listOf("mleko zagęszczone słodzone", "згущене молоко"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 400.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "kajmak_spread", "Masa kajmakowa", "Карамельна маса каймак",
      listOf("masa kajmakowa krówkowa", "карамельна маса"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 400.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "cream_12", "Śmietanka 12%", "Вершки 12%",
      listOf("śmietanka płynna 12%", "вершки 12%"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 200.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "cream_18", "Śmietanka 18%", "Вершки 18%",
      listOf("śmietanka 18% kuchenna", "вершки 18%"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 200.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "spray_whipped_cream", "Śmietana w sprayu", "Збиті вершки в балоні",
      listOf("bita śmietana w aerozolu", "збиті вершки в балоні"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "ayran_drink", "Ayran", "Айран",
      listOf("ayran napój jogurtowy", "айран"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 450.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "skyr_fruit", "Skyr owocowy", "Скір фруктовий",
      listOf("skyr z owocami", "скір фруктовий"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 4.99
    ),
    CanonicalIngredient(
      "fruit_yogurt", "Jogurt owocowy", "Фруктовий йогурт",
      listOf("jogurt owocowy kremowy", "фруктовий йогурт"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 2.99
    ),
    CanonicalIngredient(
      "drinking_yogurt", "Jogurt pitny", "Питний йогурт",
      listOf("jogurt pitny w butelce", "питний йогурт"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 290.0, referencePackPricePln = 3.49
    ),
    CanonicalIngredient(
      "protein_pudding", "Pudding proteinowy", "Протеїновий пудинг",
      listOf("pudding wysokobiałkowy", "протеїновий пудинг"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "chocolate_dessert", "Deser czekoladowy", "Шоколадний десерт",
      listOf("deser czekoladowo-śmietankowy", "шоколадний десерт"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 150.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "curd_snack", "Serek homogenizowany", "Гомогенізований сирок",
      listOf("serek homogenizowany waniliowy", "гомогенізований сирок"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 140.0, referencePackPricePln = 2.49
    ),
    CanonicalIngredient(
      "margarine", "Margaryna", "Маргарин",
      listOf("margaryna kostka", "маргарин"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 250.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "clarified_butter", "Masło klarowane (ghee)", "Масло гхі",
      listOf("masło klarowane ghee", "масло гхі"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "fresh_yeast", "Drożdże świeże", "Свіжі дріжджі",
      listOf("drożdże piekarskie świeże", "свіжі дріжджі"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 100.0, referencePackPricePln = 1.99
    ),
    CanonicalIngredient(
      "quail_eggs", "Jaja przepiórcze", "Перепелині яйця",
      listOf("jajka przepiórcze", "перепелині яйця"),
      AisleCategory.DAIRY_EGGS, UnitCode.PCS, 12.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "soy_milk", "Napój sojowy", "Соєве молоко",
      listOf("mleko sojowe napój roślinny", "соєве молоко"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "coconut_barista_drink", "Napój kokosowy barista", "Кокосовий напій баріста",
      listOf("napój kokosowy do kawy", "кокосовий напій баріста"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "rice_drink", "Napój ryżowy", "Рисове молоко",
      listOf("mleko ryżowe napój roślinny", "рисове молоко"),
      AisleCategory.DAIRY_EGGS, UnitCode.MILLILITER, 1000.0, referencePackPricePln = 7.49
    ),
    CanonicalIngredient(
      "tofu_smoked", "Tofu wędzone", "Тофу копчене",
      listOf("tofu wędzone kostka", "тофу копчене"),
      AisleCategory.DAIRY_EGGS, UnitCode.GRAM, 200.0, referencePackPricePln = 7.99
    ),
    // MEAT_FISH
    CanonicalIngredient(
      "chicken_drumsticks", "Pałki z kurczaka", "Курячі гомілки",
      listOf("pałki kurczaka świeże", "курячі гомілки"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 600.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "chicken_thighs", "Udka z kurczaka", "Курячі стегна",
      listOf("udka kurczaka świeże", "курячі стегна"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 600.0, referencePackPricePln = 9.49
    ),
    CanonicalIngredient(
      "chicken_wings", "Skrzydełka z kurczaka", "Курячі крильця",
      listOf("skrzydełka kurczaka świeże", "курячі крильця"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 600.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "whole_chicken", "Kurczak cały", "Курка ціла",
      listOf("kurczak cały świeży", "ціла курка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 1600.0, referencePackPricePln = 16.99
    ),
    CanonicalIngredient(
      "chicken_hearts", "Serca i żołądki kurczaka", "Курячі серця і шлунки",
      listOf("podroby z kurczaka", "курячі серця та шлунки"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "chicken_liver", "Wątróbka drobiowa", "Куряча печінка",
      listOf("wątróbka z kurczaka świeża", "куряча печінка свіжа"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "turkey_breast_fillet", "Filet z indyka", "Філе індички",
      listOf("filet z piersi indyka", "філе індички"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 15.99
    ),
    CanonicalIngredient(
      "minced_turkey", "Mięso mielone z indyka", "Фарш індичий",
      listOf("mielone z indyka", "індичий фарш"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "duck_breast", "Pierś z kaczki", "Качина грудка",
      listOf("filet z kaczki", "качина грудка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 350.0, referencePackPricePln = 24.99
    ),
    CanonicalIngredient(
      "pork_neck", "Karkówka wieprzowa", "Свиняча шия",
      listOf("karkówka", "karkówka wieprzowa świeża", "свиняча шия"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 15.99
    ),
    CanonicalIngredient(
      "pork_shoulder", "Łopatka wieprzowa", "Свиняча лопатка",
      listOf("łopatka", "łopatka wieprzowa bez kości", "свиняча лопатка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 13.99
    ),
    CanonicalIngredient(
      "pork_ribs", "Żeberka wieprzowe", "Свинячі реберця",
      listOf("żeberka wieprzowe surowe", "свинячі реберця"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 600.0, referencePackPricePln = 16.99
    ),
    CanonicalIngredient(
      "pork_tenderloin", "Polędwiczka wieprzowa", "Свиняча вирізка",
      listOf("polędwica wieprzowa surowa", "свиняча вирізка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "pork_knuckle", "Golonka wieprzowa", "Свиняча голяшка",
      listOf("golonka surowa", "свиняча голяшка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 800.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "veal_meat", "Cielęcina", "Телятина",
      listOf("cielęcina sznycelowa", "телятина"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 29.99
    ),
    CanonicalIngredient(
      "lamb_meat", "Jagnięcina", "Баранина",
      listOf("udziec jagnięcy", "баранина"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 34.99
    ),
    CanonicalIngredient(
      "raw_bacon", "Boczek surowy", "Сирий бекон",
      listOf("boczek surowy płat", "сирий бекон шматок"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "smoked_bacon_slices", "Boczek wędzony w plastrach", "Копчений бекон у нарізці",
      listOf("boczek wędzony plastry", "копчений бекон у нарізці"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 150.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "pork_ham_cooked", "Szynka wieprzowa gotowana", "Варена свиняча шинка",
      listOf("szynka wiejska gotowana", "варена свиняча шинка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 150.0, referencePackPricePln = 7.49
    ),
    CanonicalIngredient(
      "poultry_ham", "Szynka z indyka/kurczaka", "Шинка з індички/курки",
      listOf("szynka drobiowa w plastrach", "шинка з індички"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 150.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "poledwica_sopocka", "Polędwica sopocka", "Копчена свиняча вирізка",
      listOf("polędwica sopocka wędzona", "сопоцька вирізка копчена"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 100.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "salami_sliced", "Salami", "Салямі",
      listOf("salami w plastrach", "салямі"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 100.0, referencePackPricePln = 8.49
    ),
    CanonicalIngredient(
      "pepperoni_sliced", "Pepperoni w plastrach", "Пепероні у нарізці",
      listOf("pepperoni plastry", "пепероні у нарізці"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 100.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "chorizo_sausage", "Chorizo", "Чорізо",
      listOf("kiełbasa chorizo", "чорізо"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 200.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "prosciutto_ham", "Prosciutto (szynka parmeńska)", "Прошутто",
      listOf("szynka parmeńska", "прошутто"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 80.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "kabanosy_sausage", "Kabanosy", "Кабаноси",
      listOf("kabanosy wędzone", "кабаноси"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 180.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "frankfurters_thin", "Parówki cienkie", "Тонкі сосиски",
      listOf("parówki drobiowe cienkie", "тонкі сосиски"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "silesian_sausage", "Kiełbasa śląska", "Сілезька ковбаса",
      listOf("kiełbasa śląska parzona", "сілезька ковбаса"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 13.99
    ),
    CanonicalIngredient(
      "white_sausage", "Biała kiełbasa", "Біла ковбаса",
      listOf("biała kiełbasa surowa", "біла ковбаса"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "krakowska_sausage", "Krakowska sucha", "Краківська суха ковбаса",
      listOf("kiełbasa krakowska sucha", "краківська суха ковбаса"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 250.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "blood_sausage", "Kaszanka", "Кашанка",
      listOf("kaszanka wiejska", "кашанка"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "pate_liver", "Pasztet", "Паштет",
      listOf("pasztet drobiowy", "паштет"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 125.0, referencePackPricePln = 3.99
    ),
    CanonicalIngredient(
      "herring_fish", "Śledzie w oleju/śmietanie", "Оселедець в олії/сметані",
      listOf("śledzie matias w oleju", "оселедець у сметані"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "smoked_mackerel", "Makrela wędzona", "Копчена скумбрія",
      listOf("makrela wędzona filet", "копчена скумбрія"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "smoked_salmon", "Łosoś wędzony", "Копчений лосось",
      listOf("łosoś wędzony w plastrach", "копчений лосось"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 100.0, referencePackPricePln = 15.99
    ),
    CanonicalIngredient(
      "fresh_salmon", "Łosoś świeży filet", "Свіже філе лосося",
      listOf("łosoś świeży bez skóry", "свіже філе лосося без шкіри"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 22.99
    ),
    CanonicalIngredient(
      "pollock_fillet", "Filet z mintaja", "Філе мінтая",
      listOf("filet z mintaja mrożony", "філе мінтая"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 400.0, referencePackPricePln = 14.99
    ),
    CanonicalIngredient(
      "trout_fish", "Pstrąg", "Форель",
      listOf("pstrąg świeży cały", "форель"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 350.0, referencePackPricePln = 16.99
    ),
    CanonicalIngredient(
      "mackerel_fresh", "Makrela świeża", "Скумбрія свіжа",
      listOf("makrela mrożona", "makrela tusza", "скумбрія заморожена"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 500.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "carp_fish", "Karp", "Карп",
      listOf("karp świeży cały", "карп"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 1000.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "halibut_fish", "Halibut", "Палтус",
      listOf("filet z halibuta", "філе палтуса"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 29.99
    ),
    CanonicalIngredient(
      "canned_sardines", "Sardynki w oleju", "Сардини в олії",
      listOf("sardynki w oliwie", "сардини в олії"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 125.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "canned_sprats_tomato", "Szprot w pomidorach", "Шпроти в томаті",
      listOf("szprot w sosie pomidorowym", "шпроти в томатному соусі"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 170.0, referencePackPricePln = 4.49
    ),
    CanonicalIngredient(
      "canned_mackerel", "Makrela konserwowa w oleju", "Скумбрія консервована в олії",
      listOf("makrela w oleju konserwowa", "консервована скумбрія в олії"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 170.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "crab_sticks", "Paluszki krabowe (surimi)", "Крабові палички",
      listOf("paluszki surimi", "крабові палички"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 200.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "shrimp_seafood", "Krewetki", "Креветки",
      listOf("krewetki mrożone obrane", "креветки"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 200.0, referencePackPricePln = 19.99
    ),
    CanonicalIngredient(
      "seafood_mix", "Mieszanka owoców morza", "Морський мікс",
      listOf("koktajl z owoców morza", "морський мікс"),
      AisleCategory.MEAT_FISH, UnitCode.GRAM, 300.0, referencePackPricePln = 16.99
    ),
    // FROZEN
    CanonicalIngredient(
      "frozen_fries", "Frytki mrożone", "Заморожена картопля фрі",
      listOf("frytki mrożone proste", "заморожена картопля фрі"),
      AisleCategory.FROZEN, UnitCode.GRAM, 1000.0, referencePackPricePln = 7.99
    ),
    CanonicalIngredient(
      "frozen_fries_crinkle", "Frytki karbowane", "Хвиляста картопля фрі",
      listOf("frytki steakhouse karbowane", "хвиляста картопля фрі"),
      AisleCategory.FROZEN, UnitCode.GRAM, 1000.0, referencePackPricePln = 8.49
    ),
    CanonicalIngredient(
      "potato_wedges", "Ćwiartki ziemniaczane", "Картопляні часточки",
      listOf("ćwiartki ziemniaczane mrożone", "картопляні часточки заморожені"),
      AisleCategory.FROZEN, UnitCode.GRAM, 750.0, referencePackPricePln = 8.99
    ),
    CanonicalIngredient(
      "pelmeni_dumplings", "Pielmieni", "Пельмені",
      listOf("pielmieni z mięsem mrożone", "пельмені з мʼясом"),
      AisleCategory.FROZEN, UnitCode.GRAM, 400.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "uszka_mushroom", "Uszka z grzybami", "Вушка з грибами",
      listOf("uszka grzybowe mrożone", "вушка з грибами"),
      AisleCategory.FROZEN, UnitCode.GRAM, 300.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "pyzy_dumplings", "Pyzy", "Пизи",
      listOf("pyzy ziemniaczane mrożone", "картопляні пизи"),
      AisleCategory.FROZEN, UnitCode.GRAM, 500.0, referencePackPricePln = 8.49
    ),
    CanonicalIngredient(
      "frozen_pizza", "Pizza mrożona", "Заморожена піца",
      listOf("pizza mrożona margherita", "заморожена піца маргарита"),
      AisleCategory.FROZEN, UnitCode.GRAM, 400.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "zapiekanka_frozen", "Zapiekanka mrożona", "Заморожена запіканка",
      listOf("zapiekanka bagietka mrożona", "заморожена запіканка"),
      AisleCategory.FROZEN, UnitCode.GRAM, 230.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "fish_fingers", "Paluszki rybne", "Рибні палички",
      listOf("paluszki rybne panierowane", "рибні палички"),
      AisleCategory.FROZEN, UnitCode.GRAM, 250.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "chicken_nuggets", "Nuggetsy z kurczaka", "Курячі нагетси",
      listOf("nuggetsy kurczak mrożone", "курячі нагетси"),
      AisleCategory.FROZEN, UnitCode.GRAM, 250.0, referencePackPricePln = 9.49
    ),
    CanonicalIngredient(
      "cordon_bleu_frozen", "Cordon bleu", "Кордон блю",
      listOf("kotlet cordon bleu mrożony", "кордон блю"),
      AisleCategory.FROZEN, UnitCode.GRAM, 300.0, referencePackPricePln = 12.99
    ),
    CanonicalIngredient(
      "frozen_spinach", "Szpinak mrożony", "Заморожений шпинат",
      listOf("szpinak siekany mrożony", "заморожений шпинат"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "frozen_broccoli", "Brokuły mrożone", "Заморожена броколі",
      listOf("brokuły różyczki mrożone", "заморожена броколі"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "frozen_cauliflower", "Kalafior mrożony", "Заморожена цвітна капуста",
      listOf("kalafior różyczki mrożone", "заморожена цвітна капуста"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 6.49
    ),
    CanonicalIngredient(
      "frozen_green_beans", "Fasolka szparagowa mrożona", "Заморожена стручкова квасоля",
      listOf("fasolka szparagowa cała mrożona", "заморожена стручкова квасоля"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 5.99
    ),
    CanonicalIngredient(
      "frozen_green_peas", "Groszek zielony mrożony", "Заморожений зелений горошок",
      listOf("groszek mrożony konserwowy", "заморожений зелений горошок"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "frozen_soup_vegetables", "Włoszczyzna mrożona", "Заморожена суповна зелень",
      listOf("mieszanka warzyw na zupę mrożona", "заморожена суповна зелень"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 5.49
    ),
    CanonicalIngredient(
      "frozen_stir_fry_vegetables", "Warzywa na patelnię mrożone", "Заморожені овочі для смаження",
      listOf("mieszanka warzyw azjatyckich mrożona", "заморожені овочі для смаження"),
      AisleCategory.FROZEN, UnitCode.GRAM, 450.0, referencePackPricePln = 6.99
    ),
    CanonicalIngredient(
      "frozen_strawberries", "Truskawki mrożone", "Заморожена суниця",
      listOf("truskawki mrożone całe", "заморожена суниця"),
      AisleCategory.FROZEN, UnitCode.GRAM, 300.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "frozen_raspberries", "Malina mrożona", "Заморожена малина",
      listOf("malina mrożona cała", "заморожена малина"),
      AisleCategory.FROZEN, UnitCode.GRAM, 300.0, referencePackPricePln = 11.99
    ),
    CanonicalIngredient(
      "frozen_cherries", "Wiśnie mrożone", "Заморожена вишня",
      listOf("wiśnie mrożone bez pestek", "заморожена вишня без кісточок"),
      AisleCategory.FROZEN, UnitCode.GRAM, 300.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "frozen_forest_berries", "Owoce leśne mrożone", "Заморожені лісові ягоди",
      listOf("mieszanka owoców leśnych mrożona", "заморожені лісові ягоди"),
      AisleCategory.FROZEN, UnitCode.GRAM, 300.0, referencePackPricePln = 10.99
    ),
    CanonicalIngredient(
      "vanilla_ice_cream", "Lody waniliowo-czekoladowe", "Ванільно-шоколадне морозиво",
      listOf("lody w wiaderku", "ванільно-шоколадне морозиво"),
      AisleCategory.FROZEN, UnitCode.GRAM, 500.0, referencePackPricePln = 9.99
    ),
    CanonicalIngredient(
      "ice_cream_cones", "Lody w rożku / na patyku", "Морозиво в рожку / на паличці",
      listOf("lody na patyku w czekoladzie", "морозиво на паличці"),
      AisleCategory.FROZEN, UnitCode.PCS, 6.0, referencePackPricePln = 9.99
    ),
  )
}
