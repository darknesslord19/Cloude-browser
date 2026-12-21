package app.darknes.studio

import android.os.Build
import android.system.Os
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Studio'nun içindeki Linux (Ubuntu + proot). Root gerektirmez.
 * İndirilen programların çalışabilmesi için uygulama targetSdk 28 hedefler.
 */
object Linux {
    private const val RELEASES = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"

    private val home get() = File(App.context.filesDir, "linux").apply { mkdirs() }
    val rootfs get() = File(home, "rootfs")
    private val log get() = File(home, "son.log")
    private val native get() = App.context.applicationInfo.nativeLibraryDir

    @Volatile var running: String? = null
        private set
    @Volatile var lastExit: Int? = null
        private set

    fun installed() = File(home, "kuruldu").isFile

    private fun process(command: List<String>): ProcessBuilder {
        val lib = File(home, "lib").apply { mkdirs() }
        val talloc = File(lib, "libtalloc.so.2")
        // Uygulama güncellenince kütüphane klasörü değişir, bağ her seferinde yenilenir
        talloc.delete()
        Os.symlink("$native/libtalloc.so", talloc.path)
        return ProcessBuilder(command).redirectErrorStream(true).apply {
            environment()["LD_LIBRARY_PATH"] = "${lib.path}:$native"
            environment()["PROOT_LOADER"] = "$native/libproot-loader.so"
            environment()["PROOT_TMP_DIR"] = File(home, "tmp").apply { mkdirs() }.path
        }
    }

    private fun inside(script: String): List<String> {
        val binds = listOf("/dev", "/proc", "/sys", "/system", "/apex", "/linkerconfig/ld.config.txt", "$native:/studio")
            .filter { File(it.substringBefore(':')).exists() }.flatMap { listOf("-b", it) }
        return listOf("$native/libproot.so", "--kill-on-exit", "--link2symlink", "-0", "-r", rootfs.path) + binds +
            listOf("-w", "/root", "/usr/bin/env", "-i", "HOME=/root", "LANG=C.UTF-8", "TMPDIR=/tmp", "TERM=dumb",
                "ANDROID_HOME=/root/sdk", "PATH=/opt/gradle-$GRADLE_VERSION/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin", "/bin/bash", "-c", script)
    }

    /** Bitene kadar bekler; çıktı günlüğe eklenir. */
    private fun await(command: List<String>, minutes: Long) {
        val p = process(command).redirectOutput(ProcessBuilder.Redirect.appendTo(log)).start()
        if (!p.waitFor(minutes, TimeUnit.MINUTES)) {
            p.destroyForcibly()
            error("Süre doldu ($minutes dk)")
        }
        val code = p.exitValue()
        lastExit = code
        check(code == 0) { "Komut $code koduyla bitti:\n" + tail(2000) }
    }

    fun exec(script: String, minutes: Long = 30) {
        check(installed()) { "Linux kurulu değil" }
        await(inside(script), minutes)
    }

    fun log(line: String) { log.appendText("\n$line\n") }

    fun tail(chars: Int = 6000): String {
        if (!log.isFile) return ""
        java.io.RandomAccessFile(log, "r").use { f ->
            f.seek(maxOf(0, f.length() - chars * 2))
            return ByteArray((f.length() - f.filePointer).toInt()).also(f::readFully).decodeToString().takeLast(chars)
        }
    }

    /** Uzun işi arka planda yürütür; aynı anda tek iş. */
    @Synchronized
    fun start(title: String, work: () -> Unit): String {
        check(running == null) { "Linux meşgul: $running" }
        running = title
        lastExit = null
        log.writeText("== $title\n")
        Thread {
            Ops.step("Linux: $title")
            try {
                work()
                log.appendText("\n== Bitti\n")
                Ops.done("Linux: $title bitti", "happy")
            } catch (e: Throwable) {
                log.appendText("\n== Hata: ${e.message}\n")
                if (lastExit == null) lastExit = -1
                Ops.done("Linux: $title başarısız", "sad")
            } finally {
                running = null
            }
        }.start()
        return "Başladı: $title. Durumu linux_durum ile sor."
    }

