plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ch.uebung.metronom"
    compileSdk = 34

    defaultConfig {
        applicationId = "ch.uebung.metronom"
        minSdk = 26
        targetSdk = 34
        // GitHub builds count up automatically, so each one installs as an update
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(100) ?: 1
        versionName = "1.0"
    }

    // One fixed signing key, used by Android Studio and by GitHub alike,
    // so every new version installs as an update.
    signingConfigs {
        create("metronom") {
            storeFile = file("metronom.keystore")
            storePassword = "metronom-key"
            keyAlias = "metronom"
            keyPassword = "metronom-key"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("metronom")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("metronom")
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
