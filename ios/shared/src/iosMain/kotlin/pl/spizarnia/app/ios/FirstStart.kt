@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package pl.spizarnia.app.ios

import android.content.Context
import java.io.AppFolders
import java.io.File
import java.security.Keychain
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey

/** What has to be right before anything opens the database. */
internal fun prepareStorage() {
  val context = Context.app
  // iOS keeps the keychain when an app is deleted. No database means a new installation, which must not
  // go on as the phone it was before.
  if (!File(AppFolders.DATABASES, "spizarnia.db").exists()) Keychain.clear()

  // Both can be made again (from the app itself, from the server), so they do not belong in iCloud copies.
  val photos = File(context.filesDir, "content_photos").apply { mkdirs() }
  val barcodes = context.filesDir.listFiles { it.name.startsWith("off_poland_ean") }.orEmpty()
  for (file in listOf(photos, *barcodes)) {
    NSURL.fileURLWithPath(file.realPath).setResourceValue(NSNumber(bool = true), NSURLIsExcludedFromBackupKey, null)
  }
}
