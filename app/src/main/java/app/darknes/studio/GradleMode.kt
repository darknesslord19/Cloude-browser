package app.darknes.studio

import android.app.ActivityManager
import java.io.File

/**
 * Kotlin, Compose, C/C++ ya da yeni Gradle isteyen projeler Studio'nun Linux'unda derlenir.
 * Kaynak telefonda (Store) durur, Claude oradan düzenler; derlemeden önce Linux'a eşitlenir.
 * Karşılaşılan bilinen engeller (Java sürümü, yansı adresleri, yeni android.jar) kendiliğinden giderilir.
 */
object GradleMode {
    fun isGradle(no: Int) = File(Store.dir(no), "gradle").isFile

    private fun projectDir(no: Int) = "/root/projects/%03d".format(no)

    /** Java + XML derleyicisinin yapamayacağı bir proje mi? */
    fun looks(root: File): Boolean {
        val builds = root.walkTopDown().onEnter { it.name != ".git" && it.name != "build" }
            .filter { it.name == "build.gradle" || it.name == "build.gradle.kts" || it.name.endsWith(".versions.toml") }
            .joinToString("\n") { it.readText() }
        val kotlin = root.walkTopDown().onEnter { it.name != ".git" && it.name != "build" }.any { it.extension == "kt" }
        return kotlin || Regex("kotlin|ksp|kapt|externalNativeBuild|cmake|compose", RegexOption.IGNORE_CASE).containsMatchIn(builds)
    }

    /** Depoyu Studio projesi olarak kopyalar; derleme Linux'ta yapılır. */
    fun import(root: File, repo: String): Project {
        val base = root.listFiles()?.singleOrNull()?.takeIf { it.isDirectory } ?: root
        val manifests = base.walkTopDown().onEnter { it.name != ".git" && it.name != "build" }
            .filter { it.name == "AndroidManifest.xml" && it.parentFile?.name == "main" && it.parentFile?.parentFile?.name == "src" }.toList()
        val app = manifests.map { it.parentFile!!.parentFile!!.parentFile!! }.firstOrNull { m ->
            listOf("build.gradle", "build.gradle.kts").any { File(m, it).takeIf(File::isFile)?.readText()?.contains("com.android.application") == true || File(m, it).takeIf(File::isFile)?.readText()?.contains("android.application") == true }
        }
        val gradle = app?.let { m -> listOf("build.gradle", "build.gradle.kts").map { File(m, it) }.firstOrNull { it.isFile }?.readText() }.orEmpty()
        val pkg = Regex("(?:applicationId|namespace)\\s*=?\\s*[\"']([a-z][a-z0-9_]*(?:\\.[a-z][a-z0-9_]*)+)[\"']").find(gradle)?.groupValues?.get(1).orEmpty()
        val project = Store.create(repo, pkg)
        Store.src(project.no).deleteRecursively()
        base.copyRecursively(Store.src(project.no), true) { _, _ -> kotlin.io.OnErrorAction.SKIP }
        File(Store.src(project.no), ".git").deleteRecursively()
        File(Store.dir(project.no), "gradle").writeText("1")
        return Store.get(project.no)!!
    }

    /** Kaynağı Linux'a eşitler; derleme çıktıları ve önbellek korunur. */
    private fun sync(no: Int) {
        val from = Store.src(no)
        val to = Linux.file(projectDir(no)).apply { mkdirs() }
        val keep = setOf("build", ".gradle", ".kotlin", ".cxx", "local.properties")
        from.walkTopDown().onEnter { it.name !in keep || it == from }.filter { it.isFile }.forEach { f ->
            val out = File(to, f.relativeTo(from).path)
            if (!out.isFile || out.length() != f.length() || out.lastModified() != f.lastModified()) {
                out.parentFile?.mkdirs()
                f.copyTo(out, true)
                out.setLastModified(f.lastModified())
            }
        }
        to.walkBottomUp().onEnter { it.name !in keep || it == to }.forEach { f ->
            val rel = f.relativeTo(to).path
            if (rel.isNotEmpty() && f.name !in keep && !File(from, rel).exists()) f.deleteRecursively()
        }
    }

    private fun heap(): String {
        val info = ActivityManager.MemoryInfo()
        App.context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        return if (info.totalMem >= 7L shl 30) "-Xmx3g" else "-Xmx1536m"
    }

    private fun ensureJdk(n: Int) = Linux.exec("""
        set -e
        if ! ls -d /usr/lib/jvm/java-$n-openjdk-* >/dev/null 2>&1; then
          export DEBIAN_FRONTEND=noninteractive
          apt-get update -qq && apt-get install -y -qq openjdk-$n-jdk-headless
        fi
    """.trimIndent(), 30)

    private fun jdk(n: Int) = "/usr/lib/jvm/java-$n-openjdk-" + (if (android.os.Build.SUPPORTED_ABIS.first().startsWith("arm64")) "arm64" else "amd64")

