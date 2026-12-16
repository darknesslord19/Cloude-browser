package app.darknes.studio

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Projeyi GitHub'a gönderir, derlemeyi izler, APK'yı indirir. */
object GitHub {
    private fun open(url: String, method: String, token: String, body: JSONObject?, accept: String): HttpURLConnection {
        var address = URL(url)
        var auth = token
        repeat(5) {
            val c = address.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 30000
            c.readTimeout = 60000
            c.requestMethod = method
            c.setRequestProperty("Accept", accept)
            if (auth.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $auth")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (c.responseCode !in 301..308) return c
            // İndirme yönlendirmesinde anahtar başka sunucuya gönderilmez
            val next = URL(address, c.getHeaderField("Location"))
            if (next.host != address.host) auth = ""
            address = next
        }
        error("Çok fazla yönlendirme")
    }

    private fun api(path: String, method: String = "GET", body: JSONObject? = null): String {
        val c = open("https://api.github.com/repos/${Prefs.repo}$path", method, Prefs.token, body, "application/vnd.github+json")
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        if (code >= 400) throw Exception("GitHub $code: " + runCatching { JSONObject(text).getString("message") }.getOrDefault(text.take(200)))
        return text
    }

    private fun json(path: String, method: String = "GET", body: JSONObject? = null) = JSONObject(api(path, method, body))

    private fun push(p: Project, key: ByteArray): String {
        val branch = "proje/${p.tag}"
        val files = Store.files(p.no).associateWith { Store.read(p.no, it) }.toMutableMap()
        files[".github/workflows/build.yml"] = Templates.workflow(p)
        val tree = JSONArray()
        files.forEach { (path, text) ->
            tree.put(JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("content", text))
        }
        // Sabit imza: güncellemeler eski kurulumun üzerine kurulabilsin
        val blob = json("/git/blobs", "POST", JSONObject().put("encoding", "base64")
            .put("content", android.util.Base64.encodeToString(key, android.util.Base64.NO_WRAP))).getString("sha")
        tree.put(JSONObject().put("path", "app/debug.keystore").put("mode", "100644").put("type", "blob").put("sha", blob))
        val treeSha = json("/git/trees", "POST", JSONObject().put("tree", tree)).getString("sha")
        val parent = runCatching { json("/git/ref/heads/$branch").getJSONObject("object").getString("sha") }.getOrNull()
        val commit = JSONObject().put("message", "DarknesStudio: ${p.name} ${p.version}").put("tree", treeSha)
        if (parent != null) commit.put("parents", JSONArray().put(parent))
        val sha = json("/git/commits", "POST", commit).getString("sha")
        if (parent == null) json("/git/refs", "POST", JSONObject().put("ref", "refs/heads/$branch").put("sha", sha))
        else json("/git/refs/heads/$branch", "PATCH", JSONObject().put("sha", sha))
        return sha
    }

    private val running = java.util.Collections.synchronizedSet(HashSet<Int>())

    private fun mark(no: Int, status: String, log: String = "") {
        Store.get(no)?.let { Store.save(it.copy(status = status, log = log)) }
    }

    /** Arka planda derler; sonuç projenin durumuna ve loguna yazılır. */
    fun build(no: Int): String {
        val key = App.context.assets.open("debug.keystore").use { it.readBytes() }
        require(Prefs.repo.contains('/') && Prefs.token.isNotEmpty()) { "Ayarlar'dan GitHub deposu ve anahtarı girilmeli" }
        val p = Store.get(no) ?: error("Proje yok: $no")
        if (!running.add(no)) return "Zaten derleniyor"
        mark(no, "Gönderiliyor")
        Thread {
            try {
                val sha = push(p, key)
                mark(no, "Derleniyor")
                val end = System.currentTimeMillis() + 15 * 60_000
                while (true) {
                    check(System.currentTimeMillis() < end) { "Derleme zaman aşımı. GitHub Actions açık mı?" }
                    Thread.sleep(8000)
                    val runs = json("/actions/runs?head_sha=$sha").getJSONArray("workflow_runs")
                    if (runs.length() == 0) continue
                    val run = runs.getJSONObject(0)
                    if (run.getString("status") != "completed") continue
                    if (run.getString("conclusion") == "success") mark(no, "Başarılı")
                    else mark(no, "Hata", errors(run.getLong("id")))
                    break
                }
            } catch (e: Exception) {
                mark(no, "Hata", e.message.orEmpty())
            } finally {
                running.remove(no)
            }
        }.start()
        return "Derleme başladı"
    }

    private fun errors(run: Long): String {
        val jobs = json("/actions/runs/$run/jobs").getJSONArray("jobs")
        if (jobs.length() == 0) return "İş akışı başlamadı"
        val lines = api("/actions/jobs/${jobs.getJSONObject(0).getLong("id")}/logs").lines().map { it.substringAfter("Z ") }
        val wrong = lines.indexOfFirst { it.startsWith("e: ") || it.startsWith("FAILURE:") || it.contains("error:") || it.contains("##[error]") }
        val picked = if (wrong < 0) lines.takeLast(80) else lines.drop(maxOf(0, wrong - 3)).take(80)
        return picked.joinToString("\n").take(12000)
    }

    /** release etiketindeki ilk APK'yı indirip kurulum ekranını açar. Arka plan iş parçacığında çağrılır. */
    fun install(context: Context, repo: String, tag: String, token: String) {
        val info = open("https://api.github.com/repos/$repo/releases/tags/$tag", "GET", token, null, "application/vnd.github+json")
        check(info.responseCode == 200) { "APK bulunamadı (${info.responseCode})" }
        val asset = JSONObject(info.inputStream.bufferedReader().readText()).getJSONArray("assets").getJSONObject(0)
        val file = File(context.cacheDir, "apk/$tag.apk").apply { parentFile?.mkdirs() }
        val download = open(asset.getString("url"), "GET", token, null, "application/octet-stream")
        check(download.responseCode == 200) { "İndirilemedi (${download.responseCode})" }
        download.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
        val uri = FileProvider.getUriForFile(context, "app.darknes.studio.files", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
