package app.darknes.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream

private val colors = listOf(0xFF6A55E8, 0xFF8B7CFF, 0xFF1D63C9, 0xFF35C8E0, 0xFF00796B, 0xFF2FD39A, 0xFFF5B23D, 0xFFC2410C,
    0xFFFF5F5F, 0xFFBE2D6B, 0xFF111114, 0xFF2B2F3A, 0xFFFFFFFF)

private fun drawIcon(text: String, top: Long, bottom: Long, shape: Int, picture: Bitmap?, full: Boolean = false): Bitmap {
    if (picture != null && full) {
        // Resim ikonun tamamı: ortadan kare kesilir, seçilen şekle göre köşeleri yuvarlanır
        val s = 512
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = when (shape) { 0 -> 0f; 1 -> 117f; else -> s / 2f }
        c.drawRoundRect(RectF(0f, 0f, s.toFloat(), s.toFloat()), r, r, p)
        p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        val side = minOf(picture.width, picture.height)
        val from = android.graphics.Rect((picture.width - side) / 2, (picture.height - side) / 2, (picture.width + side) / 2, (picture.height + side) / 2)
        c.drawBitmap(picture, from, RectF(0f, 0f, s.toFloat(), s.toFloat()), p)
        return out
    }
    val size = 192f
    val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.shader = LinearGradient(0f, 0f, size, size, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
    val radius = when (shape) { 0 -> 0f; 1 -> 44f; else -> size / 2 }
    canvas.drawRoundRect(RectF(0f, 0f, size, size), radius, radius, paint)
    paint.shader = null
    if (picture != null) {
        canvas.drawBitmap(picture, null, RectF(32f, 32f, size - 32, size - 32), paint)
    } else {
        paint.color = if (top == 0xFFFFFFFF) 0xFF111114.toInt() else 0xFFFFFFFF.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true
        paint.textSize = if (text.codePointCount(0, text.length) > 2) 68f else 100f
        canvas.drawText(text, size / 2, size / 2 - (paint.ascent() + paint.descent()) / 2, paint)
    }
    return bitmap
}

private fun Bitmap.bytes(format: Bitmap.CompressFormat): ByteArray =
    ByteArrayOutputStream().also { compress(format, 90, it) }.toByteArray()

private fun load(act: MainActivity, uri: Uri, max: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    act.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > max) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return requireNotNull(act.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }) { "Resim okunamadı" }
}

/** Ana ekran düzeninin (res/layout/main.xml) kök öğesine arka plan bağlar ya da kaldırır. */
fun setRootBackground(no: Int, on: Boolean) {
    val path = "res/layout/main.xml"
    val xml = Store.read(no, path)
    val root = Regex("<(?![?!])[A-Za-z][^>]*>").find(xml) ?: error("main.xml okunamadı")
    var tag = root.value.replace(Regex("\\s+android:background=\"[^\"]*\""), "")
    if (on) tag = tag.replaceFirst(Regex("<[\\w.]+"), "$0\n    android:background=\"@drawable/arka_plan\"")
    Store.write(no, path, xml.replaceRange(root.range, tag), "Sen")
}

fun setBackground(no: Int, fileName: String, bytes: ByteArray) {
    listOf("xml", "png", "jpg").forEach { Store.file(no, "res/drawable/arka_plan.$it").delete() }
    Store.file(no, "res/drawable/$fileName").apply { parentFile?.mkdirs() }.writeBytes(bytes)
    setRootBackground(no, true)
}

@Composable
private fun Swatches(selected: Long, onPick: (Long) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    colors.forEach { c ->
        Box(Modifier.size(40.dp).background(Color(c), CircleShape)
            .border(if (selected == c) 3.dp else 1.dp, if (selected == c) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable { onPick(c) })
    }
}

@Composable
private fun Head(t: String) = Text(t, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Caption(t: String) = Text(t, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun DesignPage(p: Project) {
    val act = LocalContext.current as MainActivity
    var text by remember { mutableStateOf(p.symbol) }
    var top by remember { mutableStateOf(p.color) }
    var bottom by remember { mutableStateOf(p.color) }
    var shape by remember { mutableIntStateOf(1) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var full by remember { mutableStateOf(true) }
    var back1 by remember { mutableStateOf(0xFF111114) }
    var back2 by remember { mutableStateOf(0xFF2B2F3A) }
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act.attempt { picture = load(act, uri, 512) }
    }
    val pickBack = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act.attempt {
            setBackground(p.no, "arka_plan.jpg", load(act, uri, 2048).bytes(Bitmap.CompressFormat.JPEG))
            act.toast("Arka plan eklendi, tekrar derle")
        }
    }
    val preview = remember(text, top, bottom, shape, picture, full) { drawIcon(text, top, bottom, shape, picture, full) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Head("Uygulama ikonu")
        Image(preview.asImageBitmap(), "İkon önizlemesi", Modifier.size(120.dp).align(Alignment.CenterHorizontally))
        OutlinedTextField(text, { text = it.take(4) }, label = { Text("Harf ya da emoji") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Caption("Renk")
        Swatches(top) { top = it }
        Caption("İkinci renk (geçiş)")
        Swatches(bottom) { bottom = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Kare", "Yuvarlak köşe", "Daire").forEachIndexed { i, n ->
                FilterChip(shape == i, { shape = i }, { Text(n) })
            }
        }
        OutlinedButton({ if (picture == null) pickIcon.launch("image/*") else picture = null }, Modifier.fillMaxWidth()) {
            Text(if (picture == null) "Galeriden resim koy" else "Resmi kaldır")
        }
        if (picture != null) FilterChip(full, { full = !full }, { Text("Resim ikonun tamamını kaplasın") })
        Button({
            act.attempt {
                Store.setIcon(p.no, preview.bytes(Bitmap.CompressFormat.PNG))
                act.toast("İkon kaydedildi, tekrar derle")
            }
        }, Modifier.fillMaxWidth().height(48.dp)) { Text("İkonu kaydet") }

        HorizontalDivider()
        Head("Ekran arka planı")
        Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color(back1), Color(back2))), MaterialTheme.shapes.medium))
        Caption("Üst renk")
        Swatches(back1) { back1 = it }
        Caption("Alt renk")
        Swatches(back2) { back2 = it }
        Button({
            act.attempt {
                val xml = "<shape xmlns:android=\"http://schemas.android.com/apk/res/android\">\n    <gradient android:angle=\"270\" android:startColor=\"#%08X\" android:endColor=\"#%08X\" />\n</shape>\n"
                    .format(back1.toInt(), back2.toInt())
                setBackground(p.no, "arka_plan.xml", xml.toByteArray())
                act.toast("Arka plan eklendi, tekrar derle")
            }
        }, Modifier.fillMaxWidth().height(48.dp)) { Text("Renkleri uygula") }
        OutlinedButton({ pickBack.launch("image/*") }, Modifier.fillMaxWidth()) { Text("Galeriden arka plan seç") }
        TextButton({ act.attempt { setRootBackground(p.no, false); act.toast("Arka plan kaldırıldı") } }, Modifier.fillMaxWidth()) { Text("Arka planı kaldır") }
        Spacer(Modifier.height(20.dp))
    }
}
