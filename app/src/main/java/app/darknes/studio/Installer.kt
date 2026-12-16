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

    /** Derlenen projenin kurulum ekranını açar; son "Yükle" onayını Android ister. */
    fun confirm(no: Int) {
        val c = App.context
        check(Store.apk(no).isFile) { "Önce derle" }
        if (!c.packageManager.canRequestPackageInstalls()) {
            c.startActivity(Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", android.net.Uri.parse("package:" + c.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        install(c, Store.apk(no))
        Ops.pending.value = 0
        Ops.note("Kurulum ekranı açıldı")
    }

    private const val RELEASE = "https://github.com/darknesslord19/Cloude-browser/releases/download/darknesstudio/"

    /** Yayındaki son sürümün numarası. */
    fun latest(): Int {
        val c = URL(RELEASE + "surum.txt").openConnection()
        c.connectTimeout = 15000
        c.readTimeout = 15000
        c.useCaches = false
        return c.getInputStream().use { it.readBytes().decodeToString().trim().toInt() }
    }

    /** DarknesStudio'nun son sürümü. */
    fun update(c: Context) {
        Ops.step("Yeni sürüm indiriliyor")
        val f = File(c.cacheDir, "studio.apk")
        URL(RELEASE + "DarknesStudio.apk")
            .openStream().use { i -> f.outputStream().use(i::copyTo) }
        Ops.done("İndirildi")
        install(c, f)
    }
}
