@file:Suppress("ClassName")

package pl.spizarnia.app

import java.io.toByteArray
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile

/** The Android resources the shared code names, read from the app's folder "res" (a copy of android/app/src/main/res). */
object R {
  private val files = listOf(
    "font/inter_regular.ttf", "font/inter_medium.ttf", "font/inter_semibold.ttf", "font/inter_bold.ttf",
    "font/manrope_semibold.ttf", "font/manrope_bold.ttf", "font/manrope_extrabold.ttf",
    "drawable-nodpi/logo_biedronka.png", "drawable-nodpi/logo_lidl.png", "drawable-nodpi/logo_kaufland.png",
    "drawable-nodpi/logo_auchan.webp", "drawable-nodpi/logo_dino.webp", "drawable-nodpi/logo_netto.webp"
  )

  object font {
    const val inter_regular = 0
    const val inter_medium = 1
    const val inter_semibold = 2
    const val inter_bold = 3
    const val manrope_semibold = 4
    const val manrope_bold = 5
    const val manrope_extrabold = 6
  }

  object drawable {
    const val logo_biedronka = 7
    const val logo_lidl = 8
    const val logo_kaufland = 9
    const val logo_auchan = 10
    const val logo_dino = 11
    const val logo_netto = 12
  }

  internal fun name(id: Int): String = files[id]

  internal fun bytes(id: Int): ByteArray =
    requireNotNull(NSData.dataWithContentsOfFile("${NSBundle.mainBundle.resourcePath}/res/${files[id]}")) { "No resource ${files[id]}" }.toByteArray()
}
