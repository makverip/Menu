@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package android.graphics

import java.io.InputStream
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import java.io.toNSData
import org.jetbrains.skia.Bitmap as SkBitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect as SkRect
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorRenderingIntent
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGDataProviderCreateWithCFData
import platform.CoreGraphics.CGDataProviderRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreate
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.Foundation.CFBridgingRetain
import platform.UIKit.UIGraphicsPopContext
import platform.UIKit.UIGraphicsPushContext
import platform.UIKit.UIImage

private val SMOOTH = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

/** A picture in memory. Drawn and scaled by Skia, the same engine Compose uses on iOS. */
class Bitmap internal constructor(internal val skia: SkBitmap) {
  enum class Config { ARGB_8888, RGB_565 }
  enum class CompressFormat { JPEG, PNG, WEBP }

  val width: Int get() = skia.width
  val height: Int get() = skia.height
  val byteCount: Int get() = width * height * 4
  val allocationByteCount: Int get() = byteCount

  private fun bgra(x: Int, y: Int, w: Int, h: Int): ByteArray =
    skia.readPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL), w * 4, x, y)
      ?: error("Cannot read the pixels of a ${width}x$height picture")

  /** Colours as 0xAARRGGBB, row by row. */
  fun getPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
    val bytes = bgra(x, y, width, height)
    var p = 0
    for (row in 0 until height) {
      var at = offset + row * stride
      repeat(width) {
        pixels[at++] = (bytes[p].toInt() and 0xFF) or
          ((bytes[p + 1].toInt() and 0xFF) shl 8) or
          ((bytes[p + 2].toInt() and 0xFF) shl 16) or
          ((bytes[p + 3].toInt() and 0xFF) shl 24)
        p += 4
      }
    }
  }

  fun compress(format: CompressFormat, quality: Int, out: OutputStream): Boolean {
    val encoded = Image.makeFromBitmap(skia).encodeToData(
      when (format) {
        CompressFormat.JPEG -> EncodedImageFormat.JPEG
        CompressFormat.PNG -> EncodedImageFormat.PNG
        CompressFormat.WEBP -> EncodedImageFormat.WEBP
      },
      quality
    ) ?: return false
    out.write(encoded.bytes)
    return true
  }

  fun recycle() {}

  /** The same picture for Apple's frameworks. The caller releases it. */
  internal fun toCGImage(): CGImageRef? {
    @Suppress("UNCHECKED_CAST")
    val data = CFBridgingRetain(bgra(0, 0, width, height).toNSData()) as CFDataRef
    val provider = CGDataProviderCreateWithCFData(data)
    val space = CGColorSpaceCreateDeviceRGB()
    return CGImageCreate(
      width.convert(), height.convert(), 8u, 32u, (width * 4).convert(), space,
      kCGBitmapByteOrder32Little or CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value,
      provider, null, false, CGColorRenderingIntent.kCGRenderingIntentDefault
    ).also {
      CGColorSpaceRelease(space)
      CGDataProviderRelease(provider)
      CFRelease(data)
    }
  }

  companion object {
    private fun blank(width: Int, height: Int): Bitmap {
      require(width > 0 && height > 0) { "width and height must be > 0" }
      return Bitmap(SkBitmap().apply { allocPixels(ImageInfo.makeN32(width, height, ColorAlphaType.PREMUL)) })
    }

    internal fun draw(image: Image, width: Int, height: Int, matrix: Matrix33? = null): Bitmap = blank(width, height).also { out ->
      val canvas = Canvas(out.skia)
      if (matrix != null) {
        canvas.concat(matrix)
        canvas.drawImageRect(image, SkRect.makeWH(image.width.toFloat(), image.height.toFloat()), SMOOTH)
      } else {
        canvas.drawImageRect(
          image,
          SkRect.makeWH(image.width.toFloat(), image.height.toFloat()),
          SkRect.makeWH(width.toFloat(), height.toFloat()),
          SMOOTH, null, true
        )
      }
    }

    private fun Canvas.drawImageRect(image: Image, whole: SkRect, sampling: FilterMipmap) =
      drawImageRect(image, whole, whole, sampling, null, true)

    fun createScaledBitmap(src: Bitmap, width: Int, height: Int, filter: Boolean): Bitmap =
      if (src.width == width && src.height == height) src else draw(Image.makeFromBitmap(src.skia), width, height)

    fun createBitmap(src: Bitmap, x: Int, y: Int, width: Int, height: Int): Bitmap {
      if (x == 0 && y == 0 && width == src.width && height == src.height) return src
      return blank(width, height).also { out ->
        val part = SkRect.makeXYWH(x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat())
        Canvas(out.skia).drawImageRect(Image.makeFromBitmap(src.skia), part, SkRect.makeWH(width.toFloat(), height.toFloat()))
      }
    }

    /** The part of [src], turned by [matrix], on a canvas just large enough for it. */
    fun createBitmap(src: Bitmap, x: Int, y: Int, width: Int, height: Int, matrix: Matrix, filter: Boolean): Bitmap {
      val part = createBitmap(src, x, y, width, height)
      val box = matrix.mapBounds(width.toFloat(), height.toFloat())
      val moved = Matrix33.makeTranslate(-box.left, -box.top).makeConcat(matrix.values)
      return draw(Image.makeFromBitmap(part.skia), box.width.roundToInt().coerceAtLeast(1), box.height.roundToInt().coerceAtLeast(1), moved)
    }

    fun createBitmap(pixels: IntArray, width: Int, height: Int, config: Config): Bitmap {
      val bytes = ByteArray(width * height * 4)
      var p = 0
      for (i in 0 until width * height) {
        val c = pixels[i]
        bytes[p++] = c.toByte()
        bytes[p++] = (c shr 8).toByte()
        bytes[p++] = (c shr 16).toByte()
        bytes[p++] = (c shr 24).toByte()
      }
      return fromBgra(bytes, width, height)
    }

    internal fun fromBgra(bytes: ByteArray, width: Int, height: Int): Bitmap = Bitmap(
      SkBitmap().apply { installPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL), bytes, width * 4) }
    )
  }
}

