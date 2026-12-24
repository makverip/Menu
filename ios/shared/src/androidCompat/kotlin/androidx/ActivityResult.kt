@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.activity.result.contract

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.toBitmap
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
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
import platform.PhotosUI.PHPickerConfigurationSelectionOrdered
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.NSObject

abstract class ActivityResultContract<I, O> {
  internal abstract fun launch(input: I, deliver: (O) -> Unit)
}

/**
 * The largest photo handed to the app, in pixels. Not a limit of its longest side: a receipt saved by a
 * shop's app is a strip 1080 wide and 8000 high, whose letters would become too small to read.
 */
private const val MAX_PHOTO_PIXELS = 14_000_000.0

/** Saves the photo as the shared code expects it: a JPEG, the right way up. */
private fun UIImage.saveTo(file: File) {
  file.parentFile?.mkdirs()
  file.outputStream().use { toBitmap(maxPixels = MAX_PHOTO_PIXELS).compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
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
      present(photoPicker(1, answer))
    }

    private fun read(photo: NSItemProvider, deliver: (Uri?) -> Unit) = photo.save("picked.jpg", deliver)
  }

  object PickVisualMedia {
    sealed interface VisualMediaType
    object ImageOnly : VisualMediaType
  }

  /** The same picker for up to [maxItems] photos, in the order they were tapped. */
  class PickMultipleVisualMedia(private val maxItems: Int) : ActivityResultContract<PickVisualMediaRequest, List<Uri>>() {
    private var delegate: NSObject? = null

    override fun launch(input: PickVisualMediaRequest, deliver: (List<Uri>) -> Unit) {
      val answer = object : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
          picker.dismissViewControllerAnimated(true, null)
          delegate = null
          save(didFinishPicking.mapNotNull { (it as? PHPickerResult)?.itemProvider }, emptyList(), deliver)
        }
      }
      delegate = answer
      present(photoPicker(maxItems, answer))
    }

    private fun save(left: List<NSItemProvider>, saved: List<Uri>, deliver: (List<Uri>) -> Unit) {
      val photo = left.firstOrNull() ?: return deliver(saved)
      photo.save("picked-${left.size}.jpg") { save(left.drop(1), saved + listOfNotNull(it), deliver) }
    }
  }

  /** The iPhone's "Files": each chosen file is copied into the app, where it can be read. */
  class OpenMultipleDocuments : ActivityResultContract<Array<String>, List<Uri>>() {
    private var delegate: NSObject? = null

    override fun launch(input: Array<String>, deliver: (List<Uri>) -> Unit) {
      val answer = object : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
          finish(didPickDocumentsAtURLs.mapNotNull { (it as? NSURL)?.path }.mapIndexed { i, path -> Uri.fromFile(readable(File(path), i)) })

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = finish(emptyList())

        /** The iPhone camera's own format is known to iOS only, so such a picture is saved as a JPEG. */
        private fun readable(file: File, index: Int): File {
          if (file.name.substringAfterLast('.').lowercase() !in setOf("heic", "heif")) return file
          val photo = UIImage.imageWithContentsOfFile(file.realPath) ?: return file
          return runCatching { File(Context.app.cacheDir, "camera/document-$index.jpg").also { photo.saveTo(it) } }.getOrDefault(file)
        }

        private fun finish(files: List<Uri>) {
          delegate = null
          deliver(files)
        }
      }
      delegate = answer
      val types = input.mapNotNull { if (it == "image/*") UTTypeImage else UTType.typeWithMIMEType(it) }
      present(UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true).apply {
        allowsMultipleSelection = true
        setDelegate(answer)
      })
    }
  }

  private fun photoPicker(most: Int, answer: PHPickerViewControllerDelegateProtocol) =
    PHPickerViewController(PHPickerConfiguration().apply {
      filter = PHPickerFilter.imagesFilter
      selectionLimit = most.toLong()
      if (most > 1) selection = PHPickerConfigurationSelectionOrdered
    }).apply { setDelegate(answer) }

  private fun NSItemProvider.save(name: String, deliver: (Uri?) -> Unit) {
    loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
      val uri = runCatching {
        val file = File(Context.app.cacheDir, "camera/$name")
        UIImage(data = data!!).saveTo(file)
        Uri.fromFile(file)
      }.getOrNull()
      onMain { deliver(uri) }
    }
  }
}
