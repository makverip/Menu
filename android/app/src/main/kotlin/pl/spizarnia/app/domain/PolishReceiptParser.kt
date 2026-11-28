package pl.spizarnia.app.domain

import java.text.Normalizer
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode

data class LearnedReceiptMapping(
  val rawKey: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val unitCode: String,
  val aisleId: String
)

data class RecognizedReceiptLine(
  val id: String = "rcpt-${UUID.randomUUID()}",
  val rawLine: String,
  val normalizedKey: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val quantity: Double,
  val unitCode: String,
  val aisleId: String,
  val unitPricePln: Double? = null,
  val lineTotalPln: Double? = null,
  val confidence: Double = 0.0,
  val isSelected: Boolean = true
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
}

data class ParsedPolishReceipt(
  val detectedStoreId: String?,
  val items: List<RecognizedReceiptLine>,
  val totalPln: Double?
)

object PolishReceiptParser {

  // Built-in Polish supermarket receipt abbreviation stems -> canonical ingredient ID
  // Covers Biedronka, Lidl, Kaufland, Dino, and Auchan thermal printer abbreviations.
  private val receiptAbbreviationRules: List<Pair<String, List<String>>> = listOf(
    "chicken_fillet" to listOf(
      "filet z piersi kurcz", "fil z piersi kurcz", "fil piersi kurcz", "piers z kurcz",
      "piers kurcz", "filet kurcz", "kraina mies filet", "rzeznik filet", "kurczak filet",
      "mieso z piersi kurcz", "polfilet z kurcz"
    ),
    "minced_meat" to listOf(
      "mieso miel", "mielone wieprz", "miel z lopatki", "mielone wolow", "mielone drobiow",
      "rzeznik mielone", "kraina mies miel"
    ),
    "pork_loin" to listOf(
      "schab wieprz", "schab b/k", "schab bez kosci", "lopatka wieprz", "karkowka wieprz",
      "szynka wieprz swiez"
    ),
    "bacon_ham" to listOf(
      "boczek wedz", "boczek surow", "boczek kroj", "boczek plastry", "szynka konserw",
      "szynka gotow", "szynka z indyka", "szynka wiejska", "poledwica sopock", "poledwica lososiow"
    ),
    "sausage" to listOf(
      "kielbasa slask", "kielbasa podwaw", "kielbasa wiejsk", "kielbasa torun", "parowki berlinki",
      "parowki z szynk", "parowki drobiow", "parowki wieprz", "kabanosy", "frankfurterki"
    ),
    "salmon_fish" to listOf(
      "losos norwesk", "losos wedz", "filet z losos", "filet z dorsz", "filet z mintaj",
      "tunczyk w sos", "tunczyk w olej", "makrela wedz", "sledz w olej", "plat sledziow"
    ),
    "milk" to listOf(
      "mleko uht", "mleko swieze", "mleko pasteryz", "mleko laciate", "mleko pilos",
      "mleko prawdziwe", "mleko wypasione", "mleko bez laktoz", "mleko polskie", "mleko wiejsk"
    ),
    "butter" to listOf(
      "maslo ekstra", "maslo polskie", "maslo ose", "maslo smietank", "mlekovita maslo",
      "laciate maslo", "pilos maslo", "maslo 82", "maslo 83"
    ),
    "cottage_cheese" to listOf(
      "serek wiejski", "serek ziarnist", "piatnica serek wiej", "delikate serek wiej"
    ),
    "twarog" to listOf(
      "twarog poltl", "twarog chud", "twarog tlust", "twarog sernik", "twarog krajank",
      "twarog klinek", "delikate twarog", "piatnica twarog", "pilos twarog", "ser bialy"
    ),
    "hard_cheese" to listOf(
      "ser zolty", "ser gouda", "ser edamsk", "ser morsk", "ser krolewsk", "ser salami",
      "ser cheddar", "ser radamer", "ser tylzyck", "swiatowid gouda", "pilos gouda", "ser w plastr"
    ),
    "mozzarella" to listOf(
      "ser mozzarella", "mozzarella kulk", "mozzarella light", "mozzarella klas", "mozzarella w zalew"
    ),
    "sour_cream" to listOf(
      "smietana 18", "smietana 12", "smietana 22", "smietana do zup", "piatnica smietan",
      "pilos smietana", "krasnystaw smietan", "delikate smietana"
    ),
    "cream_30" to listOf(
      "smietanka 30", "smietanka 36", "smietanka uht", "smietanka kremow", "laciata smietanka"
    ),
    "yogurt" to listOf(
      "jogurt natural", "jogurt greck", "jogurt typu greck", "skyr natural", "bakoma jogurt",
      "pilos jogurt", "zott primo jogurt"
    ),
    "kefir" to listOf(
      "kefir natural", "kefir luksus", "kefir krasnystaw", "maslanka natural", "maslanka mrago"
    ),
    "eggs" to listOf(
      "jaja sciolk", "jaja z chowu", "jaja wolny wyb", "jaja kl m", "jaja kl l", "jaja swieze",
      "moja kurka", "jaja wiejskie", "jajka kl"
    ),
    "potatoes" to listOf(
      "ziemniaki jadal", "ziemniaki myte", "ziemniaki wczesn", "ziemniaki mlode", "ziemniaki luz",
      "ziemniak luz", "ziemniaki siatk", "ziemniaki worek"
    ),
    "tomatoes" to listOf(
      "pomidor malin", "pomidory malin", "pomidor galazk", "pomidory galazk", "pomidor luz",
      "pomidorki koktajl", "pomidorki paprycz", "pomidor czerw", "pomidor polsk"
    ),
    "cucumber" to listOf(
      "ogorek ziel", "ogorek dlug", "ogorek szklarn", "ogorki grunt", "ogorek grunt", "ogorek krotk", "ogorek luz"
    ),
    "bell_pepper" to listOf(
      "papryka czerw", "papryka zolt", "papryka ziel", "papryka mix", "papryka slodk", "papryka luz"
    ),
    "mushrooms" to listOf(
      "pieczarki swiez", "pieczarka bial", "pieczarki biale", "pieczarki tack", "pieczarki brunat", "pieczarki polsk"
    ),
    "onion" to listOf(
      "cebula zolt", "cebula czerw", "cebula luz", "cebula siatk", "cebula mlod", "cebula czosnk"
    ),
    "carrot" to listOf(
      "marchew luz", "marchew myta", "marchew mlod", "marchew polsk", "marchewka"
    ),
    "beetroot" to listOf(
      "burak czerw", "buraki czerw", "burak luz", "buraki gotow", "burak myty"
    ),
    "cabbage" to listOf(
      "kapusta bial", "kapusta mlod", "kapusta pekinsk", "kapusta kiszon", "kapusta czerw"
    ),
    "garlic" to listOf(
      "czosnek polsk", "czosnek glowk", "czosnek siatk", "czosnek szt", "czosnek luz"
    ),
    "herbs" to listOf(
      "koperek peczek", "szczypiorek pecz", "natka pietruszk", "pietruszka natk", "bazylia donicz", "kolendra"
    ),
    "zucchini" to listOf("cukinia ziel", "cukinia luz"),
    "broccoli" to listOf("brokul szt", "brokul swiez", "brokuly"),
    "cauliflower" to listOf("kalafior szt", "kalafior bial", "kalafior swiez"),
    "lettuce" to listOf("salata maslow", "salata lodow", "salata rzymsk", "rukola", "roszponka", "mix salat"),
    "spinach" to listOf("szpinak baby", "szpinak swiez", "szpinak lisci"),
    "radish" to listOf("rzodkiewka pecz", "rzodkiewka czerw"),
    "corn" to listOf("kukurydza konserw", "kukurydza zlocist", "kolba kukurydz"),
    "ginger" to listOf("imbir luz", "imbir korzen"),
    "pumpkin" to listOf("dynia hokkaido", "dynia pizmow", "dynia luz"),
    "avocado" to listOf("awokado hass", "awokado ziel", "awokado dojrz", "awokado szt"),
    "banana" to listOf("banany luz", "banan luz", "banany waga", "banany bio", "banany premium"),
    "apples" to listOf(
      "jablka polsk", "jablka gala", "jablka ligol", "jablka szampion", "jablka jonagold",
      "jablko luz", "jablka luz", "jablka czerw"
    ),
    "pear" to listOf("gruszka konfer", "gruszki konfer", "gruszka lukas", "gruszki luz", "gruszka luz"),
    "lemon" to listOf("cytryna luz", "cytryny luz", "cytryny siatk"),
    "orange" to listOf("pomarancze deser", "pomarancza luz", "pomarancze luz", "pomarancze siatk"),
    "mandarin" to listOf("mandarynki luz", "mandarynka luz", "klementynki"),
    "berries" to listOf(
      "borowka ameryk", "borowki ameryk", "truskawki polsk", "truskawka kosz", "truskawki luz", "maliny swiez"
    ),
    "grapes" to listOf("winogrona jasn", "winogrona bezpestk", "winogrona ciemn", "winogrono luz"),
    "peach" to listOf("brzoskwinia luz", "brzoskwinie", "nektarynki luz", "nektarynka"),
    "plum" to listOf("sliwki polsk", "sliwka wegierk", "sliwki luz"),
    "kiwi" to listOf("kiwi szt", "kiwi luz", "kiwi koszyk"),
    "pineapple" to listOf("ananas swiez", "ananas szt"),
    "watermelon" to listOf("arbuz luz", "arbuz bezpestk", "melon zolt", "melon ziel"),
    "oatmeal" to listOf("platki owsian", "platki gorsk", "platki blyskaw"),
    "buckwheat" to listOf("kasza grycz", "gryczana prazon", "kasza biala grycz"),
    "rice" to listOf("ryz bialy", "ryz basmati", "ryz jasmin", "ryz parboiled", "ryz dlugoz"),
    "pasta" to listOf("makaron spagh", "makaron swider", "makaron penne", "makaron kokard", "makaron nitki", "combino makaron", "lubella makaron"),
    "flour" to listOf("maka pszen", "maka tortow", "maka poznan", "maka luksus", "maka krupcz"),
    "bread" to listOf("chleb tost", "chleb balton", "chleb zytn", "chleb wiejsk", "chleb kroj", "chleb razow", "chleb slonecz"),
    "rolls" to listOf("kajzerka", "bulka pszen", "bulka graham", "bulka poznan", "bulka wieloziarn", "ciabatta"),
    "breadcrumbs" to listOf("bulka tarta"),
    "pierogi_frozen" to listOf("pierogi rusk", "pierogi z mies", "pierogi z kapust", "nasze smaki pierogi"),
    "oil" to listOf("olej rzepak", "olej kujawsk", "olej slonecz", "oliwa z oliw", "olej wyhorny"),
    "tomato_passata" to listOf("passata pomid", "przecier pomid", "koncentrat pomid", "przecier lowicz", "pudliszki koncentr"),
    "ketchup" to listOf("ketchup lagod", "ketchup pikant", "ketchup pudlisz", "ketchup kotlin", "ketchup roleski"),
    "mayo" to listOf("majonez dekor", "majonez kieleck", "majonez winiary", "majonez stołow"),
    "mustard" to listOf("musztarda sarep", "musztarda stolow", "musztarda franc", "musztarda delik"),
    "sugar" to listOf("cukier bialy", "cukier kryszt", "polski cukier", "cukier slodka"),
    "salt" to listOf("sol warzon", "sol jodow", "sol kuchen", "sol morsk", "sol kamien"),
    "black_pepper" to listOf("pieprz czarn", "pieprz mielon", "pieprz ziarn"),
    "honey" to listOf("miod wielokw", "miod lipow", "miod rzepak", "miod akacj"),
    "coffee" to listOf("kawa mielon", "kawa ziarn", "kawa rozpusz", "jacobs kronung", "mk cafe", "tchibo family"),
    "tea" to listOf("herbata czarn", "herbata zielon", "herbata lipton", "herbata remsey", "herbata minutk"),
    "water" to listOf("woda niegaz", "woda gazow", "woda lekko gaz", "zywiec zdroj", "cisowianka", "muszynianka", "polaris woda"),
    "juice" to listOf("sok jablk", "sok pomaran", "sok 100", "sok tymbark", "sok hortex", "sok riviva")
  )

