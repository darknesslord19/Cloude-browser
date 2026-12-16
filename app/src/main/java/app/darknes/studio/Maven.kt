package app.darknes.studio

import org.w3c.dom.Element
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

class Lib(val name: String, val about: String, val coordinate: String, val small: Boolean = false)

/** Maven'dan kütüphane indirir; bağımlılıklarını da çözer. Küçükler APK ile birlikte gelir. */
object Maven {
    val catalog = listOf(
        Lib("Gson", "JSON okuma/yazma", "com.google.code.gson:gson:2.11.0", true),
        Lib("Jsoup", "Web sayfası ayrıştırma", "org.jsoup:jsoup:1.18.1", true),
        Lib("OkHttp", "Hızlı HTTP istemcisi", "com.squareup.okhttp3:okhttp:4.12.0", true),
        Lib("ZXing", "QR ve barkod", "com.google.zxing:core:3.5.3", true),
        Lib("NanoHTTPD", "Küçük web sunucu", "org.nanohttpd:nanohttpd:2.3.1", true),
        Lib("AppCompat", "Uyumlu Activity ve temalar", "androidx.appcompat:appcompat:1.6.1"),
        Lib("Material", "Material tasarım bileşenleri", "com.google.android.material:material:1.11.0"),
        Lib("RecyclerView", "Hızlı listeler", "androidx.recyclerview:recyclerview:1.3.2"),
        Lib("CardView", "Kart görünümü", "androidx.cardview:cardview:1.0.0"),
        Lib("ConstraintLayout", "Esnek ekran düzeni", "androidx.constraintlayout:constraintlayout:2.1.4"),
        Lib("SwipeRefresh", "Çekip yenileme", "androidx.swiperefreshlayout:swiperefreshlayout:1.1.0"),
        Lib("ViewPager2", "Kaydırmalı sayfalar", "androidx.viewpager2:viewpager2:1.0.0"),
        Lib("Glide", "Resim yükleme", "com.github.bumptech.glide:glide:4.16.0"),
        Lib("Lottie", "Animasyon oynatma", "com.airbnb.android:lottie:6.4.0"),
        Lib("Media3 ExoPlayer", "Video ve canlı yayın", "androidx.media3:media3-exoplayer:1.3.1"),
        Lib("Media3 HLS", "m3u8 desteği", "androidx.media3:media3-exoplayer-hls:1.3.1"),
        Lib("Media3 Arayüz", "Oynatıcı düğmeleri", "androidx.media3:media3-ui:1.3.1"),
        Lib("Retrofit", "REST API istemcisi", "com.squareup.retrofit2:retrofit:2.11.0"),
        Lib("Core", "Temel AndroidX araçları", "androidx.core:core:1.12.0"),
        Lib("Fragment", "Parçalı ekranlar", "androidx.fragment:fragment:1.6.2"),
        Lib("DrawerLayout", "Yan menü", "androidx.drawerlayout:drawerlayout:1.2.0"),
        Lib("CoordinatorLayout", "Kayan başlık düzeni", "androidx.coordinatorlayout:coordinatorlayout:1.2.0"),
        Lib("Preference", "Ayar ekranları", "androidx.preference:preference:1.2.1"),
        Lib("Browser", "Chrome sekmesi açma", "androidx.browser:browser:1.7.0"),
        Lib("WebKit", "Gelişmiş WebView", "androidx.webkit:webkit:1.10.0"),
        Lib("WorkManager", "Arka plan görevleri", "androidx.work:work-runtime:2.9.0"),
        Lib("Media", "Bildirimden oynatıcı kontrolü", "androidx.media:media:1.7.0"),
        Lib("Media3 DASH", "mpd yayın desteği", "androidx.media3:media3-exoplayer-dash:1.3.1"),
        Lib("Biometric", "Parmak izi ile giriş", "androidx.biometric:biometric:1.1.0"),
        Lib("Volley", "Basit ağ istekleri", "com.android.volley:volley:1.2.1"),
        Lib("Retrofit Gson", "Retrofit için JSON", "com.squareup.retrofit2:converter-gson:2.11.0"),
        Lib("WebSocket", "Canlı bağlantı", "org.java-websocket:Java-WebSocket:1.5.6"),
        Lib("Picasso", "Resim yükleme", "com.squareup.picasso:picasso:2.8"),
        Lib("CircleImageView", "Yuvarlak resim", "de.hdodenhof:circleimageview:3.1.0"),
        Lib("PhotoView", "Yakınlaştırılabilir resim", "com.github.chrisbanes:PhotoView:2.3.0"),
        Lib("MPAndroidChart", "Grafikler", "com.github.PhilJay:MPAndroidChart:v3.1.0"),
        Lib("QR Tarayıcı", "Kamerayla barkod okuma", "com.journeyapps:zxing-android-embedded:4.3.0"),
        Lib("Commons Lang", "Metin ve sayı araçları", "org.apache.commons:commons-lang3:3.14.0"),
        Lib("Commons IO", "Dosya araçları", "commons-io:commons-io:2.16.1"),
        Lib("Guava", "Google Java araçları", "com.google.guava:guava:33.2.0-android"),
        Lib("Zip4j", "Şifreli zip", "net.lingala.zip4j:zip4j:2.11.5"),
        Lib("JSch", "SSH ve SFTP", "com.github.mwiede:jsch:0.2.17"),
    )

