plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.darknes.studio"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.darknes.studio"
        minSdk = 26
        // İçteki Linux'un indirdiği programları çalıştırabilmesi için (Termux ile aynı)
        targetSdk = 28
        versionCode = (findProperty("buildNumber") as String?)?.toInt() ?: 1
        versionName = "2.0.$versionCode"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        create("shared") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    lint { disable += "ExpiredTargetSdkVersion" }
    buildTypes { debug { signingConfig = signingConfigs.getByName("shared") } }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // aapt2 ayrı bir program olarak çalıştığı için diske açılmalı
    packaging {
        jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libaapt2.so" }
        resources { excludes += listOf("META-INF/*.SF", "META-INF/*.RSA", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "about.html", "plugin.xml", "plugin.properties") }
    }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("studio-assets"))
}

// Küçük kütüphaneler uygulamayla birlikte gelir (assets/libs)
val bundled: Configuration by configurations.creating

val studioAssets = tasks.register<Copy>("studioAssets") {
    from(bundled) { into("libs") }
    val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
    from("$sdk/platforms/android-34/android.jar")
    // Java derleme için yeni API'ler; aapt2 ise okuyabildiği 34'ü kullanmayı sürdürür
    from("$sdk/platforms/android-36/android.jar") { rename { "android-compile.jar" } }
    from("$sdk/build-tools/34.0.0/core-lambda-stubs.jar") { rename { "lambda-stubs.jar" } }
    into(layout.buildDirectory.dir("studio-assets"))
}
tasks.named("preBuild") { dependsOn(studioAssets) }

dependencies {
    bundled("com.google.code.gson:gson:2.11.0")
    bundled("org.jsoup:jsoup:1.18.1")
    bundled("com.squareup.okhttp3:okhttp:4.12.0")
    bundled("com.google.zxing:core:3.5.3")
    bundled("org.nanohttpd:nanohttpd:2.3.1")
    implementation("org.eclipse.jdt.core.compiler:ecj:4.6.1")
    implementation("com.android.tools:r8:8.5.35")
    implementation("com.android.tools.build:apksig:8.5.2")
    androidTestImplementation("androidx.test:runner:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
}