    private fun patchJar(jar: String) = Linux.exec("""
        set -e
        j='$jar'
        test -f "${'$'}j"
        [ -f "${'$'}j.orig" ] || cp "${'$'}j" "${'$'}j.orig"
        rm -rf /tmp/p34 && mkdir /tmp/p34 && cd /tmp/p34
        unzip -q /root/sdk/platforms/android-34/android.jar resources.arsc AndroidManifest.xml 'res/*'
        jar uf "${'$'}j" -C /tmp/p34 resources.arsc -C /tmp/p34 AndroidManifest.xml -C /tmp/p34 res
    """.trimIndent(), 5)

    fun build(no: Int): String {
        val p = Store.get(no) ?: error("Proje yok")
        check(Linux.installed()) { "Önce Linux'u kur (Ayarlar → Linux)" }
        check(Linux.file("/root/sdk/platforms/android-34/android.jar").isFile) { "Android SDK kurulu değil (linux_sdk)" }
        check(Builder.running.value == 0) { "Başka bir derleme sürüyor" }
        Store.save(p.copy(status = "Derleniyor", log = ""))
        Builder.running.value = no
        return Linux.start("Derleme #%03d".format(no)) {
            var result = "Hata"
            var note = ""
            try {
                Ops.stage(1)
                sync(no)
                val dir = projectDir(no)
                val wrapper = File(Linux.file(dir), "gradle/wrapper/gradle-wrapper.properties")
                val version = wrapper.takeIf { it.isFile }?.readText()?.let { Regex("gradle-(\\d+)").find(it)?.groupValues?.get(1)?.toInt() } ?: 8
                var java = if (version >= 9) 21 else 17
                val sources = Linux.file(dir).walkTopDown().onEnter { it.name != "build" && it.name != ".gradle" }
                    .filter { it.name.endsWith(".gradle") || it.name.endsWith(".kts") }.joinToString("\n") { it.readText() }
                Regex("(?:JavaLanguageVersion\\.of|jvmToolchain)\\(\\s*(\\d+)").findAll(sources).forEach { java = maxOf(java, it.groupValues[1].toInt().coerceAtMost(25)) }
                ensureJdk(java)
                var attempt = 0
                while (true) {
                    attempt++
                    try {
                        Linux.exec("""
                            set -e
                            cd $dir
                            mkdir -p /root/.gradle
                            printf 'android.aapt2FromMavenOverride=/opt/aapt2\norg.gradle.jvmargs=${heap()} -Dfile.encoding=UTF-8\norg.gradle.configuration-cache=false\nandroid.builder.sdkDownload=true\norg.gradle.java.installations.auto-download=false\n' > /root/.gradle/gradle.properties
                            echo "sdk.dir=/root/sdk" > local.properties
                            export JAVA_HOME=${jdk(java)}
                            if [ -f gradle/wrapper/gradle-wrapper.properties ]; then
                              sed -i -E 's#^(distributionUrl=).*/(gradle-[0-9][^/]*-(bin|all)\.zip)${'$'}#\1https\\://services.gradle.org/distributions/\2#' gradle/wrapper/gradle-wrapper.properties
                              chmod +x gradlew
                              ./gradlew assembleDebug --console=plain --no-daemon
                            else
                              gradle assembleDebug --console=plain --no-daemon
                            fi
                        """.trimIndent(), 90)
                        break
                    } catch (e: Exception) {
                        val tail = Linux.tail(30000)
                        check(attempt < 4) { e.message.orEmpty() }
                        val jar = Regex("failed to load include path (\\S+android\\.jar)").find(tail)?.groupValues?.get(1)
                        val tool = Regex("toolchain matching the requirements \\(\\{languageVersion=(\\d+)").find(tail)?.groupValues?.get(1)?.toInt()
                        when {
                            jar != null -> { Linux.log("Otomatik düzeltme: $jar yeni biçimdeydi, kaynak tablosu değiştiriliyor"); patchJar(jar) }
                            tool != null && tool != java -> { Linux.log("Otomatik düzeltme: Java $tool kuruluyor"); java = tool; ensureJdk(tool) }
                            else -> throw e
                        }
                    }
                }
                val apk = Linux.file(dir).walkTopDown().onEnter { it.name != "intermediates" && it.name != "tmp" && it.name != ".gradle" }
                    .filter { it.extension == "apk" && it.parentFile.path.endsWith("build/outputs/apk/debug") && "androidTest" !in it.name }
                    .maxByOrNull { it.length() } ?: error("APK bulunamadı")
                apk.copyTo(Store.apk(no), true)
                note = "Tamam: %.1f MB".format(apk.length() / 1048576.0)
                result = "Başarılı"
            } catch (e: Throwable) {
                note = Linux.tail(6000).ifBlank { e.message.orEmpty() }
                throw e
            } finally {
                Store.get(no)?.let { Store.save(it.copy(status = result, log = note.takeLast(12000), build = if (result == "Başarılı") it.build + 1 else it.build)) }
                android.os.Handler(android.os.Looper.getMainLooper()).post { Builder.running.value = 0 }
                Ops.stage(if (result == "Başarılı") 2 else 1, result != "Başarılı")
                if (result == "Başarılı") Ops.built(no)
            }
        }
    }
}
