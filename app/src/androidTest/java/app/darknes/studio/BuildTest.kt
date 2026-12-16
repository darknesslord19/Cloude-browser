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
    fun errorsAreReported() {
        val p = Store.create("Hatali", "app.darknes.test3")
        val path = "java/app/darknes/test3/MainActivity.java"
        Store.write(p.no, path, Store.read(p.no, path).replace("setContentView(R.layout.main);", "setContentView(R.layout.main)"), "test")
        Builder.run(p.no)
        assertEquals("Hata", Store.get(p.no)!!.status)
        assertEquals(path, Builder.problems.getValue(p.no).first { it.error }.path)
    }
}
