package app.darknes.studio

import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Sayfanın kendi dış çerçevesi pencerede kaldırılır. */
private const val POPUP = "body{padding:0;min-height:0;background:#1C1713}" +
    ".about-container{border:0;border-radius:0;box-shadow:none;max-width:none}"

/** Hakkında penceresi (assets/hakkinda.html). Yalnız bu yerel sayfa açılır; bağlantılar dışarıda açılır. */
@Composable
fun About(onBack: () -> Unit) = Dialog(onBack, DialogProperties(usePlatformDefaultWidth = false)) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.82f).clip(shape).background(Color(0xFF1C1713)).border(1.dp, Color(0xFF3E3328), shape)) {
        AndroidView({ context ->
            WebView(context).apply {
                setBackgroundColor(0xFF1C1713.toInt())
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.url.scheme == "https") runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(request.url.toString())))
                        }
                        return true
                    }
                }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun back() { post { onBack() } }
                }, "Studio")
                val html = context.assets.open("hakkinda.html").use { it.readBytes().decodeToString() }
                    .replace("{{SURUM}}", BuildConfig.VERSION_NAME)
                    .replace("</head>", "<style>$POPUP</style></head>")
                loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
            }
        }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
    }
}
