# kotlinx.serialization rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class pl.spizarnia.app.**$$serializer { *; }
-keepclassmembers class pl.spizarnia.app.** {
    *** Companion;
}
-keepclasseswithmembers class pl.spizarnia.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# LiteRT (TensorFlow Lite) & ML Kit offline JNI rules
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn org.tensorflow.lite.**
-dontwarn com.google.ai.edge.litert.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# WorkManager keeps its jobs in a Room database, which Room creates by reflection before the first
# screen. Room's own rule keeps the class but not its constructor, and R8 in strict full mode then
# removes it: without this line the minified app closes at every start.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