  private val headerMarkerRx = Regex(
    """PARAG[O0]N\s+F[I1L]SKALNY|^\s*F[I1L]SKALNY\s*$""",
    RegexOption.IGNORE_CASE
  )

  private val headerMetadataSkipRx = Regex(
    """(\bNIP[\s:.-]*\d|\bSP\.\s*Z\s*O\.?\s*O|\bS\.A\.\b|JERONIMO\s+MARTINS|SKLEP\s+BIEDRONKA|LIDL\s+SP|KAUFLAND\s+POLSKA|DINO\s+POLSKA|MARKET\s+DINO|AUCHAN\s+POLSKA|^\s*UL\.|^\s*AL\.|\b\d{2}-\d{3}\b\s+[A-ZĄĆĘŁŃÓŚŹŻ]|^\s*\d{4}[-./]\d{2}[-./]\d{2}|\bNR\s+SYS|\bKASA\s*\d|\bKASJER)""",
    RegexOption.IGNORE_CASE
  )

  private val footerMarkerRx = Regex(
    """(SPRZEDA[ŻZ]\s+OPODATK|^\s*SP\.?\s*OP\.?\s*[A-G]|^\s*PTU\s+[A-G]\b|^\s*SUMA\s+PTU\b|^\s*PODATEK\s+PTU\b|^\s*SUMA\s*(?:PLN|:|\d)|\bSUMA\s+PLN\b|^\s*RAZEM\b|\bDO\s+ZAP[ŁL]ATY\b|^\s*GOT[ÓO]WKA\b|^\s*KARTA\s+P[ŁL]AT|^\s*ROZLICZENIE\s+P[ŁL]AT|^\s*NIEFISKALNY\b)""",
    RegexOption.IGNORE_CASE
  )