/** Draws the photo the right way up (iOS keeps the camera's turn beside the pixels), at most [maxSide] long and of [maxPixels]. */
internal fun UIImage.toBitmap(maxSide: Int = Int.MAX_VALUE, maxPixels: Double = Double.MAX_VALUE): Bitmap {
  var w = 0.0
  var h = 0.0
  size.useContents { w = width * scale; h = height * scale }
  val f = minOf(1.0, maxSide / maxOf(w, h), sqrt(maxPixels / (w * h)))
  val width = (w * f).roundToInt().coerceAtLeast(1)
  val height = (h * f).roundToInt().coerceAtLeast(1)
  val bytes = ByteArray(width * height * 4)
  bytes.usePinned { pinned ->
    val space = CGColorSpaceCreateDeviceRGB()
    val canvas = CGBitmapContextCreate(
      pinned.addressOf(0), width.convert(), height.convert(), 8u, (width * 4).convert(), space,
      kCGBitmapByteOrder32Little or CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value
    )
    CGContextTranslateCTM(canvas, 0.0, height.toDouble())
    CGContextScaleCTM(canvas, 1.0, -1.0)
    UIGraphicsPushContext(canvas)
    drawInRect(CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()))
    UIGraphicsPopContext()
    CGContextRelease(canvas)
    CGColorSpaceRelease(space)
  }
  return Bitmap.fromBgra(bytes, width, height)
}

object BitmapFactory {
  class Options {
    var inJustDecodeBounds = false
    var inSampleSize = 1
    var inPreferredConfig = Bitmap.Config.ARGB_8888
    var outWidth = -1
    var outHeight = -1
  }

  fun decodeByteArray(bytes: ByteArray, offset: Int, length: Int, options: Options? = null): Bitmap? = try {
    val data = Data.makeFromBytes(bytes, offset, length)
    if (options?.inJustDecodeBounds == true) {
      val codec = Codec.makeFromData(data)
      options.outWidth = codec.width
      options.outHeight = codec.height
      null
    } else {
      val image = Image.makeFromEncoded(bytes)
      val sample = options?.inSampleSize?.coerceAtLeast(1) ?: 1
      Bitmap.draw(image, ceil(image.width / sample.toDouble()).toInt(), ceil(image.height / sample.toDouble()).toInt())
    }
  } catch (_: IllegalArgumentException) {
    // Not a picture: Android answers with null too.
    null
  }

  fun decodeStream(input: InputStream): Bitmap? = input.readBytes().let { decodeByteArray(it, 0, it.size) }
}

class Matrix {
  internal var values: Matrix33 = Matrix33.IDENTITY

  fun postRotate(degrees: Float): Boolean {
    values = Matrix33.makeRotate(degrees).makeConcat(values)
    return true
  }

  fun preScale(sx: Float, sy: Float): Boolean {
    values = values.makeConcat(Matrix33.makeScale(sx, sy))
    return true
  }

  internal fun mapBounds(width: Float, height: Float): SkRect {
    val m = values.mat
    val xs = floatArrayOf(0f, width, 0f, width)
    val ys = floatArrayOf(0f, 0f, height, height)
    var left = Float.MAX_VALUE; var top = Float.MAX_VALUE
    var right = -Float.MAX_VALUE; var bottom = -Float.MAX_VALUE
    for (i in 0..3) {
      val x = m[0] * xs[i] + m[1] * ys[i] + m[2]
      val y = m[3] * xs[i] + m[4] * ys[i] + m[5]
      left = minOf(left, x); right = maxOf(right, x)
      top = minOf(top, y); bottom = maxOf(bottom, y)
    }
    return SkRect.makeLTRB(left, top, right, bottom)
  }
}

class Rect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
  fun width() = right - left
  fun height() = bottom - top
  fun exactCenterX() = (left + right) * 0.5f
  fun exactCenterY() = (top + bottom) * 0.5f
}
