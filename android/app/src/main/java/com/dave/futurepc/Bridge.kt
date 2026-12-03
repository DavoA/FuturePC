package com.dave.futurepc

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject

/**
 * Мост между веб-интерфейсом (web/transport.js) и Android:
 * хранение сборки и запросы к Озону. Методы JS-интерфейса вызываются не на главном
 * потоке, поэтому всё, что трогает WebView, отправляется на главный.
 */
class Bridge(
    private val activity: MainActivity,
    private val ui: WebView,
    private val ozon: OzonFetcher,
) {
    private val main = Handler(Looper.getMainLooper())
    private val prefs = activity.getSharedPreferences("futurepc", 0)

    @JavascriptInterface
    fun loadBuild(): String = prefs.getString("build", "") ?: ""

    @JavascriptInterface
    fun saveBuild(json: String) {
        prefs.edit().putString("build", json).apply()
    }

    @JavascriptInterface
    fun version(): String = BuildConfigCompat.versionName(activity)

    /** Асинхронно: результат придёт в window.__fpcResolve(id, ok, payloadJson). */
    @JavascriptInterface
    fun fetchOzon(id: String, query: String, force: Boolean) {
        main.post {
            ozon.fetch(query, force) { result ->
                val payload = result.fold(
                    onSuccess = { it },
                    onFailure = { e ->
                        JSONObject()
                            .put("error", e.message ?: "Ошибка Озона")
                            .put("code", (e as? OzonFetcher.OzonError)?.code ?: "error")
                            .put("url", (e as? OzonFetcher.OzonError)?.url ?: JSONObject.NULL)
                    },
                )
                resolve(id, result.isSuccess, payload)
            }
        }
    }

    /** Показать страницу Озона, чтобы пройти проверку антибота руками. */
    @JavascriptInterface
    fun openOzonCheck(url: String) {
        main.post { activity.showOzonCheck(url) }
    }

    /** Ссылку, которой поделились из приложения Озона, интерфейс заберёт при старте. */
    @JavascriptInterface
    fun takeSharedText(): String = activity.takeSharedText() ?: ""

    private fun resolve(id: String, ok: Boolean, payload: JSONObject) {
        val js = "window.__fpcResolve && window.__fpcResolve(${JSONObject.quote(id)}, $ok, ${JSONObject.quote(payload.toString())})"
        main.post { ui.evaluateJavascript(js, null) }
    }
}

object BuildConfigCompat {
    fun versionName(activity: MainActivity): String = try {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }
}
