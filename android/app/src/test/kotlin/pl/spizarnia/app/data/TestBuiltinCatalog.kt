package pl.spizarnia.app.data

import java.io.File

/** JVM tests read the same bundled catalog the app ships (src/main/assets/recipes/catalog.json). */
object TestBuiltinCatalog {
  val assetsDir: File by lazy {
    listOf(File("src/main/assets"), File("app/src/main/assets"), File("android/app/src/main/assets"))
      .firstOrNull { it.isDirectory }
      ?: error("Could not locate src/main/assets from ${File(".").absolutePath}")
  }

  val assetFile: File get() = File(assetsDir, BuiltinRecipeCatalog.ASSET_PATH)

  val assetText: String by lazy { assetFile.readText(Charsets.UTF_8) }

  val catalog: BuiltinRecipes by lazy { BuiltinRecipeCatalog.parse(assetText) }

  val recipes get() = catalog.recipes
}
