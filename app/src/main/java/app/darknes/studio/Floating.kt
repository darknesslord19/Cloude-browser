package app.darknes.studio

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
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
        val at = params(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT)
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
        box.measure(View.MeasureSpec.makeMeasureSpec(dp(300), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val height = box.measuredHeight
        at.x = (r.x + dp(46) - dp(150)).coerceIn(dp(8), maxOf(dp(8), screen.widthPixels - dp(308)))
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

    private fun button(t: String, color: Int, action: () -> Unit) = label(t, 14f, color).apply {
        gravity = Gravity.CENTER
        background = shape(0xFF17171C.toInt(), 12, 0xFF34343E.toInt())
        setOnClickListener { action() }
    }

    private fun fill() {
        val box = panel ?: return
        val text = 0xFFF2F2F4.toInt()
        val muted = 0xFFA0A0AB.toInt()
        val red = 0xFFFF7369.toInt()
        val accent = Prefs.accent.value.toInt()
        val connected = Link.status.value == "Bağlı"
        box.removeAllViews()
        box.background = shape(0xF21B1B20.toInt(), 18, accent)
        box.setPadding(dp(14), dp(14), dp(14), dp(14))
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label((if (connected) "● " else "○ ") + "Claude: " + Link.status.value, 16f, if (connected) 0xFF4ADE9A.toInt() else muted),
            LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button(if (drawer) "⌃" else "⌄", accent) {
            drawer = !drawer
            refresh()
        }.apply { textSize = 18f; contentDescription = "Menü" }, LinearLayout.LayoutParams(dp(44), dp(36)))
        box.addView(header)
        val entries = Ops.log.toList()
        val log = label(if (entries.isEmpty()) "Henüz işlem yok. Claude bir şey yaptığında burada görünür." else entries.joinToString("\n"), 13f, muted)
        box.addView(ScrollView(context).apply { addView(log) }, LinearLayout.LayoutParams(-1, dp(150)).apply { topMargin = dp(8) })
        fun row(vararg buttons: View, into: LinearLayout = box) = LinearLayout(context).also { r ->
            buttons.forEachIndexed { i, b -> r.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (i > 0) leftMargin = dp(8) }) }
            into.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        val waiting = Store.get(Ops.pending.value)
        if (waiting != null) row(button("Onayla ve kur: " + waiting.name, accent) { closePanel(); Installer.confirm(waiting.no) })
        // Çekmece: düğmeler yalnız ok ikonuna basılınca görünür
        val tray = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        row(button(if (Prefs.linkOn) "Bağlantıyı kes" else "Bağlan", if (Prefs.linkOn) red else accent) {
            Prefs.linkOn = !Prefs.linkOn
            LinkService.apply(context)
            refresh()
        }, button(if (Prefs.write) "Yazma: açık" else "Yazma: kapalı", if (Prefs.write) accent else muted) {
            Prefs.write = !Prefs.write
            refresh()
        }, into = tray)
        row(button("Ayar ekranı", text) {
            closePanel()
            Ops.openSettings.value = true
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }, button("Robotu kapat", red) {
            Prefs.setRobot(false)
            LinkService.apply(context)
        }, into = tray)
        if (drawer) box.addView(tray, LinearLayout.LayoutParams(-1, -2))
        // En altta son durum
        val status = if (waiting != null && !Ops.busy.value) "Derleme bitti, operasyon başarılı\nKurulum için onay istiyorum" else Ops.text.value
        val good = status.contains("başarılı")
        box.addView(label(status, 14f, if (good) 0xFF4ADE9A.toInt() else text), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }
}
