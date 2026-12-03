package com.dave.futurepc.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dave.futurepc.engine.Detect
import com.dave.futurepc.engine.Specs
import com.dave.futurepc.engine.formatAmd
import com.dave.futurepc.model.Build
import com.dave.futurepc.model.MyGame
import com.dave.futurepc.model.Settings
import com.dave.futurepc.model.Offer
import com.dave.futurepc.model.Part
import com.dave.futurepc.model.SearchItem
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import com.dave.futurepc.model.Store
import com.dave.futurepc.ozon.OzonClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Всё состояние приложения. Живёт столько же, сколько окно. */
class AppState(
    private val store: Store,
    val ozon: OzonClient,
    private val scope: CoroutineScope,
) {
    var build by mutableStateOf(store.load())
        private set
    var settings by mutableStateOf(store.loadSettings())
        private set

    init { Palette.dark = settings.dark }

    private fun set(s: Settings) {
        settings = s
        store.saveSettings(s)
        Palette.dark = s.dark
    }

    fun toggleDark() = set(settings.copy(dark = !settings.dark))
    fun toggleRgb() = set(settings.copy(rgb = !settings.rgb))
    fun toggleCables() = set(settings.copy(cables = !settings.cables))
    fun setOnlyMine(v: Boolean) = set(settings.copy(onlyMyGames = v))
    fun addGame(g: MyGame) { if (settings.games.none { it.id == g.id }) set(settings.copy(games = settings.games + g)) }
    fun removeGame(id: String) = set(settings.copy(games = settings.games.filterNot { it.id == id }))

    /** Размер детали вручную (null — убрать и считать автоматически). */
    fun setDim(slot: Slot, key: String, value: Int?) = update(slot) { p ->
        p.copy(dims = if (value == null || value <= 0) p.dims - key else p.dims + (key to value))
    }
    val specs: Specs get() = Detect.specs(build)

    /** Открытый редактор детали. */
    var editing by mutableStateOf<Slot?>(null)

    /** Режим «Посчитать выбранные». */
    var selecting by mutableStateOf(false)
    var picked by mutableStateOf(setOf<Slot>())

    /** Изменение цены после обновления: +1 подорожало, -1 подешевело. */
    var trends by mutableStateOf(mapOf<Slot, Int>())
        private set
    var refreshing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var share by mutableStateOf<String?>(null)

    /** Текст, который подставится в поле артикула при открытии редактора (из «Поделиться»). */
    var pendingQuery by mutableStateOf<String?>(null)

    /** URL, на котором Озон просит пройти проверку (показывается поверх приложения). */
    var checkUrl by mutableStateOf<String?>(null)
    var onCheckDone: (() -> Unit)? = null

    fun rename(name: String) = commit(build.copy(name = name.ifBlank { "Мой будущий ПК" }))

    fun update(slot: Slot, f: (Part) -> Part) = commit(build.with(slot, f(build[slot])))

    private fun commit(b: Build) {
        build = b
        store.save(b)
    }

    fun setStatus(slot: Slot, status: Status) = update(slot) { p ->
        p.copy(status = status, paid = if (status == Status.BOUGHT && p.paid == null) p.offer?.price else p.paid)
    }

    /**
     * Выбранный товар становится деталью целиком: новое название, артикул и карточка.
     * Поэтому характеристики, совместимость и FPS сразу пересчитываются под него.
     */
    private fun applyOffer(slot: Slot, offer: Offer, rename: Boolean, silent: Boolean) {
        val prev = build[slot]
        val oldPrice = prev.offer?.price
        if (oldPrice != null && offer.price != null && oldPrice != offer.price && prev.offer?.sku == offer.sku) {
            val up = offer.price > oldPrice
            trends = trends + (slot to if (up) 1 else -1)
            if (!silent) message = "${slot.label}: ${if (up) "подорожал" else "подешевел"} на ${formatAmd(kotlin.math.abs(offer.price - oldPrice))}"
        }
        update(slot) { p ->
            p.copy(
                status = if (p.status == Status.NONE) Status.PLANNED else p.status,
                sku = offer.sku.ifBlank { p.sku },
                name = if (rename || p.name.isBlank()) shortName(offer.title) else p.name,
                offer = offer,
            )
        }
    }

    /** Найти товар по артикулу/ссылке и поставить в слот. */
    suspend fun lookup(slot: Slot, query: String, force: Boolean = true): Result<Offer> = runCatching {
        val offer = ozon.product(query, force)
        // другой товар — переименовываем деталь; тот же — оставляем название пользователя
        val sameItem = build[slot].offer?.sku == offer.sku && offer.sku.isNotBlank()
        applyOffer(slot, offer, rename = !sameItem, silent = false)
        offer
    }

    suspend fun search(query: String): Result<List<SearchItem>> = runCatching { ozon.search(query) }

    /** Выбор товара из результатов поиска. */
    fun choose(slot: Slot, item: SearchItem) {
        applyOffer(
            slot,
            Offer(sku = item.sku, url = item.url, title = item.title, price = item.price, currency = item.currency, image = item.image),
            rename = true,
            silent = true,
        )
        // в фоне уточняем наличие из карточки товара
        scope.launch { runCatching { ozon.product(item.sku, force = true) }.onSuccess { o -> if (build[slot].sku == o.sku) applyOffer(slot, o, rename = false, silent = true) } }
    }

    fun refreshAll(force: Boolean = false, silent: Boolean = false) {
        if (refreshing) return
        val targets = Slot.entries.filter {
            val p = build[it]
            p.status == Status.PLANNED && (p.offer?.sku ?: p.sku).isNotBlank()
        }
        if (targets.isEmpty()) {
            if (!silent) message = "Нет деталей с артикулом для обновления"
            return
        }
        refreshing = true
        scope.launch {
            val results = targets.map { s ->
                async {
                    val p = build[s]
                    runCatching { ozon.product(p.offer?.sku?.ifBlank { null } ?: p.sku, force) }
                        .onSuccess { applyOffer(s, it, rename = false, silent = silent) }
                        .isSuccess
                }
            }.awaitAll()
            refreshing = false
            val fail = results.count { !it }
            if (!silent) message = if (fail > 0) "Обновлено ${results.size - fail}, ошибок $fail" else "Цены обновлены (${results.size})"
            delay(60_000)
            trends = emptyMap()
        }
    }

    fun clear(slot: Slot) = update(slot) { Part() }

    fun togglePick(slot: Slot) {
        picked = if (slot in picked) picked - slot else picked + slot
    }

    companion object {
        fun shortName(title: String): String = title
            .replace(Regex("^(Материнская плата|Оперативная память|Блок питания( для ПК)?|Видеокарта|Процессор|Корпус|SSD|Жесткий диск|Жёсткий диск|Монитор|Клавиатура|Мышь( игровая)?|Кулер)\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*Материнская плата\\s*$", RegexOption.IGNORE_CASE), "")
            .trim()
            .take(90)
    }
}
