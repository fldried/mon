import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.tofu.pokedex"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tofu.pokedex"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    // Fixed debug signing key (debug.keystore.base64 in project root).
    // Without this, every CI runner generates a fresh debug key, each APK
    // has a different signature, and Android refuses to install updates
    // over the previous build. Debug-only key, standard android/android
    // passwords — not for release/Play Store use.
    signingConfigs {
        getByName("debug") {
            val encoded = rootProject.file("debug.keystore.base64")
            if (encoded.exists()) {
                val decoded = layout.buildDirectory.file("debug.keystore").get().asFile
                decoded.parentFile.mkdirs()
                decoded.writeBytes(
                    Base64.getMimeDecoder()
                        .decode(encoded.readText())
                )
                storeFile = decoded
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    // Star/StarBorder/Groups for favorites + team (not all in icons-core)
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Networking: plain OkHttp (with a big disk cache, per PokéAPI fair use)
    // + kotlinx.serialization. No Retrofit needed for GET-only APIs.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Images (sprites, artwork, TCG cards)
    implementation("io.coil-kt:coil-compose:2.7.0")
}
