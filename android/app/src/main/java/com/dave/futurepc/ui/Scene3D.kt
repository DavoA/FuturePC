package com.dave.futurepc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ---------------- геометрия сцены ----------------
// Единицы — условные «миллиметры». X — поперёк корпуса (плата у правой стенки),
// Y — вниз, Z — к передней панели. Центр корпуса = (0,0,0), стол на y = 226.

private enum class Kind { SHELL, PLAIN, GPU, FINS, PSU, MONITOR, KEYBOARD, MOUSE }

private class Box(val slot: Slot, val x: Float, val y: Float, val z: Float, val w: Float, val h: Float, val d: Float, val kind: Kind = Kind.PLAIN)

private val BOXES = listOf(
    Box(Slot.CASE, 0f, 0f, 0f, 230f, 450f, 470f, Kind.SHELL),
    Box(Slot.MOTHERBOARD, 108f, -55f, -40f, 6f, 300f, 290f),
    Box(Slot.CPU, 100f, -125f, -55f, 8f, 48f, 48f),
    Box(Slot.COOLER, 48f, -125f, -55f, 92f, 118f, 46f, Kind.FINS),
    Box(Slot.RAM, 88f, -122f, 12f, 34f, 116f, 6f),
    Box(Slot.RAM, 88f, -122f, 26f, 34f, 116f, 6f),
    Box(Slot.GPU, 44f, 22f, -20f, 118f, 52f, 300f, Kind.GPU),
    Box(Slot.SSD, 101.5f, -42f, 70f, 5f, 22f, 80f),
    Box(Slot.HDD, -30f, 175f, 150f, 100f, 26f, 146f),
    Box(Slot.PSU, 22f, 176f, -128f, 150f, 84f, 170f, Kind.PSU),
    Box(Slot.MONITOR, -520f, -60f, -20f, 560f, 320f, 22f, Kind.MONITOR),
    Box(Slot.MONITOR, -520f, 158f, -28f, 34f, 116f, 16f),
    Box(Slot.MONITOR, -520f, 221f, -20f, 190f, 10f, 120f),
    Box(Slot.KEYBOARD, -520f, 219f, 250f, 420f, 14f, 140f, Kind.KEYBOARD),
    Box(Slot.MOUSE, -225f, 216f, 262f, 62f, 20f, 104f, Kind.MOUSE),
)

private val EXPLODE = mapOf(
    Slot.MOTHERBOARD to V(140f, 0f, 0f), Slot.CPU to V(-40f, -150f, 0f), Slot.COOLER to V(-190f, -60f, 0f),
    Slot.RAM to V(-120f, -120f, 60f), Slot.GPU to V(-200f, 60f, 30f), Slot.SSD to V(-120f, 20f, 140f),
    Slot.HDD to V(-170f, 70f, 160f), Slot.PSU to V(-60f, 160f, -60f),
    Slot.MONITOR to V(0f, -40f, -40f), Slot.KEYBOARD to V(0f, -30f, 40f), Slot.MOUSE to V(40f, -30f, 40f),
)

private data class V(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V) = V(x + o.x, y + o.y, z + o.z)
    operator fun times(k: Float) = V(x * k, y * k, z * k)
}

enum class View3D(val yaw: Float, val pitch: Float) { ISO(38f, -20f), SIDE(90f, -4f), FRONT(0f, -8f), TOP(30f, -60f) }

/** Как рисовать деталь — по статусу. */
private class Look(val fill: Color, val top: Color, val side: Color, val edge: Color, val dashed: Boolean, val width: Float)

private fun look(status: Status) = when (status) {
    Status.BOUGHT -> Look(Color(0xFF141414), Color(0xFF2E2E2E), Color(0xFF1E1E1E), Color.Black, false, 2.2f)
    Status.PLANNED -> Look(Color.White, Color(0xFFFAFAFA), Color(0xFFEFEFEF), Ink, false, 2.2f)
    Status.NONE -> Look(Color(0x14FFFFFF), Color(0x14FFFFFF), Color(0x14FFFFFF), Dashed, true, 1.6f)
}

