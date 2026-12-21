package app.darknes.studio

import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Claude'un kullandığı araçlar. Yeni özellik = buraya yeni bir satır; sunucu listeyi uygulamadan alır. */
object Tools {
    private class Tool(val name: String, val about: String, val args: List<String>, val run: (JSONObject) -> String)

    private val writes = setOf("github_aktar", "proje_olustur", "proje_guncelle", "dosya_yaz", "ikon_yaz", "dosya_duzenle", "dosya_sil", "kutuphane_ekle", "derle", "kur", "linux_kur", "linux_komut", "linux_sdk", "linux_apk_kur")

    private fun JSONObject.no() = getString("no").trim().removePrefix("#").toInt()

    private val all = listOf(
        Tool("projeleri_listele", "DarknesStudio projelerini listeler.", emptyList()) {
            Store.projects().joinToString("\n") { "#${it.tag} ${it.name} v${it.version} [${it.status}] ${it.pkg}" }.ifEmpty { "Henüz proje yok" }
        },
        Tool("proje_olustur", "Yeni Android projesi (Java + XML) oluşturur. paket boş olabilir.", listOf("ad", "paket")) {
            val p = Store.create(it.getString("ad"), it.optString("paket")); "Oluşturuldu: #${p.tag} ${p.name} (${p.pkg})"
        },
        Tool("github_aktar", "Herkese açık bir GitHub deposundaki Java + XML Android uygulamasını (çok modüllü olabilir; dal için .../tree/dal) yeni proje olarak kopyalar. Depoya yazmaz.", listOf("adres")) {
            val p = Import.run(it.getString("adres")); "Aktarıldı: no=${p.no} ${p.name} (${p.pkg}), kütüphaneler: ${p.libs.joinToString()}"
        },
        Tool("proje_guncelle", "Projenin adını, sürümünü, simgesini (1-2 karakter) ve rengini (#RRGGBB) değiştirir. Değişmeyecek alanı boş ver.", listOf("no", "ad", "surum", "simge", "renk")) {
            val p = Store.get(it.no()) ?: error("Proje yok")
            val color = it.optString("renk").removePrefix("#")
            Store.update(p.copy(
                name = it.optString("ad").ifBlank { p.name },
                version = it.optString("surum").ifBlank { p.version },
                symbol = it.optString("simge").ifBlank { p.symbol }.take(2),
                color = if (color.length == 6) 0xFF000000 or color.toLong(16) else p.color), "Claude")
            "Güncellendi"
        },
        Tool("dosyalari_listele", "Projedeki dosyaları listeler. Yapı: AndroidManifest.xml, java/, res/, assets/, libs/ (jar/aar).", listOf("no")) { Store.files(it.no()).joinToString("\n") },
        Tool("dosya_oku", "Projeden bir dosya okur.", listOf("no", "yol")) { Store.read(it.no(), it.getString("yol")) },
        Tool("dosya_yaz", "Dosyayı oluşturur ya da tamamen değiştirir. Eski hali geçmişte saklanır.", listOf("no", "yol", "icerik")) {
            Store.write(it.no(), it.getString("yol"), it.getString("icerik"), "Claude")
            Ops.stage(0); Ops.note("Claude yazdı: " + it.getString("yol").substringAfterLast('/')); "Kaydedildi"
        },
        Tool("ikon_yaz", "Resmi (PNG/JPEG, base64) projenin uygulama ikonu yapar. Kare kırpılır, 512 piksel olur, çerçeve eklenmez. Resim için content değerini sha256:<hex>:<dosya yolu> biçiminde dosyadan ver.", listOf("no", "content")) {
            val raw = android.util.Base64.decode(it.getString("content").trim().substringAfter("base64,"), android.util.Base64.DEFAULT)
            val bmp = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: error("Resim okunamadı")
            Store.setIcon(it.no(), squarePng(bmp, 512))
            Ops.stage(0); Ops.note("Claude ikon koydu"); "İkon kaydedildi, tekrar derle"
        },
        Tool("dosya_duzenle", "Dosyada tek geçen bir metni yenisiyle değiştirir (kes/yapıştır).", listOf("no", "yol", "eski", "yeni")) {
            val text = Store.read(it.no(), it.getString("yol"))
            val old = it.getString("eski")
            val first = text.indexOf(old)
            require(old.isNotEmpty() && first >= 0) { "Eski metin bulunamadı" }
            require(text.indexOf(old, first + 1) < 0) { "Eski metin birden çok yerde geçiyor" }
            Store.write(it.no(), it.getString("yol"), text.replace(old, it.getString("yeni")), "Claude")
            Ops.stage(0); Ops.note("Claude düzeltti: " + it.getString("yol").substringAfterLast('/')); "Düzeltildi"
        },
        Tool("dosya_sil", "Projeden bir dosya siler. Geçmişten geri alınabilir.", listOf("no", "yol")) {
            Store.remove(it.no(), it.getString("yol"), "Claude")
            Ops.stage(0); Ops.note("Claude sildi: " + it.getString("yol").substringAfterLast('/')); "Silindi"
        },
        Tool("kutuphane_listele", "Hazır kütüphane kataloğunu ve projeye ekli olanları gösterir.", listOf("no")) {
            val p = Store.get(it.no()) ?: error("Proje yok")
            "Ekli: " + p.libs.joinToString().ifEmpty { "yok" } + "\n" +
                Maven.catalog.joinToString("\n") { l -> "${l.coordinate} - ${l.about} [${if (Maven.ready(l.coordinate)) "hazır" else "indirilmedi"}]" }
        },
        Tool("kutuphane_ekle", "Projeye kütüphane ekler (grup:ad:sürüm). Gerekirse derlemede indirilir.", listOf("no", "kutuphane")) {
            Store.addLibrary(it.no(), it.getString("kutuphane")); Ops.stage(0); Ops.note("Claude kütüphane ekledi"); "Eklendi"
        },
        Tool("derle", "Projeyi telefonda derlemeye başlar. Sonucu derleme_durumu ile sorgula.", listOf("no")) { Builder.start(it.no()) },
        Tool("kur", "Derlenen APK'nın kurulum ekranını telefonda açar. Kullanıcı 'Yükle'ye basar.", listOf("no")) {
            val no = it.no()
            check(Store.apk(no).isFile) { "Önce derle" }
            android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { Installer.confirm(no) }.onFailure { e -> Ops.note("Kurulum açılamadı: ${e.message}") } }
            "Kurulum ekranı açılıyor. Telefonda 'Yükle'ye basılmalı."
        },
        Tool("linux_kur", "Studio içine Ubuntu Linux ve Java kurar (ilk seferde birkaç yüz MB iner). Sonucu linux_durum ile sorgula.", emptyList()) {
            Linux.start("Kurulum") { Linux.install() }
        },
        Tool("linux_komut", "Studio içindeki Linux'ta bir bash komutu çalıştırır (arka planda). Çıktıyı linux_durum ile oku.", listOf("komut")) {
            val command = it.getString("komut")
            Linux.start(command.take(60)) { Linux.exec(command, 60) }
        },
        Tool("linux_sdk", "Linux'a Android SDK kurar (Google'dan iner). Önce kullanıcıya Google Android SDK lisans koşullarını (developer.android.com/studio/terms) sor; yalnız kabul ederse onay alanına 'kabul' yaz.", listOf("onay")) {
            check(it.getString("onay").trim().lowercase() == "kabul") { "Kullanıcının lisans onayı gerekli (developer.android.com/studio/terms)" }
            Linux.start("Android SDK") { Linux.installSdk(true) }
        },
        Tool("linux_apk_kur", "Linux içinde üretilen bir APK'nın kurulum ekranını telefonda açar. yol: /root/... Kullanıcı 'Yükle'ye basar.", listOf("yol")) {
            val apk = Linux.file(it.getString("yol"))
            check(apk.isFile && apk.extension == "apk") { "APK bulunamadı" }
            android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { Installer.install(App.context, apk) }.onFailure { e -> Ops.note("Kurulum açılamadı: ${e.message}") } }
            "Kurulum ekranı açılıyor. Telefonda 'Yükle'ye basılmalı."
        },
        Tool("linux_durum", "Linux'un kurulu olup olmadığını, süren işi ve son çıktıyı döndürür.", emptyList()) {
            "Kurulu: ${if (Linux.installed()) "evet" else "hayır"}\nSüren iş: ${Linux.running ?: "yok"}\nÇıkış kodu: ${Linux.lastExit ?: "-"}\n" + Linux.tail()
        },
        Tool("derleme_durumu", "Derleme durumunu ve hata logunu döndürür.", listOf("no")) {
            val p = Store.get(it.no()) ?: error("Proje yok")
            p.status + (if (p.status == "Derleniyor") " · " + Ops.text.value else "") + "\n" + p.log
        },
    )

    fun describe(): JSONArray = JSONArray().apply {
        all.forEach { t ->
            val props = JSONObject()
            t.args.forEach { props.put(it, JSONObject().put("type", "string")) }
            put(JSONObject().put("name", t.name).put("description", t.about).put("inputSchema",
                JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(t.args))))
        }
    }

    fun run(name: String, args: JSONObject): String {
        check(Prefs.write || name !in writes) { "Yazma kapalı. Telefonda robot panelinden 'Yazma' açılmalı." }
        Ops.record("Claude → " + name + args.optString("yol").let { if (it.isEmpty()) "" else " " + it.substringAfterLast('/') })
        return all.firstOrNull { it.name == name }?.run?.invoke(args) ?: error("Bilinmeyen araç: $name")
    }
}