    private val repos = listOf("https://dl.google.com/dl/android/maven2", "https://repo1.maven.org/maven2", "https://jitpack.io")
    private val rule = Regex("[\\w.-]+:[\\w.-]+:[\\w.+-]+")
    fun valid(c: String) = rule.matches(c)

    private fun root() = File(App.context.filesDir, "maven").apply { mkdirs() }
    private fun marker(c: String) = File(root(), "set/" + c.replace(':', '_'))

    fun ready(c: String) = bundled(c) || marker(c).let { m -> m.exists() && m.readLines().all { File(root(), it).exists() } }
    fun bundled(c: String) = catalog.any { it.small && it.coordinate == c }

    /** Kütüphanenin (ve bağımlılıklarının) jar/aar dosyaları; eksikse indirir. */
    fun files(coordinates: List<String>): List<File> {
        coordinates.filterNot(::bundled).forEach(::download)
        val all = ArrayList(coordinates.flatMap { c -> if (bundled(c)) bundledFiles(c) else listed(c) })
        var (picked, versions) = newest(all)
        for (round in 1..3) {
            // Gradle gibi: bu ailelerin parçaları aynı sürümde olmazsa aynı sınıf iki kez çıkar
            val newestOf = versions.entries.groupBy({ it.key.substringBefore(':') }, { it.value })
                .mapValues { (_, list) -> list.reduce { a, b -> if (newer(b, a)) b else a } }
            val behind = versions.filter { (key, v) -> key.substringBefore(':') in families && newer(newestOf.getValue(key.substringBefore(':')), v) }
                .map { (key, _) -> "$key:${newestOf.getValue(key.substringBefore(':'))}" }
            if (behind.isEmpty()) break
            behind.forEach { c -> runCatching { download(c); all.addAll(listed(c)) } }
            newest(all).let { picked = it.first; versions = it.second }
        }
        // kotlin-stdlib 1.8+ jdk7/jdk8 paketlerini içinde taşır
        if (versions["org.jetbrains.kotlin:kotlin-stdlib"]?.let { newer(it, "1.8") } == true) { picked.remove("org.jetbrains.kotlin:kotlin-stdlib-jdk7"); picked.remove("org.jetbrains.kotlin:kotlin-stdlib-jdk8") }
        // Guava, ListenableFuture sınıfını zaten içerir; ayrı paketi kalırsa d8 "defined multiple times" der
        if ("com.google.guava:guava" in picked) picked.remove("com.google.guava:listenablefuture")
        return picked.values.toList()
    }

    /** APK ile gelen jar'ların grup adları; indirilenlerle aynı kütüphane sayılsın diye. */
    private val bundledGroups = mapOf(
        "gson" to "com.google.code.gson", "jsoup" to "org.jsoup", "okhttp" to "com.squareup.okhttp3",
        "okio" to "com.squareup.okio", "kotlin-stdlib" to "org.jetbrains.kotlin", "annotations" to "org.jetbrains",
        "core" to "com.google.zxing", "nanohttpd" to "org.nanohttpd",
    )