  private val discountOrRebateRx = Regex(
    """(^\s*OPUST\b|^\s*RABAT\b|^\s*ZNI[ŻZ]KA\b|^\s*PROMOCJA\b|CENA\s+PO\s+OPU|RABAT\s+LIDL|LIDL\s+PLUS|MOJA\s+BIEDRONKA|KAUFLAND\s+CARD|SKARBONKA|UPUST\b)""",
    RegexOption.IGNORE_CASE
  )

  private val voidStornoRx = Regex(
    """(\bSTORNO\b|\bANULOWAN|\bWYCOFAN)""",
    RegexOption.IGNORE_CASE
  )

  private val nonFoodSkipRx = Regex(
    """(REKLAM[ÓO]WKA|TORBA\s+(?:FOLIOW|PAPIEROW|ZAKUP|EKO|BAWE|CHLODN)|SIATKA\s+ZAKUP|OP[ŁL]ATA\s+RECYKL|OP[ŁL]\.?\s*RECYKL|\bKAUCJA\b|DO[ŁL]ADOWANIE|KARTA\s+PODARUNK)""",
    RegexOption.IGNORE_CASE
  )

  private val sumaAmountRx = Regex(
    """(?:SUMA\s*(?:PLN)?|RAZEM\s*(?:PLN)?|DO\s+ZAP[ŁL]ATY)\s*[:=]?\s*(\d+[.,]\d{2})""",
    RegexOption.IGNORE_CASE
  )

