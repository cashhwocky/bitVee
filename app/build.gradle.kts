plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val ksPath: String? = System.getenv("BITVEE_KEYSTORE_PATH")
val hasKeystore = ksPath != null && file(ksPath).exists()

android {
    namespace = "com.bitdroid.vee"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bitdroid.vee"
        minSdk = 30
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
        // Pixel 10 is arm64 only; skipping the other ABIs keeps the APK much smaller
        ndk { abiFilters += "arm64-v8a" }
    }

    packaging {
        jniLibs {
            // sherpa-onnx and MediaPipe both ship the C++ runtime
            pickFirsts += "**/libc++_shared.so"
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        create("release") {
            if (hasKeystore) {
                storeFile = file(ksPath!!)
                storePassword = System.getenv("BITVEE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BITVEE_KEY_ALIAS")
                keyPassword = System.getenv("BITVEE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasKeystore) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    // sherpa-onnx neural TTS (offline). CI downloads the self-contained AAR to libs/
    // (classes com.k2fsa.sherpa.onnx.* + native .so for all ABIs) before the build.
    implementation(files("libs/sherpa-onnx.aar"))

    // Vee's brain: MediaPipe LLM Inference (runs a downloaded .task model fully on-device)
    implementation("com.google.mediapipe:tasks-genai:0.10.27")

    implementation("androidx.core:core-ktx:1.13.1")
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
