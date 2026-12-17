package app.darknes.studio

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Temaya uyan bildirim. Yenisi gelince eskisi kapanır, üst üste sıraya girmez. */
object Notice {
    private var last: Toast? = null

    @Suppress("DEPRECATION") // Özel görünüm targetSdk 28'de serbest
    fun show(c: Context, text: String) {
        val skin = skin()
        val night = c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        val dark = skin != null || Prefs.theme.value == "koyu" ||
            (Prefs.theme.value == "sistem" && night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
        val back = skin?.card ?: if (dark) Color(0xFF1B1F27) else Color.White
        val ink = skin?.text ?: if (dark) Color(0xFFEDF0F5) else Color(0xFF111114)
        val d = c.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val view = TextView(c).apply {
            this.text = text
            setTextColor(ink.toArgb())
            textSize = 13.5f
            gravity = Gravity.CENTER
            maxWidth = px(320)
            setPadding(px(18), px(12), px(18), px(12))
            background = GradientDrawable().apply {
                setColor(back.toArgb())
                cornerRadius = px(14).toFloat()
                setStroke(px(1).coerceAtLeast(1), Color(accentValue()).toArgb())
            }
        }
        last?.cancel()
        last = Toast(c.applicationContext).apply {
            this.view = view
            duration = Toast.LENGTH_SHORT
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, px(96))
            show()
        }
    }
}
