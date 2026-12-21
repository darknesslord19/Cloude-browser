package app.darknes.studio

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import org.json.JSONObject

/** Herkese açık bir GitHub deposunu kopyalayıp Java + XML projesine çevirir. Depoya hiçbir şey yazmaz. */
object Import {
    private val address = Regex("^(?:https?://)?(?:www\\.)?(?:github\\.com/)?([\\w.-]+)/([\\w.-]+?)(?:\\.git)?(?:/tree/([\\w./-]+?))?/?$")

    /** [native]: hazır C kütüphaneleri zip'i; verilmezse Studio'nun yayın sayfasından indirilir. */
    fun run(input: String, native: File? = null): Project {
        val m = address.find(input.trim()) ?: error("Adres biçimi: github.com/kullanici/depo")
        val (owner, repo, branch) = m.destructured
        val temp = File(App.context.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        try {
            Ops.step("GitHub'dan indiriliyor: $repo")
            download("https://codeload.github.com/$owner/$repo/zip/" + if (branch.isEmpty()) "HEAD" else "refs/heads/$branch", temp)
            val project = if (GradleMode.looks(temp)) GradleMode.import(temp, repo) else convert(temp, owner, repo, native)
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

    private class Module(val dir: File, val gradle: String) {
        val main = File(dir, "src/main")
    }

    private fun gradleOf(dir: File) = listOf("build.gradle", "build.gradle.kts").map { File(dir, it) }.firstOrNull { it.isFile }?.readText().orEmpty()

    private fun setting(gradle: String, name: String) =
        Regex("\\b$name\\s*=?\\s*\\(?\\s*[\"']([\\w.]+)[\"']").find(gradle)?.groupValues?.get(1)

    private fun convert(root: File, owner: String, repo: String, native: File?): Project {
        val manifests = root.walkTopDown().filter { it.name == "AndroidManifest.xml" && it.parentFile?.name == "main" && it.parentFile?.parentFile?.name == "src" }.toList()
        val manifest = manifests.firstOrNull { it.parentFile!!.parentFile!!.parentFile!!.name == "app" } ?: manifests.firstOrNull()
            ?: error("Android uygulaması bulunamadı (src/main/AndroidManifest.xml yok)")
        val main = manifest.parentFile!!
        val module = main.parentFile!!.parentFile!!
        val app = Module(module, gradleOf(module))
        val base = module.parentFile!!

        // app modülünün project(":x") ile bağlandığı kütüphane modülleri
        val modules = LinkedHashMap<String, Module>()
        val queue = ArrayDeque(listOf(app))
        while (queue.isNotEmpty()) {
            Regex("(?m)^\\s*(?:implementation|api)\\s*\\(?\\s*project\\(\\s*[\"']:([\\w:.-]+)[\"']").findAll(queue.removeFirst().gradle).forEach {
                val name = it.groupValues[1].replace(':', '/')
                val dir = File(base, name)
                if (name !in modules && dir.canonicalPath.startsWith(root.canonicalPath + File.separator) && File(dir, "src/main").isDirectory) {
                    val m = Module(dir, gradleOf(dir))
                    modules[name] = m
                    queue.add(m)
                }
            }
        }
        val all = listOf(app) + modules.values
        val kotlin = all.sumOf { m -> m.main.walkTopDown().count { it.extension == "kt" } }
        check(kotlin == 0) { "Projede $kotlin Kotlin dosyası var. Stüdyo şimdilik yalnız Java derliyor." }

        val properties = File(base, "gradle.properties").takeIf { it.isFile }?.readLines().orEmpty()
            .filter { "=" in it && !it.trimStart().startsWith("#") }.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
        var text = manifest.readText()
        val old = setting(app.gradle, "namespace") ?: Regex("\\bpackage=\"([\\w.]+)\"").find(text)?.groupValues?.get(1)
            ?: setting(app.gradle, "applicationId") ?: error("Paket adı bulunamadı")

        val sources = root.walkTopDown().filter { f ->
            f.isFile && f.extension in setOf("c", "cpp", "h", "S", "mk") && all.any { f.path.startsWith(it.main.path + File.separator) }
        }.toList()
        // C kodu ve paylaşılan kullanıcı kimliği paket adına bağlıdır; diğerleri aslıyla yan yana kurulsun diye ayrı ad alır
        val keep = sources.isNotEmpty() || "android:sharedUserId" in text
        val pkg = if (keep) old else "$old.studio"
        val rename = Regex("(?<![\\w.])" + Regex.escape(old) + "(?![\\w]|\\.studio)")
        fun renamed(s: String) = if (keep) s else rename.replace(s) { pkg }

        val libraries = if (sources.isEmpty()) null else prebuilt(root, sources, native ?: fetchNative(root.parentFile!!, owner, repo))

        val placeholders = Regex("manifestPlaceholders\\.(\\w+)\\s*=\\s*\"([^\"]*)\"").findAll(app.gradle).associate { it.groupValues[1] to it.groupValues[2] }
        val label = placeholders.entries.firstOrNull { it.key.endsWith("APP_NAME") }?.value
            ?: Regex("android:label=\"([^@\$\"][^\"]*)\"").find(text)?.groupValues?.get(1) ?: repo
        val p = Store.create(label, pkg)
        try {
            val src = Store.src(p.no)
            src.deleteRecursively()
            src.mkdirs()
            fun copy(from: File, to: String) {
                if (!from.isDirectory) return
                from.walkTopDown().filter { it.isFile }.forEach { f ->
                    var path = f.relativeTo(from).invariantSeparatorsPath
                    if (to == "java" && !keep) {
                        val folder = old.replace('.', '/') + "/"
                        if (path.startsWith(folder)) path = folder + "studio/" + path.removePrefix(folder)
                    }
                    val out = File(src, "$to/$path")
                    out.parentFile?.mkdirs()
                    if (!keep && !to.startsWith("assets") && (f.extension == "java" || f.extension == "xml")) out.writeText(renamed(f.readText()))
                    else f.copyTo(out, overwrite = true)
                }
            }
            all.forEach { m ->
                copy(File(m.main, "java"), "java")
                copy(File(m.main, "assets"), "assets")
                copy(File(m.main, "jniLibs"), "jni")
                File(m.dir, "libs").listFiles().orEmpty().filter { it.extension == "jar" || it.extension == "aar" }.forEach {
                    it.copyTo(File(src, "libs/${it.name}").apply { parentFile?.mkdirs() }, overwrite = true)
                }
            }
            copy(File(main, "res"), "res")
            libraries?.let { copy(it, "jni") }
            modules.forEach { (name, m) ->
                val folder = "modules/" + name.replace('/', '-')
                copy(File(m.main, "res"), "$folder/res")
                val file = File(m.main, "AndroidManifest.xml")
                var xml = if (file.isFile) file.readText() else "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"/>"
                val space = setting(m.gradle, "namespace") ?: Regex("\\bpackage=\"([\\w.]+)\"").find(xml)?.groupValues?.get(1)
                if (space != null) xml = xml.replace(Regex("\\s+package=\"[^\"]*\""), "").replaceFirst("<manifest", "<manifest package=\"$space\"")
                File(src, "$folder/AndroidManifest.xml").apply { parentFile?.mkdirs() }.writeText(renamed(xml))
            }
            text = renamed(text).replace(Regex("\\s+package=\"[^\"]*\""), "")
            text = text.replaceFirst("<manifest", "<manifest package=\"$pkg\"")
            File(src, "AndroidManifest.xml").writeText(text)

            // Kütüphaneler: bütün modüllerden, $degisken sürümleri gradle.properties'ten çözülür
            val wanted = all.flatMap { m ->
                Regex("(?m)^\\s*(?:implementation|api)\\s*\\(?\\s*[\"']([\\w.-]+:[\\w.-]+:[\\w.+\$\\{\\}-]+)[\"']").findAll(m.gradle).map { found ->
                    Regex("\\$\\{?(\\w+)\\}?").replace(found.groupValues[1]) { properties[it.groupValues[1]] ?: it.value }
                }.toList()
            }.filter { Maven.valid(it) && !it.startsWith("com.google.guava:listenablefuture:9999") }
            wanted.groupBy { it.substringBeforeLast(':') }.values.forEach { same ->
                Store.addLibrary(p.no, same.reduce { a, b -> if (Maven.newer(b.substringAfterLast(':'), a.substringAfterLast(':'))) b else a })
            }

            buildConfig(app, src, pkg)

            val config = JSONObject()
            if (placeholders.isNotEmpty()) config.put("placeholders", JSONObject(placeholders))
            if (keep) {
                val target = properties["targetSdkVersion"]?.toIntOrNull()
                    ?: Regex("\\btargetSdk(?:Version)?\\s*=?\\s*(\\d+)").find(app.gradle)?.groupValues?.get(1)?.toIntOrNull()
                target?.let { config.put("targetSdk", it) }
                Regex("\\bversionCode\\s*=?\\s*(\\d+)").find(app.gradle)?.groupValues?.get(1)?.toIntOrNull()?.let { config.put("versionCode", it) }
                signing(app, src)?.let { config.put("sign", it) }
            }
            if (config.length() > 0) File(src, "studio.json").writeText(config.toString(2))
            val version = setting(app.gradle, "versionName") ?: "1.0"
            Store.save(Store.get(p.no)!!.copy(version = version))
        } catch (e: Exception) {
            Store.delete(p.no)
            throw e
        }
        return Store.get(p.no)!!
    }

    private fun buildConfig(app: Module, src: File, pkg: String) {
        if (File(src, "java").walkTopDown().none { it.extension == "java" && "BuildConfig" in it.readText() }) return
        val fields = Regex("(?m)^\\s*buildConfigField\\s*\\(?\\s*\"(\\w+)\"\\s*,\\s*\"(\\w+)\"\\s*,\\s*(.+?)\\)?\\s*(?://.*)?$").findAll(app.gradle).map { m ->
            val (type, name, expression) = m.destructured
            val variable = Regex("project\\.ext\\.(\\w+)").find(expression)?.groupValues?.get(1)
            val value = if (variable != null) {
                val fallback = Regex("\\b$variable\\s*=[^\\n]*?\"([\\w.-]+)\"\\s*(?://.*)?(?=\\n|$)").findAll(app.gradle)
                    .firstOrNull()?.groupValues?.get(1).orEmpty()
                "\"$fallback\""
            } else expression.trim().removeSurrounding("\"").replace("\\\"", "\"")
            "    public static final $type $name = $value;\n"
        }.joinToString("")
        val file = File(src, "java/${pkg.replace('.', '/')}/BuildConfig.java")
        file.parentFile?.mkdirs()
        file.writeText("package $pkg;\n\npublic final class BuildConfig {\n    public static final boolean DEBUG = true;\n" +
            "    public static final String APPLICATION_ID = \"$pkg\";\n$fields}\n")
    }

    /** Projenin depoda duran hata ayıklama anahtarı: aynı imzayla derlenen kopya eski kurulumun üstüne kurulur. */
    private fun signing(app: Module, src: File): JSONObject? {
        val block = app.gradle.substringAfter("signingConfigs", "")
        fun value(name: String) = Regex("\\b$name\\s+[\"']([^\"']+)[\"']").find(block)?.groupValues?.get(1)
        val path = Regex("storeFile\\s+file\\(\\s*[\"']([^\"']+)[\"']").find(block)?.groupValues?.get(1) ?: return null
        val file = File(app.dir, path)
        if (!file.isFile || !file.canonicalPath.startsWith(app.dir.canonicalPath + File.separator)) return null
        val alias = value("keyAlias") ?: return null
        val store = value("storePassword") ?: return null
        val key = value("keyPassword") ?: return null
        file.copyTo(File(src, "sign/${file.name}").apply { parentFile?.mkdirs() }, overwrite = true)
        return JSONObject().put("file", "sign/${file.name}").put("alias", alias).put("storePassword", store).put("keyPassword", key)
    }

    private fun fetchNative(dir: File, owner: String, repo: String): File {
        val name = "native-${owner.lowercase()}-${repo.lowercase()}.zip"
        val out = File(dir, name)
        Ops.step("Hazır C kütüphaneleri indiriliyor")
        val c = URL("https://github.com/darknesslord19/Cloude-browser/releases/download/darknesstudio/$name").openConnection() as HttpURLConnection
        c.connectTimeout = 30000
        c.readTimeout = 60000
        try {
            check(c.responseCode == 200) { "Projede C kodu var ve hazır derlenmiş hali yok. Stüdyo C derleyemiyor." }
            c.inputStream.use { i -> out.outputStream().use(i::copyTo) }
        } finally {
            c.disconnect()
        }
        return out
    }

    /** Zip'i açar; C kaynakları derlendiği günden beri değiştiyse reddeder. */
    private fun prebuilt(root: File, sources: List<File>, zip: File): File {
        val top = root.listFiles().orEmpty().single { it.isDirectory }
        val sha = MessageDigest.getInstance("SHA-1")
        sources.map { it.relativeTo(top).invariantSeparatorsPath to it }.sortedBy { it.first }.forEach { sha.update(it.second.readBytes()) }
        val hash = sha.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        val out = File(root, "prebuilt").apply { mkdirs() }
        var recorded = ""
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val entry = z.nextEntry ?: break
                if (entry.isDirectory) continue
                if (entry.name == "hash.txt") { recorded = z.readBytes().decodeToString().trim(); continue }
                val f = File(out, entry.name)
                check(f.canonicalPath.startsWith(out.canonicalPath + File.separator)) { "Geçersiz arşiv" }
                f.parentFile?.mkdirs()
                f.outputStream().use { z.copyTo(it) }
            }
        }
        check(recorded == hash) { "Depodaki C kodu hazır kütüphanelerden farklı. Kütüphanelerin yeniden derlenmesi gerekiyor." }
        return out
    }
}
