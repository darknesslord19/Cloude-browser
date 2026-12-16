plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.darknes.p000"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.darknes.p000"
        minSdk = 24
        targetSdk = 34
        versionCode = (findProperty("buildNumber") as String?)?.toInt() ?: 1
        versionName = "1.0"
    }
    signingConfigs {
        getByName("debug") { storeFile = file("debug.keystore") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
}
