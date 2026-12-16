package app.darknes.studio

import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Hakkında sayfası (assets/hakkinda.html). Yalnız bu yerel sayfa açılır; bağlantılar dışarıda açılır. */
@Composable
fun About(onBack: () -> Unit) = Dialog(onBack, DialogProperties(usePlatformDefaultWidth = false)) {
    Box(Modifier.fillMaxSize().background(Color(0xFF110E0B))) {
        AndroidView({ context ->
            WebView(context).apply {
                setBackgroundColor(0xFF110E0B.toInt())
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
                loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
            }
        }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
    }
}
