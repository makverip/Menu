package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import pl.spizarnia.app.R

@Composable
fun painterResource(id: Int): Painter = remember(id) {
  val bytes = R.bytes(id)
  BitmapPainter(requireNotNull(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)).skia.asComposeImageBitmap())
}
