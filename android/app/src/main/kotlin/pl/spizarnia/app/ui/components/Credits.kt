package pl.spizarnia.app.ui.components

import android.content.Context

/** Whose work is in the app: product photos, libraries, fonts, the recognition model. Shown in Profile → Licences. */
object Credits {

  /** One photo from Wikimedia Commons. [productIds] are the catalogue products it stands for (CanonicalPhotoCatalog). */
  data class Photo(val file: String, val author: String, val licence: String, val productIds: List<String>) {
    val url: String get() = "https://commons.wikimedia.org/wiki/File:" + file.replace("(", "%28").replace(")", "%29")
  }

  data class Work(val name: String, val licence: String)

  /** Authors and licences as Commons gave them on 2026-12-25. */
  val PHOTOS: List<Photo> = listOf(
    Photo("Artichoke.jpg", "Patchallel", "CC BY 2.5", listOf("artichoke_vegetable")),
    Photo("BasilPesto.JPG", "Ɱ", "CC BY-SA 3.0", listOf("pesto")),
    Photo("Cauliflower.jpg", "Qurqa", "CC BY-SA 3.0", listOf("cauliflower", "frozen_cauliflower")),
    Photo("Coconut_oil_2.jpg", "Tiia Monto", "CC BY-SA 4.0", listOf("coconut_oil")),
    Photo("Cottage_Cheese.jpg", "Stu Spivack", "CC BY-SA 2.0", listOf("cottage_cheese")),
    Photo("Croissant.jpg", "JidGom", "CC BY-SA 3.0", listOf("croissant")),
    Photo("Fusilli_bucati.jpg", "Popo le Chien", "CC0", listOf("fusilli")),
    Photo("Fuyu_persimmon.jpg", "USDA", "Public domain", listOf("persimmon_fruit")),
    Photo("Grapes_(2).jpg", "Renee Comet", "Public domain", listOf("grapes", "green_grapes")),
    Photo(
      "USDA_Eat_Healthy_Food_Group_Gallery_serving_size_medium_bunch_purple_grapes.jpg",
      "USDA", "Public domain", listOf("red_grapes")
    ),
    Photo("Hazelnuts.jpg", "Fir0002", "CC BY-SA 3.0", listOf("hazelnuts")),
    Photo("Kohlrabi.jpg", "Ross Burgess", "CC BY-SA 3.0", listOf("kohlrabi")),
    Photo("Laundry_detergent_pods.jpg", "ajcespedes", "CC0", listOf("laundry_capsules")),
    Photo("Mandarin_Oranges_(Citrus_Reticulata).jpg", "Joe Ravi", "CC BY-SA 3.0", listOf("mandarin")),
    Photo("Pickled_cucumber_2.jpg", "Tiia Monto", "CC BY-SA 4.0", listOf("pickles", "pickled_gherkins")),
    Photo("Pistachio.jpg", "Kobi Schutz", "CC BY-SA 3.0", listOf("pistachios")),
    Photo("Plums.jpg", "Fir0002", "CC BY-SA 3.0", listOf("plum")),
    Photo("Pomelo.jpg", "Allen Timothy Chang", "CC BY-SA 3.0", listOf("pomelo_fruit")),
    Photo("Roll_of_Paper_Towels.jpg", "MrBeastRapper", "CC BY-SA 4.0", listOf("paper_towels")),
    Photo("Sesame_oil.jpg", "Mariko GODA", "CC BY-SA 3.0", listOf("sesame_oil")),
    Photo("Toilet_paper_roll.jpg", "Cmann999", "CC BY-SA 4.0", listOf("toilet_paper")),
    Photo("Watermelon_cut.jpg", "B SAYnT", "CC BY-SA 4.0", listOf("watermelon"))
  )

  val WORKS: List<Work> = listOf(
    Work("AndroidX, Jetpack Compose, CameraX, WorkManager, Room", "Apache 2.0"),
    Work("Compose Multiplatform, Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache 2.0"),
    Work("LiteRT / TensorFlow Lite", "Apache 2.0"),
    Work("MobileNetV3-Large, MediaPipe", "Apache 2.0"),
    Work("GroceryStoreDataset, © 2019 Marcus Klasson", "MIT"),
    Work("Google ML Kit", "ML Kit Terms of Service"),
    Work("Inter, © 2016 The Inter Project Authors", "OFL 1.1"),
    Work("Manrope, © 2019 The Manrope Project Authors", "OFL 1.1")
  )

  /** The licences that have to travel with the app, as files under assets/licenses. */
  val TEXTS: List<Pair<String, String>> = listOf(
    "Apache License 2.0" to "licenses/apache-2.0.txt",
    "SIL Open Font License 1.1" to "licenses/ofl-1.1.txt",
    "MIT License" to "licenses/mit.txt"
  )

  /** The paragraphs of a licence; empty when the file cannot be read. */
  fun paragraphs(context: Context, asset: String): List<String> = runCatching {
    context.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
      .split(Regex("\n\\s*\n"))
      .map { p -> p.lines().joinToString(" ") { it.trim() }.trim() }
      .filter { it.isNotEmpty() }
  }.getOrDefault(emptyList())
}
