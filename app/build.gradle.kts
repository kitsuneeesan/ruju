import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kitsuneeesan.ruju"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kitsuneeesan.ruju"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.10.0"
    }

    signingConfigs {
        create("play") {
            val f = File(System.getProperty("user.home"), ".config/ruju/keystore.properties")
            if (f.exists()) {
                val p = Properties().apply { f.inputStream().use { load(it) } }
                storeFile = file(p.getProperty("storeFile")); storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias"); keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Installs beside the Play build: a debug key can't update an app signed by Play.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Debug-signed by default, like every release so far: sideloaded updates only install over the same key.
            // `-Pplay` signs with the Play upload key kept outside the repo (~/.config/ruju), for the Play Store bundle.
            signingConfig = if (hasProperty("play")) signingConfigs.getByName("play") else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.02.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    // The murottal player: ExoPlayer for gapless verse after verse, MediaSession for the notification, lock screen and headset.
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    // Prayer times outside Indonesia, worked out on the phone. 0.0.6 and later need Java 21 to run the unit tests.
    implementation("com.batoulapps.adhan:adhan2:0.0.5")
    testImplementation("junit:junit:4.13.2")
    // The real org.json, since Android's is only a stub in unit tests (for the fasting record's stored format).
    testImplementation("org.json:json:20250517")
    // On-device Quran recitation tracker (debug test build only, keeping closed-testing releases untouched).
    debugImplementation("dev.tilawa:tilawa-android:2.5.1")
}
