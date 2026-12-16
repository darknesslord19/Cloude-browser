package app.darknes.studio

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun scheme(dark: Boolean, primary: Long, onPrimary: Long, ok: Long, tint: Long, onTint: Long, bg: Long, card: Long, text: Long, muted: Long, line: Long, error: Long) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Color(primary), onPrimary = Color(onPrimary), secondary = Color(ok),
        primaryContainer = Color(tint), onPrimaryContainer = Color(onTint),
        secondaryContainer = Color(tint), onSecondaryContainer = Color(onTint),
        background = Color(bg), onBackground = Color(text), surface = Color(bg), onSurface = Color(text),
        surfaceVariant = Color(card), onSurfaceVariant = Color(muted), outline = Color(line), outlineVariant = Color(line), error = Color(error),
        surfaceContainer = Color(card), surfaceContainerHigh = Color(card), surfaceContainerHighest = Color(card), surfaceContainerLow = Color(card),
    )

/** A: ilk tasarım (mor). B: Pro IDE (grafit + kehribar). */
private val aDark = scheme(true, 0xFF8B7CFF, 0xFFFFFFFF, 0xFF2FE0B5, 0xFF2A2552, 0xFFE5E1FF, 0xFF0D0F15, 0xFF171A23, 0xFFE7E9F0, 0xFF9AA0B4, 0xFF2C3040, 0xFFFF6B7A)
private val aLight = scheme(false, 0xFF5B48E0, 0xFFFFFFFF, 0xFF00745B, 0xFFE7E3FF, 0xFF1C1460, 0xFFF4F5F9, 0xFFFFFFFF, 0xFF161822, 0xFF545A6E, 0xFFDADDE7, 0xFFB8243A)
private val bDark = scheme(true, 0xFFF5B23D, 0xFF171002, 0xFF4ADE9A, 0xFF33280F, 0xFFFFE2AE, 0xFF0B0C0E, 0xFF131518, 0xFFECEDEF, 0xFF9298A3, 0xFF262A30, 0xFFFF7369)
private val bLight = scheme(false, 0xFF8A5A00, 0xFFFFFFFF, 0xFF117A49, 0xFFFFE8BD, 0xFF2C1D00, 0xFFF6F6F4, 0xFFFFFFFF, 0xFF17181A, 0xFF585D66, 0xFFDCDCD6, 0xFFB3261E)

@Composable
fun isDark() = when (Prefs.theme.value) {
    "koyu" -> true
    "açık" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun StudioTheme(content: @Composable () -> Unit) {
    val b = Prefs.style.value == "B"
    val dark = isDark()
    val r = if (b) 6 else 8
    MaterialTheme(
        colorScheme = if (b) (if (dark) bDark else bLight) else (if (dark) aDark else aLight),
        // Hafif yuvarlatılmış köşeler
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(r.dp), medium = RoundedCornerShape(r.dp),
            large = RoundedCornerShape((r + 2).dp), extraLarge = RoundedCornerShape((r + 2).dp),
        ),
        content = content,
    )
}
