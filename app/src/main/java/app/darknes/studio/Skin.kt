package app.darknes.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/** Kendi renkleriyle gelen hazır temalar. */
class Skin(
    val bg: Color, val card: Color, val field: Color, val text: Color, val muted: Color, val line: Color,
    val accent: Long, val onAccent: Color, private val gradient: List<Color>,
) {
    val brush: Brush get() = Brush.linearGradient(gradient)
}

val redSkin = Skin(
    Color(0xFF080405), Color(0xFF150B0C), Color(0xFF1D0F11), Color(0xFFF5F0F0), Color(0xFF9C8A8C), Color(0xFF4A1218),
    0xFFF0112B, Color.White, listOf(Color(0xFFF0112B), Color(0xFFA50010)),
)
val goldSkin = Skin(
    Color(0xFF0F0B06), Color(0xFF1D150E), Color(0xFF261C12), Color(0xFFF3E3C6), Color(0xFFA8957A), Color(0xFF4A3A26),
    0xFFF2DCBA, Color(0xFF1A1206), listOf(Color(0xFFF2DCBA), Color(0xFFC8A271)),
)

fun skin(): Skin? = when (Prefs.theme.value) {
    "kızıl" -> redSkin
    "altın" -> goldSkin
    else -> null
}

/** Vurgu rengi: hazır temada temanınki, diğerlerinde seçilen. */
fun accentValue(): Long = skin()?.accent ?: Prefs.accent.value

/** Ana buton: hazır temalarda renk geçişli, diğerlerinde düz. */
@Composable
fun AccentButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.medium, content: @Composable RowScope.() -> Unit,
) {
    val s = skin()
    if (s == null) Button(onClick, modifier, enabled, shape, content = content)
    else Button(
        onClick, modifier.alpha(if (enabled) 1f else 0.45f).background(s.brush, shape), enabled, shape,
        colors = ButtonDefaults.buttonColors(Color.Transparent, s.onAccent, Color.Transparent, s.onAccent),
        content = content,
    )
}
