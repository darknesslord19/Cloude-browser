package app.darknes.studio

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import androidx.compose.foundation.clickable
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

private val permissionGroups = listOf(
    "İnternet ve ağ" to listOf("İnternet" to "android.permission.INTERNET", "Ağ durumu" to "android.permission.ACCESS_NETWORK_STATE", "Wi-Fi durumu" to "android.permission.ACCESS_WIFI_STATE", "Wi-Fi değiştirme" to "android.permission.CHANGE_WIFI_STATE", "Ağ değiştirme" to "android.permission.CHANGE_NETWORK_STATE", "Yakındaki Wi-Fi cihazları" to "android.permission.NEARBY_WIFI_DEVICES", "NFC" to "android.permission.NFC"),
    "Dosya ve medya" to listOf("Dosya okuma" to "android.permission.READ_EXTERNAL_STORAGE", "Dosya yazma" to "android.permission.WRITE_EXTERNAL_STORAGE", "Tüm dosyalara erişim" to "android.permission.MANAGE_EXTERNAL_STORAGE", "Fotoğraflar" to "android.permission.READ_MEDIA_IMAGES", "Videolar" to "android.permission.READ_MEDIA_VIDEO", "Müzik ve ses" to "android.permission.READ_MEDIA_AUDIO", "Seçili fotoğraflar" to "android.permission.READ_MEDIA_VISUAL_USER_SELECTED", "Fotoğraf konumu" to "android.permission.ACCESS_MEDIA_LOCATION"),
    "Kamera, ses, konum" to listOf("Kamera" to "android.permission.CAMERA", "Mikrofon" to "android.permission.RECORD_AUDIO", "Ses ayarları" to "android.permission.MODIFY_AUDIO_SETTINGS", "Kesin konum" to "android.permission.ACCESS_FINE_LOCATION", "Yaklaşık konum" to "android.permission.ACCESS_COARSE_LOCATION", "Arka planda konum" to "android.permission.ACCESS_BACKGROUND_LOCATION", "Vücut sensörleri" to "android.permission.BODY_SENSORS", "Hareket algılama" to "android.permission.ACTIVITY_RECOGNITION"),
    "Bluetooth" to listOf("Bluetooth (eski)" to "android.permission.BLUETOOTH", "Bluetooth yönetimi (eski)" to "android.permission.BLUETOOTH_ADMIN", "Bluetooth bağlanma" to "android.permission.BLUETOOTH_CONNECT", "Bluetooth tarama" to "android.permission.BLUETOOTH_SCAN", "Bluetooth yayın" to "android.permission.BLUETOOTH_ADVERTISE"),
    "Telefon, SMS, kişiler" to listOf("Kişileri okuma" to "android.permission.READ_CONTACTS", "Kişileri yazma" to "android.permission.WRITE_CONTACTS", "Hesaplar" to "android.permission.GET_ACCOUNTS", "Telefon durumu" to "android.permission.READ_PHONE_STATE", "Telefon numarası" to "android.permission.READ_PHONE_NUMBERS", "Arama yapma" to "android.permission.CALL_PHONE", "Aramayı yanıtlama" to "android.permission.ANSWER_PHONE_CALLS", "Arama kaydı okuma" to "android.permission.READ_CALL_LOG", "Arama kaydı yazma" to "android.permission.WRITE_CALL_LOG", "SMS gönderme" to "android.permission.SEND_SMS", "SMS alma" to "android.permission.RECEIVE_SMS", "SMS okuma" to "android.permission.READ_SMS", "Takvim okuma" to "android.permission.READ_CALENDAR", "Takvim yazma" to "android.permission.WRITE_CALENDAR"),
    "Arka plan ve sistem" to listOf("Bildirim" to "android.permission.POST_NOTIFICATIONS", "Tam ekran bildirim" to "android.permission.USE_FULL_SCREEN_INTENT", "Titreşim" to "android.permission.VIBRATE", "Uyanık tutma" to "android.permission.WAKE_LOCK", "Açılışta başlama" to "android.permission.RECEIVE_BOOT_COMPLETED", "Arka plan servisi" to "android.permission.FOREGROUND_SERVICE", "Servis: veri" to "android.permission.FOREGROUND_SERVICE_DATA_SYNC", "Servis: medya" to "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK", "Servis: konum" to "android.permission.FOREGROUND_SERVICE_LOCATION", "Servis: özel" to "android.permission.FOREGROUND_SERVICE_SPECIAL_USE", "Tam zamanlı alarm" to "android.permission.SCHEDULE_EXACT_ALARM", "Alarm kurma" to "com.android.alarm.permission.SET_ALARM", "Pil kısıtlamasını kaldırma" to "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"),
    "Özel erişimler" to listOf("Üstte gösterme" to "android.permission.SYSTEM_ALERT_WINDOW", "Sistem ayarlarını değiştirme" to "android.permission.WRITE_SETTINGS", "APK kurma" to "android.permission.REQUEST_INSTALL_PACKAGES", "APK silme isteği" to "android.permission.REQUEST_DELETE_PACKAGES", "Tüm uygulamaları görme" to "android.permission.QUERY_ALL_PACKAGES", "Kullanım istatistiği" to "android.permission.PACKAGE_USAGE_STATS", "Arka planı kapatma" to "android.permission.KILL_BACKGROUND_PROCESSES", "Duvar kağıdı" to "android.permission.SET_WALLPAPER", "Kısayol ekleme" to "com.android.launcher.permission.INSTALL_SHORTCUT", "Parmak izi" to "android.permission.USE_BIOMETRIC", "Kızılötesi" to "android.permission.TRANSMIT_IR", "Rahatsız etme modu" to "android.permission.ACCESS_NOTIFICATION_POLICY"),
)