    /** Ubuntu'yu indirir, açar ve derleme için gerekenleri kurar. */
    fun install() {
        if (!installed()) {
            rootfs.deleteRecursively()
            rootfs.mkdirs()
            val arch = if (Build.SUPPORTED_ABIS.first().startsWith("arm64")) "arm64" else "amd64"
            val sums = URL(RELEASES + "SHA256SUMS").readText()
            val (sum, name) = Regex("([0-9a-f]{64}) \\*?(ubuntu-base-24\\.04(?:\\.\\d+)?-base-$arch\\.tar\\.gz)").findAll(sums)
                .map { it.groupValues[1] to it.groupValues[2] }.lastOrNull() ?: error("Ubuntu paketi bulunamadı")
            val archive = File(home, name)
            log.appendText("İndiriliyor: $name\n")
            download(RELEASES + name, archive)
            val actual = MessageDigest.getInstance("SHA-256").run {
                archive.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; update(b, 0, n) } }
                digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
            }
            check(actual == sum) { "İndirilen dosya bozuk" }
            log.appendText("Açılıyor\n")
            // Android sabit bağa izin vermez; proot bunları sembolik bağa çevirir
            await(listOf("$native/libproot.so", "--link2symlink", "-0", "/system/bin/tar", "-xzf", archive.path, "-C", rootfs.path, "--exclude=dev"), 20)
            archive.delete()
            File(rootfs, "etc/resolv.conf").apply { delete() }.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
            File(rootfs, "etc/hosts").writeText("127.0.0.1 localhost\n")
            File(rootfs, "etc/apt/apt.conf.d/99studio").writeText("APT::Sandbox::User \"root\";\n")
            File(home, "kuruldu").writeText(name)
        }
        exec("export DEBIAN_FRONTEND=noninteractive; apt-get update && apt-get install -y --no-install-recommends openjdk-17-jdk-headless ca-certificates ca-certificates-java unzip curl && java -version", 60)
        exec(GRADLE, 30)
        // Maven'deki aapt2 yalnız x86 içindir; Studio'nunki kullanılır (AGP dosya adının "aapt2" olmasını ister)
        exec("ln -sfn /studio/libaapt2.so /opt/aapt2 && /opt/aapt2 version && mkdir -p /root/.gradle && " +
            "echo 'android.aapt2FromMavenOverride=/opt/aapt2' > /root/.gradle/gradle.properties", 5)
    }

    private const val GRADLE_VERSION = "8.9"

    /** Gradle'ı resmi adresinden indirir, SHA-256 özetini doğrular. */
    private val GRADLE get() = """
        set -e
        if [ ! -x /opt/gradle-$GRADLE_VERSION/bin/gradle ]; then
          cd /tmp
          url=https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip
          curl -fsSL -o gradle.zip ${'$'}url
          echo "${'$'}(curl -fsSL ${'$'}url.sha256)  gradle.zip" | sha256sum -c -
          unzip -q -o gradle.zip -d /opt && rm gradle.zip
        fi
        /opt/gradle-$GRADLE_VERSION/bin/gradle --version
    """.trimIndent()

    /**
     * Android SDK'sını Google'dan indirir. [accept] yalnız kullanıcı Google'ın lisansını kabul ettiyse true olur;
     * false iken daha önce kabul edilmiş lisans dosyaları yoksa sdkmanager kurmaz.
     */
    fun installSdk(accept: Boolean) {
        val tools = "/root/sdk/cmdline-tools/latest/bin/sdkmanager"
        exec("""
            set -e
            if [ ! -x $tools ]; then
              mkdir -p /root/sdk/cmdline-tools && cd /tmp
              curl -fsSL -o tools.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
              rm -rf cmdline-tools && unzip -q tools.zip && rm tools.zip
              rm -rf /root/sdk/cmdline-tools/latest && mv cmdline-tools /root/sdk/cmdline-tools/latest
            fi
        """.trimIndent(), 20)
        if (accept) exec("yes | $tools --licenses > /dev/null", 10)
        exec("$tools 'platforms;android-34' 'build-tools;34.0.0' < /dev/null && test -f /root/sdk/platforms/android-34/android.jar", 40)
    }

    /** Linux içindeki bir dosyanın telefondaki karşılığı; Linux klasörünün dışına çıkamaz. */
    fun file(path: String): File {
        val f = File(rootfs, path.removePrefix("/"))
        require(f.canonicalPath.startsWith(rootfs.canonicalPath + File.separator)) { "Geçersiz yol" }
        return f
    }

    private fun download(url: String, out: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 30000
        c.readTimeout = 120000
        try {
            check(c.responseCode == 200) { "İndirilemedi (${c.responseCode}): $url" }
            c.inputStream.use { i -> out.outputStream().use(i::copyTo) }
        } finally {
            c.disconnect()
        }
    }
}
