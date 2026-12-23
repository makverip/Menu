package androidx.compose.ui.tooling.preview

/** Android Studio's previews; on iOS only the name is needed. */
annotation class Preview(
  val showBackground: Boolean = false,
  val backgroundColor: Long = 0,
  val widthDp: Int = -1,
  val heightDp: Int = -1
)
