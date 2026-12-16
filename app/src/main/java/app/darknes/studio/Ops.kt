package app.darknes.studio

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** O an yapılan iş: alt şeritte, robotun gözlerinde ve takip panelinde görünür. */
object Ops {
    val text = mutableStateOf("Hazır")
    val busy = mutableStateOf(false)
    /** Takip panelinden "Ayar ekranı" istendiğinde açılır. */
    val openSettings = mutableStateOf(false)
    /** Kurulum onayı bekleyen proje (0 = yok). */
    val pending = mutableStateOf(0)
    /** Robot menüsündeki 3 adım: -1 boşta, 0 kodlanıyor, 1 derleniyor, 2 hazır. */
    @Volatile var stage = -1
    @Volatile var failed = false

    fun stage(value: Int, bad: Boolean = false) {
        stage = value
        failed = bad
        Floating.refresh()
    }
    /** En yeni işlem en üstte. Sadece ana iş parçacığında değişir. */
    val log = ArrayDeque<String>()
    private val main = Handler(Looper.getMainLooper())
    private val idle = Runnable { if (!busy.value) Floating.robot?.stop() }

    /** Derleme bitti: önce sonucu yazar, sonra kurulum onayı ister. */
    fun built(no: Int) {
        done("Derleme bitti, operasyon başarılı", "star")
        main.postDelayed({
            pending.value = no
            done("Kurulum için onay istiyorum")
            Floating.showPanel()
        }, 3500)
    }

    private fun add(msg: String) {
        log.addFirst(SimpleDateFormat("HH:mm", Locale.ROOT).format(Date()) + "  " + msg)
        while (log.size > 40) log.removeLast()
        Floating.refresh()
    }

    /** Yalnız takip paneline yazar (ör. Claude dosya okudu). */
    fun record(msg: String) {
        main.post { add(msg) }
    }

    /** Süren iş (derleme, indirme). */
    fun step(msg: String) = show(msg, true, null)

    /** İş bitti. face: robotun ifadesi. */
    fun done(msg: String, face: String? = null) = show(msg, false, face)

    /** Kısa bildirim (ör. Claude dosya yazdı); süren işi kesmez. */
    fun note(msg: String) {
        main.post { if (!busy.value) done(msg) else { add(msg); Floating.robot?.task(msg) } }
    }

    private fun show(msg: String, running: Boolean, face: String?) {
        main.post {
            text.value = msg
            busy.value = running
            add(msg)
            main.removeCallbacks(idle)
            val robot = Floating.robot
            if (face != null) {
                robot?.stop()
                robot?.express(face)
                main.postDelayed({ Floating.robot?.task(msg) }, 1600)
            } else robot?.task(msg)
            if (!running) main.postDelayed(idle, 12000)
        }
    }
}
