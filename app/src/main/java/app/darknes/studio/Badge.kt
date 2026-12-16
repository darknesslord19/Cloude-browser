package app.darknes.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.exp
import kotlin.math.pow

private fun bell(p: Float, c: Float) = exp(-((p - c) / 0.045f).pow(2))

/** Alt şeritteki bağlantı rozeti. Bağlıyken kalp gibi çift atar, değilken durgun ve gridir. */
@Composable
fun ClaudeBadge(status: String) {
    if (status == "Bağlı") {
        val p by rememberInfiniteTransition(label = "nabız").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "p",
        )
        BadgeBody("Claude bağlı", MaterialTheme.colorScheme.secondary, true) { p }
    } else BadgeBody("Claude: " + status.substringBefore(':'), MaterialTheme.colorScheme.onSurfaceVariant, false) { 0f }
}

/** Faz yalnız çizim sırasında okunur; her karede yeniden düzen yapılmaz. */
@Composable
private fun BadgeBody(label: String, color: Color, live: Boolean, phase: () -> Float) {
    fun beat(p: Float) = if (live) bell(p, 0.16f) + 0.6f * bell(p, 0.34f) else 0f
    Row(
        Modifier.height(30.dp).drawBehind {
            val b = beat(phase())
            val r = CornerRadius(size.height / 2)
            // yumuşak dış ışıma
            for (i in 3 downTo 1) {
                val g = i * 2.dp.toPx()
                drawRoundRect(color.copy(alpha = 0.05f * b), Offset(-g, -g),
                    androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g), CornerRadius(size.height / 2 + g))
            }
            drawRoundRect(color.copy(alpha = 0.08f + 0.07f * b), cornerRadius = r)
            drawRoundRect(color.copy(alpha = 0.25f + 0.4f * b), cornerRadius = r, style = Stroke(1.dp.toPx()))
        }.padding(start = 4.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val p = phase()
            val b = beat(p)
            val u = size.width / 28f
            if (live) for (start in listOf(0.16f, 0.34f)) {
                val q = ((p - start + 1f) % 1f) / 0.55f
                if (q <= 1f) {
                    val e = 1f - (1f - q).pow(3)
                    drawCircle(color.copy(alpha = 0.8f * (1f - q).pow(1.6f)), (4.5f + e * 9f) * u, style = Stroke((1.6f * (1f - q) + 0.3f) * u))
                }
            }
            val radius = 4.5f * (1f + 0.38f * b) * u
            drawCircle(color.copy(alpha = 0.16f + 0.2f * b), radius + 3f * u)
            drawCircle(color, radius)
            if (live) drawCircle(Color.White.copy(alpha = 0.75f), 1.3f * (1f + 0.3f * b) * u, center - Offset(1.4f * u, 1.6f * u))
        }
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.size(44.dp, 15.dp)) {
            val u = size.width / 52f
            val path = Path().apply {
                moveTo(0f, 9f * u)
                if (live) listOf(12 to 9, 15 to 6, 18 to 9, 21 to 1, 25 to 16, 28 to 9, 33 to 9, 36 to 5, 39 to 9)
                    .forEach { (x, y) -> lineTo(x * u, y * u) }
                lineTo(52f * u, 9f * u)
            }
            drawPath(path, color.copy(alpha = 0.28f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (live) {
                // Işık sivri tepeye geldiği anda kalp atar
                val head = (21f + (((phase() - 0.16f + 0.35f + 1f) % 1f) - 0.35f) * 90f) * u
                if (head > 0f) clipRect(left = -2f * u, top = -4f * u, right = head, bottom = size.height + 4f * u) {
                    drawPath(path, Brush.horizontalGradient(listOf(color.copy(alpha = 0f), color), head - 30f * u, head),
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
