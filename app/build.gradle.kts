plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.quickcall.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.quickcall.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "3.0"
    }

    // GitHub-এ বিল্ডের সময় সবসময় একই কী দিয়ে সই, যাতে নতুন APK পুরোনোটার উপরে ইনস্টল হয়
    signingConfigs {
        getByName("debug") {
            val ks = System.getenv("QC_KEYSTORE")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
