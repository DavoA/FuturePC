package com.dave.futurepc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dave.futurepc.engine.Check
import com.dave.futurepc.engine.Detect
import com.dave.futurepc.engine.GAMES
import com.dave.futurepc.engine.Level
import com.dave.futurepc.engine.Res
import com.dave.futurepc.engine.Specs
import com.dave.futurepc.engine.BuildDims
import com.dave.futurepc.engine.GameProfile
import com.dave.futurepc.engine.LIBRARY
import com.dave.futurepc.engine.compatibility
import com.dave.futurepc.engine.dimsOf
import com.dave.futurepc.engine.gameFor
import com.dave.futurepc.engine.estimateFps
import com.dave.futurepc.engine.formatAmd
import com.dave.futurepc.engine.fpsTier
import com.dave.futurepc.engine.power
import com.dave.futurepc.engine.sumOf
import com.dave.futurepc.engine.totals
import com.dave.futurepc.model.Slot
import com.dave.futurepc.ui.ASSEMBLY
import com.dave.futurepc.model.MyGame
import com.dave.futurepc.model.Status

private enum class Tab(val label: String) { SPECS("Характеристики"), COMPAT("Совместимость"), GAMES("Игры") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(state: AppState, camera: SceneCamera, onOpenUrl: (String) -> Unit) {
    val build = state.build
    val specs = remember(build) { Detect.specs(build) }
    val checks = remember(build) { compatibility(build, specs) }
    val statuses = remember(build) { Slot.entries.associateWith { build[it].status } }
    val dims = remember(build) { dimsOf(build, specs) }
    var addingGame by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.SPECS) }
    val snack = remember { SnackbarHostState() }
    val list = rememberLazyListState()

    LaunchedEffect(state.message) {
        val m = state.message ?: return@LaunchedEffect
        state.message = null
        snack.showSnackbar(m)
    }

    BackHandler(enabled = state.selecting || state.share != null) {
        if (state.share != null) state.share = null else { state.selecting = false; state.picked = emptySet() }
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Header(state) }
            item {
                AnimatedVisibility(state.share != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    ShareBar(state.share.orEmpty(), onPick = { slot ->
                        val text = state.share.orEmpty()
                        state.share = null
                        state.editing = slot
                        state.pendingQuery = text
                    }, onClose = { state.share = null })
                }
            }
            item { Summary(state) }
            item {
                SceneCard(state, camera, statuses, dims)
            }
            item {
                SectionTitle("Детали") {
                    FChip(if (state.selecting) "Готово" else "Посчитать выбранные", on = state.selecting) {
                        state.selecting = !state.selecting
                        if (!state.selecting) state.picked = emptySet()
                    }
                }
            }
            item {
                AnimatedVisibility(state.selecting, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    FlowRow(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FChip("Всё") { state.picked = Slot.entries.toSet() }
                        FChip("Системный блок") { state.picked = Slot.entries.filter { it.inCase }.toSet() }
                        FChip("Периферия") { state.picked = Slot.entries.filter { !it.inCase }.toSet() }
                        FChip("Ещё не куплено") { state.picked = Slot.entries.filter { build[it].status == Status.PLANNED }.toSet() }
                        FChip("Сбросить") { state.picked = emptySet() }
                    }
                }
            }
            items(Slot.entries, key = { it.id }) { slot ->
                PartRow(
                    slot = slot,
                    state = state,
                    onClick = {
                        if (state.selecting) state.togglePick(slot)
                        else {
                            if (!slot.inCase) camera.desk = true
                            state.editing = slot
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(10.dp)) }
            item { Tabs(tab, checks) { tab = it } }
            when (tab) {
                Tab.SPECS -> item { SpecsPanel(state, specs, dims) }
                Tab.COMPAT -> items(checks.size) { i -> CheckRow(checks[i]) }
                Tab.GAMES -> item { GamesPanel(state, specs) { addingGame = true } }
            }
            item { Spacer(Modifier.height(if (state.selecting) 120.dp else 40.dp).navigationBarsPadding()) }
        }

        // итог по выбранным
        AnimatedVisibility(
            state.selecting,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val (sum, missing) = sumOf(build, state.picked)
            Row(
                Modifier.fillMaxWidth().background(Ink).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Выбрано: ${state.picked.size}", color = Color(0xFFBBBBBB), fontSize = 12.sp)
                    if (missing > 0) Text("$missing без цены — добавь артикул", color = Color(0xFF999999), fontSize = 11.sp)
                }
                AnimatedAmount(sum, T.h1.copy(color = Paper, fontSize = 26.sp))
            }
        }

        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = if (state.selecting) 90.dp else 24.dp).navigationBarsPadding()) { data ->
            Snackbar(containerColor = Ink, contentColor = Paper) { Text(data.visuals.message, fontWeight = FontWeight.SemiBold) }
        }
    }

    if (addingGame) AddGameSheet(state) { addingGame = false }

    state.editing?.let { slot ->
        PartSheet(state = state, slot = slot, onOpenUrl = onOpenUrl, onClose = { state.editing = null })
    }
}

