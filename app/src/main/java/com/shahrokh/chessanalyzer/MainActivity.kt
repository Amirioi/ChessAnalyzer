package com.shahrokh.chessanalyzer

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

/**
 * Thin WebView shell around the self-contained asset app.
 *
 * Deliberately loads file:///android_asset/index.html directly instead of using
 * WebViewAssetLoader, which is broken on some OEM WebView builds.
 */
class MainActivity : Activity() {

    private lateinit var webView: WebView
    private var engine: StockfishEngine? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            textZoom = 100
        }
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                Log.d(TAG, "[JS] ${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})")
                return true
            }
        }

        engine = StockfishEngine(this) { line -> postEngineLine(line) }
        webView.addJavascriptInterface(NativeEngineBridge(), "NativeEngine")

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
    }

    /** Delivers one UCI output line to the page as window.__engineLine(line). */
    private fun postEngineLine(line: String) {
        val quoted = JSONObject.quote(line)
        webView.post {
            webView.evaluateJavascript("window.__engineLine && window.__engineLine($quoted)", null)
        }
    }

    inner class NativeEngineBridge {
        @JavascriptInterface
        fun isAvailable(): Boolean = engine?.isAvailable() == true

        @JavascriptInterface
        fun send(cmd: String) {
            engine?.send(cmd)
        }

        @JavascriptInterface
        fun restart() {
            engine?.restart()
        }
    }

    override fun onDestroy() {
        engine?.shutdown()
        engine = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ChessAnalyzer"
    }
}
