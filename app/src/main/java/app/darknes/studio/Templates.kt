package app.darknes.studio

/** Yeni proje iskeleti (Java + XML, sketchware gibi). */
object Templates {
    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"")

    fun strings(p: Project) = "<resources>\n    <string name=\"app_name\">${xml(p.name)}</string>\n</resources>\n"

    fun icon(p: Project): String {
        val color = "#%06X".format(p.color and 0xFFFFFF)
        return """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="$color" android:pathData="M0,0h108v108h-108z" />
    <path android:strokeColor="#FFFFFF" android:strokeWidth="8" android:strokeLineCap="round" android:pathData="M38,40L26,54L38,68M70,40L82,54L70,68" />
</vector>
"""
    }

    fun files(p: Project): Map<String, String> = mapOf(
        "AndroidManifest.xml" to """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="${p.pkg}">

    <application
        android:icon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""",
        "java/${p.pkg.replace('.', '/')}/MainActivity.java" to """package ${p.pkg};

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);
        final TextView title = findViewById(R.id.title);
        findViewById(R.id.button).setOnClickListener(v ->
                Toast.makeText(this, title.getText(), Toast.LENGTH_SHORT).show());
    }
}
""",
        "res/layout/main.xml" to """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center"
    android:orientation="vertical">

    <TextView
        android:id="@+id/title"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/app_name"
        android:textSize="24sp" />

    <Button
        android:id="@+id/button"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginTop="16dp"
        android:text="Merhaba" />
</LinearLayout>
""",
        "res/values/strings.xml" to strings(p),
        "res/drawable/ic_launcher.xml" to icon(p),
    )
}
