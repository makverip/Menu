@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package java.io

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeDirectory
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.posix.memcpy
import platform.posix.rename

open class IOException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)
class FileNotFoundException(message: String? = null) : IOException(message)

typealias Closeable = AutoCloseable

fun NSData.toByteArray(): ByteArray {
  val size = length.toInt()
  if (size == 0) return ByteArray(0)
  return ByteArray(size).also { out -> out.usePinned { memcpy(it.addressOf(0), bytes, length) } }
}

@OptIn(kotlinx.cinterop.BetaInteropApi::class)
fun ByteArray.toNSData(): NSData =
  if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

/**
 * The app's own folders. iOS moves them to a new path with every update of the app, so a [File] keeps a
 * path that starts with one of these names, and only [realPath] turns it into today's place. That is what
 * makes a photo path saved in the database still work after an update.
 */
internal object AppFolders {
  const val FILES = "/spizarnia/files"
  const val CACHE = "/spizarnia/cache"
  const val DATABASES = "/spizarnia/databases"

  private val manager = NSFileManager.defaultManager
  private fun system(directory: ULong) = NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).first() as String

  private fun folder(path: String): String = path.also { manager.createDirectoryAtPath(it, true, null, null) }
  private val files by lazy { folder(system(NSApplicationSupportDirectory) + "/files") }
  private val databases by lazy { folder(system(NSApplicationSupportDirectory) + "/databases") }
  private val cache by lazy { folder(system(NSCachesDirectory) + "/spizarnia") }

  fun realPath(path: String): String = when {
    path.isInside(FILES) -> files + path.removePrefix(FILES)
    path.isInside(CACHE) -> cache + path.removePrefix(CACHE)
    path.isInside(DATABASES) -> databases + path.removePrefix(DATABASES)
    else -> path
  }

  private fun String.isInside(folder: String) = this == folder || startsWith("$folder/")
}

class File(val path: String) {
  constructor(parent: File, child: String) : this(parent.path.trimEnd('/') + "/" + child.trimStart('/'))
  constructor(parent: String, child: String) : this(File(parent), child)

  /** Where the file really is on this iPhone, now. */
  val realPath: String get() = AppFolders.realPath(path)

  private val manager get() = NSFileManager.defaultManager
  private fun attribute(name: String?): Any? = manager.attributesOfItemAtPath(realPath, null)?.get(name)

  val absolutePath: String get() = absoluteFile.path

  val absoluteFile: File get() = if (path.startsWith("/")) this else File(manager.currentDirectoryPath, path)
  val isFile: Boolean get() = exists() && attribute(NSFileType) != NSFileTypeDirectory
  val isDirectory: Boolean get() = exists() && attribute(NSFileType) == NSFileTypeDirectory

  /** The path without "." and "..", so that a file cannot pass for one in another folder. */
  val canonicalPath: String
    get() {
      val parts = ArrayList<String>()
      for (part in path.split('/')) when (part) {
        "", "." -> Unit
        ".." -> parts.removeLastOrNull()
        else -> parts += part
      }
      return "/" + parts.joinToString("/")
    }
  val name: String get() = path.trimEnd('/').substringAfterLast('/')
  val parentFile: File? get() = path.trimEnd('/').substringBeforeLast('/', "").ifEmpty { null }?.let(::File)

  fun exists(): Boolean = manager.fileExistsAtPath(realPath)
  fun length(): Long = (attribute(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
  fun lastModified(): Long = (attribute(NSFileModificationDate) as? NSDate)?.let { (it.timeIntervalSince1970 * 1000).toLong() } ?: 0L
  fun mkdirs(): Boolean = !exists() && manager.createDirectoryAtPath(realPath, true, null, null)
  fun delete(): Boolean = manager.removeItemAtPath(realPath, null)
  fun renameTo(target: File): Boolean = rename(realPath, target.realPath) == 0
  fun resolve(child: String): File = File(this, child)

  fun listFiles(): Array<File>? =
    manager.contentsOfDirectoryAtPath(realPath, null)?.map { File(this, it as String) }?.toTypedArray()

  fun listFiles(filter: (File) -> Boolean): Array<File>? = listFiles()?.filter(filter)?.toTypedArray()

  fun readBytes(): ByteArray =
    NSData.dataWithContentsOfFile(realPath)?.toByteArray() ?: throw FileNotFoundException("$path (No such file)")

  fun readText(charset: java.nio.charset.Charset = Charsets.UTF_8): String = readBytes().decodeToString()

  fun writeBytes(bytes: ByteArray) {
    if (!bytes.toNSData().writeToFile(realPath, true)) throw FileNotFoundException("$path (Cannot write)")
  }

  fun writeText(text: String, charset: java.nio.charset.Charset = Charsets.UTF_8) = writeBytes(text.encodeToByteArray())

  fun inputStream(): InputStream = ByteArrayInputStream(readBytes())

  /** The file is written when the stream is closed. */
  fun outputStream(): OutputStream = object : ByteArrayOutputStream() {
    private var closed = false
    override fun close() {
      if (closed) return
      closed = true
      writeBytes(toByteArray())
    }
  }

  override fun equals(other: Any?) = other is File && other.path == path
  override fun hashCode() = path.hashCode()
  override fun toString() = path
}
