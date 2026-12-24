package pl.spizarnia.app.data

import java.io.File

/** Files of the repository outside the Android project (content/, test/fixtures/), for JVM tests. */
object TestRepo {
  val root: File by lazy {
    generateSequence(File(".").absoluteFile) { it.parentFile }
      .firstOrNull { File(it, "content/schema/vocab.json").isFile }
      ?: error("Could not find the repository root (content/schema/vocab.json) above ${File(".").absolutePath}")
  }

  fun file(path: String): File = File(root, path)
  fun text(path: String): String = file(path).readText(Charsets.UTF_8)
}
