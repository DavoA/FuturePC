package com.dave.futurepc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.dave.futurepc.engine.BuildDims
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------- геометрия сцены (сборка 3D) ----------------
// Единицы ≈ миллиметры. X — поперёк корпуса (плата у правой стенки), Y — вниз,
// Z — к передней панели. Центр корпуса = (0,0,0), стол на y = 226.

private enum class Kind { SHELL, PLAIN, GPU, FINS, PUMP, RADIATOR, PSU, RAM, MONITOR, KEYBOARD, MOUSE }

private class Box(val slot: Slot, val x: Float, val y: Float, val z: Float, val w: Float, val h: Float, val d: Float, val kind: Kind = Kind.PLAIN)

/** Детали зависят от размеров: длина видеокарты, высота кулера или СЖО. */
private fun layout(dims: BuildDims): List<Box> {
    val list = ArrayList<Box>()
    list += Box(Slot.CASE, 0f, 0f, 0f, 230f, 450f, 470f, Kind.SHELL)
    list += Box(Slot.MOTHERBOARD, 108f, -55f, -40f, 6f, 300f, 290f)
    list += Box(Slot.CPU, 100f, -125f, -55f, 8f, 48f, 48f)
    val aio = dims.aio
    if (aio != null) {
        list += Box(Slot.COOLER, 90f, -125f, -55f, 12f, 58f, 58f, Kind.PUMP)
        val len = aio.v.toFloat().coerceIn(120f, 430f)
        list += Box(Slot.COOLER, 8f, -196f, 10f, 125f, 28f, len, Kind.RADIATOR)
    } else {
        val h = (dims.coolerH?.v ?: 155).toFloat().coerceIn(40f, 200f)
        list += Box(Slot.COOLER, 92f - h / 2, -125f, -55f, h, 122f, 62f, Kind.FINS)
    }
    list += Box(Slot.RAM, 88f, -122f, 12f, 34f, 116f, 6f, Kind.RAM)
    list += Box(Slot.RAM, 88f, -122f, 26f, 34f, 116f, 6f, Kind.RAM)
    val gl = (dims.gpuLen?.v ?: 270).toFloat().coerceIn(150f, 430f)
    list += Box(Slot.GPU, 44f, 22f, -195f + gl / 2, 118f, 52f, gl, Kind.GPU)
    list += Box(Slot.SSD, 101.5f, -42f, 70f, 5f, 22f, 80f)
    list += Box(Slot.HDD, -30f, 175f, 150f, 100f, 26f, 146f)
    list += Box(Slot.PSU, 22f, 176f, -128f, 150f, 84f, 170f, Kind.PSU)
    list += Box(Slot.MONITOR, -520f, -60f, -20f, 560f, 320f, 22f, Kind.MONITOR)
    list += Box(Slot.MONITOR, -520f, 158f, -28f, 34f, 116f, 16f)
    list += Box(Slot.MONITOR, -520f, 221f, -20f, 190f, 10f, 120f)
    list += Box(Slot.KEYBOARD, -520f, 219f, 250f, 420f, 14f, 140f, Kind.KEYBOARD)
    list += Box(Slot.MOUSE, -225f, 216f, 262f, 62f, 20f, 104f, Kind.MOUSE)
    return list
}

private val EXPLODE = mapOf(
    Slot.MOTHERBOARD to V(140f, 0f, 0f), Slot.CPU to V(-40f, -150f, 0f), Slot.COOLER to V(-190f, -80f, 0f),
    Slot.RAM to V(-120f, -120f, 60f), Slot.GPU to V(-200f, 60f, 30f), Slot.SSD to V(-120f, 20f, 140f),
    Slot.HDD to V(-170f, 70f, 160f), Slot.PSU to V(-60f, 160f, -60f),
    Slot.MONITOR to V(0f, -60f, -40f), Slot.KEYBOARD to V(0f, -40f, 60f), Slot.MOUSE to V(40f, -40f, 60f),
)

/** Порядок пошаговой сборки и подсказки к шагам. */
val ASSEMBLY: List<Pair<Slot, String>> = listOf(
    Slot.CASE to "Корпус: снять стекло, вынуть мелочь из коробки",
    Slot.PSU to "Блок питания — вниз, вентилятором к полу (если есть фильтр)",
    Slot.MOTHERBOARD to "Плата на стойки: сначала заглушка I/O, если она не встроена",
    Slot.CPU to "Процессор: совместить треугольник с меткой на сокете, без усилия",
    Slot.RAM to "Память в слоты A2 и B2 (второй и четвёртый от процессора) до щелчка",
    Slot.COOLER to "Охлаждение: снять плёнку с подошвы, прижать крест-накрест",
    Slot.SSD to "SSD в верхний слот M.2 — под радиатор платы",
    Slot.HDD to "HDD в корзину: кабель SATA к плате и питание SATA от БП",
    Slot.GPU to "Видеокарта в верхний PCIe x16, кабель 12V-2x6 — до упора",
    Slot.MONITOR to "Монитор подключай к видеокарте, а не к плате",
    Slot.KEYBOARD to "Клавиатура — в любой USB",
    Slot.MOUSE to "Мышь. В BIOS: обновить прошивку и включить EXPO",
)

