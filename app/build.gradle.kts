plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
}

android {
    namespace = "com.velowind"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.velowind"
        minSdk = 23
        targetSdk = 34
        versionCode = (System.getenv("BUILD_NUMBER") ?: "1").toInt()
        versionName = "0.1.${System.getenv("BUILD_NUMBER") ?: "0"}"
    }

    signingConfigs {
        // A fixed key kept in the repository, so every new build installs over the previous one
        // on the Karoo. It is not a secret store key: replace it before publishing the app anywhere.
        create("velowind") {
            storeFile = file("velowind-dev.keystore")
            storePassword = "velowind"
            keyAlias = "velowind"
            keyPassword = "velowind"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("velowind")
        }
        debug {
            signingConfig = signingConfigs.getByName("velowind")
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
        buildConfig = true
    }
}

dependencies {
    implementation(libs.hammerhead.karoo.ext)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    // Real org.json for unit tests (the Android one is only a stub off-device).
    testImplementation(libs.org.json)
}
