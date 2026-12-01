plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.echoflow"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.echoflow"
        minSdk = 26
        targetSdk = 34
        // GitHub Actions passes -PversionCode=<run number> so every build is newer than the last
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
        versionName = "1.0.$versionCode"
    }

    // Same keystore on every build, so a new APK installs OVER the old one (no uninstall needed)
    signingConfigs {
        create("fixed") {
            storeFile = file("../release.keystore")
            storePassword = "echoflow123"
            keyAlias = "echoflow"
            keyPassword = "echoflow123"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("fixed")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
