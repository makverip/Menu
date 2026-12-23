package androidx.compose.ui.text.font

import androidx.compose.ui.text.platform.Font as FileFont
import pl.spizarnia.app.R

fun Font(resId: Int, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal): Font =
  FileFont(identity = R.name(resId), getData = { R.bytes(resId) }, weight = weight, style = style)
