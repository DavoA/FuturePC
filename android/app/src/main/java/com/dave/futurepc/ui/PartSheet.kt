package com.dave.futurepc.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dave.futurepc.engine.Detect
import com.dave.futurepc.engine.Mm
import com.dave.futurepc.engine.dimsOf
import com.dave.futurepc.engine.formatAmd
import com.dave.futurepc.model.SearchItem
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import com.dave.futurepc.ozon.OzonException
import kotlinx.coroutines.launch

/** Редактор детали: статус, поиск на Озоне, артикул, карточка товара, характеристики. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartSheet(state: AppState, slot: Slot, onOpenUrl: (String) -> Unit, onClose: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val part = state.build[slot]

    var name by remember(slot) { mutableStateOf(part.name) }
    var article by remember(slot) { mutableStateOf(state.pendingQuery ?: part.sku) }
    var query by remember(slot) { mutableStateOf(part.name.ifBlank { slot.searchHint }) }
    var paid by remember(slot) { mutableStateOf(part.paid?.toLong()?.toString().orEmpty()) }
    var loading by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var results by remember(slot) { mutableStateOf<List<SearchItem>>(emptyList()) }
    var error by remember(slot) { mutableStateOf<OzonException?>(null) }
    var searchError by remember(slot) { mutableStateOf<OzonException?>(null) }

    // когда товар выбран — название в поле обновляется вслед за ним
    LaunchedEffect(part.offer?.sku, part.name) { name = part.name }

    fun lookup() {
        if (article.isBlank()) { error = OzonException("Введи артикул или вставь ссылку с Озона"); return }
        loading = true; error = null
        scope.launch {
            state.lookup(slot, article).onSuccess { article = it.sku }.onFailure { error = it as? OzonException ?: OzonException(it.message ?: "Ошибка") }
            loading = false
        }
    }
    fun search() {
        if (query.isBlank()) return
        searching = true; searchError = null; results = emptyList()
        scope.launch {
            state.search(query).onSuccess { results = it }.onFailure { searchError = it as? OzonException ?: OzonException(it.message ?: "Ошибка") }
            searching = false
        }
    }

    // ссылка из «Поделиться» — сразу ищем
    LaunchedEffect(slot) {
        if (state.pendingQuery != null) {
            state.pendingQuery = null
            lookup()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        shape = RectangleShape,
        containerColor = Paper,
        dragHandle = { Box(Modifier.padding(vertical = 10.dp).size(40.dp, 4.dp).background(Ink)) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CodeBox(slot.short, part.status, 40.dp)
                Spacer(Modifier.width(12.dp))
                Text(slot.label, style = T.h1.copy(fontSize = 24.sp), modifier = Modifier.weight(1f))
                Icon(Icons.Default.Close, "Закрыть", tint = Ink, modifier = Modifier.size(28.dp).clickable(onClick = onClose))
            }

            Segmented(Status.entries.map { it to it.label }, part.status, height = 44.dp) {
                state.setStatus(slot, it)
                if (it == Status.BOUGHT && paid.isBlank()) paid = (state.build[slot].paid ?: 0.0).toLong().takeIf { v -> v > 0 }?.toString().orEmpty()
                if (it == Status.BOUGHT) state.message = "${slot.label} — куплено ✓"
            }

            Field("Название") {
                FField(name, { v ->
                    name = v
                    state.update(slot) { p -> p.copy(name = v, status = if (p.status == Status.NONE && v.isNotBlank()) Status.PLANNED else p.status) }
                }, "Например, ${example(slot)}", Modifier.fillMaxWidth())
            }

            // --- поиск на Озоне ---
            Field("Найти на Озоне") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(query, { query = it }, "Что ищем", Modifier.weight(1f), onDone = { search() })
                    FButton(if (searching) "…" else "Искать", height = 46.dp, enabled = !searching) { search() }
                }
            }
            if (searching) LoadingBar()
            searchError?.let { e -> ErrorLine(e, onCheck = { state.checkUrl = e.url; state.onCheckDone = { search() } }) }
            AnimatedVisibility(results.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Column(Modifier.border(1.5.dp, Ink).animateContentSize()) {
                    results.take(12).forEachIndexed { i, item ->
                        val current = item.sku == part.offer?.sku
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (current) Soft else Paper)
                                .clickable {
                                    state.choose(slot, item)
                                    article = item.sku
                                    results = emptyList()
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.title, style = T.body.copy(fontSize = 13.sp, color = Ink), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(10.dp))
                            Text(formatAmd(item.price, item.currency), style = T.price)
                        }
                        if (i < minOf(results.size, 12) - 1) Divider()
                    }
                }
            }

            // --- артикул ---
            Field("Артикул или ссылка") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField(article, { article = it }, "3117051557 или ссылка", Modifier.weight(1f), onDone = { lookup() })
                    FButton(if (loading) "…" else "Найти", height = 46.dp, enabled = !loading) { lookup() }
                }
            }
            if (loading) LoadingBar()
            error?.let { e -> ErrorLine(e, onCheck = { state.checkUrl = e.url; state.onCheckDone = { lookup() } }) }

            // --- карточка товара ---
            part.offer?.let { o ->
                Column(Modifier.fillMaxWidth().border(1.5.dp, Ink).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(o.title, style = T.title.copy(fontSize = 14.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    AnimatedAmount(o.price, T.h1.copy(fontSize = 30.sp), o.currency)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tag(if (o.available == false) "НЕТ В НАЛИЧИИ" else "В НАЛИЧИИ", filled = o.available != false)
                        Spacer(Modifier.weight(1f))
                        Text("обновлено ${ago(o.fetchedAt)}", style = T.small)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FButton("Открыть на Озоне", ghost = true, height = 38.dp, modifier = Modifier.weight(1f)) { onOpenUrl(o.url) }
                        FButton("Обновить", ghost = true, height = 38.dp) { article = o.sku; lookup() }
                    }
                }
            }

            if (part.status == Status.BOUGHT) {
                Field("Сколько заплатил, ֏") {
                    FField(paid, { v ->
                        paid = v.filter { it.isDigit() }
                        state.update(slot) { p -> p.copy(paid = paid.toDoubleOrNull()) }
                    }, part.offer?.price?.toLong()?.toString() ?: "0", Modifier.fillMaxWidth(), number = true)
                }
            }

            // --- размеры (для проверки «влезет ли») ---
            if (part.status != Status.NONE && slot in setOf(Slot.GPU, Slot.COOLER, Slot.CASE)) {
                val d = dimsOf(state.build)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("РАЗМЕРЫ, ММ", style = T.caps)
                    when (slot) {
                        Slot.GPU -> DimField(slot, "len", "Длина видеокарты", part.dims["len"], d.gpuLen, state)
                        Slot.COOLER -> if (d.aio != null) DimField(slot, "rad", "Радиатор СЖО (240 / 280 / 360)", part.dims["rad"], d.aio, state)
                            else DimField(slot, "h", "Высота кулера", part.dims["h"], d.coolerH, state)
                        Slot.CASE -> {
                            DimField(slot, "gpuMax", "Макс. длина видеокарты", part.dims["gpuMax"], d.caseGpuMax, state)
                            DimField(slot, "coolerMax", "Макс. высота кулера", part.dims["coolerMax"], d.caseCoolerMax, state)
                            DimField(slot, "radMax", "Макс. радиатор СЖО", part.dims["radMax"], d.caseRadMax, state)
                        }
                        else -> {}
                    }
                    Text("Пусто — значение подставится автоматически. Точные цифры есть в характеристиках товара на Озоне.", style = T.small)
                }
            }

            // --- характеристики ---
            val details = Detect.details(slot, part)
            if (details.isNotEmpty()) {
                Column {
                    Text("ХАРАКТЕРИСТИКИ", style = T.caps)
                    Spacer(Modifier.height(6.dp))
                    details.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEach { (k, v) ->
                                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                    Text(k.uppercase(), style = T.caps.copy(fontSize = 9.sp))
                                    Text(v, style = T.title.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Divider()
                    }
                }
            } else if (part.status != Status.NONE && (part.name.isNotBlank() || part.offer != null)) {
                Text("Модель не распознана. Напиши в названии точную модель — например, «${example(slot)}» — чтобы посчитать характеристики и FPS.", style = T.body)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FButton("Очистить", ghost = true) {
                    state.clear(slot); name = ""; article = ""; paid = ""; results = emptyList(); error = null
                }
                Spacer(Modifier.weight(1f))
                FButton("Готово") { onClose() }
            }
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label.uppercase(), style = T.caps)
        content()
    }
}

@Composable
private fun LoadingBar() {
    val t = rememberInfiniteTransition(label = "load")
    val x by t.animateFloat(-0.3f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "x")
    Box(Modifier.fillMaxWidth().height(3.dp).background(Line)) {
        Box(
            Modifier
                .fillMaxWidth(0.3f)
                .fillMaxHeight()
                .padding(start = 0.dp)
                .offsetFraction(x)
                .background(Ink),
        )
    }
}

/** Сдвиг по горизонтали на долю ширины родителя. */
private fun Modifier.offsetFraction(f: Float): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val p = measurable.measure(constraints)
        layout(p.width, p.height) { p.place(((p.width / 0.3f) * f).toInt(), 0) }
    },
)

