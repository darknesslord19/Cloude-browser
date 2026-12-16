package app.darknes.studio

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Herkese açık bir GitHub deposunu kopyalayıp Java + XML projesine çevirir. Depoya hiçbir şey yazmaz. */
object Import {
    private val address = Regex("^(?:https?://)?(?:www\\.)?(?:github\\.com/)?([\\w.-]+)/([\\w.-]+?)(?:\\.git)?/?$")

    fun run(input: String): Project {
        val m = address.find(input.trim()) ?: error("Adres biçimi: github.com/kullanici/depo")
        val (owner, repo) = m.destructured
        val temp = File(App.context.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        try {
            Ops.step("GitHub'dan indiriliyor: $repo")
            download("https://codeload.github.com/$owner/$repo/zip/HEAD", temp)
            val project = convert(temp, repo)
            Ops.done("İçe aktarıldı: ${project.name}", "happy")
            return project
        } catch (e: Exception) {
            Ops.done("İçe aktarılamadı", "sad")
            throw e
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun download(url: String, into: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 30000
        c.readTimeout = 60000
        try {
            check(c.responseCode == 200) { if (c.responseCode == 404) "Depo bulunamadı (gizli depolar aktarılamaz)" else "GitHub yanıtı: ${c.responseCode}" }
            val base = into.canonicalPath + File.separator
            var total = 0L
            ZipInputStream(c.inputStream.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val out = File(into, entry.name)
                    check(out.canonicalPath.startsWith(base)) { "Geçersiz arşiv" }
                    out.parentFile?.mkdirs()
                    out.outputStream().use { total += zip.copyTo(it) }
                    check(total < 300L * 1024 * 1024) { "Depo çok büyük" }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private fun convert(root: File, repo: String): Project {
        val manifests = root.walkTopDown().filter { it.name == "AndroidManifest.xml" && it.parentFile?.name == "main" && it.parentFile?.parentFile?.name == "src" }.toList()
        val manifest = manifests.firstOrNull { it.parentFile!!.parentFile!!.parentFile!!.name == "app" } ?: manifests.firstOrNull()
            ?: error("Android uygulaması bulunamadı (src/main/AndroidManifest.xml yok)")
        val main = manifest.parentFile!!
        val module = main.parentFile!!.parentFile!!
        val kotlin = main.walkTopDown().count { it.extension == "kt" }
        check(kotlin == 0) { "Projede $kotlin Kotlin dosyası var. Stüdyo şimdilik yalnız Java derliyor." }

        val gradle = listOf("build.gradle", "build.gradle.kts").map { File(module, it) }.firstOrNull { it.isFile }?.readText().orEmpty()
        var text = manifest.readText()
        fun setting(name: String) = Regex("\\b$name\\s*=?\\s*\\(?\\s*[\"']([\\w.]+)[\"']").find(gradle)?.groupValues?.get(1)
        val old = setting("namespace") ?: Regex("\\bpackage=\"([\\w.]+)\"").find(text)?.groupValues?.get(1)
            ?: setting("applicationId") ?: error("Paket adı bulunamadı")
        // Aslıyla yan yana kurulabilsin diye kopyaya ayrı paket adı verilir
        val pkg = "$old.studio"
        val rename = Regex("(?<![\\w.])" + Regex.escape(old) + "(?![\\w]|\\.studio)")

        val label = Regex("android:label=\"([^@\"][^\"]*)\"").find(text)?.groupValues?.get(1) ?: repo
        val p = Store.create(label, pkg)
        try {
            val src = Store.src(p.no)
            src.deleteRecursively()
            src.mkdirs()
            fun copy(from: File, to: String) {
                if (!from.isDirectory) return
                from.walkTopDown().filter { it.isFile }.forEach { f ->
                    var path = f.relativeTo(from).invariantSeparatorsPath
                    if (to == "java") {
                        val folder = old.replace('.', '/') + "/"
                        if (path.startsWith(folder)) path = folder + "studio/" + path.removePrefix(folder)
                    }
                    val out = File(src, "$to/$path")
                    out.parentFile?.mkdirs()
                    if (to != "assets" && (f.extension == "java" || f.extension == "xml")) out.writeText(rename.replace(f.readText()) { pkg })
                    else f.copyTo(out, overwrite = true)
                }
            }
            copy(File(main, "java"), "java")
            copy(File(main, "res"), "res")
            copy(File(main, "assets"), "assets")
            copy(File(main, "jniLibs"), "jni")
            File(module, "libs").listFiles().orEmpty().filter { it.extension == "jar" || it.extension == "aar" }.forEach {
                it.copyTo(File(src, "libs/${it.name}").apply { parentFile?.mkdirs() }, overwrite = true)
            }
            text = rename.replace(text) { pkg }.replace(Regex("\\s+package=\"[^\"]*\""), "")
            text = text.replaceFirst("<manifest", "<manifest package=\"$pkg\"")
            File(src, "AndroidManifest.xml").writeText(text)

            val wanted = Regex("(?m)^\\s*(?:implementation|api)\\s*\\(?\\s*[\"']([\\w.-]+:[\\w.-]+:[\\w.+-]+)[\"']").findAll(gradle).map { it.groupValues[1] }.toList()
            wanted.forEach { Store.addLibrary(p.no, it) }
            val version = setting("versionName") ?: "1.0"
            Store.save(Store.get(p.no)!!.copy(version = version))
        } catch (e: Exception) {
            Store.delete(p.no)
            throw e
        }
        return Store.get(p.no)!!
    }
}
