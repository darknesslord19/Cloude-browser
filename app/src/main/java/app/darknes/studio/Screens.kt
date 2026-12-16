@file:OptIn(ExperimentalMaterial3Api::class)

package app.darknes.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
private fun Badge(p: Project, size: Int = 46) {
    val rev = Store.revision.intValue
    val image = remember(rev, p.no) {
        val f = java.io.File(Store.src(p.no), "res/drawable/ic_launcher.png")
        if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
    }
    Box(Modifier.size(size.dp).background(Color(p.color), MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium))
        else Text(p.symbol, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2.4).sp)
    }
}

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
    val rev = Store.revision.intValue
    val projects = remember(rev) { Store.projects() }
    var adding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(20.dp, 18.dp, 20.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("DarknesStudio", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Surface(onSettings, Modifier.size(44.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Settings, "Ayarlar", tint = MaterialTheme.colorScheme.primary) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (projects.isEmpty()) Empty(Icons.Rounded.Folder, "Henüz proje yok")
            else LazyColumn(contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(projects, key = { it.no }) { p ->
                    Surface({ onOpen(p.no) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Badge(p, 48)
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(p.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("#${p.tag} · v${p.version}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Status(p.status)
                            }
                            if (p.status == "Başarılı") Text("Derleme bitti, operasyon başarılı", fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 10.dp))
                            if (p.status == "Başarılı" && Ops.pending.value == p.no) {
                                Text("Kurulum için onay istiyorum", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                                Button({ runCatching { Installer.confirm(p.no) } }, Modifier.fillMaxWidth().padding(top = 8.dp), shape = MaterialTheme.shapes.small) {
                                    Text("Onayla ve kur")
                                }
                            }
                        }
                    }
                }
            }
        }
        Button({ adding = true }, Modifier.fillMaxWidth().padding(20.dp, 6.dp, 20.dp, 14.dp).height(52.dp), shape = MaterialTheme.shapes.medium) {
            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Yeni proje", fontWeight = FontWeight.SemiBold)
        }
    }
    if (adding) NewProject((projects.maxOfOrNull { it.no } ?: 0) + 1, { adding = false }) { onOpen(it) }
}

private val palette = listOf(0xFF6A55E8, 0xFF00796B, 0xFFC2410C, 0xFF1D63C9, 0xFFBE2D6B)

@Composable
private fun NewProject(next: Int, onClose: () -> Unit, onCreated: (Int) -> Unit) {
    val act = activity()
    var name by remember { mutableStateOf("") }
    var pkg by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("1.0") }
    var color by remember { mutableStateOf(palette[0]) }
    var icon by remember { mutableStateOf<ByteArray?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act.attempt { icon = readIcon(act, uri) }
    }
    Sheet("Yeni proje #%03d".format(next), onClose) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Uygulama adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pkg, { pkg = it }, label = { Text("Paket adı (boş = otomatik)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(version, { version = it }, label = { Text("Sürüm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                palette.forEach { c ->
                    Box(Modifier.size(44.dp).background(Color(c), CircleShape)
                        .border(if (color == c) 3.dp else 0.dp, if (color == c) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                        .clickable { color = c })
                }
            }
            Line(Icons.Rounded.Image, if (icon == null) "Galeriden ikon seç" else "İkon seçildi") { pick.launch("image/*") }
            Button({
                act.attempt {
                    val p = Store.create(name, pkg, version, color)
                    icon?.let { Store.setIcon(p.no, it) }
                    onClose()
                    onCreated(p.no)
                }
            }, Modifier.fillMaxWidth().height(48.dp), shape = MaterialTheme.shapes.small) { Text("Oluştur") }
        }
    }
}

