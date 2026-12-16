@file:OptIn(ExperimentalMaterial3Api::class)

package app.darknes.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun activity() = LocalContext.current as MainActivity

@Composable
fun Bar(title: String, sub: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) = TopAppBar(
    title = {
        Column {
            Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    },
    navigationIcon = { if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") } },
    actions = actions,
)

@Composable
private fun Panel(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) = Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
) {
    Row(
        (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
private fun Badge(p: Project, size: Int = 46) = Box(
    Modifier.size(size.dp).background(Color(p.color), MaterialTheme.shapes.medium), contentAlignment = Alignment.Center,
) { Text(p.symbol, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2.4).sp) }

@Composable
private fun Status(s: String) {
    val color = when (s) {
        "Başarılı" -> MaterialTheme.colorScheme.secondary
        "Hata" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(s, color = color, fontSize = 12.sp, modifier = Modifier.border(1.dp, color, MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 2.dp))
}

@Composable
private fun Empty(icon: ImageVector, text: String) = Column(
    Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Icon(icon, null, Modifier.size(56.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Tek ya da birkaç alanlı giriş penceresi. */
@Composable
fun Form(title: String, fields: List<Pair<String, String>>, ok: String = "Tamam", onClose: () -> Unit, onOk: (List<String>) -> Unit) {
    val values = remember { mutableStateListOf(*fields.map { it.second }.toTypedArray()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                fields.forEachIndexed { i, f ->
                    OutlinedTextField(values[i], { values[i] = it }, label = { Text(f.first) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { Button({ onClose(); onOk(values.toList()) }, shape = MaterialTheme.shapes.small) { Text(ok) } },
        dismissButton = { TextButton(onClose) { Text("İptal") } },
    )
}

@Composable
private fun Confirm(title: String, text: String, ok: String, onClose: () -> Unit, onOk: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { Button({ onClose(); onOk() }, shape = MaterialTheme.shapes.small) { Text(ok) } },
    dismissButton = { TextButton(onClose) { Text("İptal") } },
)

@Composable
fun HomeScreen(onOpen: (Int) -> Unit, onSettings: () -> Unit) {
    val act = activity()
    val rev = Store.revision.intValue
    val projects = remember(rev) { Store.projects() }
    var adding by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            Bar("DarknesStudio", "Claude: ${Link.status.value}") { IconButton(onSettings) { Icon(Icons.Rounded.Settings, "Ayarlar") } }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton({ adding = true }, shape = MaterialTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Yeni proje")
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (projects.isEmpty()) item { Empty(Icons.Rounded.RocketLaunch, "İlk projeni oluştur") }
            items(projects, key = { it.no }) { p ->
                Panel({ onOpen(p.no) }) {
                    Badge(p)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text("#${p.tag}  ${p.name}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("v${p.version} · ${p.pkg}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Status(p.status)
                }
            }
            item { Spacer(Modifier.height(90.dp)) }
        }
    }
    if (adding) Form("Yeni proje", listOf("Uygulama adı" to ""), "Oluştur", { adding = false }) { v ->
        act.attempt { onOpen(Store.create(v[0]).no) }
    }
}

private val tabs = listOf("Dosyalar" to Icons.Rounded.Folder, "Kütüphane" to Icons.Rounded.Extension,
    "Derleme" to Icons.Rounded.Build, "Geçmiş" to Icons.Rounded.History)

@Composable
fun ProjectScreen(no: Int, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val act = activity()
    val rev = Store.revision.intValue
    val p = remember(rev) { Store.get(no) }
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    Scaffold(
        topBar = {
            Bar("#${p.tag} ${p.name}", "v${p.version} · ${p.status}", onBack) {
                IconButton({ dialog = "bilgi" }) { Icon(Icons.Rounded.Edit, "Proje bilgisi") }
                IconButton({ dialog = "projeSil" }) { Icon(Icons.Rounded.Delete, "Projeyi sil") }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                tabs.forEachIndexed { i, t -> NavigationBarItem(tab == i, { tab = i }, { Icon(t.second, null) }, label = { Text(t.first) }) }
            }
        },
        floatingActionButton = {
            if (tab < 2) FloatingActionButton({ dialog = if (tab == 0) "dosya" else "kutuphane" }, shape = MaterialTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { Icon(Icons.Rounded.Add, "Ekle") }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> {
                    val files = remember(rev) { Store.files(no) }
                    LazyColumn {
                        items(files, key = { it }) { f ->
                            Panel({ onOpen(f) }) {
                                Icon(if (f.endsWith(".kt") || f.endsWith(".java")) Icons.Rounded.Code else Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(f.substringAfterLast('/'))
                                    if ('/' in f) Text(f.substringBeforeLast('/'), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton({ target = f; dialog = "dosyaSil" }) { Icon(Icons.Rounded.Close, "Sil") }
                            }
                        }
                        item { Spacer(Modifier.height(90.dp)) }
                    }
                }
                1 -> {
                    val libs = remember(rev) { Store.libraries(no) }
                    LazyColumn {
                        if (libs.isEmpty()) item { Empty(Icons.Rounded.Extension, "Kütüphane yok. Derlemede otomatik indirilir.") }
                        items(libs) { Panel { Icon(Icons.Rounded.Extension, null, tint = MaterialTheme.colorScheme.secondary); Spacer(Modifier.width(12.dp)); Text(it) } }
                    }
                }
                2 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button({ act.attempt { act.toast(GitHub.build(no)) } }, shape = MaterialTheme.shapes.small,
                            enabled = p.status != "Derleniyor" && p.status != "Gönderiliyor") {
                            Icon(Icons.Rounded.PlayArrow, null); Text("Derle")
                        }
                        OutlinedButton({ act.install(Prefs.repo, "apk-${p.tag}", Prefs.token) }, shape = MaterialTheme.shapes.small,
                            enabled = p.status == "Başarılı") {
                            Icon(Icons.Rounded.InstallMobile, null); Text("APK kur")
                        }
                    }
                    if (p.status == "Derleniyor" || p.status == "Gönderiliyor") LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 14.dp))
                    if (p.log.isNotEmpty()) Panel {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(p.log, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
                else -> {
                    val changes = remember(rev) { Store.history(no) }
                    val format = remember { SimpleDateFormat("d MMM HH:mm", Locale("tr")) }
                    LazyColumn {
                        if (changes.isEmpty()) item { Empty(Icons.Rounded.History, "Henüz değişiklik yok") }
                        items(changes, key = { it.id }) { c ->
                            Panel {
                                Column(Modifier.weight(1f)) {
                                    Text("#${c.id}  ${c.path.substringAfterLast('/')}", fontWeight = FontWeight.SemiBold)
                                    Text("${c.who} · ${format.format(Date(c.time))}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton({ act.attempt { Store.revert(no, c) } }) { Icon(Icons.Rounded.Undo, "Geri al") }
                            }
                        }
                    }
                }
            }
        }
    }
    val close = { dialog = "" }
    when (dialog) {
        "bilgi" -> Form("Proje bilgisi", listOf("Ad" to p.name, "Sürüm" to p.version, "Simge (1-2 karakter)" to p.symbol, "Renk (#RRGGBB)" to "#%06X".format(p.color and 0xFFFFFF)), "Kaydet", close) { v ->
            act.attempt {
                val color = v[3].removePrefix("#")
                Store.update(p.copy(name = v[0].ifBlank { p.name }, version = v[1].ifBlank { p.version }, symbol = v[2].ifBlank { p.symbol }.take(2),
                    color = if (color.length == 6) 0xFF000000 or color.toLong(16) else p.color), "Sen")
            }
        }
        "dosya" -> Form("Yeni dosya", listOf("Yol" to "app/src/main/java/${p.pkg.replace('.', '/')}/"), "Oluştur", close) { v ->
            act.attempt { Store.write(no, v[0], "", "Sen"); onOpen(v[0]) }
        }
        "kutuphane" -> Form("Kütüphane ekle", listOf("grup:ad:sürüm" to ""), "Ekle", close) { v -> act.attempt { Store.addLibrary(no, v[0], "Sen") } }
        "dosyaSil" -> Confirm("Dosya silinsin mi?", target, "Sil", close) { act.attempt { Store.remove(no, target, "Sen") } }
        "projeSil" -> Confirm("Proje silinsin mi?", "#${p.tag} ${p.name} ve geçmişi kalıcı olarak silinir.", "Sil", close) { Store.delete(no) }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val act = activity()
    var repo by remember { mutableStateOf(Prefs.repo) }
    var token by remember { mutableStateOf(Prefs.token) }
    var link by remember { mutableStateOf(Prefs.link) }
    var show by remember { mutableStateOf(false) }

    @Composable
    fun Title(t: String) = Text(t, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))

    Scaffold(topBar = { Bar("Ayarlar", "Sürüm ${BuildConfig.VERSION_NAME}", onBack) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Title("Tema")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("sistem", "koyu", "açık").forEach { t ->
                    FilterChip(Prefs.theme.value == t, { Prefs.setTheme(t) }, { Text(t.replaceFirstChar { it.titlecase(Locale("tr")) }) }, shape = MaterialTheme.shapes.small)
                }
            }
            Title("Claude bağlantısı · ${Link.status.value}")
            OutlinedTextField(link, { link = it }, label = { Text("Bağlayıcı adresi (boş = kapalı)") }, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { IconButton({ show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Göster") } })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ Prefs.link = link; LinkService.apply(act) }, shape = MaterialTheme.shapes.small) { Text("Bağlan") }
                TextButton({ act.askBattery() }) { Text("Pil izni") }
            }
            Title("GitHub (derleme)")
            OutlinedTextField(repo, { repo = it }, label = { Text("Depo: kullanıcı/depo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(token, { token = it }, label = { Text("Erişim anahtarı (token)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation())
            Button({ Prefs.repo = repo; Prefs.token = token; act.toast("Kaydedildi") }, shape = MaterialTheme.shapes.small) { Text("Kaydet") }
            Title("DarknesStudio")
            OutlinedButton({ act.install("darknesslord19/Cloude-browser", "darknesstudio", "") }, shape = MaterialTheme.shapes.small) {
                Icon(Icons.Rounded.SystemUpdate, null); Spacer(Modifier.width(8.dp)); Text("Son sürümü indir ve kur")
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
