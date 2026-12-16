package app.darknes.studio

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Uygulamanın içindeki derleyiciyi gerçek Android üzerinde dener. */
@RunWith(AndroidJUnit4::class)
class BuildTest {
    private fun build(p: Project, outName: String) {
        Builder.run(p.no)
        val result = Store.get(p.no)!!
        assertEquals(result.log, "Başarılı", result.status)
        val out = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), outName)
        Store.apk(p.no).copyTo(out, overwrite = true)
    }

    @Test
    fun plainProject() = build(Store.create("Deneme", "app.darknes.test1"), "plain.apk")

    @Test
    fun projectWithLibraries() {
        val p = Store.create("Kutuphaneli", "app.darknes.test2")
        Store.addLibrary(p.no, "com.google.code.gson:gson:2.11.0")
        Store.addLibrary(p.no, "com.squareup.okhttp3:okhttp:4.12.0")
        Store.addLibrary(p.no, "com.google.android.material:material:1.11.0")
        Store.addLibrary(p.no, "androidx.appcompat:appcompat:1.6.1")
        Store.write(p.no, "java/app/darknes/test2/MainActivity.java", """package app.darknes.test2;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.gson.Gson;
import okhttp3.OkHttpClient;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        MaterialButton button = new MaterialButton(this);
        button.setText(new Gson().toJson(new int[]{1, 2}) + new OkHttpClient().connectTimeoutMillis());
        setContentView(button);
        Runnable r = () -> button.setEnabled(true);
        r.run();
    }
}
""", "test")
        val manifest = Store.read(p.no, "AndroidManifest.xml")
        Store.write(p.no, "AndroidManifest.xml", manifest.replace("@android:style/Theme.Material.Light.NoActionBar", "@style/Theme.MaterialComponents.DayNight.NoActionBar"), "test")
        build(p, "libs.apk")
    }

    @Test
    fun projectWithMediaLibraries() {
        val p = Store.create("Medya", "app.darknes.test4")
        listOf(
            "androidx.media3:media3-exoplayer:1.3.1", "androidx.media3:media3-exoplayer-hls:1.3.1",
            "androidx.media3:media3-exoplayer-dash:1.3.1", "androidx.media3:media3-ui:1.3.1",
            "androidx.recyclerview:recyclerview:1.3.2", "com.github.bumptech.glide:glide:4.16.0"
        ).forEach { Store.addLibrary(p.no, it) }
        Store.write(p.no, "java/app/darknes/test4/MainActivity.java", """package app.darknes.test4;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ImageView;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        PlayerView view = new PlayerView(this);
        ExoPlayer player = new ExoPlayer.Builder(this).build();
        view.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri("https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"));
        player.prepare();
        player.play();
        new RecyclerView(this).setLayoutManager(new LinearLayoutManager(this));
        Glide.with(this).load("https://example.invalid/x.png").into(new ImageView(this));
        setContentView(view);
    }
}
""", "test")
        build(p, "media.apk")
    }

    @Test
    fun importedFromGitHub() {
        val p = Import.run("https://github.com/darknesslord19/Sparky-browser")
        assertEquals("com.darkness.sparkybrowser.studio", p.pkg)
        build(p, "sparky.apk")
    }

    @Test
    fun importedTermux() {
        val test = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val native = java.io.File(App.context.cacheDir, "native.zip")
        test.context.assets.open("native.zip").use { i -> native.outputStream().use(i::copyTo) }
        val p = Import.run("https://github.com/darknesslord19/Termuxxx/tree/sahra-ui", native)
        assertEquals("com.termux", p.pkg)
        build(p, "termux.apk")
    }

    @Test
    fun errorsAreReported() {
        val p = Store.create("Hatali", "app.darknes.test3")
        val path = "java/app/darknes/test3/MainActivity.java"
        Store.write(p.no, path, Store.read(p.no, path).replace("setContentView(R.layout.main);", "setContentView(R.layout.main)"), "test")
        Builder.run(p.no)
        assertEquals("Hata", Store.get(p.no)!!.status)
        assertEquals(path, Builder.problems.getValue(p.no).first { it.error }.path)
    }
}
