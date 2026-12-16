package app.darknes.studio

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** DarknesStudio'nun telefondan istediği izinler. */
class Access(val name: String, val about: String, val icon: ImageVector, val granted: () -> Boolean, val ask: (MainActivity) -> Unit)

object Accesses {
    /** İzin ekranlarından dönünce listeyi yeniler. */
    val tick = mutableIntStateOf(0)

    private fun MainActivity.settings(action: String) = attempt { startActivity(Intent(action, Uri.parse("package:$packageName"))) }

    val all = listOf(
        Access("Üstte göster", "Robot uygulama dışında da yüzsün", Icons.Rounded.Layers, { Floating.allowed() },
            { it.settings("android.settings.action.MANAGE_OVERLAY_PERMISSION") }),
        Access("Dosya erişimi", "APK'yı İndirilenler'e kaydetmek için", Icons.Rounded.Folder, {
            if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
            else App.context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0
        }, {
            if (Build.VERSION.SDK_INT >= 30) it.settings("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION")
            else it.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 2)
        }),
        Access("Bildirim", "Arka planda çalışırken gösterilir", Icons.Rounded.Notifications, {
            App.context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        }, {
            if (Build.VERSION.SDK_INT >= 33) it.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
            else it.attempt { it.startActivity(Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", it.packageName)) }
        }),
        Access("APK kurma", "Derlediğin uygulamaları kurmak için", Icons.Rounded.InstallMobile, { App.context.packageManager.canRequestPackageInstalls() },
            { it.settings("android.settings.MANAGE_UNKNOWN_APP_SOURCES") }),
        Access("Pil kısıtlaması yok", "Bağlantı arka planda kopmasın", Icons.Rounded.BatteryChargingFull, {
            App.context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(App.context.packageName)
        }, { it.askBattery() }),
    )

    fun missing() = all.any { !it.granted() }
}

@Composable
fun AccessList(act: MainActivity) {
    val tick = Accesses.tick.intValue
    Accesses.all.forEach { a ->
        val ok = remember(tick) { a.granted() }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(a.icon, null, Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(a.name)
                Text(a.about, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (ok) Icon(Icons.Rounded.CheckCircle, "Verildi", tint = MaterialTheme.colorScheme.secondary)
            else Button({ a.ask(act) }, shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Ver") }
        }
    }
    Text("İnternet izni otomatik verilir, ayrıca sorulmaz.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
}

private val projectPermissions = listOf(
    "İnternet" to "INTERNET", "Ağ durumu" to "ACCESS_NETWORK_STATE",
    "Dosya okuma" to "READ_EXTERNAL_STORAGE", "Dosya yazma" to "WRITE_EXTERNAL_STORAGE", "Tüm dosyalara erişim" to "MANAGE_EXTERNAL_STORAGE",
    "Fotoğraflar" to "READ_MEDIA_IMAGES", "Videolar" to "READ_MEDIA_VIDEO", "Müzik ve ses" to "READ_MEDIA_AUDIO",
    "Kamera" to "CAMERA", "Mikrofon" to "RECORD_AUDIO", "Konum" to "ACCESS_FINE_LOCATION", "Kişiler" to "READ_CONTACTS",
    "Bluetooth" to "BLUETOOTH_CONNECT", "Bildirim" to "POST_NOTIFICATIONS", "Titreşim" to "VIBRATE",
    "Uyanık tutma" to "WAKE_LOCK", "Üstte gösterme" to "SYSTEM_ALERT_WINDOW", "APK kurma" to "REQUEST_INSTALL_PACKAGES",
    "Arka plan servisi" to "FOREGROUND_SERVICE",
)

/** Projenin manifestindeki izinler. */
@Composable
fun ProjectPermissions(p: Project) {
    val act = androidx.compose.ui.platform.LocalContext.current as MainActivity
    val rev = Store.revision.intValue
    val manifest = remember(rev) { runCatching { Store.read(p.no, "AndroidManifest.xml") }.getOrDefault("") }
    LazyColumn {
        items(projectPermissions, key = { it.second }) { (label, short) ->
            val full = "android.permission.$short"
            val line = Regex("[ \\t]*<uses-permission[^>]*\"${Regex.escape(full)}\"[^>]*/>[ \\t]*\\r?\\n?")
            val on = line.containsMatchIn(manifest)
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label)
                    Text(short, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(on, { want ->
                    act.attempt {
                        val text = if (!want) manifest.replace(line, "") else {
                            require("<application" in manifest) { "Manifestte <application> yok" }
                            manifest.replaceFirst("<application", "<uses-permission android:name=\"$full\" />\n    <application")
                        }
                        Store.write(p.no, "AndroidManifest.xml", text, "Sen")
                    }
                })
            }
        }
    }
}
