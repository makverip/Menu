package android.content.pm

import platform.Foundation.NSBundle

object PackageManager {
  const val PERMISSION_GRANTED = 0
  const val PERMISSION_DENIED = -1

  /** Only ever asked about the app itself. */
  @Suppress("UNUSED_PARAMETER")
  fun getPackageInfo(packageName: String, flags: Int) = PackageInfo(
    NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
  )
}

class PackageInfo(val versionName: String?)
