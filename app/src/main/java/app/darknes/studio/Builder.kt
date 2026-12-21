package app.darknes.studio

import androidx.compose.runtime.mutableStateOf
import com.android.apksig.ApkSigner
import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.Diagnostic
import com.android.tools.r8.DiagnosticsHandler
import com.android.tools.r8.OutputMode
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.eclipse.jdt.internal.compiler.batch.Main as Ecj

data class Step(val title: String, val tool: String, val state: Int = 0, val seconds: Double = 0.0)
data class Problem(val path: String, val line: Int, val message: String, val error: Boolean)

/** APK'yı tamamen telefonda derler: aapt2 → ecj → d8 → imzalama. */
object Builder {
    private val names = listOf("Hazırlık" to "kütüphaneler", "Kaynaklar" to "aapt2", "Java derleme" to "ecj", "Dex" to "d8", "Paketleme" to "zip", "İmzalama" to "apksigner")
    val steps = mutableStateOf(names.map { Step(it.first, it.second) })
    val running = mutableStateOf(0)
    var problems = mapOf<Int, List<Problem>>()
        private set

    private class Failed(message: String) : Exception(message)

    @Synchronized
    fun start(no: Int): String {
        val p = Store.get(no) ?: error("Proje yok")
        if (GradleMode.isGradle(no)) return GradleMode.build(no)
        if (running.value != 0 || busy) return "Başka bir derleme sürüyor"
        busy = true
        running.value = no
        Store.save(p.copy(status = "Derleniyor", log = ""))
        Thread(null, { run(no) }, "derle", 16L shl 20).start()
        return "Derleme başladı. Sonucu derleme_durumu ile sorgula."
    }

    @Volatile private var busy = false

    private fun main(block: () -> Unit) = android.os.Handler(android.os.Looper.getMainLooper()).post(block)

    /** Testlerden de çağrılır; bitene kadar bekler. */
    fun run(no: Int) {
        val log = StringBuilder()
        val found = ArrayList<Problem>()
        var current = names.map { Step(it.first, it.second) }
        var index = 0
        var mark = System.currentTimeMillis()
        fun publish() { val copy = current; main { steps.value = copy } }
        fun step(i: Int) {
            val now = System.currentTimeMillis()
            current = current.mapIndexed { n, s -> if (n == index && i != index) s.copy(state = 2, seconds = (now - mark) / 1000.0) else if (n == i) s.copy(state = 1) else s }
            index = i
            mark = now
            publish()
            if (i < names.size && Ops.stage != 1) Ops.stage(1)
            if (i < names.size) Ops.step("${names[i].first} (${names[i].second})")
        }
        val began = System.currentTimeMillis()
        val result = try {
            step(0)
            compile(no, Store.get(no) ?: error("Proje yok"), log, found, ::step)
            step(names.size)
            val size = Store.apk(no).length() / 1048576.0
            log.append("Tamam: %.1f MB, %.1f sn\n".format(size, (System.currentTimeMillis() - began) / 1000.0))
            "Başarılı"
        } catch (e: Throwable) {
            current = current.mapIndexed { n, s -> if (n == index) s.copy(state = 3) else s }
            publish()
            log.append(if (e is Failed) e.message else e.stackTraceToString().take(3000))
            "Hata"
        }
        problems = problems + (no to found)
        Store.get(no)?.let { Store.save(it.copy(status = result, log = log.toString().takeLast(12000))) }
        busy = false
        main { running.value = 0 }
        val errors = found.count { it.error }
        Ops.stage(if (result == "Başarılı") 2 else 1, result != "Başarılı")
        if (result == "Başarılı") Ops.built(no)
        else Ops.done(if (errors > 0) "$errors hata bulundu" else "Derleme başarısız", "sad")
    }

    private fun tools(): File {
        val c = App.context
        val dir = File(c.filesDir, "tools").apply { mkdirs() }
        val stamp = File(dir, "stamp")
        val version = c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime.toString()
        if (!stamp.exists() || stamp.readText() != version) {
            listOf("android.jar", "android-compile.jar", "lambda-stubs.jar", "debug.keystore").forEach { name ->
                c.assets.open(name).use { i -> File(dir, name).outputStream().use(i::copyTo) }
            }
            stamp.writeText(version)
        }
        return dir
    }

