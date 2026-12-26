plugins {
    // AGP 9.3.1 is the published minimum for Android API 37.1 and is within
    // Kotlin 2.5.0's supported AGP range. Keep the Gradle 9.6.0 wrapper.
    id("com.android.application") version "9.3.1" apply false
    id("com.android.library") version "9.3.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