private data class V(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V) = V(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V) = V(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V(x * k, y * k, z * k)
    fun at(i: Int) = when (i) { 0 -> x; 1 -> y; else -> z }
}

enum class View3D(val yaw: Float, val pitch: Float) { ISO(38f, -20f), SIDE(90f, -4f), FRONT(0f, -8f), TOP(30f, -60f) }

/** Как рисовать деталь — по статусу и теме. */
private class Look(val fill: Color, val top: Color, val side: Color, val edge: Color, val deco: Color, val dashed: Boolean, val width: Float, val solid: Boolean)

private fun look(status: Status): Look {
    val dark = Palette.dark
    return when (status) {
        Status.BOUGHT -> if (!dark) Look(Color(0xFF141414), Color(0xFF2E2E2E), Color(0xFF1E1E1E), Color.Black, Color(0xFF5E5E5E), false, 2.2f, true)
        else Look(Color(0xFFE8E8E8), Color(0xFFFFFFFF), Color(0xFFD2D2D2), Color.Black, Color(0xFF8A8A8A), false, 2f, true)
        Status.PLANNED -> if (!dark) Look(Color.White, Color(0xFFFAFAFA), Color(0xFFEFEFEF), Ink, Ink, false, 2.2f, false)
        else Look(Color(0xFF0E0E0E), Color(0xFF1A1A1A), Color(0xFF141414), Ink, Ink, false, 2f, false)
        Status.NONE -> Look(Paper.copy(alpha = 0.08f), Paper.copy(alpha = 0.08f), Paper.copy(alpha = 0.08f), Dashed, Dashed, true, 1.6f, false)
    }
}

private class Face(val slot: Slot, val pts: List<Offset>, val color: Color, val look: Look, val alpha: Float, val box: Box, val face: Int, val world: List<V>)
private class Group(val slot: Slot, val min: V, val max: V, val depth: Float, val faces: List<Face>, val draw: (DrawScope.() -> Unit)? = null)

/** Состояние камеры и сцены, которое переживает перерисовки. */
class SceneCamera {
    var yaw by mutableStateOf(View3D.ISO.yaw)
    var pitch by mutableStateOf(View3D.ISO.pitch)
    var desk by mutableStateOf(false)
    var exploded by mutableStateOf(false)
    var lastTouch by mutableLongStateOf(0L)
    /** Пошаговая сборка: номер запуска (0 — не запускалась) и текущий прогресс в шагах (-1 — выкл). */
    var assemblyRun by mutableIntStateOf(0)
    var assembly by mutableFloatStateOf(-1f)
    internal var hits: List<Pair<Slot, List<Offset>>> = emptyList()

    fun startAssembly() {
        exploded = false
        assemblyRun++
    }

    fun stopAssembly() {
        assembly = -1f
        assemblyRun = 0
    }
}

/**
 * Нативная 3D-сцена: корпус с комплектующими и стол с периферией. Детали — параллелепипеды
 * с перспективой; порядок отрисовки считается для деталей целиком (см. depthOrder).
 */
