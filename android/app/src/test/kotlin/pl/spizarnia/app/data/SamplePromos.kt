package pl.spizarnia.app.data

import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.StorePromo

/** Made-up offers of two shops for tests that need some; the app itself ships none. */
object SamplePromos {

  val all: List<StorePromo> = listOf(
    StorePromo("pr_bied_chicken", "biedronka", "chicken_fillet", "Filet z piersi kurczaka Kraina Mięs 500 g", "Куряче філе Kraina Mięs, 500 г", 500.0, "g", 9.99, 13.49, 26, "Z kartą Moja Biedronka", ""),
    StorePromo("pr_bied_butter", "biedronka", "butter", "Masło Ekstra Polskie Mlekovita 200 g", "Масло Mlekovita 82%, 200 г", 200.0, "g", 4.99, 7.49, 33, "Z kartą Moja Biedronka", "", loyaltyCard = "Moja Biedronka"),
    StorePromo("pr_bied_milk_2plus2", "biedronka", "milk", "Mleko UHT 3,2% Łaciate 1 l", "Молоко Łaciate 3,2%, 1 л", 1000.0, "ml", 1.99, 3.99, 50, "Z kartą Moja Biedronka", "", PromoMechanicType.BUY_X_GET_Y_FREE, minBuyQty = 4, freeQty = 2, promoBadgePl = "2+2 GRATIS", promoBadgeUk = "2+2 БЕЗКОШТОВНО", loyaltyCard = "Moja Biedronka", limitLabel = "Limit dzienny 6 szt."),
    StorePromo("pr_bied_parowki_drugi70", "biedronka", "sausage", "Parówki drobiowe Berlinki 300 g", "Сосиски Berlinki, 300 г", 300.0, "g", 4.54, 6.99, 35, "Drugi -70%", "", PromoMechanicType.SECOND_PERCENT_OFF, minBuyQty = 2, secondDiscountPercent = 70, promoBadgePl = "Drugi -70%", promoBadgeUk = "Другий -70%", loyaltyCard = "Moja Biedronka", limitLabel = "Limit dzienny 3 szt."),
    StorePromo("pr_bied_twarog", "biedronka", "twarog", "Twaróg półtłusty Delikate 250 g", "Сир кисломолочний Delikate, 250 г", 250.0, "g", 3.99, 5.29, 25, "Gazetka tygodnia", ""),
    StorePromo("pr_bied_eggs", "biedronka", "eggs", "Jaja z chowu ściółkowego Moja Kurka 10 szt.", "Яйця Moja Kurka, 10 шт", 10.0, "pcs", 7.99, 9.99, 20, "Gazetka tygodnia", ""),
    StorePromo("pr_bied_cheese", "biedronka", "hard_cheese", "Ser Gouda w plastrach Światowid 400 g", "Сир Гауда Światowid, 400 г", 400.0, "g", 9.49, 12.99, 27, "Supercena", ""),
    StorePromo("pr_bied_tomatoes", "biedronka", "tomatoes", "Pomidory malinowe polskie (~4 szt.)", "Помідори малинові (~4 шт)", 4.0, "pcs", 5.99, 8.49, 29, "Świeży targ", ""),
    StorePromo("pr_bied_pierogi", "biedronka", "pierogi_frozen", "Pierogi ruskie Nasze Smaki 400 g", "Вареники Nasze Smaki, 400 г", 400.0, "g", 6.49, 8.99, 28, "Gazetka tygodnia", ""),
    StorePromo("pr_bied_banana", "biedronka", "banana", "Banany na wagę (~4 szt.)", "Банани (~4 шт)", 4.0, "pcs", 2.99, 6.99, 57, "Świeży targ", ""),
    StorePromo("pr_lidl_chicken", "lidl", "chicken_fillet", "Rzeźnik Filet z piersi kurczaka XXL 500 g", "Філе куряче Rzeźnik, 500 г", 500.0, "g", 9.79, 13.29, 26, "Lidl Plus", ""),
    StorePromo("pr_lidl_mushrooms", "lidl", "mushrooms", "Pieczarki świeże polskie 500 g", "Печериці, 500 г", 500.0, "g", 5.49, 7.69, 29, "Ryneczek Lidla", ""),
    StorePromo("pr_lidl_avocado", "lidl", "avocado", "Awokado Hass dojrzałe 1 szt.", "Авокадо Hass, стигле", 1.0, "pcs", 3.99, 5.99, 33, "1 szt", ""),
    StorePromo("pr_lidl_milk", "lidl", "milk", "Mleko UHT Pilos 3,2% 1 l", "Молоко Pilos 3,2%, 1 л", 1000.0, "ml", 2.79, 3.69, 24, "Przy zakupie 3 szt.", "", PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 3, promoBadgePl = "Przy zakupie 3 szt.", promoBadgeUk = "При купівлі 3 шт", loyaltyCard = "Lidl Plus"),
    StorePromo("pr_lidl_pasta", "lidl", "pasta", "Makaron Combino Spaghetti 500 g", "Спагеті Combino, 500 г", 500.0, "g", 3.49, 4.79, 27, "Lidl Plus", ""),
    StorePromo("pr_lidl_minced", "lidl", "minced_meat", "Mięso mielone z łopatki Rzeźnik 500 g", "Фарш свинячий Rzeźnik, 500 г", 500.0, "g", 8.99, 12.49, 28, "Lidl Plus", ""),
    StorePromo("pr_lidl_berries", "lidl", "berries", "Borówki lub truskawki 250 g", "Лохина або полуниця", 250.0, "g", 7.99, 11.99, 33, "250 г", "")
  )
}
