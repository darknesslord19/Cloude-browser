package app.darknes.studio

/** Yeni proje iskeleti. */
object Templates {
    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"")

    fun strings(p: Project) = "<resources>\n    <string name=\"app_name\">${xml(p.name)}</string>\n</resources>\n"

    fun icon(p: Project): String {
        val color = "#%06X".format(p.color and 0xFFFFFF)
        return """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="$color" android:pathData="M0,0h108v108h-108z" />
    <path android:strokeColor="#FFFFFF" android:strokeWidth="8" android:strokeLineCap="round" android:pathData="M38,40L26,54L38,68M70,40L82,54L70,68" />
</vector>
"""
    }

    fun files(p: Project): Map<String, String> = mapOf(
        "settings.gradle.kts" to """pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral(); maven("https://jitpack.io") }
}
rootProject.name = "App${p.tag}"
include(":app")
""",
        "build.gradle.kts" to """plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
""",
        "gradle.properties" to "org.gradle.jvmargs=-Xmx2g\nandroid.useAndroidX=true\n",
        "app/build.gradle.kts" to """plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "${p.pkg}"
    compileSdk = 34
    defaultConfig {
        applicationId = "${p.pkg}"
        minSdk = 24
        targetSdk = 34
        versionCode = (findProperty("buildNumber") as String?)?.toInt() ?: 1
        versionName = "${p.version}"
    }
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore").takeIf { it.exists() } ?: storeFile
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
}
""",
        "app/src/main/AndroidManifest.xml" to """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:icon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""",
        "app/src/main/java/${p.pkg.replace('.', '/')}/MainActivity.kt" to """package ${p.pkg}

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
            gravity = Gravity.CENTER
        })
    }
}
""",
        "app/src/main/res/values/strings.xml" to strings(p),
        "app/src/main/res/drawable/ic_launcher.xml" to icon(p),
    )

    /** GitHub'da projeyi derleyen iş akışı. */
    fun workflow(p: Project) = """name: DarknesStudio ${p.tag}
on:
  push:
    branches: ['proje/${p.tag}']
permissions:
  contents: write
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: gradle/actions/setup-gradle@v4
        with: { gradle-version: '8.9' }
      - uses: actions/cache@v4
        with:
          path: ~/.android/debug.keystore
          key: darknes-keystore-v1
      - run: gradle assembleDebug --no-daemon -PbuildNumber=${'$'}{{ github.run_number }}
      - name: APK yayınla
        env:
          GH_TOKEN: ${'$'}{{ github.token }}
        run: |
          cp app/build/outputs/apk/debug/app-debug.apk app.apk
          gh release delete apk-${p.tag} --yes --cleanup-tag || true
          gh release create apk-${p.tag} app.apk --target "${'$'}GITHUB_SHA" --latest=false --title "Proje ${p.tag}" --notes "DarknesStudio"
"""
}
