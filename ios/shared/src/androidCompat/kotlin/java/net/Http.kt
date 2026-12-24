@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package java.net

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.toByteArray
import java.io.toNSData
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_time
import kotlin.concurrent.AtomicReference

class MalformedURLException(message: String) : IOException(message)
class SocketTimeoutException(message: String) : IOException(message)

class URL(private val spec: String) {
  fun openConnection(): URLConnection = HttpURLConnection(spec)
  override fun toString() = spec
}

object URLEncoder {
  /** `application/x-www-form-urlencoded`, as on the JVM. */
  fun encode(text: String, charset: String): String = buildString {
    for (b in text.encodeToByteArray()) {
      val c = (b.toInt() and 0xFF).toChar()
      when {
        c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_" -> append(c)
        c == ' ' -> append('+')
        else -> append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
      }
    }
  }
}

abstract class URLConnection

/** A blocking request over NSURLSession; like on Android, it must be used off the main thread. */
class HttpURLConnection internal constructor(private val spec: String) : URLConnection() {
  var requestMethod: String = "GET"
  var connectTimeout: Int = 0
  var readTimeout: Int = 0
  var doOutput: Boolean = false
  var doInput: Boolean = true
  var useCaches: Boolean = true
  var instanceFollowRedirects: Boolean = true

  private val headers = LinkedHashMap<String, String>()
  private val body = ByteArrayOutputStream()

  private class Answer(val response: NSHTTPURLResponse?, val data: NSData?, val error: NSError?)
  private var answer: Answer? = null

  fun setRequestProperty(name: String, value: String) {
    headers[name] = value
  }

  val outputStream: OutputStream get() = body

  private fun answer(): Answer = answer ?: run {
    val url = NSURL.URLWithString(spec) ?: throw MalformedURLException(spec)
    val request = NSMutableURLRequest(uRL = url).apply {
      setHTTPMethod(requestMethod)
      setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
      // NSURLSession has one limit for "nothing arrives"; it covers both of Android's.
      val limit = maxOf(connectTimeout, readTimeout)
      if (limit > 0) setTimeoutInterval(limit / 1000.0)
      for ((name, value) in headers) setValue(value, forHTTPHeaderField = name)
      if (doOutput) setHTTPBody(body.toByteArray().toNSData())
    }
    val done = dispatch_semaphore_create(0)
    val result = AtomicReference<Answer?>(null)
    val task = session.dataTaskWithRequest(request) { data: NSData?, response: NSURLResponse?, error: NSError? ->
      result.value = Answer(response as? NSHTTPURLResponse, data, error)
      dispatch_semaphore_signal(done)
    }
    task.resume()
    // The answer is held in memory as a whole, so an endless one is stopped while it is coming.
    while (dispatch_semaphore_wait(done, dispatch_time(DISPATCH_TIME_NOW, CHECK_EVERY_NS)) != 0L) {
      if (task.countOfBytesReceived > MAX_BYTES) task.cancel()
    }
    result.value!!.also { answer = it }
  }

  private fun response(): NSHTTPURLResponse = answer().let { a ->
    a.response ?: throw when (a.error?.code) {
      -1001L -> SocketTimeoutException("timeout")
      else -> IOException(a.error?.localizedDescription ?: "No response")
    }
  }

  val responseCode: Int get() = response().statusCode.toInt()

  val contentLengthLong: Long get() = response().expectedContentLength

  private fun bytes(): ByteArray = answer().data?.toByteArray() ?: ByteArray(0)

  val inputStream: InputStream
    get() {
      if (responseCode >= 400) throw IOException("Server returned HTTP response code: $responseCode for URL: $spec")
      return ByteArrayInputStream(bytes())
    }

  /** What came with an error answer (on Android null, when there was no error). */
  val errorStream: InputStream get() = ByteArrayInputStream(if (responseCode >= 400) bytes() else ByteArray(0))

  fun disconnect() {}

  private companion object {
    /** More than anything the app loads (the content pack may have 16 MB). */
    const val MAX_BYTES = 32L * 1024 * 1024
    const val CHECK_EVERY_NS = 100_000_000L
    val session: NSURLSession = NSURLSession.sessionWithConfiguration(
      NSURLSessionConfiguration.ephemeralSessionConfiguration.apply { HTTPMaximumConnectionsPerHost = 8 }
    )
  }
}