// ---------------- шапка ----------------

@Composable
private fun Header(state: AppState) {
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo()
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("FuturePC", style = T.brand)
                Text(state.build.name, style = T.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LiveDot()
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(38.dp).border(1.5.dp, Ink).clickable { state.toggleDark() },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    drawCircle(Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    drawArc(Ink, -90f, 180f, true)
                }
            }
            Spacer(Modifier.width(8.dp))
            val spin = rememberInfiniteTransition(label = "spin")
            val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "a")
            Row(
                Modifier.height(38.dp).border(1.5.dp, Ink).clickable { state.refreshAll(force = true) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Refresh, null, tint = Ink, modifier = Modifier.size(18.dp).rotate(if (state.refreshing) angle else 0f))
                Spacer(Modifier.width(6.dp))
                Text("Цены", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Ink)
            }
        }
        Divider(Ink, 1.5.dp)
    }
}

@Composable
private fun Logo() {
    val t = rememberInfiniteTransition(label = "logo")
    val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
    Canvas(Modifier.size(20.dp, 28.dp)) {
        val s = 2.dp.toPx()
        drawRect(Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(s))
        val top = 4.dp.toPx() + (size.height - 12.dp.toPx()) * y
        drawRect(Ink, topLeft = androidx.compose.ui.geometry.Offset(4.dp.toPx(), top), size = androidx.compose.ui.geometry.Size(size.width - 8.dp.toPx(), 3.dp.toPx()))
    }
}

@Composable
private fun LiveDot() {
    val t = rememberInfiniteTransition(label = "live")
    val k by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800)), label = "k")
    Canvas(Modifier.size(18.dp)) {
        val c = center
        drawCircle(Ink.copy(alpha = 1f - k), radius = 4.dp.toPx() + 6.dp.toPx() * k, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        drawCircle(Ink, radius = 4.dp.toPx(), center = c)
    }
}

