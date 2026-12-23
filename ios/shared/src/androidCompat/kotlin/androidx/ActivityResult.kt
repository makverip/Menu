@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.activity.result.contract

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.toBitmap
import android.net.Uri
import java.io.File
import java.io.toByteArray
import pl.spizarnia.app.ios.NotificationPermission
import pl.spizarnia.app.ios.onMain
import pl.spizarnia.app.ios.present
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSItemProvider
import platform.Foundation.NSURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIImage
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject

abstract class ActivityResultContract<I, O> {
  internal abstract fun launch(input: I, deliver: (O) -> Unit)
}

/** The longest side of a photo handed to the app; no reader needs more. */
private const val MAX_PHOTO_SIDE = 3000

/** Saves the photo as the shared code expects it: a JPEG, the right way up. */
private fun UIImage.saveTo(file: File) {
  file.parentFile?.mkdirs()
  file.outputStream().use { toBitmap(MAX_PHOTO_SIDE).compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
}

object ActivityResultContracts {

  class RequestPermission : ActivityResultContract<String, Boolean>() {
    private var refusedHere = false

    override fun launch(input: String, deliver: (Boolean) -> Unit) = when (input) {
      Manifest.permission.CAMERA -> camera(deliver)
      Manifest.permission.POST_NOTIFICATIONS -> NotificationPermission.request(deliver)
      else -> deliver(false)
    }

    private fun camera(deliver: (Boolean) -> Unit) {
      when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
        AVAuthorizationStatusAuthorized -> deliver(true)
        AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
          onMain {
            refusedHere = !granted
            deliver(granted)
          }
        }
        else -> {
          // iOS asks only once. After a refusal the switch is in Settings, so a second tap leads there.
          if (refusedHere) {
            UIApplication.sharedApplication.openURL(NSURL(string = UIApplicationOpenSettingsURLString), emptyMap<Any?, Any>(), null)
          }
          refusedHere = true
          deliver(false)
        }
      }
    }
  }

  /** The iPhone's own camera screen; the photo is written to the file the app named. */
  class TakePicture : ActivityResultContract<Uri, Boolean>() {
    private var delegate: NSObject? = null

    override fun launch(input: Uri, deliver: (Boolean) -> Unit) {
      val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
      if (!UIImagePickerController.isSourceTypeAvailable(camera)) throw ActivityNotFoundException("This device has no camera")
      val answer = object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
        override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
          val photo = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
          finish(picker) { photo != null && runCatching { photo.saveTo(input.file!!) }.isSuccess }
        }

        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) = finish(picker) { false }

        private fun finish(picker: UIImagePickerController, result: () -> Boolean) {
          picker.dismissViewControllerAnimated(true, null)
          delegate = null
          deliver(result())
        }
      }
      delegate = answer
      present(UIImagePickerController().apply {
        sourceType = camera
        setDelegate(answer)
      })
    }
  }

  /** The iPhone's photo picker: it shows all photos, but the app receives only the chosen one. */
  class GetContent : ActivityResultContract<String, Uri?>() {
    private var delegate: NSObject? = null

    override fun launch(input: String, deliver: (Uri?) -> Unit) {
      val answer = object : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
          picker.dismissViewControllerAnimated(true, null)
          delegate = null
          val photo = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider
          if (photo == null) deliver(null) else read(photo, deliver)
        }
      }
      delegate = answer
      present(PHPickerViewController(PHPickerConfiguration().apply {
        filter = PHPickerFilter.imagesFilter
        selectionLimit = 1
      }).apply { setDelegate(answer) })
    }

    private fun read(photo: NSItemProvider, deliver: (Uri?) -> Unit) {
      photo.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
        val uri = runCatching {
          val file = File(Context.app.cacheDir, "camera/picked.jpg")
          UIImage(data = data!!).saveTo(file)
          Uri.fromFile(file)
        }.getOrNull()
        onMain { deliver(uri) }
      }
    }
  }
}
