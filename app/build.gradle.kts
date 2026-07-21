plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shahrokh.chessanalyzer"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shahrokh.chessanalyzer"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    // Required so the Stockfish binary (shipped as libstockfish_engine.so)
    // is extracted to disk at install time and can be executed as a process
    // from applicationInfo.nativeLibraryDir.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sign with the debug key so the release APK is installable as-is.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Intentionally empty: the app is a plain WebView shell with no AndroidX deps.
}
