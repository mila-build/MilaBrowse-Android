pluginManagement {
    // Resolve the Kotlin Compose marker to its published implementation module.
    // This avoids depending on a separate marker lookup while retaining the
    // official Compose Gradle plugin artifact and the Kotlin-matched version.
    resolutionStrategy {
        eachPlugin {
            if (requested.version != null) {
                when (requested.id.id) {
                    "com.android.application" ->
                        useModule("com.android.tools.build:gradle:${requested.version}")
                    "org.jetbrains.kotlin.plugin.compose" ->
                        useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
                }
            }
        }
    }
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
rootProject.name = "MilaBrowse"
include(":app")
