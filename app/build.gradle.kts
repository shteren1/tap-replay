import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The release key lives outside the project. Without it, the release build is left unsigned.
val signingDir = rootProject.file("../tap-replay-signing")
val signing = Properties().apply {
    signingDir.resolve("signing.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

android {
    namespace = "com.tapreplay"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.tapreplay"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    if (!signing.isEmpty) {
        signingConfigs.create("release") {
            storeFile = signingDir.resolve(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
