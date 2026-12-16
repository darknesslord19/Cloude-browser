package app.darknes.studio

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateOf

/** O an yapılan iş: alt şeritte ve robotun gözlerinde görünür. */
object Ops {
    val text = mutableStateOf("Hazır")
    val busy = mutableStateOf(false)
    var robot: RobotView? = null
    private val main = Handler(Looper.getMainLooper())
    private val idle = Runnable { if (!busy.value) robot?.stop() }

    /** Süren iş (derleme, indirme). */
    fun step(msg: String) = show(msg, true, null)

    /** İş bitti. face: robotun ifadesi. */
    fun done(msg: String, face: String? = null) = show(msg, false, face)

    /** Kısa bildirim (ör. Claude dosya yazdı); süren işi kesmez. */
    fun note(msg: String) {
        main.post { if (!busy.value) done(msg) else robot?.task(msg) }
    }

    private fun show(msg: String, running: Boolean, face: String?) {
        main.post {
            text.value = msg
            busy.value = running
            main.removeCallbacks(idle)
            if (face != null) {
                robot?.stop()
                robot?.express(face)
                main.postDelayed({ robot?.task(msg) }, 1600)
            } else robot?.task(msg)
            if (!running) main.postDelayed(idle, 12000)
        }
    }
}
