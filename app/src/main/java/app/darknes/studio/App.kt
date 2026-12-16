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
        theme.value = p.getString("theme", "sistem")!!
    }

    fun setTheme(v: String) { theme.value = v; p.edit().putString("theme", v).apply() }
    var repo: String
        get() = p.getString("repo", "")!!
        set(v) = p.edit().putString("repo", v.trim()).apply()
    var token: String
        get() = p.getString("token", "")!!
        set(v) = p.edit().putString("token", v.trim()).apply()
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
        Store.projects().filter { it.status == "Derleniyor" || it.status == "Gönderiliyor" }
            .forEach { Store.save(it.copy(status = "Yarıda kaldı")) }
    }
}

/** Uygulama arka plandayken bağlantıyı canlı tutar. */
class LinkService : Service() {
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("link", "Claude bağlantısı", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "link").setContentTitle("DarknesStudio")
            .setContentText("Claude bağlantısı açık").setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setOngoing(true).setContentIntent(open).build())
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "darknes:link").apply { setReferenceCounted(false); acquire() }
        }
        Link.start(Prefs.link)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wake?.release()
        Link.start("")
        super.onDestroy()
    }

    companion object {
        fun apply(c: Context) {
            val i = Intent(c, LinkService::class.java)
            if (Prefs.link.startsWith("https://")) {
                Link.start(Prefs.link)
                c.startForegroundService(i)
            } else {
                c.stopService(i)
                Link.start("")
            }
        }
    }
}