/** Aktarıcı sunucudan iş çeker. */
object Link {
    val status = mutableStateOf("Kapalı")
    @Volatile private var base = ""
    private var thread: Thread? = null

    @Synchronized
    fun start(url: String) {
        base = if (url.startsWith("https://") && url.contains("/mcp/")) url.replace("/mcp/", "/app/") else ""
        if (base.isEmpty()) { show("Kapalı"); return }
        if (thread?.isAlive == true) return
        thread = Thread { loop() }.apply { isDaemon = true; start() }
    }

    private fun show(s: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post { if (status.value != s) { status.value = s; Floating.refresh() } }
    }

    private fun send(url: String, body: String): Int {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 60000
        c.readTimeout = 40000
        c.doOutput = true
        c.requestMethod = "POST"
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toByteArray()) }
        return c.responseCode
    }

    private fun loop() {
        var registered = ""
        var wait = 3000L
        while (base.isNotEmpty()) {
            val current = base
            try {
                if (registered != current) {
                    check(send("$current/tools", JSONObject().put("tools", Tools.describe()).toString()) == 204) { "kayıt" }
                    registered = current
                }
                val get = URL("$current/poll").openConnection() as HttpURLConnection
                get.connectTimeout = 60000
                get.readTimeout = 40000
                val code = get.responseCode
                check(code == 200 || code == 204) { "HTTP $code" }
                if (current != base) continue
                wait = 3000L
                show("Bağlı")
                if (code == 204) continue
                val job = JSONObject(get.inputStream.bufferedReader().readText())
                val reply = JSONObject().put("id", job.getString("id"))
                try {
                    check(current == base) { "Bağlantı kapatıldı" }
                    reply.put("text", Tools.run(job.getString("tool"), job.getJSONObject("args"))).put("ok", true)
                } catch (e: Exception) {
                    reply.put("text", e.message.toString()).put("ok", false)
                }
                send("$current/result", reply.toString())
            } catch (e: Exception) {
                if (current != base) continue
                show("Bağlanamadı: ${e.message ?: e.javaClass.simpleName}".replace(current, "sunucu"))
                registered = ""
                // Sunucuya ulaşılamadıkça denemeler seyrekleşir
                Thread.sleep(wait)
                wait = (wait * 2).coerceAtMost(60000L)
            }
        }
        show("Kapalı")
    }
}

/** Resmi ortadan kare keser, boyutlandırır, PNG verir (ezilmez). */
fun squarePng(src: android.graphics.Bitmap, size: Int): ByteArray {
    val side = minOf(src.width, src.height)
    val crop = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    val out = java.io.ByteArrayOutputStream()
    android.graphics.Bitmap.createScaledBitmap(crop, size, size, true).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}
