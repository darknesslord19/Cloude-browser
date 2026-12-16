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
    val status: String,
    val log: String,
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

    private fun dir(no: Int) = File(root, "%03d".format(no))
    fun src(no: Int) = File(dir(no), "src")

    @Synchronized
    fun projects(): List<Project> =
        (root.listFiles() ?: emptyArray()).mapNotNull { it.name.toIntOrNull() }.sorted().mapNotNull { get(it) }

    @Synchronized
    fun get(no: Int): Project? {
        val f = File(dir(no), "project.json")
        if (!f.exists()) return null
        val j = JSONObject(f.readText())
        return Project(no, j.getString("name"), j.getString("pkg"), j.optString("version", "1.0"),
            j.optString("symbol", "A"), j.optLong("color", 0xFF7C6CFF), j.optString("status", "Derlenmedi"), j.optString("log"))
    }

    @Synchronized
    fun save(p: Project) {
        File(dir(p.no), "project.json").writeText(JSONObject().put("name", p.name).put("pkg", p.pkg)
            .put("version", p.version).put("symbol", p.symbol).put("color", p.color)
            .put("status", p.status).put("log", p.log).toString())
        touched()
    }

    @Synchronized
    fun create(name: String): Project {
        require(name.isNotBlank()) { "Proje adı boş olamaz" }
        val no = (projects().maxOfOrNull { it.no } ?: 0) + 1
        src(no).mkdirs()
        val p = Project(no, name.trim(), "app.darknes.p%03d".format(no), "1.0",
            name.trim().take(1).uppercase(), 0xFF7C6CFF, "Derlenmedi", "")
        save(p)
        Templates.files(p).forEach { (path, text) -> file(no, path).apply { parentFile?.mkdirs() }.writeText(text) }
        touched()
        return p
    }

    /** İsim, simge, renk ya da sürüm değişince APK tarafındaki dosyaları da günceller. */
    @Synchronized
    fun update(p: Project, who: String) {
        val old = get(p.no) ?: return
        save(p)
        if (old.name != p.name) write(p.no, "app/src/main/res/values/strings.xml", Templates.strings(p), who)
        if (old.color != p.color) write(p.no, "app/src/main/res/drawable/ic_launcher.xml", Templates.icon(p), who)
        if (old.version != p.version) {
            val gradle = file(p.no, "app/build.gradle.kts")
            if (gradle.exists()) write(p.no, "app/build.gradle.kts",
                gradle.readText().replace(Regex("versionName = \"[^\"]*\""), "versionName = \"" + p.version.filter { it.isLetterOrDigit() || it in ".-_" } + "\""), who)
        }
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
        if (c.existed) write(no, c.path, File(dir(no), "history/${c.id}").readText(), "Geri alma #${c.id}")
        else if (file(no, c.path).isFile) remove(no, c.path, "Geri alma #${c.id}")
    }

    fun addLibrary(no: Int, coordinate: String, who: String) {
        val c = coordinate.trim()
        require(Regex("[\\w.-]+:[\\w.-]+:[\\w.+-]+").matches(c)) { "Biçim: grup:ad:sürüm" }
        val path = "app/build.gradle.kts"
        val text = read(no, path)
        require(!text.contains("\"$c\"")) { "Kütüphane zaten ekli" }
        require(text.contains("dependencies {")) { "dependencies bloğu bulunamadı" }
        write(no, path, text.replaceFirst("dependencies {", "dependencies {\n    implementation(\"$c\")"), who)
    }

    fun libraries(no: Int): List<String> = runCatching {
        Regex("implementation\\(\"([^\"]+)\"\\)").findAll(read(no, "app/build.gradle.kts")).map { it.groupValues[1] }.toList()
    }.getOrDefault(emptyList())
}
