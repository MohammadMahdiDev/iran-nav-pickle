plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ir.mahdi.irannav"
    compileSdk = 35

    defaultConfig {
        applicationId = "ir.mahdi.irannav"
        minSdk = 27
        targetSdk = 34
        versionCode = 20001
        versionName = "2.0.1"
        vectorDrawables { useSupportLibrary = false }
        ndk {
            // Honor X9b (arm64-v8a) و مانیتور خودرو FYT UIS8141E (armeabi-v7a)
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        getByName("debug") {
            val ks = File(System.getenv("HOME") ?: System.getProperty("user.home") ?: ".", ".android/debug.keystore")
            if (ks.isFile) storeFile = ks
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            // R8 خاموش می‌ماند تا کلاس‌های JNI/MapLibre دست‌نخورده بمانند؛ قواعد -keep هم برای
            // بیلدهای آینده با minify فعال در proguard-rules.pro آماده است.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = false }
    lint { checkReleaseBuilds = false; abortOnError = false }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json", "**/*.kotlin_builtins"
            )
        }
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
}

dependencies {
    implementation("org.maplibre.gl:android-sdk:11.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
