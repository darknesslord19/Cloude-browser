package app.darknes.studio

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.net.URL

object Installer {
    fun install(c: Context, apk: File) {
        val dir = File(c.cacheDir, "apk").apply { mkdirs() }
        val copy = File(dir, apk.name)
        apk.copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(c, "app.darknes.studio.files", copy)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** DarknesStudio'nun son sürümü. */
    fun update(c: Context) {
        Ops.step("Yeni sürüm indiriliyor")
        val f = File(c.cacheDir, "studio.apk")
        URL("https://github.com/darknesslord19/Cloude-browser/releases/download/darknesstudio/DarknesStudio.apk")
            .openStream().use { i -> f.outputStream().use(i::copyTo) }
        Ops.done("İndirildi")
        install(c, f)
    }
}