private class Face(val slot: Slot, val pts: List<Offset>, val depth: Float, val color: Color, val look: Look, val alpha: Float, val box: Box, val face: Int, val world: List<V>)

/** Состояние камеры, которое переживает перерисовки. */
class SceneCamera {
    var yaw by mutableStateOf(View3D.ISO.yaw)
    var pitch by mutableStateOf(View3D.ISO.pitch)
    var desk by mutableStateOf(false)
    var exploded by mutableStateOf(false)
    var lastTouch by mutableLongStateOf(0L)
    internal var hits: List<Pair<Slot, List<Offset>>> = emptyList()
}

/**
 * Нативная 2.5D/3D-сцена: корпус с комплектующими и стол с периферией.
 * Каждая деталь — параллелепипеды, спроецированные с перспективой и отсортированные по глубине.
 */
@Composable
fun Scene3D(
    camera: SceneCamera,
    statuses: Map<Slot, Status>,
    selected: Slot?,
    onTap: (Slot?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val yawA = remember { Animatable(camera.yaw) }
    val pitchA = remember { Animatable(camera.pitch) }
    val intro = remember { Animatable(0f) }
    val explode by animateFloatAsState(if (camera.exploded) 1f else 0f, tween(900, easing = FastOutSlowInEasing), label = "explode")
    val deskK by animateFloatAsState(if (camera.desk) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow), label = "desk")
    var time by remember { mutableStateOf(0f) }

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

    // переход между видами
    LaunchedEffect(camera.yaw, camera.pitch) {
        launch { yawA.animateTo(camera.yaw, spring(stiffness = Spring.StiffnessLow)) }
        launch { pitchA.animateTo(camera.pitch, spring(stiffness = Spring.StiffnessLow)) }
    }

    // лёгкое покачивание, когда сцену не трогают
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
        val idle = System.currentTimeMillis() - camera.lastTouch > 3000
        val sway = if (idle) sin(time * 0.35f) * 6f else 0f
        drawScene(
            camera = camera,
            yaw = yawA.value + sway,
            pitch = pitchA.value,
            explode = explode,
            intro = intro.value,
            deskK = deskK,
            statuses = statuses,
            selected = selected,
            pulseSlot = pulseSlot,
            pulse = pulse.value,
        )
    }
}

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