    private fun identity(f: File, artifact: String): String {
        val downloaded = File(root(), "repo").path + File.separator
        // "-jvm" eki korunur: annotation (boş çatı) ile annotation-jvm (asıl sınıflar) ayrı dosyalardır
        val group = if (f.path.startsWith(downloaded))
            f.parentFile!!.parentFile!!.parentFile!!.path.removePrefix(downloaded).replace(File.separatorChar, '.')
        else bundledGroups[artifact.removeSuffix("-jvm")].orEmpty()
        return "$group:$artifact"
    }

    private val families = setOf("androidx.activity", "androidx.fragment", "androidx.lifecycle", "androidx.savedstate", "androidx.collection")

    private fun listed(c: String) = marker(c).readLines().map { File(root(), it) }

    /** Aynı kütüphanenin birden çok sürümünden en yenisi kalır. */
    private fun newest(all: List<File>): Pair<LinkedHashMap<String, File>, HashMap<String, String>> {
        val picked = LinkedHashMap<String, File>()
        val versions = HashMap<String, String>()
        all.forEach { f ->
            val stem = f.name.substringBeforeLast('.')
            val cut = Regex("-(?=\\d)").findAll(stem).lastOrNull()?.range?.first ?: stem.length
            val artifact = stem.substring(0, cut)
            val version = stem.substring(cut).removePrefix("-")
            // Ad tek başına yetmez: androidx "core" ile markwon "core" ayrı kütüphanelerdir
            val key = identity(f, artifact)
            if (key !in picked || newer(version, versions.getValue(key))) { picked[key] = f; versions[key] = version }
        }
        return picked to versions
    }

    private val small = mapOf(
        "com.google.code.gson:gson" to listOf("gson"),
        "org.jsoup:jsoup" to listOf("jsoup"),
        "com.squareup.okhttp3:okhttp" to listOf("okhttp", "okio", "kotlin-stdlib", "annotations"),
        "com.google.zxing:core" to listOf("core"),
        "org.nanohttpd:nanohttpd" to listOf("nanohttpd"),
    )

    private fun bundledFiles(c: String): List<File> {
        val dir = File(root(), "bundled").apply { mkdirs() }
        val assets = App.context.assets
        val wanted = small.getValue(c.substringBeforeLast(':'))
        return assets.list("libs").orEmpty().filter { name ->
            wanted.any { w -> Regex(Regex.escape(w) + "(-jvm)?-\\d.*\\.jar").matches(name) }
        }.map { name ->
            File(dir, name).also { f -> if (!f.exists()) assets.open("libs/$name").use { i -> f.outputStream().use(i::copyTo) } }
        }
    }

