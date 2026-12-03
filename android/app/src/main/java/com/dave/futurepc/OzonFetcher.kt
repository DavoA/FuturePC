package com.dave.futurepc

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Цена, наличие и название товара с Озона — без сервера.
 *
 * Озон закрыт антиботом, поэтому карточку открывает скрытый WebView: для Озона это обычный
 * браузер (куки антибота сохраняются между запусками). Данные читаются из JSON-LD карточки,
 * с запасными вариантами — та же логика, что в server/ozon.js.
 *
 * Все методы — на главном потоке. Запросы идут по одному (очередь).
 */
class OzonFetcher(context: Context) {

    class OzonError(message: String, val code: String = "error", val url: String? = null) : Exception(message)

    private data class Job(val input: String, val force: Boolean, val done: (Result<JSONObject>) -> Unit)
    private data class Cached(val at: Long, val data: JSONObject)

    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<Job>()
    private val cache = HashMap<String, Cached>()
    private var busy = false
    private var currentUrl: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    val webView: WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = false
        settings.blockNetworkImage = true
        settings.userAgentString = DESKTOP_UA
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                // внутри Озона ходим как браузер; всё остальное (intent://, приложение Озона) — не открываем
                val scheme = request.url.scheme ?: return true
                return scheme != "https" && scheme != "http"
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    }

    fun fetch(input: String, force: Boolean, done: (Result<JSONObject>) -> Unit) {
        val key = try { normalize(input).first } catch (e: OzonError) { done(Result.failure(e)); return }
        val hit = cache[key]
        if (!force && hit != null && System.currentTimeMillis() - hit.at < CACHE_MS) {
            done(Result.success(JSONObject(hit.data.toString()).put("cached", true)))
            return
        }
        queue.addLast(Job(input, force, done))
        next()
    }

    private fun next() {
        if (busy) return
        val job = queue.removeFirstOrNull() ?: return
        busy = true
        val (key, url) = try { normalize(job.input) } catch (e: OzonError) {
            finish(job, Result.failure(e)); return
        }
        currentUrl = url
        webView.stopLoading()
        webView.loadUrl(url)
        poll(job, key, url, attempt = 0)
    }

    private fun poll(job: Job, key: String, url: String, attempt: Int) {
        main.postDelayed({
            webView.evaluateJavascript(EXTRACT_JS) { raw ->
                val data = parse(raw)
                val pageUrl = data?.optString("url").orEmpty()
                val blocked = data?.optBoolean("blocked") ?: true
                val ready = data != null && !blocked && pageUrl.contains("/product/") &&
                    (data.has("price") || data.optString("title").isNotBlank())
                when {
                    ready -> {
                        val finalUrl = pageUrl.substringBefore('?')
                        val result = JSONObject()
                            .put("sku", skuFromUrl(finalUrl) ?: key)
                            .put("url", finalUrl)
                            .put("title", data!!.optString("title"))
                            .put("price", if (data.has("price")) data.getDouble("price") else JSONObject.NULL)
                            .put("currency", data.optString("currency").ifBlank { "AMD" })
                            .put("available", if (data.has("available")) data.getBoolean("available") else JSONObject.NULL)
                            .put("image", data.optString("image").ifBlank { null } ?: JSONObject.NULL)
                            .put("fetchedAt", java.time.Instant.now().toString())
                            .put("mock", false)
                        cache[key] = Cached(System.currentTimeMillis(), result)
                        result.optString("sku").takeIf { it.isNotBlank() }?.let { cache[it] = Cached(System.currentTimeMillis(), result) }
                        finish(job, Result.success(JSONObject(result.toString()).put("cached", false)))
                    }
                    attempt >= MAX_ATTEMPTS -> {
                        val err = if (blocked) OzonError("Озон просит пройти проверку", "antibot", url)
                        else OzonError("Не удалось прочитать карточку товара", "parse", url)
                        finish(job, Result.failure(err))
                    }
                    else -> poll(job, key, url, attempt + 1)
                }
            }
        }, if (attempt == 0) 1500L else 1000L)
    }

    private fun finish(job: Job, result: Result<JSONObject>) {
        result.exceptionOrNull()?.let { Log.w(TAG, "fetch ${job.input}: ${it.message}") }
        busy = false
        currentUrl = null
        job.done(result)
        next()
    }

    private fun parse(raw: String?): JSONObject? = try {
        // evaluateJavascript отдаёт строку в JSON-кавычках
        val s = JSONTokener(raw ?: "null").nextValue() as? String
        s?.let { JSONObject(it) }
    } catch (e: Exception) { null }

    companion object {
        private const val TAG = "FuturePC"
        const val BASE = "https://am.ozon.com"
        private const val CACHE_MS = 5 * 60_000L
        private const val MAX_ATTEMPTS = 28
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val SKU_RE = Regex("""/product/(?:[^/?#]*-)?(\d{4,15})/?(?:[?#]|$)""")
        private val SKU_RE2 = Regex("""/product/(\d{4,15})""")

        fun skuFromUrl(href: String): String? =
            (SKU_RE.find(href) ?: SKU_RE2.find(href))?.groupValues?.get(1)

        /** Артикул / ссылка / короткая ссылка → (ключ кэша, URL). */
        fun normalize(raw: String): Pair<String, String> {
            val input = raw.trim()
            if (input.isEmpty()) throw OzonError("Пустой артикул")
            if (Regex("""^\d{4,15}$""").matches(input)) return input to "$BASE/product/$input/"
            // ссылку могли вставить вместе с текстом («Посмотрите… https://ozon…»)
            val link = Regex("""https?://\S+""").find(input)?.value ?: if (input.contains("ozon.")) "https://$input" else null
            val uri = try { link?.let { android.net.Uri.parse(it) } } catch (e: Exception) { null }
                ?: throw OzonError("Это не похоже на артикул или ссылку Озона")
            val host = uri.host.orEmpty()
            if (!host.contains("ozon.")) throw OzonError("Ссылка должна вести на Озон")
            val sku = skuFromUrl(link!!)
            return if (sku != null) sku to "$BASE/product/$sku/" else link to link
        }

        /** Выполняется в странице товара. Возвращает JSON-строку. */
        private val EXTRACT_JS = """
            (function () {
              var out = { url: location.href, blocked: /antibot|challenge|доступ ограничен/i.test(document.title) };
              try {
                var ss = document.querySelectorAll('script[type="application/ld+json"]');
                for (var i = 0; i < ss.length; i++) {
                  try {
                    var j = JSON.parse(ss[i].textContent);
                    var items = Array.isArray(j) ? j : [j];
                    var p = items.filter(function (x) { return x && (x['@type'] === 'Product' || x.offers); })[0];
                    if (!p) continue;
                    if (p.name) out.title = p.name;
                    if (p.image) out.image = Array.isArray(p.image) ? p.image[0] : p.image;
                    var o = Array.isArray(p.offers) ? p.offers[0] : p.offers;
                    if (o) {
                      if (o.price != null) out.price = Number(String(o.price).replace(/[^\d.]/g, ''));
                      if (o.priceCurrency) out.currency = o.priceCurrency;
                      if (o.availability) out.available = /InStock|PreOrder|LimitedAvailability/i.test(o.availability);
                    }
                  } catch (e) {}
                }
                var html = document.documentElement.innerHTML;
                if (out.price == null) {
                  var m = html.match(/"price":"(\d[\d\s ]*)"/);
                  if (m) out.price = Number(m[1].replace(/\D/g, ''));
                }
                var text = document.body ? document.body.innerText : '';
                if (out.price == null) {
                  var m2 = text.match(/(\d[\d\s  ]{2,})\s?(֏|₽|₸)/);
                  if (m2) { out.price = Number(m2[1].replace(/\D/g, '')); out.currency = { '֏': 'AMD', '₽': 'RUB', '₸': 'KZT' }[m2[2]]; }
                }
                if (!out.title) {
                  var h1 = document.querySelector('h1');
                  out.title = h1 ? h1.textContent.trim() : document.title.replace(/\s*купить на OZON.*$/i, '').trim();
                }
                if (!out.image) {
                  var og = document.querySelector('meta[property="og:image"]');
                  if (og) out.image = og.content;
                }
                if (/Этот товар закончился|Товар закончился|Нет в наличии|Сейчас нет в продаже/i.test(text)) out.available = false;
                else if (out.available == null && out.price) out.available = true;
                if (out.price == null) delete out.price;
                if (out.available == null) delete out.available;
              } catch (e) { out.error = String(e); }
              return JSON.stringify(out);
            })();
        """.trimIndent()
    }
}