    private fun aapt2(args: List<String>, log: StringBuilder, src: File, found: MutableList<Problem>) {
        val bin = File(App.context.applicationInfo.nativeLibraryDir, "libaapt2.so")
        val process = ProcessBuilder(listOf(bin.path) + args).redirectErrorStream(true).start()
        val out = process.inputStream.bufferedReader().readText()
        if (process.waitFor() == 0) return
        val text = out.replace(src.path + "/", "")
        Regex("(?m)^(?:error: )?([^\\s:]+\\.xml):(\\d+)?:? error: (.+)$").findAll(text).forEach {
            found.add(Problem(it.groupValues[1], it.groupValues[2].toIntOrNull() ?: 1, it.groupValues[3], true))
        }
        throw Failed("aapt2:\n$text")
    }

    private fun compile(no: Int, p: Project, log: StringBuilder, found: MutableList<Problem>, step: (Int) -> Unit) {
        val tools = tools()
        val androidJar = File(tools, "android.jar")
        val compileJar = File(tools, "android-compile.jar")
        val stubs = File(tools, "lambda-stubs.jar")
        val src = Store.src(no).canonicalFile
        require(File(src, "AndroidManifest.xml").isFile) { "AndroidManifest.xml yok" }
        val work = File(App.context.cacheDir, "build").apply { deleteRecursively(); mkdirs() }

        // 0: kütüphaneler
        val jars = ArrayList<File>()
        val aars = ArrayList<File>()
        val local = File(src, "libs").listFiles().orEmpty().filter { it.extension == "jar" || it.extension == "aar" }
        (Maven.files(p.libs) + local).forEach { f ->
            if (f.extension == "jar") jars.add(f) else {
                val out = unpack(f)
                File(out, "classes.jar").takeIf { it.exists() }?.let(jars::add)
                jars.addAll(File(out, "libs").listFiles().orEmpty().filter { it.extension == "jar" })
                aars.add(out)
            }
        }
        log.append("Kütüphane: ${jars.size} jar, ${aars.size} aar\n")

        // İçe aktarılan çok modüllü projelerin ek ayarları
        val config = File(src, "studio.json").takeIf { it.isFile }?.let { JSONObject(it.readText()) } ?: JSONObject()
        val modules = File(src, "modules").listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }
        val holders = config.optJSONObject("placeholders")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } }.orEmpty()

        // 1: kaynaklar
        step(1)
        val manifest = File(work, "AndroidManifest.xml")
        mergeManifest(File(src, "AndroidManifest.xml"), (aars + modules).map { File(it, "AndroidManifest.xml") }, p.pkg, manifest, holders)
        val compiled = ArrayList<String>()
        aars.forEach { a ->
            val res = File(a, "res")
            if (res.isDirectory) {
                val zip = File(a, "res.zip")
                if (!zip.exists()) aapt2(listOf("compile", "--dir", res.path, "-o", zip.path), log, src, found)
                compiled.add(zip.path)
            }
        }
        modules.filter { File(it, "res").isDirectory }.forEach { m ->
            val zip = File(work, "mod-${m.name}.zip")
            aapt2(listOf("compile", "--dir", File(m, "res").path, "-o", zip.path), log, src, found)
            compiled.add(zip.path)
        }
        if (File(src, "res").isDirectory) {
            val zip = File(work, "res.zip")
            aapt2(listOf("compile", "--dir", File(src, "res").path, "-o", zip.path), log, src, found)
            compiled.add(zip.path)
        }
        val gen = File(work, "gen").apply { mkdirs() }
        val base = File(work, "base.apk")
        val link = mutableListOf("link", "-I", androidJar.path, "--manifest", manifest.path, "--java", gen.path, "-o", base.path,
            "--auto-add-overlay", "--min-sdk-version", "24", "--target-sdk-version", config.optInt("targetSdk", 34).toString(),
            "--version-code", (config.optInt("versionCode", 0) + p.build + 1).toString(), "--version-name", p.version)
        val packages = (aars + modules).mapNotNull { packageOf(File(it, "AndroidManifest.xml")) }.distinct() - p.pkg
        if (packages.isNotEmpty()) link += listOf("--extra-packages", packages.joinToString(":"))
        compiled.forEach { link += listOf("-R", it) }
        (aars.map { File(it, "assets") } + File(src, "assets")).filter { it.isDirectory }.forEach { link += listOf("-A", it.path) }
        aapt2(link, log, src, found)

        // 2: java
        step(2)
        val sources = (File(src, "java").walkTopDown() + gen.walkTopDown()).filter { it.extension == "java" }.map { it.path }.toList()
        require(sources.isNotEmpty()) { "java klasöründe kaynak yok" }
        val classes = File(work, "classes").apply { mkdirs() }
        val out = StringWriter()
        val writer = PrintWriter(out)
        val args = mutableListOf("-1.8", "-nowarn", "-proceedOnError:Fatal", "-proc:none", "-encoding", "utf-8",
            "-bootclasspath", compileJar.path + File.pathSeparator + stubs.path, "-d", classes.path)
        args.remove("-proceedOnError:Fatal")
        if (jars.isNotEmpty()) args += listOf("-classpath", jars.joinToString(File.pathSeparator) { it.path })
        val ok = Ecj(writer, writer, false, null, null).compile((args + sources).toTypedArray())
        writer.flush()
        val text = out.toString().replace(src.path + "/", "")
        Regex("(?m)^\\d+\\. (ERROR|WARNING) in (.+?) \\(at line (\\d+)\\)\\r?\\n.*\\r?\\n.*\\r?\\n(.+)$").findAll(text).forEach {
            found.add(Problem(it.groupValues[2], it.groupValues[3].toInt(), it.groupValues[4].trim(), it.groupValues[1] == "ERROR"))
        }
        if (!ok) throw Failed("Java:\n$text")
        log.append("${sources.size} Java dosyası derlendi\n")

        // 3: dex
        step(3)
        val libraryDex = jars.flatMap { preDex(it, compileJar, stubs, jars) }
        val dex = File(work, "dex").apply { mkdirs() }
        val program = classes.walkTopDown().filter { it.extension == "class" }.map { it.toPath() }.toList()
        d8(program + libraryDex.map { it.toPath() }, listOf(compileJar, stubs) + jars, dex, false)

        // 4: paketleme
        step(4)
        val unsigned = File(work, "unsigned.apk")
        pack(base, dex, jars, aars, File(src, "jni"), unsigned)

        // 5: imza
        step(5)
        // Proje kendi imza anahtarını bildiriyorsa o kullanılır; eski kurulumun üstüne kurulabilsin
        val own = config.optJSONObject("sign")
        val (key, certificates) = if (own != null) {
            Jks.load(File(src, own.getString("file")), own.getString("alias"), own.getString("storePassword"), own.getString("keyPassword"))
        } else {
            val keys = KeyStore.getInstance("PKCS12")
            File(tools, "debug.keystore").inputStream().use { keys.load(it, "android".toCharArray()) }
            (keys.getKey("androiddebugkey", "android".toCharArray()) as PrivateKey) to
                listOf(keys.getCertificate("androiddebugkey") as X509Certificate)
        }
        val signer = ApkSigner.SignerConfig.Builder("darknes", key, certificates).build()
        val signed = File(work, "signed.apk")
        ApkSigner.Builder(listOf(signer)).setInputApk(unsigned).setOutputApk(signed).setMinSdkVersion(24).build().sign()
        signed.copyTo(Store.apk(no), overwrite = true)
        Store.get(no)?.let { Store.save(it.copy(build = p.build + 1)) }
        work.deleteRecursively()
    }

    private fun d8(program: List<java.nio.file.Path>, libraries: List<File>, out: File, intermediate: Boolean) {
        val messages = StringBuilder()
        val handler = object : DiagnosticsHandler {
            override fun error(d: Diagnostic) { messages.appendLine(d.diagnosticMessage) }
            override fun warning(d: Diagnostic) {}
            override fun info(d: Diagnostic) {}
        }
        try {
            D8.run(D8Command.builder(handler)
                .addProgramFiles(program)
                .addLibraryFiles(libraries.map { it.toPath() })
                .setMinApiLevel(24)
                .setMode(CompilationMode.DEBUG)
                .setIntermediate(intermediate)
                .setOutput(out.toPath(), OutputMode.DexIndexed)
                .build())
        } catch (e: Exception) {
            throw Failed("d8:\n$messages${e.message}")
        }
    }

    /** Her kütüphane bir kez dex'lenip saklanır; sonraki derlemeler hızlanır. */
    private fun preDex(jar: File, androidJar: File, stubs: File, all: List<File>): List<File> {
        val out = File(App.context.filesDir, "dexcache/${Integer.toHexString(jar.path.hashCode())}-${jar.length()}")
        val done = File(out, "done")
        if (!done.exists()) {
            Ops.step("Dex hazırlanıyor: ${jar.parentFile?.name}/${jar.name}")
            out.deleteRecursively()
            out.mkdirs()
            d8(listOf(jar.toPath()), listOf(androidJar, stubs) + all.filter { it != jar }, out, true)
            done.createNewFile()
        }
        return out.listFiles().orEmpty().filter { it.extension == "dex" }
    }

    private fun unpack(aar: File): File {
        val out = File(App.context.filesDir, "aar/${aar.nameWithoutExtension}-${aar.length()}")
        val done = File(out, "done")
        if (done.exists()) return out
        out.deleteRecursively()
        out.mkdirs()
        ZipFile(aar).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory }.forEach { e ->
                val f = File(out, e.name)
                require(f.canonicalPath.startsWith(out.canonicalPath + File.separator)) { "Bozuk arşiv" }
                f.parentFile?.mkdirs()
                zip.getInputStream(e).use { i -> f.outputStream().use(i::copyTo) }
            }
        }
        done.createNewFile()
        return out
    }

    private fun xml(f: File) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }.newDocumentBuilder().parse(f)
    private fun Element.elements() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
    private fun packageOf(f: File) = if (f.isFile) xml(f).documentElement.getAttribute("package").ifEmpty { null } else null

    /** Kütüphanelerin izin ve bileşenlerini projenin manifestine ekler. */
    private fun mergeManifest(main: File, libs: List<File>, pkg: String, out: File, holders: Map<String, String>) {
        val doc = xml(main)
        val root = doc.documentElement
        root.setAttribute("package", pkg)
        val app = root.elements().firstOrNull { it.tagName == "application" } ?: throw Failed("Manifestte <application> yok")
        fun key(e: Element) = e.tagName + "|" + e.getAttribute("android:name").let { if (it.startsWith(".")) pkg + it else it }
        fun fill(e: Element) {
            val a = e.attributes
            for (i in 0 until a.length) a.item(i).nodeValue = a.item(i).nodeValue.replace("\${applicationId}", pkg)
            // Derleme aracına ait "tools:" bilgileri manifeste taşınmaz
            (0 until a.length).map { a.item(it).nodeName }.filter { it.startsWith("tools:") }.forEach(e::removeAttribute)
            e.elements().forEach(::fill)
        }
        fun merge(target: Element, incoming: Element) {
            val copy = doc.importNode(incoming, true) as Element
            fill(copy)
            val same = target.elements().firstOrNull { key(it) == key(copy) }
            if (same == null) target.appendChild(copy)
            else if (copy.tagName == "provider") copy.elements().forEach { child ->
                if (same.elements().none { key(it) == key(child) }) same.appendChild(child)
            }
        }
        libs.filter { it.isFile }.forEach { f ->
            val lib = xml(f).documentElement
            val declared = lib.attributes
            (0 until declared.length).map { declared.item(it) }.filter { it.nodeName.startsWith("xmlns:") && !root.hasAttribute(it.nodeName) }
                .forEach { root.setAttribute(it.nodeName, it.nodeValue) }
            lib.elements().forEach { e ->
                when (e.tagName) {
                    "uses-permission", "permission" -> merge(root, e)
                    "application" -> e.elements().forEach { merge(app, it) }
                }
            }
        }
        fun replace(e: Element) {
            val a = e.attributes
            for (i in 0 until a.length) holders.forEach { (k, v) -> a.item(i).nodeValue = a.item(i).nodeValue.replace("\${$k}", v) }
            e.elements().forEach(::replace)
        }
        if (holders.isNotEmpty()) replace(root)
        TransformerFactory.newInstance().newTransformer().transform(DOMSource(doc), StreamResult(out))
    }

    private fun pack(base: File, dex: File, jars: List<File>, aars: List<File>, jni: File, out: File) {
        val seen = HashSet<String>()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            fun put(name: String, bytes: ByteArray, stored: Boolean = false) {
                if (!seen.add(name)) return
                val e = ZipEntry(name)
                if (stored) {
                    e.method = ZipEntry.STORED
                    e.size = bytes.size.toLong()
                    e.compressedSize = e.size
                    e.crc = CRC32().apply { update(bytes) }.value
                }
                zip.putNextEntry(e)
                zip.write(bytes)
                zip.closeEntry()
            }
            ZipFile(base).use { z ->
                z.entries().asSequence().forEach { put(it.name, z.getInputStream(it).readBytes(), it.method == ZipEntry.STORED) }
            }
            dex.listFiles().orEmpty().sortedBy { it.name }.forEach { put(it.name, it.readBytes()) }
            jars.forEach { j ->
                ZipFile(j).use { z ->
                    z.entries().asSequence().filter { e ->
                        !e.isDirectory && !e.name.endsWith(".class") && !e.name.endsWith(".kotlin_module") &&
                            !e.name.startsWith("META-INF/maven/") && !e.name.startsWith("META-INF/versions/") &&
                            e.name != "META-INF/MANIFEST.MF" && !Regex("META-INF/.*\\.(SF|RSA|DSA)").matches(e.name)
                    }.forEach { put(it.name, z.getInputStream(it).readBytes()) }
                }
            }
            (aars.map { File(it, "jni") } + jni).forEach { dir ->
                dir.walkTopDown().filter { it.extension == "so" }.forEach { put("lib/${it.parentFile!!.name}/${it.name}", it.readBytes()) }
            }
        }
    }
}