    fun newer(a: String, b: String): Boolean {
        val x = a.split('.', '-')
        val y = b.split('.', '-')
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrNull(i); val q = y.getOrNull(i)
            if (p == q) continue
            val m = p?.toIntOrNull(); val n = q?.toIntOrNull()
            return when {
                m != null && n != null -> m > n
                p == null -> q?.toIntOrNull() == null // 1.0 > 1.0-beta
                q == null -> m != null
                m != null -> true
                n != null -> false
                else -> p > q
            }
        }
        return false
    }

    private class Dep(val group: String, val name: String, val version: String)

    @Synchronized
    fun download(coordinate: String) {
        if (ready(coordinate)) return
        require(valid(coordinate)) { "Biçim: grup:ad:sürüm" }
        val (g, a, v) = coordinate.split(':')
        val chosen = LinkedHashMap<String, Dep>()
        val queue = ArrayDeque(listOf(Dep(g, a, v)))
        val poms = HashMap<String, Pom>()
        while (queue.isNotEmpty()) {
            val d = queue.removeFirst()
            val key = "${d.group}:${d.name}"
            if (d.name == "listenablefuture" && d.version.startsWith("9999")) continue
            val old = chosen[key]
            if (old != null && !newer(d.version, old.version)) continue
            chosen[key] = d
            Ops.step("Kütüphane çözülüyor: ${d.name}")
            val pom = pom(d.group, d.name, d.version, poms)
            queue.addAll(pom.deps())
        }
        val paths = ArrayList<String>()
        chosen.values.forEachIndexed { i, d ->
            val pom = pom(d.group, d.name, d.version, poms)
            if (pom.packaging == "pom") return@forEachIndexed
            val ext = if (pom.packaging == "aar") "aar" else "jar"
            val base = "${d.group.replace('.', '/')}/${d.name}/${d.version}/${d.name}-${d.version}"
            val rel = "repo/$base.$ext"
            val file = File(root(), rel)
            if (!file.exists()) {
                Ops.step("İndiriliyor ${i + 1}/${chosen.size}: ${d.name}")
                fetch("$base.$ext", file)
                ZipFile(file).close()
            }
            paths.add(rel)
        }
        marker(coordinate).apply { parentFile?.mkdirs() }.writeText(paths.joinToString("\n"))
        Ops.done("$a indirildi (${paths.size} parça)", "happy")
    }

    private fun fetch(path: String, to: File) {
        to.parentFile?.mkdirs()
        var last = "bulunamadı"
        for (repo in repos) {
            val c = URL("$repo/$path").openConnection() as HttpURLConnection
            c.connectTimeout = 30000
            c.readTimeout = 60000
            try {
                if (c.responseCode != 200) { last = "HTTP ${c.responseCode}"; continue }
                val part = File(to.path + ".part")
                c.inputStream.use { i -> part.outputStream().use(i::copyTo) }
                check(part.renameTo(to)) { "Dosya yazılamadı" }
                return
            } finally {
                c.disconnect()
            }
        }
        error("İndirilemedi ($last): ${path.substringAfterLast('/')}")
    }

    private class Pom(val packaging: String, val props: Map<String, String>, val managed: Map<String, String>, val raw: List<Element>) {
        fun resolve(s: String): String {
            var out = s
            repeat(5) { out = Regex("\\$\\{([^}]+)\\}").replace(out) { props[it.groupValues[1]] ?: it.value } }
            return out
        }

        fun deps() = raw.mapNotNull { e ->
            val scope = e.text("scope") ?: "compile"
            if (scope != "compile" && scope != "runtime") return@mapNotNull null
            if (e.text("optional") == "true") return@mapNotNull null
            val g = resolve(e.text("groupId").orEmpty())
            val a = resolve(e.text("artifactId").orEmpty())
            var v = resolve(e.text("version") ?: managed["$g:$a"] ?: return@mapNotNull null)
            v = v.trim('[', ']', '(', ')').substringBefore(',')
            Dep(g, a, v)
        }
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == tag }

    private fun Element.text(tag: String) = children(tag).firstOrNull()?.textContent?.trim()

    private fun pom(g: String, a: String, v: String, cache: HashMap<String, Pom>): Pom {
        val key = "$g:$a:$v"
        cache[key]?.let { return it }
        val path = "${g.replace('.', '/')}/$a/$v/$a-$v.pom"
        val file = File(root(), "repo/$path")
        if (!file.exists()) fetch(path, file)
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val parent = root.children("parent").firstOrNull()?.let {
            pom(it.text("groupId")!!, it.text("artifactId")!!, it.text("version")!!, cache)
        }
        val props = HashMap(parent?.props.orEmpty())
        root.children("properties").firstOrNull()?.let { p ->
            (0 until p.childNodes.length).mapNotNull { p.childNodes.item(it) as? Element }.forEach { props[it.tagName] = it.textContent.trim() }
        }
        props["project.version"] = v; props["version"] = v; props["pom.version"] = v
        props["project.groupId"] = g
        val managed = HashMap(parent?.managed.orEmpty())
        val deps = root.children("dependencies").firstOrNull()?.children("dependency").orEmpty()
        val result = Pom(root.text("packaging") ?: "jar", props, managed, deps)
        root.children("dependencyManagement").firstOrNull()?.children("dependencies")?.firstOrNull()?.children("dependency")?.forEach {
            val mg = result.resolve(it.text("groupId").orEmpty())
            val ma = result.resolve(it.text("artifactId").orEmpty())
            managed["$mg:$ma"] = result.resolve(it.text("version").orEmpty())
        }
        cache[key] = result
        return result
    }
}
