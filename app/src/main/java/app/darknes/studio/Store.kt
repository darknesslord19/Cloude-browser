package app.darknes.studio

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Project(
    val no: Int,
    val name: String,
    val pkg: String,
    val version: String,
    val symbol: String,
    val color: Long,
    val status: String = "Derlenmedi",
    val log: String = "",
    val build: Int = 0,
    val libs: List<String> = emptyList(),
) {
    val tag get() = "%03d".format(no)
}

data class Change(val id: Int, val time: Long, val who: String, val path: String, val existed: Boolean)

/** Projeler uygulamanın özel klasöründe durur; her değişiklik numaralanıp geri alınabilir. */
object Store {
    /** Arayüzü yenilemek için sayaç. */
    val revision = mutableIntStateOf(0)
    private lateinit var root: File

    fun init(c: Context) {
        root = File(c.filesDir, "projects").apply { mkdirs() }
    }

    private fun touched() {
        android.os.Handler(android.os.Looper.getMainLooper()).post { revision.intValue++ }
    }

    fun dir(no: Int) = File(root, "%03d".format(no))
    fun src(no: Int) = File(dir(no), "src")
    fun apk(no: Int) = File(dir(no), "app.apk")

    @Synchronized
    fun projects(): List<Project> =
        (root.listFiles() ?: emptyArray()).mapNotNull { it.name.toIntOrNull() }.sorted().mapNotNull { get(it) }

    @Synchronized
    fun get(no: Int): Project? {
        val f = File(dir(no), "project.json")
        if (!f.exists()) return null
        val j = JSONObject(f.readText())
        val libs = j.optJSONArray("libs") ?: JSONArray()
        return Project(no, j.getString("name"), j.getString("pkg"), j.optString("version", "1.0"),
            j.optString("symbol", "A"), j.optLong("color", 0xFF6A55E8), j.optString("status", "Derlenmedi"), j.optString("log"),
            j.optInt("build"), (0 until libs.length()).map { libs.getString(it) })
    }

    @Synchronized
    fun save(p: Project) {
        File(dir(p.no), "project.json").writeText(JSONObject().put("name", p.name).put("pkg", p.pkg)
            .put("version", p.version).put("symbol", p.symbol).put("color", p.color)
            .put("status", p.status).put("log", p.log).put("build", p.build).put("libs", JSONArray(p.libs)).toString())
        touched()
    }

    private val pkgRule = Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")

    @Synchronized
    fun create(name: String, pkg: String = "", version: String = "1.0", color: Long = 0xFF6A55E8): Project {
        require(name.isNotBlank()) { "Proje adı boş olamaz" }
        val no = (projects().maxOfOrNull { it.no } ?: 0) + 1
        val id = pkg.trim().ifEmpty { "app.darknes.p%03d".format(no) }
        require(pkgRule.matches(id)) { "Paket adı küçük harfli olmalı, örnek: app.darknes.oyun" }
        dir(no).deleteRecursively()
        src(no).mkdirs()
        val p = Project(no, name.trim(), id, version.trim().ifEmpty { "1.0" }, name.trim().take(1).uppercase(), color)
        save(p)
        Templates.files(p).forEach { (path, text) -> file(no, path).apply { parentFile?.mkdirs() }.writeText(text) }
        touched()
        return p
    }

    /** Ad, renk değişince kaynak dosyaları da güncellenir. */
    @Synchronized
    fun update(p: Project, who: String) {
        val old = get(p.no) ?: return
        save(p)
        if (GradleMode.isGradle(p.no)) return
        if (old.name != p.name) write(p.no, "res/values/strings.xml", Templates.strings(p), who)
        if (old.color != p.color && file(p.no, "res/drawable/ic_launcher.xml").isFile)
            write(p.no, "res/drawable/ic_launcher.xml", Templates.icon(p), who)
    }

    /** Galeriden seçilen resmi proje simgesi yapar. */
    @Synchronized
    fun setIcon(no: Int, png: ByteArray) {
        file(no, "res/drawable/ic_launcher.xml").delete()
        file(no, "res/drawable/ic_launcher.png").apply { parentFile?.mkdirs() }.writeBytes(png)
        touched()
    }

    @Synchronized
    fun delete(no: Int) {
        dir(no).deleteRecursively()
        touched()
    }

    fun file(no: Int, path: String): File {
        require(get(no) != null) { "Proje yok: $no" }
        val base = src(no).canonicalFile
        val f = File(base, path).canonicalFile
        require(f.path.startsWith(base.path + File.separator)) { "Geçersiz dosya yolu: $path" }
        return f
    }

    @Synchronized
    fun files(no: Int): List<String> {
        val base = src(no)
        return base.walkTopDown().filter { it.isFile }.map { it.relativeTo(base).invariantSeparatorsPath }.sorted().toList()
    }

    fun read(no: Int, path: String): String {
        val f = file(no, path)
        require(f.isFile) { "Dosya yok: $path" }
        require(f.length() < 1_000_000) { "Dosya çok büyük" }
        return f.readText()
    }

    private fun index(no: Int): JSONArray {
        val f = File(dir(no), "history.json")
        return if (f.exists()) JSONArray(f.readText()) else JSONArray()
    }

    private fun remember(no: Int, path: String, who: String) {
        val list = index(no)
        val id = if (list.length() == 0) 1 else list.getJSONObject(list.length() - 1).getInt("id") + 1
        val f = file(no, path)
        if (f.isFile) {
            File(dir(no), "history").mkdirs()
            f.copyTo(File(dir(no), "history/$id"), overwrite = true)
        }
        list.put(JSONObject().put("id", id).put("time", System.currentTimeMillis()).put("who", who)
            .put("path", path).put("existed", f.isFile))
        File(dir(no), "history.json").writeText(list.toString())
    }

    @Synchronized
    fun write(no: Int, path: String, text: String, who: String) {
        val f = file(no, path)
        if (f.isFile && f.readText() == text) return
        remember(no, path, who)
        f.parentFile?.mkdirs()
        f.writeText(text)
        touched()
    }

    @Synchronized
    fun remove(no: Int, path: String, who: String) {
        val f = file(no, path)
        require(f.isFile) { "Dosya yok: $path" }
        remember(no, path, who)
        f.delete()
        touched()
    }

    @Synchronized
    fun history(no: Int): List<Change> {
        val list = index(no)
        return (0 until list.length()).map { list.getJSONObject(it) }.map {
            Change(it.getInt("id"), it.getLong("time"), it.getString("who"), it.getString("path"), it.getBoolean("existed"))
        }.reversed()
    }

    @Synchronized
    fun revert(no: Int, c: Change) {
        if (c.existed) {
            val f = file(no, c.path)
            val old = File(dir(no), "history/${c.id}").readBytes()
            remember(no, c.path, "Geri alma #${c.id}")
            f.parentFile?.mkdirs()
            f.writeBytes(old)
            touched()
        } else if (file(no, c.path).isFile) remove(no, c.path, "Geri alma #${c.id}")
    }

    @Synchronized
    fun addLibrary(no: Int, coordinate: String) {
        val p = get(no) ?: error("Proje yok")
        val c = coordinate.trim()
        require(Maven.valid(c)) { "Biçim: grup:ad:sürüm" }
        val key = c.substringBeforeLast(':')
        save(p.copy(libs = p.libs.filter { it.substringBeforeLast(':') != key } + c))
    }

    @Synchronized
    fun removeLibrary(no: Int, coordinate: String) {
        val p = get(no) ?: return
        save(p.copy(libs = p.libs - coordinate))
    }
}