@Composable
fun Scene3D(
    camera: SceneCamera,
    statuses: Map<Slot, Status>,
    selected: Slot?,
    dims: BuildDims,
    rgb: Boolean,
    cables: Boolean,
    onTap: (Slot?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val yawA = remember { Animatable(camera.yaw) }
    val pitchA = remember { Animatable(camera.pitch) }
    val intro = remember { Animatable(0f) }
    val explode by animateFloatAsState(if (camera.exploded) 1f else 0f, tween(900, easing = FastOutSlowInEasing), label = "explode")
    val deskK by animateFloatAsState(if (camera.desk) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow), label = "desk")
    var time by remember { mutableFloatStateOf(0f) }
    val boxes = remember(dims) { layout(dims) }

    // подпрыгивание детали при смене статуса
    val pulse = remember { Animatable(0f) }
    var pulseSlot by remember { mutableStateOf<Slot?>(null) }
    var prevStatuses by remember { mutableStateOf(statuses) }
    LaunchedEffect(statuses) {
        val changed = Slot.entries.firstOrNull { prevStatuses[it] != statuses[it] }
        prevStatuses = statuses
        if (changed != null) {
            pulseSlot = changed
            pulse.snapTo(1f)
            pulse.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessLow))
        }
    }

    LaunchedEffect(Unit) { intro.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }

    // пошаговая сборка: деталь за деталью с паузой
    LaunchedEffect(camera.assemblyRun) {
        if (camera.assemblyRun == 0) return@LaunchedEffect
        val steps = ASSEMBLY.size
        val anim = Animatable(0f)
        camera.assembly = 0f
        for (i in 0 until steps) {
            val slot = ASSEMBLY[i].first
            // периферию в режиме «Корпус» не показываем — и шаги по ней пропускаем
            if (!slot.inCase && !camera.desk) { anim.snapTo(i + 1f); camera.assembly = anim.value; continue }
            anim.animateTo(i + 1f, tween(750, easing = FastOutSlowInEasing)) { camera.assembly = value }
            delay(900)
        }
        delay(600)
        camera.assembly = -1f
        camera.assemblyRun = 0
    }

    // переход между видами
    LaunchedEffect(camera.yaw, camera.pitch) {
        launch { yawA.animateTo(camera.yaw, spring(stiffness = Spring.StiffnessLow)) }
        launch { pitchA.animateTo(camera.pitch, spring(stiffness = Spring.StiffnessLow)) }
    }

    // часы для покачивания, вентиляторов и RGB
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) time += (now - last) / 1e9f
                last = now
            }
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { camera.lastTouch = System.currentTimeMillis() },
                    onDragEnd = { camera.lastTouch = System.currentTimeMillis() },
                ) { change, drag ->
                    change.consume()
                    camera.lastTouch = System.currentTimeMillis()
                    val y = yawA.value + drag.x * 0.35f
                    val p = (pitchA.value - drag.y * 0.25f).coerceIn(-70f, 15f)
                    camera.yaw = y
                    camera.pitch = p
                    scope.launch { yawA.snapTo(y) }
                    scope.launch { pitchA.snapTo(p) }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    camera.lastTouch = System.currentTimeMillis()
                    val hit = camera.hits.lastOrNull { inside(pos, it.second) }?.first
                    onTap(hit)
                }
            },
    ) {
        val idle = System.currentTimeMillis() - camera.lastTouch > 3000 && camera.assembly < 0
        val sway = if (idle) sin(time * 0.35f) * 6f else 0f
        drawScene(
            SceneArgs(
                camera = camera, boxes = boxes, dims = dims, yaw = yawA.value + sway, pitch = pitchA.value,
                explode = explode, intro = intro.value, deskK = deskK, statuses = statuses, selected = selected,
                pulseSlot = pulseSlot, pulse = pulse.value, time = time, rgb = rgb, cables = cables,
                assembly = camera.assembly,
            ),
        )
    }
}

private class SceneArgs(
    val camera: SceneCamera, val boxes: List<Box>, val dims: BuildDims, val yaw: Float, val pitch: Float,
    val explode: Float, val intro: Float, val deskK: Float, val statuses: Map<Slot, Status>, val selected: Slot?,
    val pulseSlot: Slot?, val pulse: Float, val time: Float, val rgb: Boolean, val cables: Boolean, val assembly: Float,
)

private fun inside(p: Offset, poly: List<Offset>): Boolean {
    var c = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val a = poly[i]; val b = poly[j]
        if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) c = !c
        j = i
    }
    return c
}

private fun rgbColor(time: Float, shift: Float = 0f): Color = Color.hsv(((time * 50f + shift) % 360f + 360f) % 360f, 0.85f, 1f)