// ---------------- «Поделиться» ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareBar(text: String, onPick: (Slot) -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Ink).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ссылка с Озона", color = Paper, fontWeight = FontWeight.Bold)
                Text("К какой детали добавить?", color = Color(0xFFAAAAAA), fontSize = 12.sp)
            }
            Icon(Icons.Default.Close, null, tint = Paper, modifier = Modifier.size(24.dp).clickable(onClick = onClose))
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Slot.entries.forEach { s ->
                Box(Modifier.height(32.dp).border(1.dp, Paper).clickable { onPick(s) }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(s.label, color = Paper, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text(text, color = Color(0xFF777777), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

// ---------------- итоги ----------------

@Composable
private fun Summary(state: AppState) {
    val t = totals(state.build)
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${t.boughtCount}", style = T.h1.copy(fontSize = 38.sp))
            Text("/${Slot.entries.size} куплено", style = T.small.copy(fontSize = 14.sp), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Slot.entries.forEach { s ->
                val st = state.build[s].status
                val bg by animateColorAsState(if (st == Status.BOUGHT) Ink else Paper, tween(400), label = "cell")
                Box(
                    Modifier.size(width = 46.dp, height = 30.dp).background(bg).clickable { state.editing = s },
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(
                            if (st == Status.NONE) Dashed else Ink,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = if (st == Status.NONE) PathEffect.dashPathEffect(floatArrayOf(6f, 5f)) else null),
                        )
                    }
                    Text(s.short, style = T.code.copy(fontSize = 8.sp, color = when (st) { Status.BOUGHT -> Paper; Status.NONE -> Mute; else -> Ink }), modifier = Modifier.padding(4.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Money("Потрачено", t.bought)
            Money("Осталось", t.left)
            Column(horizontalAlignment = Alignment.End) {
                Text("ВСЯ СБОРКА", style = T.caps)
                AnimatedAmount(t.total, T.h1.copy(fontSize = 24.sp))
                if (t.unknown > 0) Text("+${t.unknown} без цены", style = T.small.copy(fontSize = 11.sp))
            }
        }
    }
    Divider()
}

@Composable
private fun Money(label: String, v: Double) {
    Column {
        Text(label.uppercase(), style = T.caps)
        AnimatedAmount(v, T.price.copy(fontSize = 17.sp))
    }
}

// ---------------- сцена ----------------

@Composable
private fun SceneCard(state: AppState, camera: SceneCamera, statuses: Map<Slot, Status>, dims: BuildDims) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(400.dp)
            .clipToBounds()
            .background(Paper),
    ) {
        DotGrid()
        Scene3D(
            camera = camera,
            statuses = statuses,
            selected = state.editing,
            dims = dims,
            rgb = state.settings.rgb,
            cables = state.settings.cables,
            onTap = { slot -> if (slot != null) { if (state.selecting) state.togglePick(slot) else state.editing = slot } },
        )
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FChip("Изо") { camera.yaw = View3D.ISO.yaw; camera.pitch = View3D.ISO.pitch; camera.lastTouch = System.currentTimeMillis() }
                FChip("Бок") { camera.yaw = View3D.SIDE.yaw; camera.pitch = View3D.SIDE.pitch; camera.lastTouch = System.currentTimeMillis() }
                FChip("Фронт") { camera.yaw = View3D.FRONT.yaw; camera.pitch = View3D.FRONT.pitch; camera.lastTouch = System.currentTimeMillis() }
                FChip("Сверху") { camera.yaw = View3D.TOP.yaw; camera.pitch = View3D.TOP.pitch; camera.lastTouch = System.currentTimeMillis() }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FChip(if (camera.desk) "Стол" else "Корпус", on = camera.desk) { camera.desk = !camera.desk }
                FChip(if (camera.exploded) "Собрать" else "Разобрать", on = camera.exploded) { camera.stopAssembly(); camera.exploded = !camera.exploded }
                FChip(if (camera.assembly >= 0f) "Стоп" else "По шагам", on = camera.assembly >= 0f) {
                    if (camera.assembly >= 0f) camera.stopAssembly() else camera.startAssembly()
                }
                FChip("Кабели", on = state.settings.cables) { state.toggleCables() }
                FChip("RGB", on = state.settings.rgb) { state.toggleRgb() }
            }
        }
        // подпись шага сборки
        val step = camera.assembly
        AnimatedVisibility(step >= 0f, modifier = Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
            val i = step.toInt().coerceIn(0, ASSEMBLY.size - 1)
            val (slot, tip) = ASSEMBLY[i]
            Column(Modifier.fillMaxWidth().padding(12.dp).background(Ink).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ШАГ ${i + 1}/${ASSEMBLY.size}", style = T.code.copy(color = Paper))
                    Spacer(Modifier.width(10.dp))
                    Text(slot.label, color = Paper, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                }
                Text(tip, color = Paper.copy(alpha = 0.75f), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).background(Paper.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((step / ASSEMBLY.size).coerceIn(0f, 1f)).background(Paper))
                }
            }
        }
        if (camera.assembly < 0f) Row(Modifier.align(Alignment.BottomStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Legend(Status.BOUGHT, "Куплено"); Legend(Status.PLANNED, "Хочу"); Legend(Status.NONE, "Не выбрано")
        }
    }
    Divider(Ink, 1.5.dp)
}

@Composable
private fun DotGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val step = 22.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) { drawCircle(Grid, 1.1f, androidx.compose.ui.geometry.Offset(x, y)); x += step }
            y += step
        }
    }
}

@Composable
private fun Legend(st: Status, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(11.dp)) {
            when (st) {
                Status.BOUGHT -> drawRect(Ink)
                Status.PLANNED -> drawRect(Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                Status.NONE -> drawRect(Dashed, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
            }
        }
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 11.sp, color = Ink2)
    }
}

// ---------------- строки деталей ----------------

