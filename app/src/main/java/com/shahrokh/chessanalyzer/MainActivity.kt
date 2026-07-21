package com.shahrokh.chessanalyzer

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

/**
 * Thin WebView shell. All UI and chess logic live in assets/index.html.
 *
 * The page is loaded straight from file:///android_asset/ (deliberately NOT via
 * WebViewAssetLoader, which misbehaves on some OEM WebView builds). Stockfish
 * runs as a child process and its UCI lines are forwarded to the page through
 * window.__engineLine(line).
 */
class MainActivity : Activity() {

    private lateinit var webView: WebView
    private var engine: StockfishEngine? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        webView.setBackgroundColor(0xFF262421.toInt())

        val s: WebSettings = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = true
        s.allowContentAccess = true
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.mediaPlaybackRequiresUserGesture = false
        s.textZoom = 100 // ignore OS font scale so the board layout stays stable

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                android.util.Log.d("ChessAnalyzerJS", "${msg.message()} @${msg.lineNumber()}")
                return true
            }
        }

        engine = StockfishEngine(this) { line -> postEngineLine(line) }
        webView.addJavascriptInterface(NativeEngineBridge(engine!!), "NativeEngine")

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
    }

    /** Delivers one UCI output line to the page as window.__engineLine(line). */
    private fun postEngineLine(line: String) {
        runOnUiThread {
            if (isDestroyed || isFinishing) return@runOnUiThread
            val js = "window.__engineLine && window.__engineLine(" + JSONObject.quote(line) + ")"
            webView.evaluateJavascript(js, null)
        }
    }

    override fun onDestroy() {
        engine?.shutdown()
        engine = null
        webView.destroy()
        super.onDestroy()
    }

    /** Object exposed to JS as `NativeEngine`. */
    private class NativeEngineBridge(private val engine: StockfishEngine) {
        @JavascriptInterface
        fun isAvailable(): Boolean = engine.isAvailable()

        @JavascriptInterface
        fun send(command: String) = engine.send(command)

        @JavascriptInterface
        fun restart() = engine.restart()
    }
}
