package kotlin.io

import java.io.ByteArrayInputStream
import java.io.InputStream

fun ByteArray.inputStream(): InputStream = ByteArrayInputStream(this)
