package app.darknes.studio

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.mutableStateOf

object Prefs {
    private lateinit var p: android.content.SharedPreferences
    val theme = mutableStateOf("sistem")

    fun init(c: Context) {
        p = c.getSharedPreferences("studio", Context.MODE_PRIVATE)
        theme.value = p.getString("theme", "koyu")!!
        accent.value = p.getLong("accent", 0xFF8B7CFF)
        robot.value = p.getBoolean("robot", true)
    }

    fun setTheme(v: String) { theme.value = v; p.edit().putString("theme", v).apply() }
    val accent = mutableStateOf(0xFF8B7CFF)
    val robot = mutableStateOf(true)
    fun setAccent(v: Long) { accent.value = v; p.edit().putLong("accent", v).apply() }
    var linkOn: Boolean
        get() = p.getBoolean("linkOn", true)
        set(v) = p.edit().putBoolean("linkOn", v).apply()
    var write: Boolean
        get() = p.getBoolean("write", true)
        set(v) = p.edit().putBoolean("write", v).apply()
    fun setRobot(v: Boolean) { robot.value = v; p.edit().putBoolean("robot", v).apply() }
    var hue: Int
        get() = p.getInt("hue", 0)
        set(v) = p.edit().putInt("hue", v).apply()
    var robotX: Float
        get() = p.getFloat("robotX", -1f)
        set(v) = p.edit().putFloat("robotX", v).apply()
    var robotY: Float
        get() = p.getFloat("robotY", -1f)
        set(v) = p.edit().putFloat("robotY", v).apply()
    var link: String
        get() = p.getString("link", "")!!
        set(v) = p.edit().putString("link", v.trim()).apply()
}

class App : Application() {
    companion object {
        lateinit var context: Context
    }

    override fun onCreate() {
        super.onCreate()
        context = this
        Prefs.init(this)
        Store.init(this)
        // Süreç kapanırken yarım kalan derlemeler sonsuza kadar "Derleniyor" görünmesin
        Store.projects().filter { it.status == "Derleniyor" }
            .forEach { Store.save(it.copy(status = "Yarıda kaldı")) }
    }
}

/** Bağlantıyı ve yüzen robotu uygulama kapalıyken de canlı tutar. */
class LinkService : Service() {
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("link", "DarknesStudio", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "link").setContentTitle("DarknesStudio")
            .setContentText("Robot ve Claude bağlantısı çalışıyor").setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setOngoing(true).setContentIntent(open).build())
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "darknes:link").apply { setReferenceCounted(false); acquire() }
        }
        Link.start(address())
        Floating.sync()
        return START_STICKY
    }

    override fun onDestroy() {
        wake?.release()
        Link.start("")
        super.onDestroy()
    }

    companion object {
        private fun address() = if (Prefs.linkOn && Prefs.link.startsWith("https://")) Prefs.link else ""

        fun apply(c: Context) {
            val i = Intent(c, LinkService::class.java)
            Link.start(address())
            Floating.sync()
            if (address().isNotEmpty() || (Prefs.robot.value && Floating.allowed())) c.startForegroundService(i)
            else c.stopService(i)
        }
    }
}
