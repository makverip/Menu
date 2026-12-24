@file:OptIn(kotlin.ExperimentalStdlibApi::class)

package kotlin

import java.io.File
import java.io.InputStream
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo

/** The Android tests run in android/app and look for their files from there; so do these. */
@Suppress("unused")
@EagerInitialization
private val startInAndroidApp = NSProcessInfo.processInfo.environment["SPIZARNIA_TEST_DIR"]?.let {
  check(NSFileManager.defaultManager.changeCurrentDirectoryPath(it as String)) { "No folder $it" }
}

/** `javaClass.classLoader.getResourceAsStream`: the files of android/app/src/test/resources. */
object TestClass {
  val classLoader: TestClassLoader? = TestClassLoader
}

object TestClassLoader {
  fun getResourceAsStream(name: String): InputStream? = File("src/test/resources", name).takeIf { it.exists() }?.inputStream()
}

val Any.javaClass: TestClass get() = TestClass
