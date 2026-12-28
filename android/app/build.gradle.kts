plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.krono.browser"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.krono.browser"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.9.0"
    }

    signingConfigs {
        val ksPath = System.getenv("KRONO_KEYSTORE_PATH")
        if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
            create("kronoPersistent") {
                storeFile = file(ksPath)
                storePassword = System.getenv("KRONO_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KRONO_KEY_ALIAS") ?: "krono"
                keyPassword = System.getenv("KRONO_KEY_PASSWORD") ?: ""
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    buildTypes {
        debug {
            val persistent = signingConfigs.findByName("kronoPersistent")
            if (persistent != null) {
                signingConfig = persistent
            }
        }
        release {
            val persistent = signingConfigs.findByName("kronoPersistent")
            if (persistent != null) {
                signingConfig = persistent
            }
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
        jniLibs {
            // Compress libxul.so inside the APK to dramatically reduce download size (~70 MB vs ~187 MB)
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:engine"))
    implementation(project(":core:runtime"))
    implementation(project(":core:extensions"))
    implementation(project(":core:downloader"))
    implementation(project(":core:storage"))
    implementation(project(":feature:tabs"))
    implementation(project(":feature:tasks"))
    implementation(project(":feature:extensions"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:ai"))
    implementation(project(":feature:izydownloader"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons)
    implementation(libs.kotlinx.coroutines.android)
}
