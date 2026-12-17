package app.darknes.studio

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Robot ve altındaki takip paneli: uygulama dışında da ekranda yüzer. */
object Floating {
    var robot: RobotView? = null
        private set
    private var panel: LinearLayout? = null
    private var robotAt: WindowManager.LayoutParams? = null
    private val main = Handler(Looper.getMainLooper())

    private val context: Context get() = App.context
    private val wm: WindowManager get() = context.getSystemService(WindowManager::class.java)
    private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()

    fun allowed() = Settings.canDrawOverlays(context)

    private fun params(w: Int, h: Int) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        .apply { gravity = Gravity.TOP or Gravity.START }

    /** Ayara ve izne göre robotu gösterir ya da kaldırır. */
    fun sync() {
        main.post {
            if (Prefs.robot.value && allowed()) show() else hide()
        }
    }

    private fun show() {
        if (robot != null) return
        val view = RobotView(context)
        val screen = context.resources.displayMetrics
        val at = params(dp(92), dp(92)).apply {
            x = Prefs.robotX.takeIf { it >= 0 }?.toInt() ?: dp(4)
            y = Prefs.robotY.takeIf { it >= 0 }?.toInt() ?: (screen.heightPixels - dp(250))
        }
        view.setMover(object : RobotView.Mover {
            override fun x() = at.x
            override fun y() = at.y
            override fun move(x: Int, y: Int) {
                at.x = x.coerceIn(0, screen.widthPixels - dp(92))
                at.y = y.coerceIn(0, screen.heightPixels - dp(92))
                wm.updateViewLayout(view, at)
                placePanel()
            }
            override fun dropped() { Prefs.robotX = at.x.toFloat(); Prefs.robotY = at.y.toFloat() }
        })
        view.setOnClickListener { if (panel == null) openPanel() else closePanel() }
        wm.addView(view, at)
        view.setHue(Prefs.hue)
        robot = view
        robotAt = at
    }

    /** Ekran kapanınca robotun animasyonu durdurulur. */
    fun awake(on: Boolean) {
        main.post { robot?.visibility = if (on) View.VISIBLE else View.GONE; robot?.awake(on) }
    }

    private fun hide() {
        closePanel()
        robot?.let { wm.removeView(it) }
        robot = null
        robotAt = null
    }

    /** Robotun kendi ayar penceresi (tam ekran). */
    fun settings() {
        val view = robot ?: return
        val at = robotAt ?: return
        closePanel()
        val x = at.x
        val y = at.y
        at.x = 0
        at.y = 0
        at.width = -1
        at.height = -1
        at.flags = at.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        wm.updateViewLayout(view, at)
        view.openSettings {
            main.post {
                if (robot !== view) return@post
                at.x = x
                at.y = y
                at.width = dp(92)
                at.height = dp(92)
                at.flags = at.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                wm.updateViewLayout(view, at)
            }
        }
    }

    private var panelAt: WindowManager.LayoutParams? = null
    /** Düğme çekmecesi açık mı? */
    private var drawer = false

    private fun openPanel() {
        drawer = false
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val at = params(dp(310), ViewGroup.LayoutParams.WRAP_CONTENT)
        panel = box
        panelAt = at
        fill()
        wm.addView(box, at)
        placePanel()
    }

    fun closePanel() {
        panel?.let { wm.removeView(it) }
        panel = null
        panelAt = null
    }

    /** Kurulum onayı gibi bir şey beklerken paneli kendiliğinden açar. */
    fun showPanel() {
        if (robot != null && panel == null) openPanel() else refresh()
    }

    private fun placePanel() {
        val box = panel ?: return
        val at = panelAt ?: return
        val r = robotAt ?: return
        val screen = context.resources.displayMetrics
        box.measure(View.MeasureSpec.makeMeasureSpec(dp(310), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val height = box.measuredHeight
        at.x = (r.x + dp(46) - dp(155)).coerceIn(dp(8), maxOf(dp(8), screen.widthPixels - dp(318)))
        // Altta yer yoksa robotun üstünde açılır
        at.y = if (r.y + dp(92) + height < screen.heightPixels) r.y + dp(92) else maxOf(0, r.y - height)
        wm.updateViewLayout(box, at)
    }

    /** Panel açıksa içeriğini yeniler. */
    fun refresh() {
        main.post { if (panel != null) { fill(); placePanel() } }
    }

    private fun shape(color: Int, radius: Int, line: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), line)
    }

    private fun label(t: String, size: Float, color: Int) = TextView(context).apply {
        text = t
        textSize = size
        setTextColor(color)
    }

    private fun icon(res: Int, color: Int, size: Int) = ImageView(context).apply {
        setImageResource(res)
        setColorFilter(color)
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }

    private fun button(res: Int, t: String, color: Int, action: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        background = shape(0xFF1B1F27.toInt(), 12, 0xFF242A34.toInt())
        isClickable = true
        contentDescription = t
        setOnClickListener { action() }
        addView(icon(res, color, 16))
        addView(label(t, 13f, color).apply { maxLines = 1; setPadding(dp(8), 0, 0, 0) })
    }

