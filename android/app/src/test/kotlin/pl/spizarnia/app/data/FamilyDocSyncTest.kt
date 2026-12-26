package pl.spizarnia.app.data

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ShoppingItem

/** Whole rounds of the family sync against a small server that behaves like `lib/family.js`. */
class FamilyDocSyncTest {

  private val serverNow = 1_800_000_000_000L

  private fun milk(qty: Double, id: String = "milk", at: Long = 100L, stocked: Long = 100L) =
    PantryItem(id, "mleko", "Mleko", "Молоко", qty, "szt", "dairy", updatedAt = at, stockedAt = stocked)

  private fun doc(vararg items: PantryItem) = FamilyMainDoc(pantry = items.toList())

  private class Server(var rev: Long, var doc: FamilyMainDoc) {
    var loseNextAnswer = false
    var answerAfterMs = 0L
    var refusesOver = Int.MAX_VALUE
    var uploads = 0

    suspend fun put(sent: FamilyMainDoc, baseRev: Long): Result<FamilyPutOutcome<FamilyMainDoc>> {
      uploads++
      if (sent.pantry.size > refusesOver) return Result.failure(FamilySyncHttpException(413))
      if (baseRev != rev) return Result.success(FamilyPutOutcome.Conflict(FamilyCopy(rev, doc)))
      rev++
      doc = sent
      delay(answerAfterMs)
      if (loseNextAnswer) {
        loseNextAnswer = false
        return Result.failure(java.io.IOException("lost"))
      }
      return Result.success(FamilyPutOutcome.Saved(rev))
    }
  }

  private inner class Phone(val server: Server, var lists: FamilyMainDoc) {
    var base: FamilySyncStore.Base<FamilyMainDoc>? = FamilySyncStore.Base(server.rev, server.doc)
    var sent: FamilyMainDoc? = null

    /** As the real store does: a new base forgets the upload that was waiting for its answer. */
    private fun newBase(rev: Long, d: FamilyMainDoc) {
      base = FamilySyncStore.Base(rev, d)
      sent = null
    }

    suspend fun round(pull: Boolean): Throwable? = FamilyDocSync(
      same = FamilyMerge::sameMain,
      local = { lists },
      takeIn = { b, incoming ->
        lists = FamilyMerge.mergeMain(b, lists, incoming.doc, incoming.serverNow)
        newBase(incoming.rev, incoming.doc)
      },
      put = server::put,
      saveBase = ::newBase,
      loadSent = { sent },
      saveSent = { sent = it }
    ).run(base, if (pull && server.rev != base?.rev) FamilyCopy(server.rev, server.doc) else null)
  }

  @Test
  fun `quick taps end at the amount on the screen`() = runTest {
    val server = Server(1, doc(milk(3.0))).apply { answerAfterMs = 500 }
    val phone = Phone(server, doc(milk(2.0)))
    // The next tap cancels the round while its upload is on the way.
    val first = launch { phone.round(pull = false) }
    runCurrent()
    phone.lists = doc(milk(1.0))
    first.cancelAndJoin()
    assertNull(phone.round(pull = false))
    assertEquals(1.0, phone.lists.pantry.single().quantity, 1e-9)
    assertEquals(1.0, server.doc.pantry.single().quantity, 1e-9)
  }

  @Test
  fun `an upload whose answer was lost is not taken for somebody else's change`() = runTest {
    val server = Server(1, doc(milk(3.0))).apply { loseNextAnswer = true }
    val phone = Phone(server, doc(milk(2.0)))
    assertTrue(phone.round(pull = false) is java.io.IOException)
    phone.lists = doc(milk(1.0))
    assertNull(phone.round(pull = true))
    assertEquals(1.0, phone.lists.pantry.single().quantity, 1e-9)
    assertEquals(1.0, server.doc.pantry.single().quantity, 1e-9)
  }

  @Test
  fun `an edit made after a lost answer is counted once when the phone sends before it asks`() = runTest {
    val server = Server(1, doc(milk(3.0))).apply { loseNextAnswer = true }
    val phone = Phone(server, doc(milk(2.0)))
    assertTrue(phone.round(pull = false) is java.io.IOException)
    phone.lists = doc(milk(1.0))
    assertNull(phone.round(pull = false))
    assertEquals(1.0, phone.lists.pantry.single().quantity, 1e-9)
    assertEquals(1.0, server.doc.pantry.single().quantity, 1e-9)
  }

  @Test
  fun `an upload that never arrived is sent again, with what was changed since`() = runTest {
    val server = Server(1, doc(milk(3.0)))
    val phone = Phone(server, doc(milk(1.0))).apply { sent = doc(milk(2.0)) }
    assertNull(phone.round(pull = false))
    assertEquals(1.0, server.doc.pantry.single().quantity, 1e-9)
    assertNull(phone.sent)
  }

