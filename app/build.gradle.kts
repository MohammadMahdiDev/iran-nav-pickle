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
        versionCode = 30300
        versionName = "3.3.0"
        vectorDrawables { useSupportLibrary = false }
    }

    // Honor X9b (arm64-v8a) و مانیتور خودرو FYT UIS8141E (armeabi-v7a):
    // یک APK جدا برای هر ABI + یک APK جامع (universal) فقط با همین دو ABI.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    // v3: کلید امضای انتشار از Secrets مخزن (RELEASE_KEYSTORE_*) در CI خوانده می‌شود؛
    // keystore و رمزها هرگز در مخزن کامیت نمی‌شوند. بدون آن‌ها به کلید debug برمی‌گردد.
    val releaseKs = System.getenv("RELEASE_KEYSTORE_FILE")?.let { File(it) }?.takeIf { it.isFile }
    signingConfigs {
        getByName("debug") {
            val ks = File(System.getenv("HOME") ?: System.getProperty("user.home") ?: ".", ".android/debug.keystore")
            if (ks.isFile) storeFile = ks
        }
        if (releaseKs != null) {
            create("release") {
                storeFile = releaseKs
                storeType = "pkcs12"
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "irannav"
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (releaseKs != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
        // فقط دو ABI هدف؛ x86/x86_64 کتابخانهٔ MapLibre از APK جامع هم حذف می‌شود.
        jniLibs { excludes += listOf("lib/x86/**", "lib/x86_64/**") }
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
