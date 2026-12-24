// The iPhone app. A build of its own, so that nothing here can change how the Android app is built.
// The Kotlin code itself is shared: see shared/build.gradle.kts.
pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "SpizarniaIos"

include(":shared")