@Composable
private fun PartRow(slot: Slot, state: AppState, onClick: () -> Unit) {
    val p = state.build[slot]
    val picked = slot in state.picked
    val bg by animateColorAsState(if (state.selecting && picked) Soft else Paper, label = "row")
    Column {
        Row(
            Modifier.fillMaxWidth().background(bg).clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(state.selecting) {
                Box(Modifier.padding(end = 12.dp).size(24.dp).border(1.5.dp, Ink).background(if (picked) Ink else Paper), contentAlignment = Alignment.Center) {
                    if (picked) Icon(Icons.Default.Check, null, tint = Paper, modifier = Modifier.size(16.dp))
                }
            }
            CodeBox(slot.short, p.status)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(slot.label.uppercase(), style = T.caps)
                Text(
                    if (p.status == Status.NONE) "Не выбрано" else p.displayName,
                    style = T.title.copy(color = if (p.status == Status.NONE) Mute else Ink, fontWeight = if (p.status == Status.NONE) FontWeight.Normal else FontWeight.SemiBold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (p.status != Status.NONE) {
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = 70.dp)) {
                    val trend = state.trends[slot]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AnimatedAmount(p.price, T.price.copy(textDecoration = if (p.status == Status.PLANNED && p.offer?.available == false) androidx.compose.ui.text.style.TextDecoration.LineThrough else null), p.offer?.currency ?: "AMD")
                        if (trend != null) Text(if (trend > 0) " ↑" else " ↓", style = T.price)
                    }
                    Text(
                        when {
                            p.status == Status.BOUGHT -> "куплено"
                            p.offer?.available == false -> "нет в наличии"
                            p.offer != null -> "Озон"
                            else -> "без цены"
                        },
                        style = T.small.copy(fontSize = 11.sp),
                    )
                }
            }
        }
        Divider()
    }
}

// ---------------- вкладки ----------------

@Composable
private fun Tabs(tab: Tab, checks: List<Check>, onTab: (Tab) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Tab.entries.forEach { t ->
                val on = t == tab
                val color by animateColorAsState(if (on) Ink else Mute, label = "tab")
                val ink by animateFloatAsState(if (on) 1f else 0f, tween(350), label = "ink")
                Column(Modifier.clickable { onTab(t) }.padding(top = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.label, color = color, fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = (-0.4).sp)
                        if (t == Tab.COMPAT) {
                            val errors = checks.count { it.level == Level.ERROR }
                            val warns = checks.count { it.level == Level.WARN }
                            if (errors + warns > 0) { Spacer(Modifier.width(6.dp)); Tag("${errors + warns}", filled = errors > 0) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.height(3.dp).fillMaxWidth(ink).background(Ink))
                }
            }
        }
        Divider()
    }
}

