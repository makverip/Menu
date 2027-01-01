plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.compose.multiplatform)
}

// The screens and the logic are the Android app's own files, compiled here for iPhone. `androidCompat` gives them
// the Android and Java classes they name, made with Apple's tools; `iosMain` holds the iPhone's own parts.
val androidSources = layout.projectDirectory.dir("../../android/app/src/main/kotlin")
// Their iPhone twins are named *.ios.kt, so that these patterns leave them in.
val androidOnly = listOf(
  "**/MainActivity.kt",
  "**/ReceiptShareActivity.kt",
  "**/data/FamilyCodeKeeper.kt",
  "**/domain/PushPolicy.kt",
  "**/reminders/PantryReminders.kt",
  "**/reminders/PromoAlerts.kt",
  "**/scanner/PdfPages.kt",
  "**/ui/screens/CameraPreview.kt",
  "**/timers/AndroidTimerEffects.kt",
  "**/timers/CookingTimer*.kt",
  "**/timers/TimerAlarmScheduler.kt",
  "**/timers/TimerNotifications.kt",
  "**/timers/TimerRuntime.kt"
)

// A copy, because Kotlin/Native allows fewer characters in the names of tests than the JVM does.
val androidTests = tasks.register<Sync>("androidTests") {
  from("../../android/app/src/test/kotlin")
  into(layout.buildDirectory.dir("androidTests"))
  // They look into classes with Java reflection, which Kotlin/Native does not have.
  exclude("**/domain/PushPolicyTest.kt", "**/data/FamilyMergeV2Test.kt", "**/ui/components/SpizarniaIconsTest.kt", "**/ui/i18n/StringsTest.kt")
  filter { line: String -> Regex("fun `([^`]+)`").replace(line) { "fun `" + it.groupValues[1].replace(Regex("[^\\p{L}\\p{Nd}_ ]"), " ") + "`" } }
  filteringCharset = "UTF-8"
}

kotlin {
  compilerOptions {
    // The JVM names Kotlin code uses without an import (System, Math, String.format) are declared in package kotlin.
    freeCompilerArgs.addAll("-Xallow-kotlin-package", "-Xexpect-actual-classes")
    optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlinx.cinterop.BetaInteropApi", "androidx.compose.ui.ExperimentalComposeUiApi", "kotlin.experimental.ExperimentalObjCRefinement")
  }

  listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
    target.binaries.framework {
      baseName = "Shared"
      isStatic = true
      binaryOption("bundleId", "pl.spizarnia.app.shared")
    }
  }

  sourceSets {
    iosMain {
      kotlin.srcDir(androidSources)
      kotlin.srcDir("src/androidCompat/kotlin")
      kotlin.exclude(androidOnly)
    }
    iosMain.dependencies {
      implementation(libs.compose.runtime)
      implementation(libs.compose.foundation)
      implementation(libs.compose.material3)
      implementation(libs.compose.ui)
      implementation(libs.compose.backhandler)
      implementation(libs.compose.icons.core)
      implementation(libs.lifecycle.viewmodel.compose)
      implementation(libs.lifecycle.runtime.compose)
      implementation(libs.coroutines.core)
      implementation(libs.serialization.json)
      implementation(libs.sqlite.bundled)
    }

    // The Android app's own unit tests, run on the iPhone simulator too.
    iosTest {
      kotlin.srcDir(androidTests)
    }
    iosTest.dependencies {
      implementation(kotlin("test"))
      implementation(libs.coroutines.test)
    }
  }
}

tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
  environment("SIMCTL_CHILD_SPIZARNIA_TEST_DIR", layout.projectDirectory.dir("../../android/app").asFile.absolutePath)
}
