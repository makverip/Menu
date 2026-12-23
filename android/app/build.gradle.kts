import java.io.StringReader
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

// Upload-key signing for Google Play. The values come from environment variables or from
// android/keystore.properties (gitignored, see keystore.properties.example); an environment
// variable wins over the file. Without all four values the release build stays unsigned, so
// debug builds and CI without the key keep working.
val keystoreProperties = Properties().apply {
  providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
    .asText.orNull?.let { load(StringReader(it)) }
}

fun releaseSigningValue(propertyKey: String, envName: String): String? =
  providers.environmentVariable(envName).orNull?.takeIf { it.isNotBlank() }
    ?: keystoreProperties.getProperty(propertyKey)?.trim()?.takeIf { it.isNotEmpty() }

val releaseSigning = mapOf(
  "storeFile" to releaseSigningValue("storeFile", "SPIZARNIA_UPLOAD_STORE_FILE"),
  "storePassword" to releaseSigningValue("storePassword", "SPIZARNIA_UPLOAD_STORE_PASSWORD"),
  "keyAlias" to releaseSigningValue("keyAlias", "SPIZARNIA_UPLOAD_KEY_ALIAS"),
  "keyPassword" to releaseSigningValue("keyPassword", "SPIZARNIA_UPLOAD_KEY_PASSWORD"),
)
val hasReleaseSigning = releaseSigning.values.all { it != null }

if (!hasReleaseSigning && releaseSigning.values.any { it != null }) {
  val missing = releaseSigning.filterValues { it == null }.keys.joinToString()
  logger.warn("Release signing is partly configured (missing: $missing); the release build will be unsigned.")
}

// Optional, for sideloaded APKs only: -Pspizarnia.abiFilters=arm64-v8a,armeabi-v7a drops the
// x86/x86_64 native libraries (debug APK: about 126 MB -> 78 MB). Play builds need no filter,
// because Google Play delivers only the device's ABI from the app bundle.
val sideloadAbiFilters = providers.gradleProperty("spizarnia.abiFilters").orNull
  ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

android {
  namespace = "pl.spizarnia.app"
  compileSdk = 36

  defaultConfig {
    applicationId = "pl.spizarnia.app"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"

    if (sideloadAbiFilters.isNotEmpty()) {
      ndk { abiFilters += sideloadAbiFilters }
    }
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = rootProject.file(releaseSigning.getValue("storeFile")!!)
        storePassword = releaseSigning.getValue("storePassword")
        keyAlias = releaseSigning.getValue("keyAlias")
        keyPassword = releaseSigning.getValue("keyPassword")
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }

  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(21)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.core)

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.play.services)
  implementation(libs.kotlinx.serialization.json)

  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.exifinterface)
  implementation(libs.androidx.work.runtime.ktx)

  implementation(libs.mlkit.barcode.scanning)
  implementation(libs.mlkit.text.recognition)
  implementation(libs.google.ai.edge.litert)

  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
}