private fun DrawScope.drawScene(
    camera: SceneCamera, yaw: Float, pitch: Float, explode: Float, intro: Float, deskK: Float,
    statuses: Map<Slot, Status>, selected: Slot?, pulseSlot: Slot?, pulse: Float,
) {
    val ry = yaw * PI.toFloat() / 180f
    val rx = pitch * PI.toFloat() / 180f
    val cy = cos(ry); val sy = sin(ry); val cx = cos(rx); val sx = sin(rx)
    // кадрирование: только корпус или весь стол
    val focus = V(-330f * deskK, 20f * deskK, 90f * deskK)
    val span = 800f + 800f * deskK
    val scale = min(size.width, size.height * 1.1f) / span
    // сверху лежат кнопки видов — центр сцены чуть ниже середины
    val center = Offset(size.width / 2f, size.height * 0.6f)
    val f = 1900f

    // те же формулы, что у CSS rotateY → rotateX: положительный Z смотрит на зрителя
    fun rot(p: V): V {
        val q = V(p.x - focus.x, p.y - focus.y, p.z - focus.z)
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

    // --- стол (контур) и тень корпуса ---
    if (deskK > 0.02f) {
        val deskPts = listOf(V(-900f, 228f, -300f), V(220f, 228f, -300f), V(220f, 228f, 520f), V(-900f, 228f, 520f)).map { proj(rot(it)) }
        val path = Path().apply { moveTo(deskPts[0].x, deskPts[0].y); deskPts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(path, Soft.copy(alpha = 0.7f * deskK))
        drawPath(path, Line.copy(alpha = deskK), style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
    }
    val shadow = listOf(V(-140f, 228f, -260f), V(140f, 228f, -260f), V(140f, 228f, 260f), V(-140f, 228f, 260f)).map { proj(rot(it)) }
    drawPath(Path().apply { moveTo(shadow[0].x, shadow[0].y); shadow.drop(1).forEach { lineTo(it.x, it.y) }; close() }, Color(0x0F000000))

    // --- собрать грани ---
    val order = Slot.entries
    val groups = ArrayList<Group>()
    val shellEdges = ArrayList<Pair<V, V>>()
    for (b in BOXES) {
        val st = statuses[b.slot] ?: Status.NONE
        if (!b.slot.inCase && st == Status.NONE && deskK < 0.5f) continue
        val idx = order.indexOf(b.slot)
        val appear = ((intro * 1.8f) - idx * 0.07f).coerceIn(0f, 1f)
        if (appear <= 0f) continue
        val flyIn = (1f - appear) * 3f
        val lift = when {
            b.slot == selected -> V(-16f, -10f, 6f)
            b.slot == pulseSlot -> V(-14f, -14f, 0f) * pulse
            else -> V(0f, 0f, 0f)
        }
        val off = (EXPLODE[b.slot] ?: V(0f, 0f, 0f)) * (explode + flyIn) + lift
        val hx = b.w / 2; val hy = b.h / 2; val hz = b.d / 2
        val o = V(b.x, b.y, b.z) + off
        val c = listOf(
            V(-hx, -hy, -hz), V(hx, -hy, -hz), V(hx, hy, -hz), V(-hx, hy, -hz),
            V(-hx, -hy, hz), V(hx, -hy, hz), V(hx, hy, hz), V(-hx, hy, hz),
        ).map { it + o }
        if (b.kind == Kind.SHELL) {
            listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 4, 0 to 4, 1 to 5, 2 to 6, 3 to 7)
                .forEach { (i, j) -> shellEdges += c[i] to c[j] }
            continue
        }
        // грани: перед(+z), зад(-z), право(+x), лево(-x), верх(-y), низ(+y)
        val quads = listOf(
            listOf(4, 5, 6, 7) to V(0f, 0f, 1f), listOf(1, 0, 3, 2) to V(0f, 0f, -1f),
            listOf(5, 1, 2, 6) to V(1f, 0f, 0f), listOf(0, 4, 7, 3) to V(-1f, 0f, 0f),
            listOf(0, 1, 5, 4) to V(0f, -1f, 0f), listOf(7, 6, 2, 3) to V(0f, 1f, 0f),
        )
        val lk = look(st)
        val dim = if (selected != null && selected != b.slot) 0.28f else 1f
        val faces = ArrayList<Face>()
        groups += Group(V(o.x - hx, o.y - hy, o.z - hz), V(o.x + hx, o.y + hy, o.z + hz), rot(o).z, faces)
        quads.forEachIndexed { fi, (ids, n) ->
            val rn = rot(n + focus) // поворот нормали (сдвиг компенсируем ниже)
            val rn0 = rot(focus)
            val nz = rn.z - rn0.z
            if (nz <= 0.001f) return@forEachIndexed
            val world = ids.map { c[it] }
            val r = world.map { rot(it) }
            val color = when {
                n.y < 0 -> lk.top
                n.x != 0f -> lk.side
                else -> lk.fill
            }
            faces += Face(b.slot, r.map { proj(it) }, r.map { it.z }.average().toFloat(), color, lk, appear * dim, b, fi, world)
        }
    }

    // --- каркас корпуса (за деталями) ---
    val caseSt = statuses[Slot.CASE] ?: Status.NONE
    val caseLook = look(caseSt)
    val caseAlpha = ((intro * 2f).coerceIn(0f, 1f)) * (if (selected != null && selected != Slot.CASE) 0.35f else 1f)
    val caseW = when (caseSt) { Status.BOUGHT -> 4f; Status.PLANNED -> 2.4f; Status.NONE -> 1.6f }
    val caseColor = (if (caseSt == Status.NONE) Dashed else Ink).copy(alpha = caseAlpha)
    val caseEffect = if (caseLook.dashed) PathEffect.dashPathEffect(floatArrayOf(9f, 7f)) else null
    // прозрачная «стеклянная» заливка корпуса для купленного
    if (caseSt != Status.NONE) {
        val r = shellEdges.map { (a, _) -> proj(rot(a)) }
        if (r.isNotEmpty()) {
            val hull = listOf(r[0], r[1], r[2], r[3])
            drawPath(Path().apply { moveTo(hull[0].x, hull[0].y); hull.drop(1).forEach { lineTo(it.x, it.y) }; close() },
                Color.Black.copy(alpha = if (caseSt == Status.BOUGHT) 0.05f else 0.02f))
        }
    }
    shellEdges.forEach { (a, b) -> drawLine(caseColor, proj(rot(a)), proj(rot(b)), caseW, pathEffect = caseEffect) }

    // --- порядок отрисовки: дальние детали первыми ---
    // Сортировка граней по средней глубине ошибается у соседних деталей разного размера
    // (большая грань «наезжает» на меньшую деталь). Поэтому сортируем детали целиком:
    // у двух непересекающихся коробок есть ось, по которой они разделены, и ближе к зрителю
    // та, что лежит со стороны камеры вдоль этой оси. Дальше — топологическая сортировка.
    // положение камеры в мире (перспектива: глаз на расстоянии f перед экраном)
    val eye = floatArrayOf(focus.x - f * cx * sy, focus.y + f * sx, focus.z + f * cx * cy)
    val faces = depthOrder(groups, eye).flatMap { it.faces }
    val hits = ArrayList<Pair<Slot, List<Offset>>>()
    // корпус тоже можно выбрать — по его габаритам (самый «дальний» хит)
    run {
        val c = BOXES.first { it.kind == Kind.SHELL }
        val hx = c.w / 2; val hy = c.h / 2; val hz = c.d / 2
        val corners = listOf(V(-hx, -hy, -hz), V(hx, -hy, -hz), V(hx, hy, -hz), V(-hx, hy, -hz), V(-hx, -hy, hz), V(hx, -hy, hz), V(hx, hy, hz), V(-hx, hy, hz)).map { proj(rot(it)) }
        hits += Slot.CASE to convexHull(corners)
    }
    for (fc in faces) {
        val path = Path().apply { moveTo(fc.pts[0].x, fc.pts[0].y); fc.pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(path, fc.color.copy(alpha = fc.color.alpha * fc.alpha))
        decorate(fc, ::rot, ::proj)
        val edge = fc.look.edge.copy(alpha = fc.alpha)
        drawPath(path, edge, style = Stroke(if (fc.slot == selected) 3.4f else fc.look.width, pathEffect = if (fc.look.dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null))
        hits += fc.slot to fc.pts
    }
    camera.hits = hits
}

private class Group(val min: V, val max: V, val depth: Float, val faces: List<Face>)

private fun V.at(i: Int) = when (i) { 0 -> x; 1 -> y; else -> z }

/** Топологическая сортировка коробок «дальняя → ближняя». */
private fun depthOrder(gs: List<Group>, eye: FloatArray): List<Group> {
    val n = gs.size
    val after = Array(n) { ArrayList<Int>() } // i рисуется раньше всех из after[i]
    val indeg = IntArray(n)
    for (i in 0 until n) for (j in i + 1 until n) {
        val a = gs[i]; val b = gs[j]
        // По каждой оси, вдоль которой коробки разделены, решаем, какая из них дальше.
        // Если оси «голосуют» по-разному — коробки на экране не перекрываются, порядок не важен.
        // (Раньше бралась одна «главная» ось — из-за этого появлялись циклы и плата
        // рисовалась поверх видеокарты при крутом наклоне камеры.)
        var aFirstVote: Boolean? = null
        var conflict = false
        for (k in 0..2) {
            val e = eye[k]
            val sepAB = a.max.at(k) <= b.min.at(k) + 0.5f // a с меньшей стороны
            val sepBA = b.max.at(k) <= a.min.at(k) + 0.5f
            // Камера по ту же сторону плоскости, что и коробка, — эта коробка ближе (рисуется позже).
            // Учитываем реальное положение камеры, а не только направление взгляда: при перспективе
            // камера может стоять сбоку от корпуса, даже когда смотрит почти прямо.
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
            // цикл (детали пересеклись при разборке) — берём самую дальнюю из оставшихся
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

/** Детали на гранях: вентиляторы, экран монитора, клавиши. */
private fun DrawScope.decorate(fc: Face, rot: (V) -> V, proj: (V) -> Offset) {
    val b = fc.box
    val bought = fc.look.fill.red < 0.5f && fc.look.fill.alpha > 0.5f
    val lineC = (if (bought) Color(0xFF5A5A5A) else fc.look.edge).copy(alpha = fc.alpha)
    val w = fc.world // 4 угла грани в мире
    val u = V((w[1].x - w[0].x), (w[1].y - w[0].y), (w[1].z - w[0].z))
    val v = V((w[3].x - w[0].x), (w[3].y - w[0].y), (w[3].z - w[0].z))
    val lu = kotlin.math.sqrt(u.x * u.x + u.y * u.y + u.z * u.z).coerceAtLeast(1f)
    val lv = kotlin.math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1f)
    fun at(a: Float, bb: Float) = proj(rot(V(w[0].x + u.x * a + v.x * bb, w[0].y + u.y * a + v.y * bb, w[0].z + u.z * a + v.z * bb)))
    /** Круг радиуса r (в мировых единицах) с центром в долях грани. */
    fun circle(ca: Float, cb: Float, r: Float) {
        val path = Path()
        for (i in 0..28) {
            val t = i / 28f * 2f * PI.toFloat()
            val p = at(ca + cos(t) * r / lu, cb + sin(t) * r / lv)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, lineC, style = Stroke(1.6f))
    }
    fun quad(a0: Float, b0: Float, a1: Float, b1: Float, fill: Color) {
        val ps = listOf(at(a0, b0), at(a1, b0), at(a1, b1), at(a0, b1))
        val path = Path().apply { moveTo(ps[0].x, ps[0].y); ps.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(path, fill)
    }
    when (b.kind) {
        Kind.GPU -> if (fc.face == 5 || fc.face == 4) {
            // 3 вентилятора вдоль длинной стороны
            val r = minOf(lu, lv / 3f) * 0.42f
            listOf(0.18f, 0.5f, 0.82f).forEach { t -> circle(0.5f, t, r); circle(0.5f, t, r * 0.22f) }
        }
        Kind.FINS -> when (fc.face) {
            0, 1, 4 -> for (i in 1 until 14) { val t = i / 14f; drawLine(lineC, at(t, 0.04f), at(t, 0.96f), 1f) }
            3 -> { val r = minOf(lu, lv) * 0.4f; circle(0.5f, 0.5f, r); circle(0.5f, 0.5f, r * 0.22f) }
            else -> {}
        }
        Kind.PSU -> if (fc.face == 3 || fc.face == 4) circle(0.5f, 0.5f, minOf(lu, lv) * 0.36f)
        Kind.MONITOR -> if (fc.face == 0) {
            quad(0.03f, 0.05f, 0.97f, 0.88f, (if (bought) Color(0xFF000000) else Color(0xFFF2F2F2)).copy(alpha = fc.alpha))
            // блик на экране
            drawLine(Color.White.copy(alpha = 0.25f * fc.alpha), at(0.1f, 0.15f), at(0.35f, 0.75f), 6f)
        }
        Kind.KEYBOARD -> if (fc.face == 4) {
            for (row in 1 until 5) { val t = row / 5f; drawLine(lineC, at(0.04f, t), at(0.96f, t), 1f) }
            for (col in 1 until 14) { val t = col / 14f; drawLine(lineC, at(t, 0.06f), at(t, 0.94f), 1f) }
        }
        Kind.MOUSE -> if (fc.face == 4) drawLine(lineC, at(0.5f, 0.06f), at(0.5f, 0.42f), 1.4f)
        else -> {}
    }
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
private fun clamp01(v: Float) = max(0f, min(1f, v))