    /** Kodlanıyor → Derleniyor → Hazır kutusu. */
    private fun steps(accent: Int): View {
        val ok = 0xFF3DDC97.toInt()
        val muted = 0xFF8B94A6.toInt()
        val line = 0xFF242A34.toInt()
        val at = Ops.stage
        val box = LinearLayout(context).apply {
            background = shape(0xFF0C0E12.toInt(), 14, line)
            setPadding(dp(4), dp(12), dp(4), dp(10))
        }
        listOf(R.drawable.ic_p_code to "Kodlanıyor", R.drawable.ic_p_gear to "Derleniyor", R.drawable.ic_p_check to "Hazır").forEachIndexed { i, step ->
            val done = at >= 0 && (i < at || at == 2)
            val current = i == at && at < 2
            val active = if (current && Ops.failed) 0xFFFF7369.toInt() else accent
            val color = if (done) ok else if (current) active else muted
            if (i > 0) box.addView(View(context).apply { setBackgroundColor(if (at >= i) ok else line) },
                LinearLayout.LayoutParams(0, dp(2), 1f).apply { topMargin = dp(19) })
            val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val circle = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                background = shape(if (done || current) (color and 0x00FFFFFF) or 0x26000000 else 0xFF1B1F27.toInt(), 20,
                    if (done || current) color else line)
                addView(icon(step.first, color, 19))
            }
            column.addView(circle, LinearLayout.LayoutParams(dp(40), dp(40)))
            column.addView(label(step.second, 11f, if (done || current) 0xFFEDF0F5.toInt() else muted).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(6), 0, 0) },
                LinearLayout.LayoutParams(-1, -2))
            box.addView(column, LinearLayout.LayoutParams(dp(74), -2))
        }
        return box
    }

    private fun fill() {
        val box = panel ?: return
        val text = 0xFFEDF0F5.toInt()
        val muted = 0xFF8B94A6.toInt()
        val red = 0xFFFF7A70.toInt()
        val ok = 0xFF3DDC97.toInt()
        val accent = accentValue().toInt()
        val connected = Link.status.value == "Bağlı"
        box.removeAllViews()
        box.background = shape(0xFA14171D.toInt(), 18, 0xFF242A34.toInt())
        box.setPadding(dp(14), dp(14), dp(14), dp(14))

        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("●", 10f, if (connected) ok else muted).apply { setPadding(0, 0, dp(8), 0) })
        header.addView(label(if (connected) "Claude bağlı" else "Claude: " + Link.status.value, 15f, text).apply { setTypeface(null, Typeface.BOLD) },
            LinearLayout.LayoutParams(0, -2, 1f))
        val arrow = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = shape(0xFF1B1F27.toInt(), 10, 0xFF242A34.toInt())
            isClickable = true
            contentDescription = "Menü"
            setOnClickListener { drawer = !drawer; refresh() }
            addView(icon(if (drawer) R.drawable.ic_p_up else R.drawable.ic_p_down, accent, 20))
        }
        header.addView(arrow, LinearLayout.LayoutParams(dp(44), dp(36)))
        box.addView(header)
        box.addView(steps(accent), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val entries = Ops.log.toList()
        val log = label(if (entries.isEmpty()) "Henüz işlem yok." else entries.joinToString("\n"), 12f, muted)
        box.addView(ScrollView(context).apply { addView(log) }, LinearLayout.LayoutParams(-1, dp(68)).apply { topMargin = dp(10) })

        fun row(into: LinearLayout, vararg buttons: View) = LinearLayout(context).also { r ->
            buttons.forEachIndexed { i, b -> r.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (i > 0) leftMargin = dp(8) }) }
            into.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        val waiting = Store.get(Ops.pending.value)
        if (waiting != null) row(box, button(R.drawable.ic_p_install, "Onayla ve kur: " + waiting.name, accent) { closePanel(); Installer.confirm(waiting.no) })
        if (drawer) {
            row(box, button(R.drawable.ic_p_link, if (Prefs.linkOn) "Bağlantıyı kes" else "Bağlan", if (Prefs.linkOn) red else accent) {
                Prefs.linkOn = !Prefs.linkOn
                LinkService.apply(context)
                refresh()
            }, button(R.drawable.ic_p_pen, if (Prefs.write) "Yazma açık" else "Yazma kapalı", if (Prefs.write) accent else muted) {
                Prefs.write = !Prefs.write
                refresh()
            })
            row(box, button(R.drawable.ic_p_tune, "Ayar ekranı", text) {
                closePanel()
                Ops.openSettings.value = true
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }, button(R.drawable.ic_p_close, "Robotu kapat", red) {
                Prefs.setRobot(false)
                LinkService.apply(context)
            })
        }

        // En altta son durum
        box.addView(View(context).apply { setBackgroundColor(0xFF242A34.toInt()) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(12) })
        val ready = waiting != null && !Ops.busy.value
        val status = if (ready) "Derleme bitti, operasyon başarılı\nKurulum için onay istiyorum" else Ops.text.value
        val color = if (ready || status.contains("başarılı")) ok else if (Ops.failed) red else if (Ops.busy.value) accent else text
        box.addView(label(status, 13f, color), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }
}
