@file:OptIn(ExperimentalMaterial3Api::class)

package app.darknes.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.TextFieldValue

private val code = Regex(
    "(//[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->)|" +
    "(\"(?:[^\"\\\\\\n]++|\\\\.)*+\"|'(?:[^'\\\\\\n]++|\\\\.)*+')|" +
    "\\b(package|import|class|object|interface|fun|val|var|if|else|when|for|while|return|override|private|public|data|null|true|false|this|super|new|void|static|final|plugins|dependencies|android)\\b|" +
    "(</?[\\w.:-]+|/?>)|\\b([0-9]+(?:\\.[0-9]+)?)\\b"
)

private class Highlight(private val dark: Boolean) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val colors = if (dark) listOf(0xFF6B7289, 0xFF9BE28A, 0xFFC792EA, 0xFF6EC6FF, 0xFFF7B267)
        else listOf(0xFF7A8093, 0xFF2E7D32, 0xFF7B1FA2, 0xFF1565C0, 0xFFB35C00)
        val out = AnnotatedString.Builder(text)
        if (text.length < 60_000) code.findAll(text.text).forEach { m ->
            val g = (1..5).firstOrNull { m.groups[it] != null } ?: return@forEach
            out.addStyle(SpanStyle(color = Color(colors[g - 1])), m.range.first, m.range.last + 1)
        }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
fun EditorScreen(no: Int, path: String, line: Int, onBack: () -> Unit) {
    val act = LocalContext.current as MainActivity
    val rev = Store.revision.intValue
    val disk = remember(rev) { runCatching { Store.read(no, path) }.getOrNull() }
    var field by rememberSaveable(path, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(disk.orEmpty())) }
    val text = field.text
    var loaded by rememberSaveable(path) { mutableStateOf(disk.orEmpty()) }
    var leaving by remember { mutableStateOf(false) }
    val changed = text != loaded
    // Claude dosyayı değiştirirse, kaydedilmemiş düzenlemen yoksa ekran yenilenir
    LaunchedEffect(disk) { if (disk != null && !changed && disk != loaded) { field = TextFieldValue(disk); loaded = disk } }
    fun save() = act.attempt { Store.write(no, path, text, "Sen"); loaded = text; act.toast("Kaydedildi") }
    val back = { if (changed) leaving = true else onBack() }
    BackHandler { back() }
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface)
    val highlight = remember { mutableMapOf<Boolean, Highlight>() }.getOrPut(isDark()) { Highlight(isDark()) }
    fun insert(s: String, inside: Int = s.length) {
        val from = field.selection.min
        field = TextFieldValue(field.text.replaceRange(from, field.selection.max, s), TextRange(from + inside))
    }
    val problems = Builder.problems[no].orEmpty().filter { it.path == path }
    val scroll = rememberScrollState()
    val rowHeight = with(LocalDensity.current) { 19.sp.toPx() }
    LaunchedEffect(line) { if (line > 6) { kotlinx.coroutines.delay(150); scroll.scrollTo(((line - 6) * rowHeight).toInt()) } }
    Scaffold(bottomBar = {
        Column(Modifier.imePadding()) {
            problems.firstOrNull()?.let { x ->
                Text("${problems.size} sorun · satır ${x.line}: ${x.message}", fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("⇥", "{}", "()", ";", "\"\"", "=", ".", "<", ">", "/", "[]", ",", "+", "-", "!").forEach { k ->
                    OutlinedButton({
                        when (k) {
                            "⇥" -> insert("    ")
                            "{}", "()", "\"\"", "[]" -> insert(k, 1)
                            else -> insert(k)
                        }
                    }, shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(46.dp)) { Text(k, fontFamily = FontFamily.Monospace) }
                }
            }
        }
    }, topBar = {
        Bar(path.substringAfterLast('/') + if (changed) " •" else "",
            if (disk != null && disk != loaded) "Dosya dışarıdan değişti; kaydedersen üzerine yazılır" else path, back) {
            IconButton({ save() }) { Icon(Icons.Rounded.Save, "Kaydet") }
        }
    }) { pad ->
        Row(Modifier.padding(pad).fillMaxSize().verticalScroll(scroll)) {
            val lines = text.count { it == '\n' } + 1
            val bad = problems.filter { it.error }.map { it.line }.toSet()
            val error = MaterialTheme.colorScheme.error
            val numbers = buildAnnotatedString {
                (1..lines).forEach { n ->
                    if (n in bad) withStyle(SpanStyle(color = Color.White, background = error)) { append("$n") } else append("$n")
                    if (n < lines) append("\n")
                }
            }
            Text(numbers, style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End),
                modifier = Modifier.padding(start = 8.dp, end = 10.dp))
            Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                BasicTextField(field, { field = it }, textStyle = style, visualTransformation = highlight,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(autoCorrect = false, capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.widthIn(min = 320.dp).heightIn(min = 500.dp).padding(end = 24.dp))
            }
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Kaydedilsin mi?") },
        confirmButton = { Button({ save(); onBack() }, shape = MaterialTheme.shapes.small) { Text("Kaydet") } },
        dismissButton = { TextButton(onBack) { Text("Kaydetme") } },
    )
}
