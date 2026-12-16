package app.darknes.studio

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** İçteki Linux'ta Gradle + Kotlin derlemesi. SDK ve örnek proje emülatörün ana makinesinden alınır. */
@RunWith(AndroidJUnit4::class)
class LinuxTest {
    @Test
    fun gradleKotlinBuild() {
        fun step(name: String, work: () -> Unit) {
            val start = System.currentTimeMillis()
            try {
                work()
            } catch (e: Throwable) {
                throw AssertionError("$name: ${e.message}\n" + Linux.tail(12000))
            }
            android.util.Log.i("LinuxTest", "$name: ${(System.currentTimeMillis() - start) / 1000} sn")
        }
        step("kurulum") { Linux.install() }
        step("sdk") {
            Linux.exec("set -e; mkdir -p /root/sdk /root/ornek; curl -fsS http://10.0.2.2:8000/sdk.tar.gz | tar -xz -C /root/sdk; curl -fsS http://10.0.2.2:8000/ornek.tar.gz | tar -xz -C /root/ornek")
        }
        // Telefondaki yol: SDK'yı Google'dan indirir (lisanslar derleme makinesinde zaten kabul edilmiş, yeni onay verilmez)
        step("sdk indirme") { Linux.installSdk(false) }
        step("derleme") {
            Linux.exec("cd /root/ornek && gradle assembleDebug --no-daemon --console=plain", 60)
        }
        val apk = File(Linux.rootfs, "root/ornek/app/build/outputs/apk/debug/app-debug.apk")
        assertTrue(Linux.tail(), apk.isFile)
        apk.copyTo(File(App.context.getExternalFilesDir(null), "ornek.apk"), overwrite = true)
    }
}
