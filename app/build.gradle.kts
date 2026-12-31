plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val verName = "1.0.0"

android {
    namespace = "ir.mahdi.irannav"
    compileSdk = 35

    defaultConfig {
        applicationId = "ir.mahdi.irannav"
        minSdk = 27
        targetSdk = 34
        versionCode = 10000
        versionName = verName
        vectorDrawables { useSupportLibrary = false }
    }

    signingConfigs {
        getByName("debug") {
            // مسیر صریح کلید debug (در این محیط user.home گِرِدل به‌درستی ست نمی‌شود)
            val ks = File(System.getenv("HOME") ?: System.getProperty("user.home") ?: ".", ".android/debug.keystore")
            if (ks.isFile) storeFile = ks
        }
    }

    buildTypes {
        release {
            // امضای debug برای نصب مستقیم روی گوشی و مانیتور خودرو (بدون keystore انتشار)
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            isShrinkResources = false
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
    testImplementation("junit:junit:4.13.2")
}
