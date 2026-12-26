package pl.spizarnia.app

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.IntentCompat

/**
 * Takes a receipt shared from a shop's app, the gallery or mail and passes it to the one
 * [MainActivity]: shared straight to it, Android would open a second one inside the other app.
 */
class ReceiptShareActivity : Activity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val files = sharedFiles(intent)
    if (savedInstanceState == null && files.isEmpty()) {
      Toast.makeText(this, R.string.share_receipt_nothing, Toast.LENGTH_LONG).show()
    } else if (savedInstanceState == null) {
      val open = Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putParcelableArrayListExtra(EXTRA_RECEIPTS, ArrayList(files))
      // The right to read the files is this screen's and ends with it, so it is passed on: with the clip, not the extra.
      val withFiles = Intent(open).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
        clipData = ClipData.newRawUri(null, files.first()).also { clip -> files.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
      }
      try {
        startActivity(withFiles)
      } catch (_: SecurityException) {
        // The other app gave no right to its file: the scanner says it could not be opened.
        startActivity(open)
      }
    }
    finish()
  }

  private fun sharedFiles(intent: Intent): List<Uri> {
    val one = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).takeIf { intent.action == Intent.ACTION_SEND }
    val several = if (intent.action == Intent.ACTION_SEND_MULTIPLE) IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) else null
    return (listOfNotNull(one) + several.orEmpty()).filter { isFromAnotherApp(it, packageName) }.take(MAX_PASSED_ON)
  }

  companion object {
    const val EXTRA_RECEIPTS = "pl.spizarnia.app.receipts"

    /** Far more than are read at once; thousands of addresses would not fit through Android's binder. */
    private const val MAX_PASSED_ON = 200

    /** A "file://" address could point at this app's own files, which the sender has no right to. */
    fun isFromAnotherApp(file: Uri, packageName: String): Boolean =
      // "0@pl.spizarnia.app…" is the same place: Android takes the user's number off.
      file.scheme == "content" && file.authority?.substringAfterLast('@')?.startsWith(packageName) != true
  }
}
