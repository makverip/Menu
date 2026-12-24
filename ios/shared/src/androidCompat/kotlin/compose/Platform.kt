package androidx.compose.ui.platform

import android.content.Context
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf<Context> { android.app.Activity }
val LocalView = staticCompositionLocalOf { View(android.app.Activity) }
