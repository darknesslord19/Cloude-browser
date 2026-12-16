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

private val Dark = darkColorScheme(
    primary = Color(0xFF8B7CFF), onPrimary = Color.White, secondary = Color(0xFF2FE0B5),
    primaryContainer = Color(0xFF2A2552), onPrimaryContainer = Color(0xFFE5E1FF),
    secondaryContainer = Color(0xFF2A2552), onSecondaryContainer = Color(0xFFE5E1FF),
    background = Color(0xFF0D0F15), onBackground = Color(0xFFE7E9F0),
    surface = Color(0xFF0D0F15), onSurface = Color(0xFFE7E9F0),
    surfaceVariant = Color(0xFF171A23), onSurfaceVariant = Color(0xFF9AA0B4),
    outline = Color(0xFF2C3040), error = Color(0xFFFF6B7A),
)
private val Light = lightColorScheme(
    primary = Color(0xFF5B48E0), onPrimary = Color.White, secondary = Color(0xFF00896B),
    primaryContainer = Color(0xFFE7E3FF), onPrimaryContainer = Color(0xFF1C1460),
    secondaryContainer = Color(0xFFE7E3FF), onSecondaryContainer = Color(0xFF1C1460),
    background = Color(0xFFF7F8FB), onBackground = Color(0xFF161822),
    surface = Color(0xFFF7F8FB), onSurface = Color(0xFF161822),
    surfaceVariant = Color(0xFFFFFFFF), onSurfaceVariant = Color(0xFF5C6275),
    outline = Color(0xFFD9DCE6), error = Color(0xFFC62B3F),
)

@Composable
fun isDark() = when (Prefs.theme.value) {
    "koyu" -> true
    "açık" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun StudioTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isDark()) Dark else Light,
    // Hafif yuvarlatılmış köşeler
    shapes = Shapes(
        extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(10.dp), extraLarge = RoundedCornerShape(10.dp),
    ),
    content = content,
)
