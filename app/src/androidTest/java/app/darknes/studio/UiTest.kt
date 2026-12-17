package app.darknes.studio

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Temaları ve bağlantı rozetini gerçek ekranda açıp görüntü alır. */
@RunWith(AndroidJUnit4::class)
class UiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun shot(name: String) {
        Thread.sleep(1500)
        val out = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        out.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun themes() {
        if (Store.projects().isEmpty()) Store.create("Deneme", "app.darknes.ui")
        val old = Prefs.theme.value
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate() // ilk açılıştaki izin penceresi kapanır
            listOf("kızıl" to "kizil", "altın" to "altin", "koyu" to "koyu").forEach { (id, file) ->
                instrumentation.runOnMainSync { Prefs.setTheme(id); Link.status.value = "Bağlı" }
                shot("tema-$file")
                instrumentation.runOnMainSync { Ops.openSettings.value = true }
                shot("tema-$file-ayar")
                instrumentation.runOnMainSync { Ops.openSettings.value = false }
            }
        }
        // Görünüm ve Hakkında sayfaları
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate()
            listOf("gorunum", "hakkinda").forEach { page ->
                instrumentation.runOnMainSync { Prefs.setTheme("altın"); settingsStart = page; Ops.openSettings.value = true }
                Thread.sleep(4000)
                shot("tema-$page")
                instrumentation.runOnMainSync { Ops.openSettings.value = false }
                Thread.sleep(500)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { Prefs.setTheme("altın"); it.toast("Uygulama güncel (2.0.0)") }
            Thread.sleep(300)
            shot("tema-bildirim")
        }
        instrumentation.runOnMainSync { settingsStart = ""; Prefs.setTheme(old); Link.status.value = "Kapalı" }
    }
}
