package com.dave.futurepc

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import com.dave.futurepc.model.Store
import com.dave.futurepc.ozon.OzonClient
import com.dave.futurepc.ui.AppState
import com.dave.futurepc.ui.FuturePcTheme
import com.dave.futurepc.ui.MainScreen
import com.dave.futurepc.ui.Palette
import com.dave.futurepc.ui.Paper
import com.dave.futurepc.ui.SceneCamera
import kotlinx.coroutines.delay

/**
 * Нативное приложение на Jetpack Compose. Под интерфейсом лежит невидимый движок для Озона
 * (OzonClient.engine) — он показывается только если Озон попросит пройти проверку.
 */
class MainActivity : ComponentActivity() {

    lateinit var state: AppState
        private set
    private lateinit var checkLayer: LinearLayout
    private lateinit var compose: ComposeView
    private var checkBack: OnBackPressedCallback? = null
    val camera = SceneCamera()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
        )
        super.onCreate(savedInstanceState)

        val ozon = OzonClient(this)
        state = AppState(Store(this), ozon, lifecycleScope)
        state.share = sharedFrom(intent)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }

        // слой Озона: под интерфейсом, пока не нужна проверка
        checkLayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            addView(checkBar())
            addView(ozon.engine, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        root.addView(checkLayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        ViewCompat.setOnApplyWindowInsetsListener(checkLayer) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        compose = ComposeView(this).apply {
            setBackgroundColor(Color.WHITE)
            setContent {
                FuturePcTheme {
                    // стартовый вид: если периферия уже выбрана — показываем стол
                    remember {
                        camera.desk = listOf(Slot.MONITOR, Slot.KEYBOARD, Slot.MOUSE).any { state.build[it].status != Status.NONE }
                        true
                    }
                    Box(Modifier.fillMaxSize().statusBarsPadding()) {
                        MainScreen(state, camera, onOpenUrl = ::openUrl)
                    }
                    // тёмная тема: фон окна и цвет иконок статус-бара
                    LaunchedEffect(Palette.dark) {
                        val bg = Paper.toArgb()
                        root.setBackgroundColor(bg)
                        setBackgroundColor(bg)
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = !Palette.dark
                            isAppearanceLightNavigationBars = !Palette.dark
                        }
                    }
                    LaunchedEffect(Unit) {
                        snapshotFlow { state.checkUrl }.collect { url -> if (url != null) showCheck(url) }
                    }
                    // цены: сразу при запуске и потом раз в 3 минуты
                    LaunchedEffect(Unit) {
                        delay(1200)
                        val missing = Slot.entries.any { state.build[it].let { p -> p.status == Status.PLANNED && p.sku.isNotBlank() && p.offer == null } }
                        state.refreshAll(silent = !missing)
                        while (true) {
                            delay(3 * 60_000L)
                            state.refreshAll(silent = true)
                        }
                    }
                }
            }
        }
        root.addView(compose, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)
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
                setOnClickListener { hideCheck() }
            })
        }
    }

    private fun showCheck(url: String) {
        state.ozon.open(url)
        checkLayer.bringToFront()
        checkBack?.remove()
        checkBack = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = hideCheck()
        }.also { onBackPressedDispatcher.addCallback(this, it) }
    }

    private fun hideCheck() {
        checkBack?.remove()
        checkBack = null
        state.ozon.quiet()
        compose.bringToFront()
        state.checkUrl = null
        val retry = state.onCheckDone
        state.onCheckDone = null
        retry?.invoke() ?: state.refreshAll(force = true)
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    private fun sharedFrom(intent: Intent?): String? =
        if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedFrom(intent)?.let { state.share = it }
    }

    override fun onResume() {
        super.onResume()
        if (::state.isInitialized) state.refreshAll(silent = true)
    }
}