  // Pure continuation line: e.g. "  2 * 3,29   6,58 C" or "0,645 kg x 6,99 = 4,51C"
  private val pureQtyPriceContinuationRx = Regex(
    """^\s*(\d+(?:[.,]\d{1,3})?)\s*(?:szt\.?|kg|g|l|op\.?)?\s*[*xX×]\s*(\d+[.,]\d{2})(?:\s*=?\s*(\d+[.,]\d{2}))?\s*[A-G]?\s*$""",
    RegexOption.IGNORE_CASE
  )

  // Inline qty * unitPrice [total] [VAT]: e.g. "MLEKO UHT 3,2% 1L  2 * 3,49  6,98 C"
  private val inlineQtyPriceRx = Regex(
    """^(.*?)\s+(\d+(?:[.,]\d{1,3})?)\s*(?:szt\.?|kg|g|l|op\.?)?\s*[*xX×]\s*(\d+[.,]\d{2})(?:\s*=?\s*(\d+[.,]\d{2}))?\s*[A-G]?\s*$""",
    RegexOption.IGNORE_CASE
  )

  // Fallback single-price line: e.g. "CHLEB WIEJSKI 500G   4,49 C"
  private val trailingSinglePriceRx = Regex(
    """^(.*?)\s+(\d+[.,]\d{2})\s*[A-G]?\s*$"""
  )

  private val negativeAmountRx = Regex("""(-\s*\d+[.,]\d{2}|\d+[.,]\d{2}\s*-)\s*[A-G]?\s*$""")

  // Embedded pack size in title: e.g. "1L", "1,5L", "500ML", "200G", "1,5KG", "10SZT"
  private val embeddedPackRx = Regex(
    """(?<!\d[.,])(\d+(?:[.,]\d+)?)\s*(kg|g|ml|l|szt\.?)\b""",
    RegexOption.IGNORE_CASE
  )

  fun foldPolishDiacritics(raw: String): String {
    val replaced = raw.lowercase()
      .replace('ł', 'l')
      .replace('ø', 'o')
    val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{Mn}+"), "")
  }

  /**
   * Produces a stable lookup key for user correction dictionary learning:
   * folds Polish diacritics, removes percentages, weights, VAT codes, and extra punctuation.
   */
  fun normalizeReceiptKey(rawProductTitle: String): String {
    var s = foldPolishDiacritics(rawProductTitle)
    // Remove trailing single VAT letter (A/B/C/D)
    s = s.replace(Regex("""\s+[a-g]$"""), "")
    // Remove percentages like 3,2% or 18%
    s = s.replace(Regex("""\b\d+(?:[.,]\d+)?\s*%"""), " ")
    // Remove pack weights like 500g, 1l, 1,5kg, 10szt
    s = s.replace(Regex("""\b\d+(?:[.,]\d+)?\s*(?:kg|g|ml|l|szt\.?|op\.?|opak\.?)\b"""), " ")
    // Remove standalone LUZ / WAGA / KL M / KL L
    s = s.replace(Regex("""\b(?:luz|na wage|waga)\b"""), " ")
    s = s.replace(Regex("""[^a-z0-9]+"""), " ")
    return s.trim().replace(Regex("""\s+"""), " ")
  }

  fun trigramSimilarity(aRaw: String, bRaw: String): Double {
    val a = foldPolishDiacritics(aRaw).trim()
    val b = foldPolishDiacritics(bRaw).trim()
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0

    fun trigrams(s: String): Map<String, Int> {
      val padded = "  $s "
      val counts = HashMap<String, Int>(padded.length)
      for (i in 0..padded.length - 3) {
        val tri = padded.substring(i, i + 3)
        counts[tri] = (counts[tri] ?: 0) + 1
      }
      return counts
    }

    val ta = trigrams(a)
    val tb = trigrams(b)
    var intersection = 0
    var totalA = 0
    var totalB = 0
    for ((k, va) in ta) {
      totalA += va
      val vb = tb[k] ?: 0
      intersection += min(va, vb)
    }
    for (vb in tb.values) totalB += vb
    val denom = totalA + totalB
    return if (denom == 0) 0.0 else (2.0 * intersection) / denom.toDouble()
  }