@Composable
private fun SpecsPanel(state: AppState, s: Specs, dims: BuildDims) {
    val b = state.build
    fun row(slot: Slot, v: String?, d: String?): Triple<Slot, String?, String?> = Triple(slot, v, d)
    fun gb(v: Int?) = v?.let { if (it >= 1000) "${it / 1000.0} ТБ".replace(".0 ", " ") else "$it ГБ" }
    val rows = listOf(
        row(Slot.CPU, s.cpu?.name, s.cpu?.let { "${it.cores} ядер / ${it.threads} потоков · до ${it.boost} ГГц · ${it.tdp} Вт" + if (it.x3d) " · 3D V-Cache" else "" }),
        row(Slot.GPU, s.gpu?.name, s.gpu?.let { "${it.vram} ГБ · ${it.tdp} Вт · ${it.up}" }),
        row(Slot.RAM, s.ram?.let { r -> r.size?.let { "$it ГБ ${r.type}" } }, s.ram?.let { r -> listOfNotNull(r.size?.let { "${r.sticks} × ${it / r.sticks} ГБ" }, r.speed?.let { "$it МГц" }, r.cl?.let { "CL$it" }, when (r.expo) { true -> "EXPO"; false -> "XMP"; null -> null }).joinToString(" · ") }),
        row(Slot.MOTHERBOARD, s.board?.let { "${it.chip} · ${it.socket}" }, s.board?.let { listOfNotNull(it.form, it.mem, it.wifi).joinToString(" · ") }),
        row(Slot.SSD, gb(s.ssd?.sizeGb), s.ssd?.let { listOfNotNull(if (it.nvme) "NVMe M.2" else null, it.gen).joinToString(" · ") }),
        row(Slot.HDD, gb(s.hdd?.sizeGb), s.hdd?.rpm?.let { "$it об/мин" }),
        row(Slot.PSU, s.psu?.watts?.let { "$it Вт" }, s.psu?.let { listOfNotNull(it.cert?.let { c -> "80+ $c" }, if (it.atx3) "ATX 3.x" else null).joinToString(" · ") }),
        row(Slot.COOLER, s.cooler?.type, null),
        row(Slot.CASE, s.case?.let { "Формат ${it.form}" }, null),
        row(Slot.MONITOR, s.monitor?.let { listOfNotNull(it.inches?.let { i -> "$i″" }, it.res?.label).joinToString(" · ").ifBlank { null } }, s.monitor?.let { listOfNotNull(it.hz?.let { h -> "$h Гц" }, it.panel).joinToString(" · ") }),
        row(Slot.KEYBOARD, s.keyboard?.let { if (it.mechanical) "Механическая" else "Клавиатура" }, s.keyboard?.let { listOfNotNull(if (it.wireless) "беспроводная" else "проводная", it.layout).joinToString(" · ") }),
        row(Slot.MOUSE, s.mouse?.dpi?.let { "$it DPI" }, s.mouse?.let { listOfNotNull(if (it.wireless) "беспроводная" else "проводная", it.grams?.let { g -> "$g г" }).joinToString(" · ") }),
    )
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        rows.forEach { (slot, v, d) ->
            val p = b[slot]
            val fallback = if (p.status != Status.NONE) p.displayName else null
            val value = v ?: fallback
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(slot.label.uppercase(), style = T.caps, modifier = Modifier.weight(1f))
                    when (p.status) {
                        Status.BOUGHT -> Tag("КУПЛЕНО", filled = true)
                        Status.PLANNED -> Tag("ПЛАН")
                        Status.NONE -> {}
                    }
                }
                Text(value ?: "Не выбрано", style = T.h2.copy(fontSize = 18.sp, color = if (value == null) Dashed else Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val desc = d?.ifBlank { null } ?: if (value != null && v == null) "Модель не распознана — допиши её в названии" else null
                if (desc != null) Text(desc, style = T.body.copy(fontSize = 13.sp))
            }
            Divider()
        }
        // размеры
        val sizeRows = listOfNotNull(
            dims.gpuLen?.let { "Длина видеокарты" to "${it.v} мм · ${it.src.label}" },
            dims.coolerH?.let { "Высота кулера" to "${it.v} мм · ${it.src.label}" },
            dims.aio?.let { "Радиатор СЖО" to "${it.v} мм · ${it.src.label}" },
            dims.caseGpuMax?.let { "Корпус: видеокарта до" to "${it.v} мм · ${it.src.label}" },
            dims.caseCoolerMax?.let { "Корпус: кулер до" to "${it.v} мм · ${it.src.label}" },
            dims.caseRadMax?.let { "Корпус: радиатор до" to "${it.v} мм · ${it.src.label}" },
        )
        if (sizeRows.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("РАЗМЕРЫ", style = T.caps)
            Spacer(Modifier.height(4.dp))
            sizeRows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(k, style = T.body, modifier = Modifier.weight(1f))
                    Text(v, style = T.title.copy(fontSize = 14.sp))
                }
            }
            val ok = dims.gpuFits && dims.coolerFits && dims.aioFits
            Text(
                when {
                    !dims.caseChosen -> "Выбери корпус — проверю, всё ли влезет. Точные размеры можно ввести в карточке детали."
                    ok -> "Всё влезает в корпус."
                    else -> "Что-то не влезает — подробности во вкладке «Совместимость»."
                },
                style = T.small, modifier = Modifier.padding(top = 4.dp),
            )
        }
        // энергопотребление
        val pw = power(s)
        val watts = s.psu?.watts
        val scale = maxOf(watts ?: 0, pw.recommended, pw.typical, 1) * 1.08f
        val fill by animateFloatAsState(pw.typical / scale, tween(1100, easing = FastOutSlowInEasing), label = "pw")
        val rec by animateFloatAsState(pw.recommended / scale, tween(1100, easing = FastOutSlowInEasing), label = "rec")
        Spacer(Modifier.height(18.dp))
        Text("ЭНЕРГОПОТРЕБЛЕНИЕ", style = T.caps)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(14.dp).border(1.5.dp, Ink)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Ink))
            Canvas(Modifier.fillMaxSize()) { val x = size.width * rec; drawLine(Ink, androidx.compose.ui.geometry.Offset(x, -6f), androidx.compose.ui.geometry.Offset(x, size.height + 6f), 3f) }
        }
        Spacer(Modifier.height(6.dp))
        Text("Под нагрузкой ≈ ${pw.typical} Вт · рекомендуемый БП ${pw.recommended} Вт" + (watts?.let { " · твой $it Вт" } ?: ""), style = T.body.copy(fontSize = 13.sp))
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CheckRow(c: Check) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
            val (sym, filled) = when (c.level) { Level.ERROR -> "✕" to true; Level.WARN -> "!" to false; Level.INFO -> "i" to false; Level.OK -> "✓" to false }
            Box(
                Modifier.size(34.dp).background(if (filled) Ink else Paper).border(if (c.level == Level.WARN) 3.dp else 1.5.dp, Ink),
                contentAlignment = Alignment.Center,
            ) { Text(sym, fontFamily = Mono, fontWeight = FontWeight.ExtraBold, color = if (filled) Paper else Ink) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(c.title, style = T.title.copy(fontWeight = FontWeight.Bold))
                Text(c.text, style = T.body)
            }
        }
        Divider()
    }
}

