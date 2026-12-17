package app.darknes.studio

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** Geri düğmeli, ortada başlıklı pencere. */
@Composable
fun Sheet(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onDismissRequest = onBack) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(onBack, Modifier.size(44.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Geri") }
                }
                when (skin()) {
                    redSkin -> Text(title.uppercase(java.util.Locale("tr")), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    goldSkin -> Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 21.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    else -> Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.width(44.dp))
            }
            HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 8.dp))
            Column(Modifier.verticalScroll(rememberScrollState()), content = content)
        }
    }
}

@Composable
fun Line(icon: ImageVector, label: String, value: String = "", end: @Composable (() -> Unit)? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp).heightIn(min = 56.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(22.dp))
    Text(label, Modifier.weight(1f).padding(horizontal = 16.dp))
    if (end != null) end() else {
        Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Caption(t: String) = Text(t, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp, 10.dp, 4.dp, 8.dp))

/** Ayarların açılacağı sayfa; normalde ana liste. */
var settingsStart = ""

@Composable
fun SettingsDialog(act: MainActivity, onClose: () -> Unit) {
    var page by remember { mutableStateOf(settingsStart) }
    var update by remember { mutableStateOf("") }
    var newer by remember { mutableIntStateOf(0) }
    var link by remember { mutableStateOf(Prefs.link) }
    var hue by remember { mutableFloatStateOf(Prefs.hue.toFloat()) }
    val titles = mapOf("" to "Ayarlar", "gorunum" to "Görünüm", "robot" to "Robot", "claude" to "Claude bağlantısı", "hakkinda" to "Hakkında", "izin" to "İzinler")
    if (page == "hakkinda") {
        About { page = "" }
        return
    }
    if (newer > 0) AlertDialog(
        onDismissRequest = { newer = 0 },
        title = { Text("Yeni sürüm var") },
        text = { Text("Yüklü: ${BuildConfig.VERSION_NAME}\nYeni: 2.0.$newer\n\nİndirilsin mi?") },
        confirmButton = { Button({ newer = 0; act.install { Installer.update(act) } }, shape = MaterialTheme.shapes.small) { Text("İndir ve kur") } },
        dismissButton = { TextButton({ newer = 0 }) { Text("Sonra") } },
    )
    Sheet(titles.getValue(page), { if (page.isEmpty()) onClose() else page = "" }) {
        when (page) {
            "" -> {
                Line(Icons.Rounded.Palette, "Görünüm") { page = "gorunum" }
                Line(Icons.Rounded.SmartToy, "Robot") { page = "robot" }
                Line(Icons.Rounded.Security, "İzinler", if (Accesses.missing()) "Eksik var" else "Tamam") { page = "izin" }
                Line(Icons.Rounded.Link, "Claude bağlantısı", Link.status.value.substringBefore(':')) { page = "claude" }
                Line(Icons.Rounded.SystemUpdate, "Güncelleme", update.ifEmpty { BuildConfig.VERSION_NAME }) {
                    update = "Kontrol ediliyor…"
                    act.background {
                        val latest = runCatching { Installer.latest() }.getOrNull()
                        when {
                            latest == null -> { update = BuildConfig.VERSION_NAME; act.toast("Sürüm kontrol edilemedi, internete bak") }
                            latest > BuildConfig.VERSION_CODE -> { update = "Yeni: 2.0.$latest"; newer = latest }
                            else -> { update = "Güncel · ${BuildConfig.VERSION_NAME}"; act.toast("Uygulama güncel (${BuildConfig.VERSION_NAME})") }
                        }
                    }
                }
                Line(Icons.Rounded.Info, "Hakkında") { page = "hakkinda" }
            }
            "izin" -> AccessList(act)
            "gorunum" -> {
                Caption("Tema")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("koyu" to "Koyu", "açık" to "Açık", "sistem" to "Sistem").forEach { (id, name) ->
                        val on = Prefs.theme.value == id
                        Button({ Prefs.setTheme(id); Floating.refresh() }, Modifier.weight(1f), shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(0.dp),
                            colors = if (on) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface)) { Text(name) }
                    }
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("kızıl", "Kızıl", redSkin), Triple("altın", "Altın", goldSkin)).forEach { (id, name, s) ->
                        val on = Prefs.theme.value == id
                        Button({ Prefs.setTheme(id); Floating.refresh() },
                            Modifier.weight(1f).alpha(if (on) 1f else 0.4f).background(s.brush, MaterialTheme.shapes.small),
                            shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(Color.Transparent, s.onAccent)) { Text(name, fontWeight = FontWeight.Bold) }
                    }
                }
                val ready = skin() != null
                Caption(if (ready) "Buton rengi · bu temada renk hazır gelir" else "Buton rengi")
                accents.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).alpha(if (ready) 0.35f else 1f), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { c ->
                            val on = !ready && Prefs.accent.value == c
                            Box(Modifier.size(48.dp).background(Color(c), CircleShape)
                                .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                                .clickable(enabled = !ready) { Prefs.setAccent(c); Floating.refresh() })
                        }
                    }
                }
            }
            "robot" -> {
                Line(Icons.Rounded.SmartToy, "Yüzen robot", end = {
                    Switch(Prefs.robot.value, { Prefs.setRobot(it); LinkService.apply(act) })
                }) { Prefs.setRobot(!Prefs.robot.value); LinkService.apply(act) }
                if (!Floating.allowed()) Line(Icons.Rounded.Layers, "Uygulama dışında yüzme", "İzin ver") { act.askOverlay() }
                Caption("Robot rengi")
                Slider(hue, { hue = it; Floating.robot?.setHue(it.toInt()) }, valueRange = 0f..359f, onValueChangeFinished = { Prefs.hue = hue.toInt() })
                Line(Icons.Rounded.Visibility, "Göz şekli ve yazılar") {
                    if (Floating.robot == null) act.toast("Önce robotu aç ve izni ver") else { onClose(); Floating.settings() }
                }
            }
            "claude" -> {
                Caption("Durum: " + Link.status.value)
                OutlinedTextField(link, { link = it }, label = { Text("Bağlayıcı adresi") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                Spacer(Modifier.height(10.dp))
                var on by remember { mutableStateOf(Prefs.linkOn && Prefs.link.isNotEmpty()) }
                if (on) {
                    Button({ Prefs.linkOn = false; on = false; LinkService.apply(act); Floating.refresh() }, Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, Color(0xFF1A0605))) { Text("Bağlantıyı kes", fontWeight = FontWeight.Bold) }
                } else {
                    Button({ Prefs.link = link; Prefs.linkOn = true; on = true; LinkService.apply(act); Floating.refresh() },
                        Modifier.fillMaxWidth().height(48.dp), shape = MaterialTheme.shapes.small) { Text("Bağlan") }
                }
                Caption("Bağlantı açıkken pil harcar. Kestiğinde sen bağlanana kadar kapalı kalır.")
                Line(Icons.Rounded.Edit, "Claude dosyalara yazabilsin", end = {
                    var write by remember { mutableStateOf(Prefs.write) }
                    Switch(write, { write = it; Prefs.write = it })
                }) {}
                Line(Icons.Rounded.BatteryChargingFull, "Arka planda çalışsın", "Pil izni") { act.askBattery() }
            }
        }
    }
}