  fun levenshteinDistance(aRaw: String, bRaw: String): Int {
    val a = foldPolishDiacritics(aRaw).trim()
    val b = foldPolishDiacritics(bRaw).trim()
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    val s1 = if (a.length <= b.length) a else b
    val s2 = if (a.length <= b.length) b else a
    var prev = IntArray(s1.length + 1) { it }
    var curr = IntArray(s1.length + 1)

    for (j in 1..s2.length) {
      curr[0] = j
      val c2 = s2[j - 1]
      for (i in 1..s1.length) {
        val cost = if (s1[i - 1] == c2) 0 else 1
        curr[i] = minOf(
          curr[i - 1] + 1,
          prev[i] + 1,
          prev[i - 1] + cost
        )
      }
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[s1.length]
  }

  fun normalizedLevenshteinSimilarity(aRaw: String, bRaw: String): Double {
    val a = foldPolishDiacritics(aRaw).trim()
    val b = foldPolishDiacritics(bRaw).trim()
    val maxLen = max(a.length, b.length)
    if (maxLen == 0) return 1.0
    return 1.0 - (levenshteinDistance(a, b).toDouble() / maxLen.toDouble())
  }

  fun detectStoreFromReceipt(rawText: String): String? {
    val folded = foldPolishDiacritics(rawText)
    return when {
      folded.contains("jeronimo martins") || folded.contains("biedronka") -> "biedronka"
      folded.contains("lidl") -> "lidl"
      folded.contains("kaufland") -> "kaufland"
      folded.contains("dino polska") || folded.contains("market dino") || Regex("""\bdino\b""").containsMatchIn(folded) -> "dino"
      folded.contains("auchan") -> "auchan"
      else -> null
    }
  }

  private data class RawExtractedItem(
    val rawSource: String,
    val titleRaw: String,
    val receiptMultiplier: Double,
    val isWeightedKg: Boolean,
    val unitPricePln: Double?,
    var lineTotalPln: Double?
  )

  fun parseReceipt(
    rawText: String,
    catalog: List<CanonicalIngredient>,
    userDictionary: Map<String, LearnedReceiptMapping> = emptyMap()
  ): ParsedPolishReceipt {
    val allLines = rawText.lines().map { normalizeOcrLine(it.trim()) }.filter { it.isNotBlank() }
    if (allLines.isEmpty()) {
      return ParsedPolishReceipt(detectedStoreId = null, items = emptyList(), totalPln = null)
    }

    val detectedStore = detectStoreFromReceipt(rawText)

    // 1. Locate header boundary (after PARAGON FISKALNY if present)
    val headerIdx = allLines.indexOfFirst { headerMarkerRx.containsMatchIn(it) }
    val startIdx = if (headerIdx >= 0) headerIdx + 1 else 0

    // 2. Locate footer boundary (before SUMA PLN / SPRZEDAŻ OPODATKOWANA / PTU)
    var footerIdx = allLines.size
    for (i in startIdx until allLines.size) {
      if (footerMarkerRx.containsMatchIn(allLines[i])) {
        footerIdx = i
        break
      }
    }

    // Extract receipt total from footer (or anywhere after startIdx)
    var receiptTotal: Double? = null
    for (i in footerIdx until allLines.size) {
      val m = sumaAmountRx.find(allLines[i])
      if (m != null) {
        receiptTotal = m.groupValues[1].replace(',', '.').toDoubleOrNull()
        if (receiptTotal != null) break
      }
    }

    // 3. Parse item lines between startIdx and footerIdx (supporting 1-line & 2-line Polish items)
    val extracted = ArrayList<RawExtractedItem>()
    var pendingTitleLine: String? = null

    for (i in startIdx until footerIdx) {
      val line = allLines[i]

      // Skip obvious store header lines when PARAGON FISKALNY was cropped out
      if (headerIdx < 0 && extracted.isEmpty() && headerMetadataSkipRx.containsMatchIn(line)) {
        continue
      }

      // Handle STORNO / voided lines
      if (voidStornoRx.containsMatchIn(line)) {
        pendingTitleLine = null
        val cleanedVoid = normalizeReceiptKey(line.replace(voidStornoRx, " "))
        if (cleanedVoid.isNotBlank()) {
          val matchIdx = extracted.indexOfLast {
            val k = normalizeReceiptKey(it.titleRaw)
            k.contains(cleanedVoid) || cleanedVoid.contains(k)
          }
          if (matchIdx >= 0) extracted.removeAt(matchIdx)
          else if (extracted.isNotEmpty()) extracted.removeAt(extracted.lastIndex)
        } else if (extracted.isNotEmpty()) {
          extracted.removeAt(extracted.lastIndex)
        }
        continue
      }

      // Handle OPUST / RABAT / negative discount lines
      if (discountOrRebateRx.containsMatchIn(line) || negativeAmountRx.containsMatchIn(line)) {
        pendingTitleLine = null
        val negMatch = Regex("""(\d+[.,]\d{2})""").findAll(line).lastOrNull()
        val discVal = negMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        if (discVal != null && extracted.isNotEmpty()) {
          val last = extracted.last()
          if (last.lineTotalPln != null && discVal < last.lineTotalPln!!) {
            last.lineTotalPln = KitchenEngine.roundQty(last.lineTotalPln!! - discVal)
          }
        }
        continue
      }

      // Check if line is a pure 2nd-line qty * price continuation
      val contMatch = pureQtyPriceContinuationRx.matchEntire(line)
      if (contMatch != null) {
        val pending = pendingTitleLine
        if (pending != null) {
          val mult = contMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
          val uPrice = contMatch.groupValues[2].replace(',', '.').toDoubleOrNull()
          val tot = contMatch.groupValues[3].replace(',', '.').toDoubleOrNull()
            ?: (if (uPrice != null) KitchenEngine.roundQty(mult * uPrice) else null)
          val isWeighted = isFractionalKg(contMatch.groupValues[1], line, pending)
          if (!nonFoodSkipRx.containsMatchIn(pending)) {
            extracted.add(
              RawExtractedItem(
                rawSource = "$pending  $line",
                titleRaw = stripTrailingVat(pending),
                receiptMultiplier = mult,
                isWeightedKg = isWeighted,
                unitPricePln = uPrice,
                lineTotalPln = tot
              )
            )
          }
          pendingTitleLine = null
        }
        continue
      }

      // Check single-line item with inline "qty * unitPrice [total] [VAT]"
      val inlineMatch = inlineQtyPriceRx.matchEntire(line)
      if (inlineMatch != null) {
        pendingTitleLine = null
        val rawTitle = stripTrailingVat(inlineMatch.groupValues[1].trim())
        if (rawTitle.length >= 2 && !nonFoodSkipRx.containsMatchIn(rawTitle)) {
          val multStr = inlineMatch.groupValues[2]
          val mult = multStr.replace(',', '.').toDoubleOrNull() ?: 1.0
          val uPrice = inlineMatch.groupValues[3].replace(',', '.').toDoubleOrNull()
          val tot = inlineMatch.groupValues[4].replace(',', '.').toDoubleOrNull()
            ?: (if (uPrice != null) KitchenEngine.roundQty(mult * uPrice) else null)
          val isWeighted = isFractionalKg(multStr, line, rawTitle)
          extracted.add(
            RawExtractedItem(
              rawSource = line,
              titleRaw = rawTitle,
              receiptMultiplier = mult,
              isWeightedKg = isWeighted,
              unitPricePln = uPrice,
              lineTotalPln = tot
            )
          )
        }
        continue
      }

      // Check single-price line: "PRODUCT NAME 4,99 C"
      val singlePriceMatch = trailingSinglePriceRx.matchEntire(line)
      if (singlePriceMatch != null) {
        pendingTitleLine = null
        val rawTitle = stripTrailingVat(singlePriceMatch.groupValues[1].trim())
        val price = singlePriceMatch.groupValues[2].replace(',', '.').toDoubleOrNull()
        val hasLetters = rawTitle.count { it.isLetter() } >= 3
        if (hasLetters && price != null && price in 0.20..999.0 && !nonFoodSkipRx.containsMatchIn(rawTitle)) {
          extracted.add(
            RawExtractedItem(
              rawSource = line,
              titleRaw = rawTitle,
              receiptMultiplier = 1.0,
              isWeightedKg = false,
              unitPricePln = price,
              lineTotalPln = price
            )
          )
        }
        continue
      }

      // Otherwise, if line has letters (at least 3) and isn't non-food, hold it as pending 1st line of a 2-line item
      if (line.count { it.isLetter() } >= 3 && !nonFoodSkipRx.containsMatchIn(line)) {
        pendingTitleLine = stripTrailingVat(line)
      }
    }

    val resolvedItems = extracted.map { raw ->
      resolveReceiptItem(raw, catalog, userDictionary)
    }

    return ParsedPolishReceipt(
      detectedStoreId = detectedStore,
      items = resolvedItems,
      totalPln = receiptTotal
    )
  }

  private val splitDecimalRx = Regex("""(?<=\d)\s*([.,])\s+(?=\d{2}(?!\d))|(?<=\d)\s+([.,])\s*(?=\d{2}(?!\d))""")
  private val noisyNumberRx = Regex("""(?<![A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż])[0-9OoIlS]{1,4}[.,][0-9OoIlS]{2,3}(?![A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż])""")

  /**
   * Repairs typical OCR damage in price/quantity columns of crumpled or low-contrast receipts:
   * "3 ,49" / "3, 49" -> "3,49" and look-alike letters inside numbers ("O,99" -> "0,99", "l,49" -> "1,49").
   */
  fun normalizeOcrLine(line: String): String {
    if (line.isEmpty()) return line
    var out = splitDecimalRx.replace(line) { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
    out = noisyNumberRx.replace(out) { m ->
      val token = m.value
      if (token.none { it.isDigit() }) token
      else token.map {
        when (it) {
          'O', 'o' -> '0'
          'I', 'l' -> '1'
          'S' -> '5'
          else -> it
        }
      }.joinToString("")
    }
    return out
  }

  private fun stripTrailingVat(s: String): String =
    s.trim().replace(Regex("""\s+[A-G]$"""), "").trim()

  private fun isFractionalKg(multRaw: String, fullLine: String, titleRaw: String): Boolean {
    val foldedTitle = foldPolishDiacritics(titleRaw)
    val foldedLine = foldPolishDiacritics(fullLine)
    if (Regex("""\b(luz|na wage|waga)\b""").containsMatchIn(foldedTitle)) return true
    if (Regex("""\d+[.,]\d+\s*kg\b""").containsMatchIn(foldedLine)) return true
    // On Polish fiscal printers, 3 decimal places like "0,645" or "1,240" without 'szt' means kg weight
    if (Regex("""^\d+[.,]\d{3}$""").matches(multRaw.trim())) {
      val v = multRaw.replace(',', '.').toDoubleOrNull() ?: 1.0
      // Note: some printers print "1,000 * 3,49" for 1 szt of packaged goods!
      // Only treat whole ".000" as kg if title explicitly says kg/luz/wag; fractional e.g. 0,645 is always kg!
      if (v % 1.0 != 0.0) return true
    }
    if ((multRaw.contains(',') || multRaw.contains('.')) && (multRaw.replace(',', '.').toDoubleOrNull() ?: 1.0) % 1.0 != 0.0) {
      return true
    }
    return false
  }

  private fun parseEmbeddedPackSize(titleRaw: String): Pair<Double, UnitCode>? {
    // Find last valid pack size in title (avoiding fat percentages because % isn't matched by embeddedPackRx)
    val matches = embeddedPackRx.findAll(titleRaw).toList()
    val m = matches.lastOrNull() ?: return null
    val num = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    if (num <= 0.0) return null
    return when (m.groupValues[2].lowercase().trimEnd('.')) {
      "kg" -> KitchenEngine.roundQty(num * 1000.0) to UnitCode.GRAM
      "g" -> KitchenEngine.roundQty(num) to UnitCode.GRAM
      "l" -> KitchenEngine.roundQty(num * 1000.0) to UnitCode.MILLILITER
      "ml" -> KitchenEngine.roundQty(num) to UnitCode.MILLILITER
      "szt" -> KitchenEngine.roundQty(num) to UnitCode.PCS
      else -> null
    }
  }

  data class MatchCandidate(
    val canonical: CanonicalIngredient?,
    val learned: LearnedReceiptMapping?,
    val confidence: Double
  )

  fun matchProductToCatalog(
    titleRaw: String,
    catalog: List<CanonicalIngredient>,
    userDictionary: Map<String, LearnedReceiptMapping> = emptyMap()
  ): MatchCandidate {
    val normKey = normalizeReceiptKey(titleRaw)
    val exactFolded = foldPolishDiacritics(titleRaw).trim()

    // 1. Check user's local learned corrections first (exact key, then prefix/substring)
    userDictionary[normKey]?.let {
      return MatchCandidate(
        canonical = catalog.firstOrNull { c -> c.id == it.ingredientId },
        learned = it,
        confidence = 1.0
      )
    }
    userDictionary[exactFolded]?.let {
      return MatchCandidate(
        canonical = catalog.firstOrNull { c -> c.id == it.ingredientId },
        learned = it,
        confidence = 1.0
      )
    }
    for ((savedKey, mapping) in userDictionary) {
      if (savedKey.length >= 5 && (normKey.contains(savedKey) || savedKey.contains(normKey))) {
        return MatchCandidate(
          canonical = catalog.firstOrNull { c -> c.id == mapping.ingredientId },
          learned = mapping,
          confidence = 0.97
        )
      }
    }

    // 2. Check built-in Polish receipt abbreviation stems
    for ((ingId, patterns) in receiptAbbreviationRules) {
      if (patterns.any { pat -> exactFolded.contains(pat) || normKey.contains(pat) }) {
        val c = catalog.firstOrNull { it.id == ingId }
        if (c != null) return MatchCandidate(canonical = c, learned = null, confidence = 0.93)
      }
    }

    // 3. Fuzzy search (Trigram Sorensen-Dice + Word-level Normalized Levenshtein) over catalog
    if (normKey.isEmpty()) return MatchCandidate(null, null, 0.0)
    val receiptTokens = normKey.split(' ').filter { it.length >= 3 }

    var bestCanonical: CanonicalIngredient? = null
    var bestScore = 0.0

    for (ing in catalog) {
      val candidatePhrases = buildList {
        add(foldPolishDiacritics(ing.namePl))
        add(foldPolishDiacritics(ing.nameUk))
        for (al in ing.aliases) add(foldPolishDiacritics(al))
      }.filter { it.isNotBlank() }

      for (phrase in candidatePhrases) {
        // Exact word containment check (e.g., "twarog", "banany", "awokado", "brokul")
        val phraseWords = phrase.split(' ').filter { it.length >= 3 }
        val fullTrigram = trigramSimilarity(normKey, phrase)
        val fullLev = normalizedLevenshteinSimilarity(normKey, phrase)

        var tokenBest = 0.0
        if (receiptTokens.isNotEmpty() && phraseWords.isNotEmpty()) {
          // Compare main noun (first word of canonical phrase) & all words against receipt tokens
          var sumBest = 0.0
          for (pw in phraseWords) {
            val bestForPw = receiptTokens.maxOf { rt ->
              max(
                normalizedLevenshteinSimilarity(rt, pw),
                trigramSimilarity(rt, pw)
              )
            }
            sumBest += bestForPw
          }
          tokenBest = sumBest / phraseWords.size.toDouble()
          // Bonus if single-word canonical name matches first/key receipt token closely (e.g. "cebula", "marchew")
          if (phraseWords.size == 1 && phraseWords[0].length >= 4) {
            val headSim = receiptTokens.maxOf { rt -> normalizedLevenshteinSimilarity(rt, phraseWords[0]) }
            if (headSim >= 0.80) tokenBest = max(tokenBest, headSim * 0.96)
          }
        }

        val combined = maxOf(
          fullTrigram * 0.55 + fullLev * 0.45,
          tokenBest * 0.92
        )
        if (combined > bestScore) {
          bestScore = combined
          bestCanonical = ing
        }
      }
    }

    return if (bestCanonical != null && bestScore >= 0.62) {
      MatchCandidate(canonical = bestCanonical, learned = null, confidence = bestScore.coerceAtMost(0.90))
    } else {
      MatchCandidate(canonical = null, learned = null, confidence = bestScore)
    }
  }

  private fun resolveReceiptItem(
    raw: RawExtractedItem,
    catalog: List<CanonicalIngredient>,
    userDictionary: Map<String, LearnedReceiptMapping>
  ): RecognizedReceiptLine {
    val normKey = normalizeReceiptKey(raw.titleRaw)
    val match = matchProductToCatalog(raw.titleRaw, catalog, userDictionary)
    val canonical = match.canonical
    val learned = match.learned
    val embeddedPack = parseEmbeddedPackSize(raw.titleRaw)

    val finalQty: Double
    val finalUnit: UnitCode

    when {
      // Sold by weight ("0,456 kg x 6,99"): keep the weighed amount in grams
      raw.isWeightedKg -> {
        finalQty = KitchenEngine.roundQty(raw.receiptMultiplier * 1000.0)
        finalUnit = UnitCode.GRAM
      }
      else -> {
        // Sold by count ("2 x 3,49"): the receipt's quantity column is the truth.
        val count = KitchenEngine.roundQty(raw.receiptMultiplier.coerceAtLeast(1.0))
        val learnedUnit = learned?.let { UnitCode.fromAny(it.unitCode) }
        when {
          // User previously chose a weight/volume unit for this product and the pack size is printed
          learnedUnit != null && learnedUnit != UnitCode.PCS && embeddedPack != null &&
            KitchenEngine.areUnitsCompatible(learnedUnit, embeddedPack.second) -> {
            finalQty = KitchenEngine.roundQty(embeddedPack.first * count)
            finalUnit = embeddedPack.second
          }
          // Multi-piece packs such as "JAJA L 10SZT": count the pieces inside
          embeddedPack != null && embeddedPack.second == UnitCode.PCS -> {
            finalQty = KitchenEngine.roundQty(embeddedPack.first * count)
            finalUnit = UnitCode.PCS
          }
          else -> {
            finalQty = count
            finalUnit = UnitCode.PCS
          }
        }
      }
    }

    val cleanFallbackName = prettifyRawReceiptTitle(raw.titleRaw)
    val namePl = learned?.namePl?.ifBlank { null }
      ?: canonical?.namePl
      ?: cleanFallbackName
    val nameUk = learned?.nameUk?.ifBlank { null }
      ?: canonical?.nameUk
      ?: cleanFallbackName
    val aisleId = learned?.aisleId
      ?: canonical?.aisle?.id
      ?: AisleCategory.PANTRY_SPICES.id

    return RecognizedReceiptLine(
      rawLine = raw.rawSource,
      normalizedKey = normKey.ifBlank { foldPolishDiacritics(raw.titleRaw).trim() },
      ingredientId = learned?.ingredientId ?: canonical?.id,
      namePl = namePl,
      nameUk = nameUk,
      quantity = finalQty.coerceAtLeast(0.1),
      unitCode = finalUnit.id,
      aisleId = aisleId,
      unitPricePln = raw.unitPricePln,
      lineTotalPln = raw.lineTotalPln,
      confidence = match.confidence,
      isSelected = match.confidence >= 0.60
    )
  }

  private fun prettifyRawReceiptTitle(raw: String): String {
    val cleaned = raw
      .replace(Regex("""\s+[A-G]$"""), "")
      .replace(Regex("""\s+"""), " ")
      .trim()
    if (cleaned.isEmpty()) return raw
    return cleaned.lowercase().replaceFirstChar { it.titlecase() }
  }
}