@Composable
private fun GamesPanel(state: AppState, s: Specs, onAdd: () -> Unit) {
    val monRes = s.monitor?.res
    var res by rememberSaveable(monRes) { mutableStateOf(monRes ?: Res.QHD) }
    var upscale by rememberSaveable { mutableStateOf(false) }
    val mine = state.settings.games
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        if (s.cpu == null || s.gpu == null) {
            Text("Нужны процессор и видеокарта с распознанной моделью — тогда посчитаю FPS.", style = T.body, modifier = Modifier.padding(vertical = 16.dp))
            return@Column
        }
        Segmented(Res.entries.map { it to it.label }, res, height = 36.dp) { res = it }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = upscale, onCheckedChange = { upscale = it },
                colors = SwitchDefaults.colors(checkedTrackColor = Ink, checkedThumbColor = Paper, uncheckedTrackColor = Paper, uncheckedThumbColor = Ink, uncheckedBorderColor = Ink),
            )
            Spacer(Modifier.width(10.dp))
            Text("DLSS / FSR «Качество»", style = T.title)
        }
        if (monRes != null) Text("Разрешение взято с монитора: ${monRes.label}${s.monitor?.hz?.let { ", $it Гц" } ?: ""}", style = T.small, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FChip("+ Добавить игру", on = true) { onAdd() }
            if (mine.isNotEmpty()) FChip(if (state.settings.onlyMyGames) "Только мои" else "Все игры", on = state.settings.onlyMyGames) { state.setOnlyMine(!state.settings.onlyMyGames) }
        }
        Spacer(Modifier.height(4.dp))

        val my = mine.mapNotNull { g -> gameFor(g.id, g.name, g.profile)?.let { it to true } }
        val base = if (state.settings.onlyMyGames && my.isNotEmpty()) emptyList() else GAMES.filter { g -> mine.none { it.id == g.id } }.map { it to false }
        val all = my + base
        val results = all.map { (g, isMine) -> Triple(g, isMine, estimateFps(s, g, res, upscale)) }
        val maxFps = results.maxOfOrNull { it.third?.fps ?: 0 } ?: 0
        val scaleMax = when { maxFps > 400 -> ((maxFps + 99) / 100) * 100; maxFps > 240 -> 300; else -> 240 }.toFloat()
        val hz = s.monitor?.hz ?: 144
        if (my.isNotEmpty()) { Text("МОИ ИГРЫ", style = T.caps, modifier = Modifier.padding(top = 10.dp)) }
        results.forEachIndexed { idx, (g, isMine, r) ->
            if (r == null) return@forEachIndexed
            if (!isMine && idx == my.size && my.isNotEmpty()) Text("ОСТАЛЬНЫЕ", style = T.caps, modifier = Modifier.padding(top = 14.dp))
            val w by animateFloatAsState((r.fps / scaleMax).coerceAtMost(1f), tween(1000, easing = FastOutSlowInEasing), label = "bar")
            val n by animateFloatAsState(r.fps.toFloat(), tween(900), label = "fps")
            Column(Modifier.padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = T.title.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${g.preset} · ${res.label}", style = T.small)
                    }
                    Text(n.toInt().toString(), style = T.h1.copy(fontSize = 26.sp))
                    Text(" fps", style = T.small, modifier = Modifier.padding(bottom = 4.dp))
                    if (isMine) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.Close, "Убрать", tint = Mute, modifier = Modifier.padding(bottom = 6.dp).size(18.dp).clickable { state.removeGame(g.id) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(12.dp)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(w).background(Ink))
                    Canvas(Modifier.fillMaxSize()) {
                        listOf(60, hz).distinct().filter { it < scaleMax }.forEach { m ->
                            val x = size.width * m / scaleMax
                            drawLine(Mute, androidx.compose.ui.geometry.Offset(x, -3f), androidx.compose.ui.geometry.Offset(x, size.height + 3f), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fpsTier(r.fps), style = T.small.copy(color = Ink2), modifier = Modifier.weight(1f))
                    Tag(r.limit.label)
                }
            }
            Divider()
        }
        val mfg = s.gpu.name.contains("RTX 50")
        Text(
            "Примерная оценка для ${s.cpu.name} + ${s.gpu.name}: по относительной производительности железа и типичным тестам. " +
                (if (mfg) "С генерацией кадров DLSS 4 (×2–×4) в одиночных играх FPS на экране будет кратно выше. " else "") +
                "Пунктир — 60 и $hz Гц.",
            style = T.small, modifier = Modifier.padding(vertical = 14.dp),
        )
    }
}

