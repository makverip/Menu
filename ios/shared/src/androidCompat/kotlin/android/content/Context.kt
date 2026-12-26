@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package android.content

import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Vibrator
import android.os.VibratorManager
import java.io.AppFolders
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.toByteArray
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.dataWithContentsOfFile
import kotlin.reflect.KClass

/** The app: its folders, its bundled files, and a way to hand things to iOS. */
open class Context internal constructor() {
  open val applicationContext: Context get() = app
  val packageName: String get() = NSBundle.mainBundle.bundleIdentifier ?: "pl.spizarnia.app"

  val filesDir: File get() = File(AppFolders.FILES)
  val cacheDir: File get() = File(AppFolders.CACHE)
  val assets: AssetManager get() = AssetManager
  val packageManager: PackageManager get() = PackageManager
  val contentResolver: ContentResolver get() = ContentResolver

  fun startActivity(intent: Intent) = intent.start()

  @Suppress("UNCHECKED_CAST")
  fun <T : Any> getSystemService(service: Class<T>): T? = when (service.kotlin as KClass<*>) {
    VibratorManager::class -> VibratorManager as T
    ConnectivityManager::class -> ConnectivityManager as T
    else -> null
  }

  fun getSystemService(name: String): Any? = if (name == VIBRATOR_SERVICE) Vibrator() else null

  companion object {
    const val VIBRATOR_SERVICE = "vibrator"
    internal val app: Context by lazy { android.app.Application() }
  }
}

/** The files of android/app/src/main/assets, copied into the app as the folder "assets". */
object AssetManager {
  private val root: String get() = NSBundle.mainBundle.resourcePath + "/assets"

  fun open(path: String): InputStream =
    ByteArrayInputStream(NSData.dataWithContentsOfFile("$root/$path")?.toByteArray() ?: throw FileNotFoundException(path))

  fun list(path: String): Array<String>? =
    NSFileManager.defaultManager.contentsOfDirectoryAtPath("$root/$path", null)?.map { it as String }?.toTypedArray()
}

object ContentResolver {
  fun openInputStream(uri: Uri): InputStream? = uri.file?.inputStream()
}

class ActivityNotFoundException(message: String? = null) : RuntimeException(message)
