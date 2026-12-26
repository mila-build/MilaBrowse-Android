pluginManagement {
    // Resolve the Kotlin Compose marker to its published implementation module.
    // This avoids depending on a separate marker lookup while retaining the
    // official Compose Gradle plugin artifact and the Kotlin-matched version.
    resolutionStrategy {
        eachPlugin {
            if (requested.version != null) {
                when (requested.id.id) {
                    "com.android.application", "com.android.library" ->
                        useModule("com.android.tools.build:gradle:${requested.version}")
                    "org.jetbrains.kotlin.plugin.compose" ->
                        useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
                }
            }
        }
    }
    repositories {
        google()
        maven {
            name = "GcsMavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven {
            name = "GcsMavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
rootProject.name = "MilaBrowse"
include(":app", ":download-manager")