/** Добавить игру: из библиотеки или свою по профилю нагрузки. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddGameSheet(state: AppState, onClose: () -> Unit) {
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var q by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf(GameProfile.AAA) }
    val mine = state.settings.games.map { it.id }.toSet()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        shape = androidx.compose.ui.graphics.RectangleShape,
        containerColor = Paper,
        dragHandle = { Box(Modifier.padding(vertical = 10.dp).size(40.dp, 4.dp).background(Ink)) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Добавить игру", style = T.h1.copy(fontSize = 24.sp), modifier = Modifier.weight(1f))
                Icon(Icons.Default.Close, "Закрыть", tint = Ink, modifier = Modifier.size(28.dp).clickable(onClick = onClose))
            }
            FField(q, { q = it }, "Название игры", Modifier.fillMaxWidth())
            val found = LIBRARY.filter { q.isBlank() || it.name.contains(q.trim(), ignoreCase = true) }
            if (found.isNotEmpty()) {
                Text("ИЗ БИБЛИОТЕКИ", style = T.caps)
                Column(Modifier.border(1.5.dp, Ink)) {
                    found.forEachIndexed { i, g ->
                        val added = g.id in mine
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !added) { state.addGame(MyGame(g.id, g.name)); state.message = "${g.name} — добавлена" }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(g.name, style = T.title)
                                Text(g.preset, style = T.small)
                            }
                            if (added) Icon(Icons.Default.Check, null, tint = Ink, modifier = Modifier.size(18.dp))
                            else Text("+", style = T.h2)
                        }
                        if (i < found.size - 1) Divider()
                    }
                }
            }
            if (q.isNotBlank()) {
                Text("НЕТ В СПИСКЕ? ДОБАВЬ ПО ТИПУ НАГРУЗКИ", style = T.caps)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GameProfile.entries.forEach { p -> FChip(p.label, on = p == profile) { profile = p } }
                }
                Text("Похоже на: ${profile.hint}", style = T.small)
                FButton("Добавить «${q.trim()}»", modifier = Modifier.fillMaxWidth()) {
                    val id = "custom-" + q.trim().lowercase().replace(Regex("[^a-zа-я0-9]+"), "-")
                    state.addGame(MyGame(id, q.trim(), profile.id))
                    state.message = "${q.trim()} — добавлена"
                    q = ""
                }
            }
        }
    }
}

@Suppress("unused")
private fun money(v: Double?) = formatAmd(v)