  @Test
  fun `a list the server refuses is not sent again for ever`() = runTest {
    val server = Server(1, doc()).apply { refusesOver = 1 }
    val phone = Phone(server, doc(milk(1.0, id = "a"), milk(1.0, id = "b").copy(ingredientId = "maslo", namePl = "Masło")))
    assertTrue(phone.round(pull = false) is FamilySyncHttpException)
    // Shortened by the user: the next round sends the short one, once.
    phone.lists = doc(milk(1.0, id = "a"))
    val before = server.uploads
    assertNull(phone.round(pull = false))
    assertEquals(before + 1, server.uploads)
    assertEquals(listOf("a"), server.doc.pantry.map { it.id })
  }

  @Test
  fun `a product deleted after a lost answer stays deleted`() = runTest {
    val server = Server(1, doc()).apply { loseNextAnswer = true }
    val phone = Phone(server, doc(milk(1.0)))
    phone.round(pull = false)
    phone.lists = doc()
    assertNull(phone.round(pull = true))
    assertTrue(phone.lists.pantry.isEmpty())
    assertTrue(server.doc.pantry.isEmpty())
  }

  @Test
  fun `uses on two phones are both counted`() = runTest {
    val server = Server(1, doc(milk(5.0)))
    val a = Phone(server, doc(milk(4.0)))
    val b = Phone(server, doc(milk(3.0)))
    a.round(pull = false)
    assertNull(b.round(pull = false))
    a.round(pull = true)
    assertEquals(2.0, a.lists.pantry.single().quantity, 1e-9)
    assertEquals(2.0, b.lists.pantry.single().quantity, 1e-9)
  }

  @Test
  fun `joining keeps both sides and does not double the same product`() {
    val eggs = PantryItem("e", null, "Jajka", "Яйця", 10.0, "szt", "dairy", updatedAt = 1)
    val joined = FamilyMerge.mergeMain(null, doc(milk(2.0, id = "b"), eggs), doc(milk(3.0, id = "a")), serverNow)
    assertEquals(setOf("a", "e"), joined.pantry.map { it.id }.toSet())
    assertEquals(3.0, joined.pantry.first { it.id == "a" }.quantity, 1e-9)
  }

  @Test
  fun `the same product added on two phones becomes one row with one id on both`() = runTest {
    val server = Server(1, doc())
    val first = Phone(server, doc(milk(1.0, id = "z")))
    val second = Phone(server, doc(milk(2.0, id = "a")))
    assertNull(first.round(pull = false))
    assertNull(second.round(pull = false))
    assertNull(first.round(pull = true))
    assertEquals(first.lists.pantry, second.lists.pantry)
    assertEquals(2.0, first.lists.pantry.single().quantity, 1e-9)
    // The id the family already had: an amount changed on a third phone at that moment is not lost.
    assertEquals("z", first.lists.pantry.single().id)
  }

  @Test
  fun `a list with one id twice can still be saved`() {
    val merged = FamilyMerge.mergePantry(emptyList(), listOf(milk(1.0)), listOf(milk(1.0), milk(2.0)))
    assertEquals(1, merged.size)
  }

  @Test
  fun `rows that were apart before the sync stay apart`() {
    val old = milk(1.0, id = "a")
    val merged = FamilyMerge.mergePantry(listOf(old), listOf(old, milk(1.0, id = "b")), listOf(old))
    assertEquals(listOf("a", "b"), merged.map { it.id })
  }

  @Test
  fun `a ticked purchase is not joined with one still to buy`() {
    fun row(id: String, ticked: Boolean) = ShoppingItem(id, "mleko", "Mleko", "Молоко", 1.0, "szt", "dairy", isChecked = ticked, updatedAt = 1)
    assertEquals(2, FamilyMerge.mergeShopping(emptyList(), listOf(row("a", true)), listOf(row("b", false))).size)
    assertEquals(1, FamilyMerge.mergeShopping(emptyList(), listOf(row("a", false)), listOf(row("b", false))).size)
  }

  @Test
  fun `what one phone bought survives the other finishing the old stock`() {
    val base = listOf(milk(1.0))
    val bought = listOf(milk(3.0, at = 200, stocked = 200))
    assertEquals(2.0, FamilyMerge.mergePantry(base, bought, emptyList()).single().quantity, 1e-9)
    assertEquals(2.0, FamilyMerge.mergePantry(base, emptyList(), bought).single().quantity, 1e-9)
    // Using some of it is not buying: deleted stays deleted.
    assertTrue(FamilyMerge.mergePantry(base, listOf(milk(0.5, at = 200)), emptyList()).isEmpty())
  }

  @Test
  fun `times from a clock that runs ahead are brought back to the server's`() {
    val ahead = serverNow + 400L * 24 * 60 * 60 * 1000
    val merged = FamilyMerge.mergeMain(null, doc(milk(1.0, at = ahead, stocked = ahead)), doc(), serverNow)
    assertEquals(serverNow, merged.pantry.single().updatedAt)
    assertEquals(serverNow, merged.pantry.single().stockedAt)
    assertEquals(ahead, FamilyMerge.withoutFutureTimes(doc(milk(1.0, at = ahead)), null).pantry.single().updatedAt)
  }
}
