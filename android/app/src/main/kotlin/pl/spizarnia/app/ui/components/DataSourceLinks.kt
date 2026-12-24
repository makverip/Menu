package pl.spizarnia.app.ui.components

/**
 * Links for the "data sources" card on the Profile screen.
 *
 * ODbL and CC BY-SA ask for a pointer to the licence text next to the credit, so the licence names
 * (and the source names) inside the card text become tappable. Kept free of Compose types so it can
 * be unit-tested; the screen turns the spans into `LinkAnnotation.Url`.
 */
object DataSourceLinks {
  data class Span(val start: Int, val end: Int, val url: String)

  /** Visible term to URL. The terms are the same in Ukrainian and Polish. */
  val TERMS: List<Pair<String, String>> = listOf(
    "Open Food Facts" to "https://world.openfoodfacts.org",
    "ODbL 1.0" to "https://opendatacommons.org/licenses/odbl/1-0/",
    "CC BY-SA 3.0" to "https://creativecommons.org/licenses/by-sa/3.0/",
    "Wikimedia Commons" to "https://commons.wikimedia.org"
  )

  /** Every occurrence of every known term in [text], ordered by position. */
  fun spans(text: String): List<Span> =
    TERMS.flatMap { (term, url) ->
      buildList {
        var from = text.indexOf(term)
        while (from >= 0) {
          add(Span(from, from + term.length, url))
          from = text.indexOf(term, from + term.length)
        }
      }
    }.sortedBy { it.start }
}