private fun DrawScope.drawScene(a: SceneArgs) {
    val ry = a.yaw * PI.toFloat() / 180f
    val rx = a.pitch * PI.toFloat() / 180f
    val cy = cos(ry); val sy = sin(ry); val cx = cos(rx); val sx = sin(rx)
    val deskK = a.deskK
    // кадрирование: только корпус или весь стол
    val focus = V(-330f * deskK, 20f * deskK, 90f * deskK)
    val span = 800f + 800f * deskK
    val scale = min(size.width, size.height * 1.1f) / span
    // сверху лежат кнопки видов — центр сцены чуть ниже середины
    val center = Offset(size.width / 2f, size.height * 0.6f)
    val f = 1900f

    // те же формулы, что у CSS rotateY → rotateX: положительный Z смотрит на зрителя
    fun rot(p: V): V {
        val q = p - focus
        val x1 = q.x * cy + q.z * sy
        val z1 = -q.x * sy + q.z * cy
        val y2 = q.y * cx - z1 * sx
        val z2 = q.y * sx + z1 * cx
        return V(x1, y2, z2)
    }
    fun proj(r: V): Offset {
        val k = f / (f - r.z)
        return Offset(center.x + r.x * k * scale, center.y + r.y * k * scale)
    }
    fun pp(p: V) = proj(rot(p))
    fun poly(pts: List<Offset>) = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }

    val assembling = a.assembly >= 0f
    fun stepT(slot: Slot): Float {
        val i = ASSEMBLY.indexOfFirst { it.first == slot }
        return (a.assembly - i).coerceIn(0f, 1f)
    }

    // --- стол и тень ---
    if (deskK > 0.02f) {
        val desk = listOf(V(-900f, 228f, -300f), V(220f, 228f, -300f), V(220f, 228f, 520f), V(-900f, 228f, 520f)).map { pp(it) }
        drawPath(poly(desk), Soft.copy(alpha = 0.8f * deskK))
        drawPath(poly(desk), Line.copy(alpha = deskK), style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
    }
    drawPath(poly(listOf(V(-140f, 228f, -260f), V(140f, 228f, -260f), V(140f, 228f, 260f), V(-140f, 228f, 260f)).map { pp(it) }), Ink.copy(alpha = 0.06f))

    // --- грани деталей ---
    val order = Slot.entries
    val groups = ArrayList<Group>()
    val shellEdges = ArrayList<Pair<V, V>>()
    val shellFront = ArrayList<Boolean>() // ребро принадлежит грани корпуса, обращённой к камере
    // положение камеры в мире (перспектива: глаз на расстоянии f перед экраном)
    val eye = floatArrayOf(focus.x - f * cx * sy, focus.y + f * sx, focus.z + f * cx * cy)
    val eyeV = V(eye[0], eye[1], eye[2])
    fun facesCamera(pts: List<V>, n: V): Boolean {
        val c = V(pts.sumOf { it.x.toDouble() }.toFloat() / pts.size, pts.sumOf { it.y.toDouble() }.toFloat() / pts.size, pts.sumOf { it.z.toDouble() }.toFloat() / pts.size)
        val d = eyeV - c
        return d.x * n.x + d.y * n.y + d.z * n.z > 0f
    }
    // грани коробки: перед(+z), зад(-z), право(+x), лево(-x), верх(-y), низ(+y)
    val quads = listOf(
        listOf(4, 5, 6, 7) to V(0f, 0f, 1f), listOf(1, 0, 3, 2) to V(0f, 0f, -1f),
        listOf(5, 1, 2, 6) to V(1f, 0f, 0f), listOf(0, 4, 7, 3) to V(-1f, 0f, 0f),
        listOf(0, 1, 5, 4) to V(0f, -1f, 0f), listOf(7, 6, 2, 3) to V(0f, 1f, 0f),
    )
    var caseAlphaK = 1f
    for (b in a.boxes) {
        val st = a.statuses[b.slot] ?: Status.NONE
        if (!b.slot.inCase && st == Status.NONE && deskK < 0.5f) continue
        val appear: Float
        val flyIn: Float
        if (assembling) {
            val t = stepT(b.slot)
            appear = t
            flyIn = (1f - FastOutSlowInEasing.transform(t)) * 2.2f
        } else {
            val idx = order.indexOf(b.slot)
            appear = ((a.intro * 1.8f) - idx * 0.07f).coerceIn(0f, 1f)
            flyIn = (1f - appear) * 3f
        }
        if (b.kind == Kind.SHELL) caseAlphaK = appear
        if (appear <= 0f) continue
        val lift = when {
            b.slot == a.selected -> V(-16f, -10f, 6f)
            b.slot == a.pulseSlot -> V(-14f, -14f, 0f) * a.pulse
            else -> V(0f, 0f, 0f)
        }
        val off = (EXPLODE[b.slot] ?: V(0f, 0f, 0f)) * (a.explode + flyIn) + lift
        val hx = b.w / 2; val hy = b.h / 2; val hz = b.d / 2
        val o = V(b.x, b.y, b.z) + off
        val c = listOf(
            V(-hx, -hy, -hz), V(hx, -hy, -hz), V(hx, hy, -hz), V(-hx, hy, -hz),
            V(-hx, -hy, hz), V(hx, -hy, hz), V(hx, hy, hz), V(-hx, hy, hz),
        ).map { it + o }
        if (b.kind == Kind.SHELL) {
            listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 4, 0 to 4, 1 to 5, 2 to 6, 3 to 7)
                .forEach { (i, j) ->
                    shellEdges += c[i] to c[j]
                    // ребро «переднее», если хоть одна из двух его граней смотрит на камеру
                    shellFront += quads.any { (ids, n) -> i in ids && j in ids && facesCamera(ids.map { c[it] }, n) }
                }
            continue
        }
        val lk = look(st)
        val dim = if (a.selected != null && a.selected != b.slot) 0.28f else 1f
        val faces = ArrayList<Face>()
        groups += Group(b.slot, V(o.x - hx, o.y - hy, o.z - hz), V(o.x + hx, o.y + hy, o.z + hz), rot(o).z, faces)
        quads.forEachIndexed { fi, (ids, n) ->
            val world = ids.map { c[it] }
            // видимость грани — по реальному положению камеры (с учётом перспективы)
            if (!facesCamera(world, n)) return@forEachIndexed
            val color = when {
                n.y < 0 -> lk.top
                n.x != 0f -> lk.side
                else -> lk.fill
            }
            faces += Face(b.slot, world.map { pp(it) }, color, lk, appear * dim, b, fi, world)
        }
    }

    // --- каркас корпуса: задние рёбра — за деталями, передние — поверх (см. ниже) ---
    val caseSt = a.statuses[Slot.CASE] ?: Status.NONE
    val caseAlpha = (if (assembling) caseAlphaK else (a.intro * 2f).coerceIn(0f, 1f)) *
        (if (a.selected != null && a.selected != Slot.CASE) 0.35f else 1f)
    val caseW = when (caseSt) { Status.BOUGHT -> 4f; Status.PLANNED -> 2.4f; Status.NONE -> 1.6f }
    val caseColor = (if (caseSt == Status.NONE) Dashed else Ink).copy(alpha = caseAlpha)
    val caseEffect = if (caseSt == Status.NONE) PathEffect.dashPathEffect(floatArrayOf(9f, 7f)) else null
    if (caseSt != Status.NONE && shellEdges.size >= 4) {
        drawPath(poly(shellEdges.take(4).map { pp(it.first) }), Ink.copy(alpha = (if (caseSt == Status.BOUGHT) 0.05f else 0.02f) * caseAlpha))
    }
    shellEdges.forEachIndexed { i, (p, q) -> if (!shellFront[i]) drawLine(caseColor, pp(p), pp(q), caseW, pathEffect = caseEffect) }

    // --- порядок отрисовки: дальние детали первыми ---
    // положение камеры в мире (перспектива: глаз на расстоянии f перед экраном)
    // кабели и трубки СЖО — короткими кусками, каждый со своим объёмом: так они
    // сортируются вместе с деталями и прячутся за тем, что ближе к камере
    val cableOn = a.cables && (a.statuses[Slot.PSU] ?: Status.NONE) != Status.NONE && a.explode < 0.05f &&
        (!assembling || a.assembly >= ASSEMBLY.indexOfFirst { it.first == Slot.GPU } + 1f)
    val tubesOn = a.dims.aio != null && (a.statuses[Slot.COOLER] ?: Status.NONE) != Status.NONE && a.explode < 0.05f &&
        (!assembling || stepT(Slot.COOLER) >= 1f)
    cableRoutes(a, cableOn, tubesOn).forEach { (route, isTube) ->
        val dim = if (a.selected != null && !(isTube && a.selected == Slot.COOLER)) 0.28f else 1f
        val w = (if (isTube) 6.5f else 7f) * scale * 1.6f
        val pts = smoothWorld(route, 10)
        for (k in 0 until pts.size - 1 step 2) {
            val piece = pts.subList(k, minOf(k + 3, pts.size))
            // объём куска — впритык к осевой линии: кабели проложены в зазорах шириной в пару мм
            // (между видеокартой и платой), и запас больше 1 мм «склеил» бы их с деталями
            val mn = V(piece.minOf { it.x } - 1f, piece.minOf { it.y } - 1f, piece.minOf { it.z } - 1f)
            val mx = V(piece.maxOf { it.x } + 1f, piece.maxOf { it.y } + 1f, piece.maxOf { it.z } + 1f)
            val mid = piece[piece.size / 2]
            groups += Group(if (isTube) Slot.COOLER else Slot.PSU, mn, mx, rot(mid).z, emptyList()) {
                val sp = piece.map { pp(it) }
                val path = Path().apply { moveTo(sp[0].x, sp[0].y); sp.drop(1).forEach { lineTo(it.x, it.y) } }
                drawPath(path, Ink.copy(alpha = 0.92f * dim), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (!isTube) drawPath(path, Paper.copy(alpha = 0.3f * dim), style = Stroke(w * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
    val ordered = depthOrder(groups, eye)

    val hits = ArrayList<Pair<Slot, List<Offset>>>()
    // корпус тоже можно выбрать — по его габаритам (самый «дальний» хит)
    a.boxes.firstOrNull { it.kind == Kind.SHELL }?.let { s ->
        val hx = s.w / 2; val hy = s.h / 2; val hz = s.d / 2
        val corners = listOf(V(-hx, -hy, -hz), V(hx, -hy, -hz), V(hx, hy, -hz), V(-hx, hy, -hz), V(-hx, -hy, hz), V(hx, -hy, hz), V(hx, hy, hz), V(-hx, hy, hz)).map { pp(it) }
        hits += Slot.CASE to convexHull(corners)
    }
    val ctx = Deco(a.time, a.rgb, ::pp)
    for (g in ordered) {
        for (fc in g.faces) {
            val path = poly(fc.pts)
            drawPath(path, fc.color.copy(alpha = fc.color.alpha * fc.alpha))
            decorate(fc, ctx)
            drawPath(path, fc.look.edge.copy(alpha = fc.alpha), style = Stroke(if (fc.slot == a.selected) 3.4f else fc.look.width, pathEffect = if (fc.look.dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null))
            hits += fc.slot to fc.pts
        }
        g.draw?.invoke(this)
    }
    // передние рёбра корпуса — поверх деталей, иначе кажется, что детали торчат наружу
    shellEdges.forEachIndexed { i, (p, q) -> if (shellFront[i]) drawLine(caseColor, pp(p), pp(q), caseW, pathEffect = caseEffect) }
    // RGB-подсветка корпуса: светящаяся полоса по нижнему переднему ребру
    if (a.rgb && caseAlpha > 0f && shellEdges.size >= 8) {
        val (p, q) = shellEdges[6]
        drawLine(rgbColor(a.time).copy(alpha = 0.8f * caseAlpha), pp(p), pp(q), 6f, cap = StrokeCap.Round)
    }
    // предупреждения о размерах — подпись над деталью
    if (!assembling && a.explode < 0.05f) {
        if (!a.dims.gpuFits) warn(pp(V(44f, -20f, 120f)), "видеокарта не влезет")
        if (!a.dims.coolerFits) warn(pp(V(10f, -200f, -55f)), "кулер не влезет")
        if (!a.dims.aioFits) warn(pp(V(10f, -230f, 10f)), "радиатор не влезет")
    }
    a.camera.hits = hits
}

private fun DrawScope.warn(at: Offset, text: String) {
    drawIntoCanvas { c ->
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = 30f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            color = Paper.toArgb()
        }
        val w = paint.measureText(text)
        val bg = android.graphics.Paint().apply { color = Ink.toArgb() }
        c.nativeCanvas.drawRect(at.x - w / 2 - 12f, at.y - 34f, at.x + w / 2 + 12f, at.y + 10f, bg)
        c.nativeCanvas.drawText(text, at.x - w / 2, at.y, paint)
    }
}

/** Сглаженная линия через точки (квадратичные кривые через середины отрезков). */
private fun smooth(pts: List<Offset>): Path = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    if (pts.size == 2) { lineTo(pts[1].x, pts[1].y); return@apply }
    for (i in 1 until pts.size - 1) {
        val m = Offset((pts[i].x + pts[i + 1].x) / 2, (pts[i].y + pts[i + 1].y) / 2)
        quadraticTo(pts[i].x, pts[i].y, if (i == pts.size - 2) pts[i + 1].x else m.x, if (i == pts.size - 2) pts[i + 1].y else m.y)
    }
}

/**
 * Маршруты кабелей и трубок СЖО (в мировых координатах). Проложены в свободном
 * пространстве — не проходят сквозь детали, иначе никакой порядок отрисовки не помог бы.
 */
private fun cableRoutes(a: SceneArgs, cables: Boolean, tubes: Boolean): List<Pair<List<V>, Boolean>> {
    val out = ArrayList<Pair<List<V>, Boolean>>()
    val st = a.statuses
    if (cables) {
        // 24-pin: вдоль переднего края платы, между видеокартой и платой
        out += listOf(V(80f, 132f, -50f), V(104f, 120f, 122f), V(104f, -20f, 122f), V(104f, -80f, 112f)) to false
        // питание процессора: вдоль заднего края платы
        out += listOf(V(90f, 132f, -200f), V(104f, 80f, -208f), V(104f, -150f, -208f), V(104f, -195f, -178f)) to false
        if ((st[Slot.GPU] ?: Status.NONE) != Status.NONE) {
            val gl = (a.dims.gpuLen?.v ?: 270).toFloat().coerceIn(150f, 430f)
            val zc = -195f + gl * 0.6f
            // 12V-2x6: идёт со стороны платы (за видеокартой) и заходит в разъём сверху
            out += listOf(V(92f, 132f, -90f), V(104f, 120f, -90f), V(104f, 60f, zc), V(104f, -10f, zc), V(104f, -14f, zc), V(92f, -12f, zc), V(78f, -8f, zc)) to false
        }
        if ((st[Slot.HDD] ?: Status.NONE) != Status.NONE) {
            out += listOf(V(-20f, 132f, -48f), V(-20f, 128f, -30f), V(-40f, 150f, 50f), V(-40f, 170f, 76f)) to false
        }
    }
    if (tubes) {
        val len = (a.dims.aio?.v ?: 240).toFloat().coerceIn(120f, 430f)
        val zEnd = 10f - len / 2 + 30f
        listOf(-14f, 14f).forEach { dz ->
            out += listOf(V(83f, -125f, -55f + dz), V(60f, -150f, -55f + dz), V(40f, -168f, (zEnd - 55f) / 2 + dz), V(30f, -181f, zEnd + dz)) to true
        }
    }
    return out
}

/** Сглаживание ломаной в мире: квадратичные кривые через середины отрезков, n точек на кусок. */
private fun smoothWorld(p: List<V>, n: Int): List<V> {
    if (p.size < 3) return p
    val out = ArrayList<V>()
    for (i in 1 until p.size - 1) {
        val s = if (i == 1) p[0] else (p[i - 1] + p[i]) * 0.5f
        val e = if (i == p.size - 2) p[i + 1] else (p[i] + p[i + 1]) * 0.5f
        val c = p[i]
        for (k in 0 until n) {
            if (i > 1 && k == 0) continue
            val t = k / (n - 1).toFloat()
            val u = 1 - t
            out += s * (u * u) + c * (2 * u * t) + e * (t * t)
        }
    }
    return out
}

private class Deco(val time: Float, val rgb: Boolean, val pp: (V) -> Offset)

/** Детали на гранях: вентиляторы (крутятся), рёбра радиаторов, экран монитора, клавиши, RGB. */
private fun DrawScope.decorate(fc: Face, d: Deco) {
    val b = fc.box
    val lineC = fc.look.deco.copy(alpha = fc.alpha)
    val w = fc.world
    val u = w[1] - w[0]
    val v = w[3] - w[0]
    val lu = sqrt(u.x * u.x + u.y * u.y + u.z * u.z).coerceAtLeast(1f)
    val lv = sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1f)
    fun at(p: Float, q: Float) = d.pp(w[0] + u * p + v * q)
    fun circle(ca: Float, cb: Float, r: Float, color: Color = lineC, width: Float = 1.6f) {
        val path = Path()
        for (i in 0..28) {
            val t = i / 28f * 2f * PI.toFloat()
            val p = at(ca + cos(t) * r / lu, cb + sin(t) * r / lv)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, color, style = Stroke(width))
    }
    /** Вентилятор: обод, ступица и 7 лопастей, которые крутятся. */
    fun fan(ca: Float, cb: Float, r: Float, shift: Float) {
        val spin = d.time * 7f + shift
        circle(ca, cb, r, if (d.rgb) rgbColor(d.time, shift * 40f).copy(alpha = fc.alpha) else lineC, if (d.rgb) 3f else 1.6f)
        circle(ca, cb, r * 0.24f)
        for (i in 0 until 7) {
            val t0 = spin + i * 2f * PI.toFloat() / 7f
            val p0 = at(ca + cos(t0) * r * 0.26f / lu, cb + sin(t0) * r * 0.26f / lv)
            val p1 = at(ca + cos(t0 + 0.35f) * r * 0.62f / lu, cb + sin(t0 + 0.35f) * r * 0.62f / lv)
            val p2 = at(ca + cos(t0 + 0.55f) * r * 0.92f / lu, cb + sin(t0 + 0.55f) * r * 0.92f / lv)
            val path = Path().apply { moveTo(p0.x, p0.y); quadraticTo(p1.x, p1.y, p2.x, p2.y) }
            drawPath(path, lineC, style = Stroke(1.4f))
        }
    }
    fun quad(a0: Float, b0: Float, a1: Float, b1: Float, fill: Color) {
        val ps = listOf(at(a0, b0), at(a1, b0), at(a1, b1), at(a0, b1))
        drawPath(Path().apply { moveTo(ps[0].x, ps[0].y); ps.drop(1).forEach { lineTo(it.x, it.y) }; close() }, fill)
    }
    when (b.kind) {
        Kind.GPU -> {
            if (fc.face == 5 || fc.face == 4) {
                // вентиляторы вдоль длинной стороны: 2 у короткой карты, 3 у длинной
                val n = if (b.d < 260f) 2 else 3
                val r = min(lu * 0.42f, lv / n * 0.45f)
                for (i in 0 until n) fan(0.5f, (i + 0.5f) / n, r, i * 1.3f)
            }
            if (d.rgb && fc.face == 3) drawLine(rgbColor(d.time, 90f).copy(alpha = fc.alpha), at(0.02f, 0.12f), at(0.98f, 0.12f), 5f, cap = StrokeCap.Round)
        }
        Kind.FINS -> when (fc.face) {
            0 -> fan(0.5f, 0.5f, min(lu, lv) * 0.44f, 0.7f)
            3 -> for (i in 1 until 16) { val t = i / 16f; drawLine(lineC, at(0.03f, t), at(0.97f, t), 1f) }
            4 -> for (i in 1 until 10) { val t = i / 10f; drawLine(lineC, at(t, 0.05f), at(t, 0.95f), 1f) }
            else -> {}
        }
        Kind.PUMP -> if (fc.face == 3) {
            circle(0.5f, 0.5f, min(lu, lv) * 0.36f, if (d.rgb) rgbColor(d.time, 200f).copy(alpha = fc.alpha) else lineC, if (d.rgb) 3f else 1.6f)
        }
        Kind.RADIATOR -> when (fc.face) {
            5 -> { val n = (b.d / 120f).toInt().coerceAtLeast(1); for (i in 0 until n) fan(0.5f, (i + 0.5f) / n, min(lu * 0.45f, lv / n * 0.46f), i * 1.1f) }
            3, 4 -> for (i in 1 until 24) { val t = i / 24f; drawLine(lineC, at(0.04f, t), at(0.96f, t), 0.8f) }
            else -> {}
        }
        Kind.PSU -> if (fc.face == 5 || fc.face == 4) fan(0.5f, 0.5f, min(lu, lv) * 0.38f, 2.1f)
        Kind.RAM -> {
            if (fc.face == 3) for (i in 1 until 8) { val t = i / 8f; drawLine(lineC, at(t, 0.3f), at(t, 0.9f), 1f) }
            if (d.rgb && (fc.face == 4 || fc.face == 3)) {
                val c = rgbColor(d.time, if (b.z > 20f) 60f else 0f).copy(alpha = fc.alpha)
                if (fc.face == 4) quad(0f, 0f, 1f, 1f, c) else drawLine(c, at(0.02f, 0.04f), at(0.98f, 0.04f), 5f)
            }
        }
        Kind.MONITOR -> if (fc.face == 0) {
            val screen = when {
                fc.look.solid && !Palette.dark -> Color.Black
                fc.look.solid -> Color(0xFF202020)
                Palette.dark -> Color(0xFF181818)
                else -> Color(0xFFF2F2F2)
            }
            quad(0.03f, 0.05f, 0.97f, 0.88f, screen.copy(alpha = fc.alpha))
        }
        Kind.KEYBOARD -> if (fc.face == 4) {
            for (row in 1 until 5) { val t = row / 5f; drawLine(lineC, at(0.04f, t), at(0.96f, t), 1f) }
            for (col in 1 until 14) { val t = col / 14f; drawLine(lineC, at(t, 0.06f), at(t, 0.94f), 1f) }
            if (d.rgb) quad(0.02f, 0.02f, 0.98f, 0.98f, rgbColor(d.time, 140f).copy(alpha = 0.25f * fc.alpha))
        }
        Kind.MOUSE -> if (fc.face == 4) {
            drawLine(lineC, at(0.5f, 0.06f), at(0.5f, 0.42f), 1.4f)
            if (d.rgb) drawLine(rgbColor(d.time, 300f).copy(alpha = fc.alpha), at(0.2f, 0.9f), at(0.8f, 0.9f), 4f, cap = StrokeCap.Round)
        }
        else -> {}
    }
}

/**
 * Топологическая сортировка деталей «дальняя → ближняя».
 * Для каждой оси, вдоль которой две коробки разделены, ближе та, что со стороны камеры.
 * Если оси расходятся — коробки на экране не перекрываются, порядок не важен.
 */
private fun depthOrder(gs: List<Group>, eye: FloatArray): List<Group> {
    val n = gs.size
    val after = Array(n) { ArrayList<Int>() }
    val indeg = IntArray(n)
    for (i in 0 until n) for (j in i + 1 until n) {
        val a = gs[i]; val b = gs[j]
        var aFirstVote: Boolean? = null
        var conflict = false
        for (k in 0..2) {
            val e = eye[k]
            val sepAB = a.max.at(k) <= b.min.at(k) + 0.5f
            val sepBA = b.max.at(k) <= a.min.at(k) + 0.5f
            val vote: Boolean? = when {
                sepAB && e >= b.min.at(k) -> true
                sepAB && e <= a.max.at(k) -> false
                sepBA && e >= a.min.at(k) -> false
                sepBA && e <= b.max.at(k) -> true
                else -> null
            }
            if (vote == null) continue
            if (aFirstVote == null) aFirstVote = vote else if (aFirstVote != vote) conflict = true
        }
        val aFirst = aFirstVote ?: continue
        if (conflict) continue
        if (aFirst) { after[i] += j; indeg[j]++ } else { after[j] += i; indeg[i]++ }
    }
    val out = ArrayList<Group>(n)
    val done = BooleanArray(n)
    val ready = java.util.PriorityQueue<Int>(compareBy { gs[it].depth })
    for (i in 0 until n) if (indeg[i] == 0) ready += i
    while (out.size < n) {
        if (ready.isEmpty()) {
            val k = (0 until n).filter { !done[it] }.minBy { gs[it].depth }
            indeg[k] = 0; ready += k
        }
        val i = ready.poll() ?: break
        if (done[i]) continue
        done[i] = true
        out += gs[i]
        for (j in after[i]) if (!done[j] && --indeg[j] == 0) ready += j
    }
    return out
}

private fun convexHull(points: List<Offset>): List<Offset> {
    val p = points.sortedWith(compareBy({ it.x }, { it.y }))
    if (p.size < 3) return p
    fun cross(o: Offset, a: Offset, b: Offset) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val lower = ArrayList<Offset>()
    for (pt in p) { while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), pt) <= 0) lower.removeAt(lower.size - 1); lower += pt }
    val upper = ArrayList<Offset>()
    for (pt in p.reversed()) { while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), pt) <= 0) upper.removeAt(upper.size - 1); upper += pt }
    lower.removeAt(lower.size - 1); upper.removeAt(upper.size - 1)
    return lower + upper
}

@Suppress("unused")
private val keepImports = listOf(LinearEasing, abs(0f))
