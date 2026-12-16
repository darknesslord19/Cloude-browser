package app.darknes.studio

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        LinkService.apply(this)
        setContent {
            StudioTheme {
                val bar = androidx.compose.material3.MaterialTheme.colorScheme.background.toArgb()
                val dark = isDark()
                SideEffect {
                    @Suppress("DEPRECATION")
                    window.apply {
                        statusBarColor = bar
                        navigationBarColor = bar
                        decorView.systemUiVisibility = if (dark) 0 else 0x2000 or 0x10
                    }
                }
                // Basit gezinme: "ana", "ayarlar", "p:<no>", "e:<no>:<yol>"
                var route by rememberSaveable { mutableStateOf("ana") }
                Surface(Modifier.fillMaxSize()) {
                    val parts = route.split(":", limit = 3)
                    when (parts[0]) {
                        "ayarlar" -> { BackHandler { route = "ana" }; SettingsScreen { route = "ana" } }
                        "p" -> {
                            val no = parts[1].toInt()
                            BackHandler { route = "ana" }
                            ProjectScreen(no, onBack = { route = "ana" }, onOpen = { route = "e:$no:$it" })
                        }
                        "e" -> EditorScreen(parts[1].toInt(), parts[2]) { route = "p:${parts[1]}" }
                        else -> HomeScreen(onOpen = { route = "p:$it" }, onSettings = { route = "ayarlar" })
                    }
                }
            }
        }
    }

    fun toast(text: String) = runOnUiThread { Toast.makeText(this, text, Toast.LENGTH_LONG).show() }

    fun attempt(block: () -> Unit) {
        runCatching(block).onFailure { toast(it.message ?: "Hata") }
    }

    fun install(repo: String, tag: String, token: String) {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("Kuruluma izin ver, sonra tekrar dene")
            attempt { startActivity(Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:$packageName"))) }
            return
        }
        toast("İndiriliyor…")
        Thread { attempt { GitHub.install(this, repo, tag, token) } }.start()
    }

    fun askBattery() {
        if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) toast("Pil izni zaten verilmiş")
        else attempt { startActivity(Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", Uri.parse("package:$packageName"))) }
    }
}