@Composable
private fun ErrorLine(e: OzonException, onCheck: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.width(3.dp).height(36.dp).background(Ink))
        Spacer(Modifier.width(10.dp))
        Text(e.message ?: "Ошибка", style = T.title.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp), modifier = Modifier.weight(1f))
        if (e.antibot && e.url != null) FButton("Пройти проверку", ghost = true, height = 34.dp) { onCheck() }
    }
}

private fun example(slot: Slot) = when (slot) {
    Slot.CPU -> "Ryzen 7 9800X3D"
    Slot.COOLER -> "DeepCool AK620"
    Slot.MOTHERBOARD -> "B850M WiFi"
    Slot.RAM -> "DDR5 6000 CL30 2x16 ГБ"
    Slot.GPU -> "RTX 5070"
    Slot.SSD -> "Samsung 990 Pro 2 ТБ"
    Slot.HDD -> "Seagate 4 ТБ 7200"
    Slot.PSU -> "850W Gold"
    Slot.CASE -> "ATX Mid-Tower"
    Slot.MONITOR -> "27\" 2560x1440 165 Гц"
    Slot.KEYBOARD -> "механическая TKL"
    Slot.MOUSE -> "беспроводная 26000 dpi"
}

private fun ago(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60000).toInt()
    return when {
        m < 1 -> "только что"
        m < 60 -> "$m мин назад"
        m < 60 * 24 -> "${m / 60} ч назад"
        else -> "${m / 60 / 24} дн назад"
    }
}

@Composable
private fun DimField(slot: Slot, key: String, label: String, manual: Int?, auto: Mm?, state: AppState) {
    var text by remember(slot, key) { mutableStateOf(manual?.toString().orEmpty()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = T.body, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        FField(
            text,
            { v ->
                text = v.filter { it.isDigit() }.take(3)
                state.setDim(slot, key, text.toIntOrNull())
            },
            auto?.let { if (manual == null) "${it.v} · ${it.src.label}" else "${it.v}" } ?: "мм",
            Modifier.width(150.dp),
            number = true,
        )
    }
}
