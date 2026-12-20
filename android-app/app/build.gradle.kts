import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
}

val signingPropertiesFile = File(
    System.getProperty("user.home"),
    ".jarvis-signing.properties"
)
val signingProperties = Properties()

if (signingPropertiesFile.exists()) {
    signingPropertiesFile.inputStream().use {
        signingProperties.load(it)
    }
}

android {
    namespace = "com.pbai.jarvis"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pbai.jarvis"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

    }

    if (signingPropertiesFile.exists()) {
        signingConfigs {
            create("release") {
                storeFile = File(
                    signingProperties.getProperty("storeFile")
                )
                storePassword =
                    signingProperties.getProperty("storePassword")
                keyAlias =
                    signingProperties.getProperty("keyAlias")
                keyPassword =
                    signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (signingPropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("com.google.android.gms:play-services-ads:24.9.0")
}
