package androidx.core.content

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import java.io.File
import pl.spizarnia.app.ios.NotificationPermission
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType

object ContextCompat {
  fun checkSelfPermission(context: Context, permission: String): Int {
    val granted = when (permission) {
      Manifest.permission.CAMERA -> AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized
      Manifest.permission.POST_NOTIFICATIONS -> NotificationPermission.granted
      else -> false
    }
    return if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
  }
}

object FileProvider {
  /** iOS hands photos over inside the app, so the file itself is the address. */
  fun getUriForFile(context: Context, authority: String, file: File): Uri = Uri.fromFile(file)
}
