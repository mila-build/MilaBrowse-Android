plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val geckoAbi = providers.gradleProperty("geckoAbi").orElse("arm64-v8a").get()
val geckoArtifact = when (geckoAbi) {
    "arm64-v8a" -> "geckoview-arm64-v8a"
    "armeabi-v7a" -> "geckoview-armeabi-v7a"
    "x86_64" -> "geckoview-x86_64"
    else -> throw GradleException("Unsupported GeckoView ABI: $geckoAbi")
}
val geckoViewVersion = "162.0.20261204170453"

// Release key material is generated and retained by GitHub Actions, never committed to source.
val releaseStoreFile = System.getenv("MILA_RELEASE_KEYSTORE_FILE")
val releaseStorePassword = System.getenv("MILA_RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("MILA_RELEASE_KEY_ALIAS")
val releaseKeyPassword = System.getenv("MILA_RELEASE_KEY_PASSWORD")
val releaseSigningConfigured = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.milagro.browser"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        ndk {
            abiFilters += geckoAbi
        }
        applicationId = "com.milagro.browser"
        minSdk = 26
        targetSdk = 37
        versionCode = 46
        versionName = "0.43.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.mozilla.geckoview:$geckoArtifact:$geckoViewVersion")
    implementation("androidx.webkit:webkit:1.18.0") // Removed after the GeckoView migration is complete.
    implementation("androidx.browser:browser:1.10.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