@Suppress("DEPRECATION")
private fun readIcon(c: android.content.Context, uri: android.net.Uri): ByteArray {
    val source = c.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
    requireNotNull(source) { "Resim okunamadı" }
    val bitmap = android.graphics.Bitmap.createScaledBitmap(source, 192, 192, true)
    val out = java.io.ByteArrayOutputStream()
    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

private class Tile(val id: String, val title: String, val icon: ImageVector)

private val tiles = listOf(
    Tile("ekran", "Ekranlar", Icons.Rounded.Dashboard), Tile("java", "Java kodu", Icons.Rounded.Code),
    Tile("dosya", "Tüm dosyalar", Icons.Rounded.Folder), Tile("lib", "Kütüphane", Icons.Rounded.Extension), Tile("izin", "İzinler", Icons.Rounded.Security),
    Tile("tasarim", "İkon ve arka plan", Icons.Rounded.Palette),
    Tile("derle", "Derleme", Icons.Rounded.Build), Tile("gecmis", "Geçmiş", Icons.Rounded.History),
)

@Composable
fun ProjectScreen(no: Int, onBack: () -> Unit, onOpen: (String, Int) -> Unit) {
    val act = activity()
    val rev = Store.revision.intValue
    val p = remember(rev) { Store.get(no) }
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    var page by rememberSaveable { mutableStateOf("") }
    var dialog by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    val files = remember(rev) { Store.files(no) }
    val building = Builder.running.value == no
    fun build() { act.attempt { act.toast(Builder.start(no).substringBefore('.')); page = "derle" } }
    fun install() = act.install { Installer.install(act, Store.apk(no)) }
    BackHandler(page.isNotEmpty()) { page = "" }

    Scaffold(
        topBar = {
            Bar("#${p.tag} ${p.name}", "${p.pkg} · v${p.version}", { if (page.isEmpty()) onBack() else page = "" }) {
                IconButton({ dialog = "bilgi" }) { Icon(Icons.Rounded.Edit, "Proje bilgisi") }
                IconButton({ dialog = "projeSil" }) { Icon(Icons.Rounded.Delete, "Projeyi sil") }
            }
        },
        bottomBar = {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ install() }, Modifier.weight(1f).height(50.dp), enabled = !building && Store.apk(no).exists(), shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Rounded.InstallMobile, null); Spacer(Modifier.width(6.dp)); Text("APK kur")
                }
                Button({ build() }, Modifier.weight(1f).height(50.dp), enabled = !building, shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(if (building) "Derleniyor" else "Derle")
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (page) {
                "" -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    Panel {
                        Badge(p, 56)
                        Column(Modifier.padding(start = 14.dp)) {
                            Status(p.status)
                            Text("${files.size} dosya · ${p.libs.size} kütüphane", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    tiles.chunked(2).forEach { row ->
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { t ->
                                Surface({ page = t.id }, Modifier.weight(1f), shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.height(10.dp))
                                        Text(t.title, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
                "ekran", "java", "dosya" -> {
                    val shown = when (page) {
                        "ekran" -> files.filter { it.startsWith("res/layout") }
                        "java" -> files.filter { it.endsWith(".java") }
                        else -> files
                    }
                    LazyColumn {
                        items(shown, key = { it }) { f ->
                            Panel({ if (!f.endsWith(".png")) onOpen(f, 0) }) {
                                Icon(if (f.endsWith(".java")) Icons.Rounded.Code else Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(f.substringAfterLast('/'))
                                    if ('/' in f) Text(f.substringBeforeLast('/'), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton({ target = f; dialog = "dosyaSil" }) { Icon(Icons.Rounded.Close, "Sil") }
                            }
                        }
                        item {
                            OutlinedButton({ dialog = "dosya" }, Modifier.fillMaxWidth().padding(14.dp), shape = MaterialTheme.shapes.medium) {
                                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Yeni dosya")
                            }
                        }
                    }
                }
                "lib" -> Libraries(p)
                "izin" -> ProjectPermissions(p)
                "tasarim" -> DesignPage(p)
                "derle" -> BuildPage(p, onOpen, { install() })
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
        "dosya" -> Form("Yeni dosya", listOf("Yol" to when (page) {
            "ekran" -> "res/layout/"
            "java" -> "java/${p.pkg.replace('.', '/')}/"
            else -> ""
        }), "Oluştur", close) { v -> act.attempt { require(v[0].isNotBlank() && !v[0].endsWith("/")) { "Dosya adı yaz" }; Store.write(no, v[0], "", "Sen"); onOpen(v[0], 0) } }
        "dosyaSil" -> Confirm("Dosya silinsin mi?", target, "Sil", close) { act.attempt { Store.remove(no, target, "Sen") } }
        "projeSil" -> Confirm("Proje silinsin mi?", "#${p.tag} ${p.name} ve geçmişi kalıcı olarak silinir.", "Sil", close) { Store.delete(no) }
    }
}

@Composable
private fun Libraries(p: Project) {
    val act = activity()
    var adding by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val busy = Ops.busy.value
    val ready = remember(tick, busy) { Maven.catalog.filter { Maven.ready(it.coordinate) }.map { it.coordinate }.toSet() }
    val custom = p.libs.filter { c -> Maven.catalog.none { it.coordinate == c } }
    LazyColumn {
        items(Maven.catalog, key = { it.coordinate }) { l ->
            val added = l.coordinate in p.libs
            Panel {
                Column(Modifier.weight(1f)) {
                    Text(l.name, fontWeight = FontWeight.SemiBold)
                    Text(l.about + if (l.small) " · hazır gelir" else "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    added -> TextButton({ Store.removeLibrary(p.no, l.coordinate) }) { Text("Çıkar") }
                    l.coordinate in ready -> Button({ act.attempt { Store.addLibrary(p.no, l.coordinate) } }, shape = MaterialTheme.shapes.small) { Text("Ekle") }
                    else -> OutlinedButton({ act.background { Maven.download(l.coordinate); act.runOnUiThread { tick++ } } }, enabled = !busy, shape = MaterialTheme.shapes.small) { Text("İndir") }
                }
            }
        }
        items(custom) { c ->
            Panel {
                Text(c, Modifier.weight(1f), fontSize = 12.sp)
                TextButton({ Store.removeLibrary(p.no, c) }) { Text("Çıkar") }
            }
        }
        item {
            OutlinedButton({ adding = true }, Modifier.fillMaxWidth().padding(14.dp), shape = MaterialTheme.shapes.medium) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Başka kütüphane (Maven)")
            }
        }
    }
    if (adding) Form("Maven kütüphanesi", listOf("grup:ad:sürüm" to ""), "İndir ve ekle", { adding = false }) { v ->
        act.background { val c = v[0].trim(); Maven.download(c); Store.addLibrary(p.no, c) }
    }
}

@Composable
private fun BuildPage(p: Project, onOpen: (String, Int) -> Unit, onInstall: () -> Unit) {
    val context = LocalContext.current
    val building = Builder.running.value == p.no
    val steps = Builder.steps.value
    val problems = Builder.problems[p.no].orEmpty()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(if (building) "Derleniyor…" else p.status, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = when (p.status) { "Başarılı" -> MaterialTheme.colorScheme.secondary; "Hata" -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.onSurface })
        if (building || steps.any { it.state > 0 }) steps.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                when (s.state) {
                    1 -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    2 -> Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), MaterialTheme.colorScheme.secondary)
                    3 -> Icon(Icons.Rounded.Cancel, null, Modifier.size(20.dp), MaterialTheme.colorScheme.error)
                    else -> Icon(Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(20.dp), MaterialTheme.colorScheme.outline)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.title)
                    Text(s.tool, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (s.state == 2) Text("%.1f sn".format(s.seconds), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        problems.take(30).forEach { x ->
            Panel({ if (Store.files(p.no).contains(x.path)) onOpen(x.path, x.line) }) {
                Column {
                    Text("${x.path.substringAfterLast('/')} : ${x.line}", fontWeight = FontWeight.SemiBold,
                        color = if (x.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text(x.message, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
        if (p.status == "Başarılı") Button(onInstall, Modifier.fillMaxWidth().padding(14.dp).height(50.dp), shape = MaterialTheme.shapes.medium) {
            Icon(Icons.Rounded.InstallMobile, null); Spacer(Modifier.width(8.dp)); Text("APK'yı kur")
        }
        if (p.status == "Başarılı") OutlinedButton({ (context as MainActivity).attempt {
            val dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "DarknesStudio")
            check(dir.isDirectory || dir.mkdirs()) { "Dosya erişimi izni gerekli (Ayarlar → İzinler)" }
            val out = java.io.File(dir, p.name.filter { it.isLetterOrDigit() }.ifEmpty { "app" } + "-v" + p.version.filter { it.isLetterOrDigit() || it == '.' } + ".apk")
            Store.apk(p.no).copyTo(out, overwrite = true)
            context.toast("Kaydedildi: İndirilenler/DarknesStudio/" + out.name)
        } }, Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(50.dp), shape = MaterialTheme.shapes.medium) {
            Text("İndirilenler'e kaydet")
        }
        if (p.log.isNotEmpty()) {
            Panel {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(p.log, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
            TextButton({
                context.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("log", "Proje #${p.tag} derleme çıktısı:\n${p.log}"))
            }, Modifier.padding(horizontal = 14.dp)) { Text("Logu kopyala") }
        }
    }
}

