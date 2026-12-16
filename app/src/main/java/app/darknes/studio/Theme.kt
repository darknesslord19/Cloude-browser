package app.darknes.studio

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Buton ve vurgu renkleri. */
val accents = listOf(0xFF8B7CFF, 0xFFF5B23D, 0xFF4C9BFF, 0xFF2FD39A, 0xFFFF6FA8, 0xFFFF8A4C, 0xFF35C8E0, 0xFFFF5F5F)

@Composable
fun isDark() = when (Prefs.theme.value) {
    "koyu" -> true
    "açık" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun StudioTheme(content: @Composable () -> Unit) {
    val dark = isDark()
    val picked = Color(Prefs.accent.value)
    // Açık temada renk yazı olarak da okunsun diye koyulaştırılır
    val accent = if (dark) picked else lerp(picked, Color.Black, 0.35f)
    val onAccent = if (accent.luminance() > 0.3f) Color(0xFF111114) else Color.White
    val bg = if (dark) Color(0xFF111114) else Color(0xFFFFFFFF)
    val card = if (dark) Color(0xFF1B1B20) else Color(0xFFF4F4F5)
    val field = if (dark) Color(0xFF25252B) else Color(0xFFE9E9EB)
    val text = if (dark) Color(0xFFF2F2F4) else Color(0xFF111114)
    val muted = if (dark) Color(0xFFA0A0AB) else Color(0xFF5E5E66)
    val line = if (dark) Color(0xFF2E2E36) else Color(0xFFD9D9DD)
    val tint = lerp(card, accent, 0.25f)
    MaterialTheme(
        colorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = accent, onPrimary = onAccent, secondary = if (dark) Color(0xFF4ADE9A) else Color(0xFF08754C),
            primaryContainer = tint, onPrimaryContainer = text, secondaryContainer = tint, onSecondaryContainer = text,
            background = bg, onBackground = text, surface = bg, onSurface = text,
            surfaceVariant = card, onSurfaceVariant = muted, outline = line, outlineVariant = line,
            error = if (dark) Color(0xFFFF7369) else Color(0xFFB3261E),
            surfaceContainer = field, surfaceContainerHigh = card, surfaceContainerHighest = field, surfaceContainerLow = card,
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(18.dp),
        ),
        content = content,
    )
}
