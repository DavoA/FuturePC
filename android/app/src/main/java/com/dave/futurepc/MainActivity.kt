package com.dave.futurepc

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

/**
 * Окно приложения: веб-интерфейс из папки web/ (тот же, что у сайта) в WebView
 * + скрытый WebView для Озона, который можно показать, если Озон попросит проверку.
 */
class MainActivity : ComponentActivity() {

    lateinit var ui: WebView
        private set
    lateinit var ozon: OzonFetcher
        private set
    private lateinit var ozonLayer: LinearLayout
    private var checkShown = false
    private var sharedText: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        sharedText = sharedFrom(intent)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }

        // --- слой Озона (под интерфейсом, пока не нужен) ---
        ozon = OzonFetcher(this)
        ozonLayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            addView(checkBar())
            addView(ozon.webView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        root.addView(ozonLayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // --- интерфейс ---
        val assets = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        ui = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.textZoom = 100
            overScrollMode = View.OVER_SCROLL_NEVER
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    assets.shouldInterceptRequest(request.url)

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.host == APP_HOST) return false
                    // «Открыть на Озоне» и прочие внешние ссылки — в приложении Озона / браузере
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                    return true
                }
            }
        }
        ui.addJavascriptInterface(Bridge(this, ui, ozon), "FuturePCNative")
        root.addView(ui, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // отступы под статус-бар, навигацию и клавиатуру (Android 15 рисует «от края до края»)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }

        setContentView(root)
        if (savedInstanceState != null) ui.restoreState(savedInstanceState)
        else ui.loadUrl("https://$APP_HOST/assets/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (checkShown) { hideOzonCheck(); return }
                ui.evaluateJavascript("window.__fpcBack ? window.__fpcBack() : false") { handled ->
                    if (handled != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    private fun checkBar(): View {
        val dp = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
            setBackgroundColor(Color.WHITE)
            addView(TextView(context).apply {
                text = "Проверка Озона — пройди её и нажми «Готово»"
                setTextColor(0xFF0A0A0A.toInt())
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(context).apply {
                text = "Готово"
                setTextColor(Color.WHITE)
                setBackgroundColor(0xFF0A0A0A.toInt())
                typeface = Typeface.DEFAULT_BOLD
                textSize = 14f
                setPadding((16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
                setOnClickListener { hideOzonCheck() }
            })
            visibility = View.GONE
            tag = "checkBar"
        }
    }

    fun showOzonCheck(url: String) {
        checkShown = true
        ozonLayer.findViewWithTag<View>("checkBar").visibility = View.VISIBLE
        ozon.webView.settings.blockNetworkImage = false
        ozon.webView.settings.loadsImagesAutomatically = true
        ozon.webView.loadUrl(url)
        ozonLayer.bringToFront()
    }

    fun hideOzonCheck() {
        checkShown = false
        ozonLayer.findViewWithTag<View>("checkBar").visibility = View.GONE
        ozon.webView.settings.blockNetworkImage = true
        ozon.webView.settings.loadsImagesAutomatically = false
        ui.bringToFront()
        ui.evaluateJavascript("window.__fpcOzonChecked && window.__fpcOzonChecked()", null)
    }

    // --- «Поделиться» из Озона ---
    private fun sharedFrom(intent: Intent?): String? =
        if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null

    fun takeSharedText(): String? = sharedText.also { sharedText = null }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val text = sharedFrom(intent) ?: return
        ui.evaluateJavascript("window.__fpcShared && window.__fpcShared(${JSONObject.quote(text)})", null)
    }

    override fun onResume() {
        super.onResume()
        ui.onResume()
        ui.evaluateJavascript("window.__fpcResume && window.__fpcResume()", null)
    }

    override fun onPause() {
        ui.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        ui.saveState(outState)
    }

    companion object {
        const val APP_HOST = "appassets.androidplatform.net"
    }
}
