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
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var askOverlayNow = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        askOverlayNow.value = savedInstanceState == null && Prefs.robot.value && !Floating.allowed()
        setContent {
            StudioTheme {
                val bar = MaterialTheme.colorScheme.background.toArgb()
                val dark = isDark()
                SideEffect {
                    @Suppress("DEPRECATION")
                    window.apply {
                        statusBarColor = bar
                        navigationBarColor = bar
                        decorView.systemUiVisibility = if (dark) 0 else 0x2000 or 0x10
                    }
                }
                // Gezinme: "ana", "p:<no>", "e:<no>:<satır>:<yol>"
                var route by rememberSaveable { mutableStateOf("ana") }
                Surface(Modifier.fillMaxSize()) {
                    Column {
                        Box(Modifier.weight(1f)) {
                            val parts = route.split(":", limit = 4)
                            when (parts[0]) {
                                "p" -> {
                                    val no = parts[1].toInt()
                                    BackHandler { route = "ana" }
                                    ProjectScreen(no, onBack = { route = "ana" }, onOpen = { path, line -> route = "e:$no:$line:$path" })
                                }
                                "e" -> EditorScreen(parts[1].toInt(), parts[3], parts[2].toInt()) { route = "p:${parts[1]}" }
                                else -> HomeScreen(onOpen = { route = "p:$it" }, onSettings = { Ops.openSettings.value = true })
                            }
                        }
                        OpsStrip()
                    }
                }
                if (Ops.openSettings.value) SettingsDialog(this) { Ops.openSettings.value = false }
                if (askOverlayNow.value) AlertDialog(
                    onDismissRequest = { askOverlayNow.value = false },
                    title = { Text("Robot ekranda yüzsün mü?") },
                    text = { Text("Uygulama dışında da takip edebilmen için \"Diğer uygulamaların üzerinde göster\" iznini aç.") },
                    confirmButton = { Button({ askOverlayNow.value = false; askOverlay() }) { Text("İzin ver") } },
                    dismissButton = { TextButton({ askOverlayNow.value = false }) { Text("Sonra") } },
                )
            }
        }
    }

    /** İzin ekranından dönünce robot hemen görünür. */
    override fun onResume() {
        super.onResume()
        LinkService.apply(this)
    }

    fun askOverlay() = attempt {
        startActivity(Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION", Uri.parse("package:$packageName")))
    }

    fun toast(text: String) = runOnUiThread { Toast.makeText(this, text, Toast.LENGTH_LONG).show() }

    fun attempt(block: () -> Unit) {
        runCatching(block).onFailure { toast(it.message ?: "Hata") }
    }

    /** Uzun işleri arka planda yapar. */
    fun background(block: () -> Unit) {
        Thread {
            runCatching(block).onFailure { Ops.done("Hata: ${it.message}", "sad"); toast(it.message ?: "Hata") }
        }.start()
    }

    fun install(action: () -> Unit) {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("Kuruluma izin ver, sonra tekrar dene")
            attempt { startActivity(Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:$packageName"))) }
            return
        }
        background(action)
    }

    fun askBattery() {
        if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) toast("Pil izni zaten verilmiş")
        else attempt { startActivity(Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", Uri.parse("package:$packageName"))) }
    }
}

@Composable
private fun OpsStrip() {
    Column {
        if (Ops.busy.value) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        else HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Ops.text.value, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Claude: ${Link.status.value}", fontSize = 12.sp, maxLines = 1,
                color = if (Link.status.value == "Bağlı") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