/** Projenin manifestindeki izinler: kutucukla seçilir ya da elle yazılır. */
@Composable
fun ProjectPermissions(p: Project) {
    val act = androidx.compose.ui.platform.LocalContext.current as MainActivity
    val rev = Store.revision.intValue
    val manifest = remember(rev) { runCatching { Store.read(p.no, "AndroidManifest.xml") }.getOrDefault("") }
    var search by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    val present = remember(manifest) { Regex("<uses-permission[^>]*android:name=\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toSet() }
    val known = remember { permissionGroups.flatMap { g -> g.second.map { it.second } }.toSet() }

    fun set(name: String, want: Boolean) = act.attempt {
        val line = Regex("[ \\t]*<uses-permission[^>]*\"${Regex.escape(name)}\"[^>]*/>[ \\t]*\\r?\\n?")
        val text = if (!want) manifest.replace(line, "") else if (name in present) manifest else {
            require("<application" in manifest) { "Manifestte <application> yok" }
            manifest.replaceFirst("<application", "<uses-permission android:name=\"$name\" />\n    <application")
        }
        Store.write(p.no, "AndroidManifest.xml", text, "Sen")
    }

    @Composable
    fun Box(label: String, name: String) = Row(
        Modifier.fillMaxWidth().clickable { set(name, name !in present) }.padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(name in present, { set(name, it) })
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Text(label)
            Text(name.removePrefix("android.permission."), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Seçili: ${present.size}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(manual, { manual = it }, label = { Text("Elle izin yaz") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { TextButton({
                        val typed = manual.trim()
                        if (!Regex("[A-Za-z0-9_.]+").matches(typed)) act.toast("Örnek: CAMERA ya da com.ornek.IZIN")
                        else { set(if ('.' in typed) typed else "android.permission." + typed.uppercase(java.util.Locale.ROOT), true); manual = "" }
                    }) { Text("Ekle") } })
                OutlinedTextField(search, { search = it }, label = { Text("İzin ara") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        val others = (present - known).toList()
        if (others.isNotEmpty()) {
            item { Group("Elle eklenenler") }
            items(others) { Box("Özel izin", it) }
        }
        permissionGroups.forEach { (group, list) ->
            val shown = list.filter { search.isBlank() || it.first.contains(search, true) || it.second.contains(search, true) }
            if (shown.isNotEmpty()) {
                item { Group(group) }
                items(shown) { Box(it.first, it.second) }
            }
        }
    }
}

@Composable
private fun Group(name: String) = Text(name, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp,
    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
