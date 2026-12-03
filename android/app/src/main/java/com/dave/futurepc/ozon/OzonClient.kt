package com.dave.futurepc.ozon

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.dave.futurepc.model.Offer
import com.dave.futurepc.model.SearchItem
import com.dave.futurepc.model.objects
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OzonException(message: String, val antibot: Boolean = false, val url: String? = null) : Exception(message)

/**
 * Озон без своего сервера.
 *
 * Обычный HTTP-запрос Озон отбивает антиботом (нужен JavaScript), поэтому страницы грузит
 * невидимый движок браузера — его никто не видит, интерфейс приложения полностью нативный.
 * Из карточки товара читаем JSON-LD (цена, наличие, название), из поиска — плитки товаров.
 * Запросы идут по одному, результаты кэшируются на 5 минут. Все вызовы — с главного потока.
 */
class OzonClient(context: Context) {

    private sealed class Task {
        abstract val url: String
        class Product(override val url: String, val key: String, val done: (Result<Offer>) -> Unit) : Task()
        class Search(override val url: String, val done: (Result<List<SearchItem>>) -> Unit) : Task()
    }

    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<Task>()
    private val cache = HashMap<String, Pair<Long, Offer>>()
    private var busy = false
    private var generation = 0

    @SuppressLint("SetJavaScriptEnabled")
    val engine: WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = false
        settings.blockNetworkImage = true
        settings.userAgentString = DESKTOP_UA
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme ?: return true
                return scheme != "https" && scheme != "http"
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    }

    // ---------------- публичное API ----------------

    suspend fun product(input: String, force: Boolean = false): Offer = suspendCancellableCoroutine { c ->
        val (key, url) = try { normalize(input) } catch (e: OzonException) { c.resumeWithException(e); return@suspendCancellableCoroutine }
        val hit = cache[key]
        if (!force && hit != null && System.currentTimeMillis() - hit.first < CACHE_MS) { c.resume(hit.second); return@suspendCancellableCoroutine }
        enqueue(Task.Product(url, key) { r -> if (c.isActive) r.fold({ c.resume(it) }, { c.resumeWithException(it) }) })
    }

    suspend fun search(query: String): List<SearchItem> = suspendCancellableCoroutine { c ->
        val q = query.trim()
        if (q.isEmpty()) { c.resume(emptyList()); return@suspendCancellableCoroutine }
        val url = "$BASE/search/?text=${Uri.encode(q)}&from_global=true"
        enqueue(Task.Search(url) { r -> if (c.isActive) r.fold({ c.resume(it) }, { c.resumeWithException(it) }) })
    }

    /** Загрузить страницу в движок (для ручного прохождения проверки). */
    fun open(url: String) {
        engine.settings.blockNetworkImage = false
        engine.settings.loadsImagesAutomatically = true
        engine.loadUrl(url)
    }

    fun quiet() {
        engine.settings.blockNetworkImage = true
        engine.settings.loadsImagesAutomatically = false
    }

    // ---------------- очередь ----------------

    private fun enqueue(t: Task) {
        queue.addLast(t)
        next()
    }

    private fun next() {
        if (busy) return
        val t = queue.removeFirstOrNull() ?: return
        busy = true
        val gen = ++generation
        engine.stopLoading()
        engine.loadUrl(t.url)
        poll(t, gen, 0)
    }

    private fun poll(t: Task, gen: Int, attempt: Int) {
        main.postDelayed({
            if (gen != generation) return@postDelayed
            val js = if (t is Task.Search) SEARCH_JS else PRODUCT_JS
            engine.evaluateJavascript(js) { raw ->
                if (gen != generation) return@evaluateJavascript
                val data = parse(raw)
                val blocked = data?.optBoolean("blocked") ?: true
                when (t) {
                    is Task.Product -> {
                        val pageUrl = data?.optString("url").orEmpty()
                        val offline = data?.optBoolean("offline") == true
                        // цена есть — карточка точно загрузилась; без цены нужен хотя бы JSON-LD товара
                        val ready = data != null && !blocked && !offline && pageUrl.contains("/product/") &&
                            (data.has("price") || (data.optBoolean("ld") && data.optString("title").isNotBlank()))
                        when {
                            offline && attempt >= 3 -> finish { t.done(Result.failure(OzonException("Нет подключения к Озону — проверь интернет", false, t.url))) }
                            ready -> {
                                val finalUrl = pageUrl.substringBefore('?')
                                val offer = Offer(
                                    sku = skuFromUrl(finalUrl) ?: t.key,
                                    url = finalUrl,
                                    title = data!!.optString("title"),
                                    price = if (data.has("price")) data.optDouble("price") else null,
                                    currency = data.optString("currency").ifBlank { "AMD" },
                                    available = if (data.has("available")) data.optBoolean("available") else null,
                                    image = data.optString("image").ifBlank { null },
                                )
                                cache[t.key] = System.currentTimeMillis() to offer
                                if (offer.sku.isNotBlank()) cache[offer.sku] = System.currentTimeMillis() to offer
                                finish { t.done(Result.success(offer)) }
                            }
                            attempt >= MAX_ATTEMPTS -> finish {
                                t.done(Result.failure(
                                    if (blocked) OzonException("Озон просит пройти проверку", true, t.url)
                                    else OzonException("Не удалось прочитать карточку товара", false, t.url),
                                ))
                            }
                            else -> poll(t, gen, attempt + 1)
                        }
                    }
                    is Task.Search -> {
                        val items = data?.optJSONArray("items")?.objects()?.mapNotNull { o ->
                            val sku = o.optString("sku")
                            val title = o.optString("title")
                            if (sku.isBlank() || title.isBlank()) null
                            else SearchItem(
                                sku = sku,
                                title = title,
                                price = if (o.isNull("price") || !o.has("price")) null else o.optDouble("price"),
                                currency = o.optString("currency").ifBlank { "AMD" },
                                url = o.optString("url"),
                                image = if (o.isNull("image")) null else o.optString("image").ifBlank { null },
                            )
                        }.orEmpty()
                        val offline = data?.optBoolean("offline") == true
                        when {
                            offline && attempt >= 3 -> finish { t.done(Result.failure(OzonException("Нет подключения к Озону — проверь интернет", false, t.url))) }
                            !blocked && items.size >= 4 -> finish { t.done(Result.success(items)) }
                            // результаты могли догрузиться не полностью — подождём ещё немного
                            !blocked && items.isNotEmpty() && attempt >= 3 -> finish { t.done(Result.success(items)) }
                            attempt >= MAX_ATTEMPTS -> finish {
                                t.done(
                                    if (items.isNotEmpty()) Result.success(items)
                                    else Result.failure(
                                        if (blocked) OzonException("Озон просит пройти проверку", true, t.url)
                                        else OzonException("Ничего не нашлось", false, t.url),
                                    ),
                                )
                            }
                            else -> poll(t, gen, attempt + 1)
                        }
                    }
                }
            }
        }, if (attempt == 0) 1500L else 1000L)
    }

    private fun finish(deliver: () -> Unit) {
        busy = false
        try { deliver() } catch (e: Exception) { Log.w(TAG, "deliver", e) }
        next()
    }

    private fun parse(raw: String?): JSONObject? = try {
        (JSONTokener(raw ?: "null").nextValue() as? String)?.let { JSONObject(it) }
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

        fun skuFromUrl(href: String): String? = (SKU_RE.find(href) ?: SKU_RE2.find(href))?.groupValues?.get(1)

        /** Артикул / ссылка / короткая ссылка / текст «Поделиться» → (ключ, URL). */
        fun normalize(raw: String): Pair<String, String> {
            val input = raw.trim()
            if (input.isEmpty()) throw OzonException("Пустой артикул")
            if (Regex("""^\d{4,15}$""").matches(input)) return input to "$BASE/product/$input/"
            val link = Regex("""https?://\S+""").find(input)?.value
                ?: if (input.contains("ozon.")) "https://$input" else throw OzonException("Это не похоже на артикул или ссылку Озона")
            if (!link.contains("ozon.")) throw OzonException("Ссылка должна вести на Озон")
            val sku = skuFromUrl(link)
            return if (sku != null) sku to "$BASE/product/$sku/" else link to link
        }

        private val PRODUCT_JS = """
            (function () {
              var out = { url: location.href, blocked: /antibot|challenge|доступ ограничен/i.test(document.title),
                offline: /no connection|не удается получить доступ|нет подключения|ERR_[A-Z_]+|webpage not available/i.test(document.title + ' ' + (document.body ? document.body.innerText.slice(0, 400) : '')) };
              try {
                var ss = document.querySelectorAll('script[type="application/ld+json"]');
                for (var i = 0; i < ss.length; i++) {
                  try {
                    var j = JSON.parse(ss[i].textContent);
                    var items = Array.isArray(j) ? j : [j];
                    var p = items.filter(function (x) { return x && (x['@type'] === 'Product' || x.offers); })[0];
                    if (!p) continue;
                    out.ld = true;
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

        private val SEARCH_JS = """
            (function () {
              var out = { url: location.href, blocked: /antibot|challenge|доступ ограничен/i.test(document.title), items: [],
                offline: /no connection|не удается получить доступ|нет подключения|ERR_[A-Z_]+|webpage not available/i.test(document.title + ' ' + (document.body ? document.body.innerText.slice(0, 400) : '')) };
              var seen = {};
              var cur = { '֏': 'AMD', '₽': 'RUB', '₸': 'KZT' };
              var junk = /осталось|доставка|рассрочк|баллов|отзыв|бестселлер|распродажа|скидк/i;
              try {
                var states = document.querySelectorAll('[data-state]');
                for (var i = 0; i < states.length; i++) {
                  var s = states[i].getAttribute('data-state');
                  if (s.indexOf('"items"') < 0) continue;
                  var j; try { j = JSON.parse(s); } catch (e) { continue; }
                  (j.items || []).forEach(function (it) {
                    var link = ((it.action && it.action.link) || '').split('?')[0];
                    var sm = link.match(/(\d{5,15})\/?$/);
                    if (!sm || seen[sm[1]]) return;
                    var txt = JSON.stringify(it);
                    var names = [];
                    txt.replace(/"text":"([^"]{25,})"/g, function (m, a) { if (!junk.test(a)) names.push(a); });
                    var pm = txt.match(/"text":"([\d   ]+)\s?(֏|₽|₸)"/);
                    var img = (txt.match(/"(https:\/\/[^"]+\.(?:jpg|jpeg|webp|png))"/) || [])[1];
                    if (!names.length) return;
                    seen[sm[1]] = 1;
                    out.items.push({ sku: sm[1], title: names[0], price: pm ? Number(pm[1].replace(/\D/g, '')) : null,
                      currency: pm ? cur[pm[2]] : 'AMD', url: location.origin + link, image: img || null });
                  });
                }
                if (!out.items.length) {
                  var as = document.querySelectorAll('a[href*="/product/"]');
                  for (var k = 0; k < as.length; k++) {
                    var a = as[k];
                    var href = a.getAttribute('href') || '';
                    var m = href.match(/\/product\/[^?]*?(\d{5,15})\/?(\?|$)/);
                    if (!m || seen[m[1]]) continue;
                    var t = (a.innerText || '').trim();
                    if (t.length < 20) continue;
                    var el = a;
                    for (var d = 0; d < 6 && el && (el.innerText || '').indexOf('֏') < 0; d++) el = el.parentElement;
                    var p2 = el && (el.innerText || '').match(/(\d[\d\s  ]{2,})\s?(֏|₽|₸)/);
                    seen[m[1]] = 1;
                    out.items.push({ sku: m[1], title: t, price: p2 ? Number(p2[1].replace(/\D/g, '')) : null,
                      currency: p2 ? cur[p2[2]] : 'AMD', url: location.origin + href.split('?')[0], image: null });
                  }
                }
                out.items = out.items.slice(0, 30);
              } catch (e) { out.error = String(e); }
              return JSON.stringify(out);
            })();
        """.trimIndent()
    }
}
