package com.dave.futurepc.engine

import com.dave.futurepc.model.Build
import com.dave.futurepc.model.Part
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ---------------- характеристики ----------------

data class CpuSpec(val name: String, val socket: String, val cores: Int, val threads: Int, val boost: Double, val tdp: Int, val game: Int, val x3d: Boolean = false, val mem: String = "DDR5")
data class GpuSpec(val name: String, val vram: Int, val tdp: Int, val psu: Int, val perf: Int, val up: String)
data class BoardSpec(val chip: String, val socket: String, val mem: String, val form: String, val wifi: String?)
data class RamSpec(val type: String, val sticks: Int, val size: Int?, val speed: Int?, val cl: Int?, val expo: Boolean?)
data class PsuSpec(val watts: Int?, val cert: String?, val atx3: Boolean)
data class SsdSpec(val sizeGb: Int?, val nvme: Boolean, val gen: String?)
data class HddSpec(val sizeGb: Int?, val rpm: Int?)
data class CoolerSpec(val type: String)
data class CaseSpec(val form: String)
data class MonitorSpec(val inches: Double?, val res: Res?, val hz: Int?, val panel: String?)
data class KeyboardSpec(val mechanical: Boolean, val wireless: Boolean, val layout: String?)
data class MouseSpec(val dpi: Int?, val wireless: Boolean, val grams: Int?)

/** Разрешение для оценки FPS: gpu — множитель нагрузки относительно 1440p. */
enum class Res(val label: String, val gpu: Double) {
    FHD("1080p", 1.42), QHD("1440p", 1.0), UWQHD("3440×1440", 0.78), UHD("4K", 0.54)
}

data class Specs(
    val cpu: CpuSpec? = null, val gpu: GpuSpec? = null, val board: BoardSpec? = null, val ram: RamSpec? = null,
    val psu: PsuSpec? = null, val ssd: SsdSpec? = null, val hdd: HddSpec? = null, val cooler: CoolerSpec? = null,
    val case: CaseSpec? = null, val monitor: MonitorSpec? = null, val keyboard: KeyboardSpec? = null, val mouse: MouseSpec? = null,
)

private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
private fun Regex.has(t: String) = containsMatchIn(t)
private fun num(s: String) = s.replace(Regex("[^\\d.]"), "").toDoubleOrNull()

// ---------------- каталог ----------------

private class C(val re: Regex, val spec: CpuSpec)
private class G(val re: Regex, val spec: GpuSpec)

private val CPUS = listOf(
    C(rx("9950X3D"), CpuSpec("Ryzen 9 9950X3D", "AM5", 16, 32, 5.7, 170, 101, true)),
    C(rx("9900X3D"), CpuSpec("Ryzen 9 9900X3D", "AM5", 12, 24, 5.5, 120, 96, true)),
    C(rx("9800X3D"), CpuSpec("Ryzen 7 9800X3D", "AM5", 8, 16, 5.2, 120, 100, true)),
    C(rx("7950X3D"), CpuSpec("Ryzen 9 7950X3D", "AM5", 16, 32, 5.7, 120, 89, true)),
    C(rx("7800X3D"), CpuSpec("Ryzen 7 7800X3D", "AM5", 8, 16, 5.0, 120, 88, true)),
    C(rx("7600X3D"), CpuSpec("Ryzen 5 7600X3D", "AM5", 6, 12, 4.7, 65, 82, true)),
    C(rx("9950X(?!3D)"), CpuSpec("Ryzen 9 9950X", "AM5", 16, 32, 5.7, 170, 82)),
    C(rx("9900X(?!3D)"), CpuSpec("Ryzen 9 9900X", "AM5", 12, 24, 5.6, 120, 80)),
    C(rx("9700X"), CpuSpec("Ryzen 7 9700X", "AM5", 8, 16, 5.5, 65, 78)),
    C(rx("9600X"), CpuSpec("Ryzen 5 9600X", "AM5", 6, 12, 5.4, 65, 74)),
    C(rx("\\b9600\\b"), CpuSpec("Ryzen 5 9600", "AM5", 6, 12, 5.2, 65, 72)),
    C(rx("7700X"), CpuSpec("Ryzen 7 7700X", "AM5", 8, 16, 5.4, 105, 76)),
    C(rx("\\b7700\\b"), CpuSpec("Ryzen 7 7700", "AM5", 8, 16, 5.3, 65, 74)),
    C(rx("7600X"), CpuSpec("Ryzen 5 7600X", "AM5", 6, 12, 5.3, 105, 72)),
    C(rx("\\b7600\\b"), CpuSpec("Ryzen 5 7600", "AM5", 6, 12, 5.1, 65, 70)),
    C(rx("8600G"), CpuSpec("Ryzen 5 8600G", "AM5", 6, 12, 5.0, 65, 60)),
    C(rx("5800X3D"), CpuSpec("Ryzen 7 5800X3D", "AM4", 8, 16, 4.5, 105, 72, true, "DDR4")),
    C(rx("5700X3D"), CpuSpec("Ryzen 7 5700X3D", "AM4", 8, 16, 4.1, 105, 66, true, "DDR4")),
    C(rx("5600X?\\b"), CpuSpec("Ryzen 5 5600", "AM4", 6, 12, 4.4, 65, 55, mem = "DDR4")),
    C(rx("285K"), CpuSpec("Core Ultra 9 285K", "LGA1851", 24, 24, 5.7, 250, 82)),
    C(rx("265K"), CpuSpec("Core Ultra 7 265K", "LGA1851", 20, 20, 5.5, 250, 78)),
    C(rx("245K"), CpuSpec("Core Ultra 5 245K", "LGA1851", 14, 14, 5.2, 159, 72)),
    C(rx("14900K"), CpuSpec("Core i9-14900K", "LGA1700", 24, 32, 6.0, 253, 84)),
    C(rx("14700K"), CpuSpec("Core i7-14700K", "LGA1700", 20, 28, 5.6, 253, 80)),
    C(rx("14600K"), CpuSpec("Core i5-14600K", "LGA1700", 14, 20, 5.3, 181, 75)),
    C(rx("14400F?"), CpuSpec("Core i5-14400F", "LGA1700", 10, 16, 4.7, 148, 64)),
    C(rx("12400F?"), CpuSpec("Core i5-12400F", "LGA1700", 6, 12, 4.4, 117, 58)),
)

private val GPUS = listOf(
    G(rx("5090"), GpuSpec("GeForce RTX 5090", 32, 575, 1000, 230, "DLSS 4 + MFG")),
    G(rx("5080"), GpuSpec("GeForce RTX 5080", 16, 360, 850, 150, "DLSS 4 + MFG")),
    G(rx("5070\\s?Ti"), GpuSpec("GeForce RTX 5070 Ti", 16, 300, 750, 130, "DLSS 4 + MFG")),
    G(rx("5070(?!\\s?Ti)"), GpuSpec("GeForce RTX 5070", 12, 250, 650, 100, "DLSS 4 + MFG")),
    G(rx("5060\\s?Ti"), GpuSpec("GeForce RTX 5060 Ti", 16, 180, 550, 72, "DLSS 4 + MFG")),
    G(rx("5060(?!\\s?Ti)"), GpuSpec("GeForce RTX 5060", 8, 145, 550, 58, "DLSS 4 + MFG")),
    G(rx("4090"), GpuSpec("GeForce RTX 4090", 24, 450, 850, 185, "DLSS 3")),
    G(rx("4080"), GpuSpec("GeForce RTX 4080 Super", 16, 320, 750, 140, "DLSS 3")),
    G(rx("4070\\s?Ti"), GpuSpec("GeForce RTX 4070 Ti Super", 16, 285, 700, 112, "DLSS 3")),
    G(rx("4070\\s?Super|4070S"), GpuSpec("GeForce RTX 4070 Super", 12, 220, 650, 96, "DLSS 3")),
    G(rx("4070(?!\\s?(Ti|Super|S))"), GpuSpec("GeForce RTX 4070", 12, 200, 650, 82, "DLSS 3")),
    G(rx("4060\\s?Ti"), GpuSpec("GeForce RTX 4060 Ti", 8, 160, 550, 62, "DLSS 3")),
    G(rx("4060(?!\\s?Ti)"), GpuSpec("GeForce RTX 4060", 8, 115, 550, 50, "DLSS 3")),
    G(rx("3080"), GpuSpec("GeForce RTX 3080", 10, 320, 750, 80, "DLSS 2")),
    G(rx("3070"), GpuSpec("GeForce RTX 3070", 8, 220, 650, 62, "DLSS 2")),
    G(rx("3060"), GpuSpec("GeForce RTX 3060", 12, 170, 550, 42, "DLSS 2")),
    G(rx("9070\\s?XT"), GpuSpec("Radeon RX 9070 XT", 16, 304, 750, 124, "FSR 4")),
    G(rx("9070(?!\\s?XT)"), GpuSpec("Radeon RX 9070", 16, 220, 650, 110, "FSR 4")),
    G(rx("9060\\s?XT"), GpuSpec("Radeon RX 9060 XT", 16, 160, 550, 70, "FSR 4")),
    G(rx("7900\\s?XTX"), GpuSpec("Radeon RX 7900 XTX", 24, 355, 800, 145, "FSR 3")),
    G(rx("7900\\s?GRE"), GpuSpec("Radeon RX 7900 GRE", 16, 260, 700, 92, "FSR 3")),
    G(rx("7800\\s?XT"), GpuSpec("Radeon RX 7800 XT", 16, 263, 700, 88, "FSR 3")),
    G(rx("7700\\s?XT"), GpuSpec("Radeon RX 7700 XT", 12, 245, 700, 74, "FSR 3")),
    G(rx("RX\\s?7600"), GpuSpec("Radeon RX 7600", 8, 165, 550, 48, "FSR 3")),
)

private data class Chipset(val re: Regex, val chip: String, val socket: String, val mem: String?)

private val CHIPSETS = listOf(
    Chipset(rx("X870E"), "X870E", "AM5", "DDR5"), Chipset(rx("X870"), "X870", "AM5", "DDR5"),
    Chipset(rx("B850"), "B850", "AM5", "DDR5"), Chipset(rx("B840"), "B840", "AM5", "DDR5"),
    Chipset(rx("X670E?"), "X670", "AM5", "DDR5"), Chipset(rx("B650E?"), "B650", "AM5", "DDR5"),
    Chipset(rx("A620"), "A620", "AM5", "DDR5"), Chipset(rx("Z890"), "Z890", "LGA1851", "DDR5"),
    Chipset(rx("B860"), "B860", "LGA1851", "DDR5"), Chipset(rx("H810"), "H810", "LGA1851", "DDR5"),
    Chipset(rx("Z790"), "Z790", "LGA1700", null), Chipset(rx("B760"), "B760", "LGA1700", null),
    Chipset(rx("H610"), "H610", "LGA1700", null), Chipset(rx("B550"), "B550", "AM4", "DDR4"),
    Chipset(rx("X570"), "X570", "AM4", "DDR4"), Chipset(rx("A520"), "A520", "AM4", "DDR4"),
)

// ---------------- распознавание ----------------

object Detect {
    fun cpu(t: String): CpuSpec? = CPUS.firstOrNull { it.re.has(t) }?.spec

    fun gpu(t: String): GpuSpec? {
        val g = GPUS.firstOrNull { it.re.has(t) }?.spec ?: return null
        val v = rx("(\\d{1,2})\\s?(ГБ|GB|Гб|G\\b)").find(t)?.groupValues?.get(1)?.toIntOrNull()
        return if (v != null && v in 4..48) g.copy(vram = v) else g
    }

    fun board(t: String): BoardSpec? {
        // берём первый встретившийся чипсет — у Озона в конце названия бывает лишний «X870E»
        var best: Pair<Chipset, Int>? = null
        for (c in CHIPSETS) {
            val m = c.re.find(t) ?: continue
            if (best == null || m.range.first < best.second) best = c to m.range.first
        }
        val c = best?.first ?: return null
        val mem = when {
            rx("DDR4").has(t) -> "DDR4"
            rx("DDR5").has(t) -> "DDR5"
            else -> c.mem ?: "DDR5"
        }
        val form = when {
            rx("mini[-\\s]?itx|\\bITX\\b|-I\\b").has(t) -> "Mini-ITX"
            rx("m[-\\s]?atx|micro|\\b[XBAZH]\\d{3}E?M\\b|\\d{3}M[-\\s]").has(t) -> "mATX"
            else -> "ATX"
        }
        val wifi = when {
            rx("wi-?fi\\s?7|WF7|wifi7").has(t) -> "Wi-Fi 7"
            rx("wi-?fi\\s?6e").has(t) -> "Wi-Fi 6E"
            rx("wi-?fi|\\bWF").has(t) -> "Wi-Fi"
            else -> null
        }
        return BoardSpec(c.chip, c.socket, mem, form, wifi)
    }

    fun ram(t: String): RamSpec? {
        if (!rx("DDR|ГБ|GB|МГц|MHz").has(t)) return null
        val kit = rx("(\\d)\\s?[x×х]\\s?(\\d{1,2})\\s?(ГБ|GB|Гб)").find(t)
        val total = rx("(\\d{2,3})\\s?(ГБ|GB|Гб)").find(t)
        val speed = (rx("(\\d{4})\\s?(МГц|MHz|MT/s|МТ/с)").find(t) ?: rx("DDR5[-\\s](\\d{4})").find(t))?.groupValues?.get(1)?.toIntOrNull()
        val cl = (rx("CL\\s?(\\d{2})").find(t) ?: Regex("C(\\d{2})(?=[A-Z]*K)").find(t))?.groupValues?.get(1)?.toIntOrNull()
        val sticks = kit?.groupValues?.get(1)?.toIntOrNull() ?: 2
        val size = kit?.let { (it.groupValues[2].toIntOrNull() ?: 0) * sticks } ?: total?.groupValues?.get(1)?.toIntOrNull()
        val expo = when {
            rx("EXPO|\\bAMD\\b").has(t) -> true
            rx("XMP|MPOWER|Intel").has(t) -> false
            else -> null
        }
        return RamSpec(if (rx("DDR4").has(t)) "DDR4" else "DDR5", sticks, size, speed, cl, expo)
    }

    fun psu(t: String): PsuSpec? {
        val w = (Regex("(\\d{3,4})\\s?(W|Вт|w)\\b").find(t) ?: Regex("\\b(\\d{3,4})\\s?(GM|GL|GN|G)\\b").find(t))
            ?.groupValues?.get(1)?.toIntOrNull()
        val cert = rx("(Titanium|Platinum|Gold|Silver|Bronze)").find(t)?.groupValues?.get(1)
            ?.lowercase()?.replaceFirstChar { it.uppercase() }
        if (w == null && cert == null) return null
        return PsuSpec(w, cert, rx("ATX\\s?3|Gen\\.?\\s?5|PCIE5|PCIe 5|12V-2x6|12VHPWR").has(t))
    }

    private fun capacityGb(t: String): Int? {
        rx("(\\d+(?:[.,]\\d+)?)\\s?(ТБ|TB|Тб)").find(t)?.let { m ->
            return ((m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null) * 1000).roundToInt()
        }
        return rx("(\\d{3,4})\\s?(ГБ|GB|Гб)").find(t)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun ssd(t: String): SsdSpec? {
        val size = capacityGb(t)
        val gen = rx("PCIe\\s?(\\d\\.\\d|\\d)").find(t)?.groupValues?.get(1)
        if (size == null && gen == null) return null
        return SsdSpec(size, rx("NVMe|M\\.2").has(t), gen?.let { "PCIe $it" })
    }

    fun hdd(t: String): HddSpec? {
        val size = capacityGb(t)
        val rpm = rx("(5400|5900|7200|10000)\\s?(rpm|об)").find(t)?.groupValues?.get(1)?.toIntOrNull()
            ?: rx("\\b(5400|7200)\\b").find(t)?.groupValues?.get(1)?.toIntOrNull()
        if (size == null && rpm == null) return null
        return HddSpec(size, rpm)
    }

    fun cooler(t: String): CoolerSpec? =
        if (t.isBlank()) null
        else CoolerSpec(if (rx("AIO|жидкост|СЖО|водян|\\b(240|280|360|420)\\b").has(t)) "СЖО" else "Воздушный")

    fun case(t: String): CaseSpec? =
        if (t.isBlank()) null
        else CaseSpec(
            when {
                rx("mini[-\\s]?itx|\\bITX\\b").has(t) -> "Mini-ITX"
                rx("m[-\\s]?atx|micro|mini[-\\s]?tower").has(t) -> "mATX"
                else -> "ATX"
            },
        )

    fun monitor(t: String): MonitorSpec? {
        val inches = rx("(\\d{2}(?:[.,]\\d)?)\\s?(\"|″|”|''|дюйм|inch)").find(t)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        val res = when {
            rx("3840|\\b4K\\b|UHD").has(t) -> Res.UHD
            rx("3440|5120|ultra-?wide|UWQHD").has(t) -> Res.UWQHD
            rx("2560|QHD|WQHD|\\b2K\\b|1440").has(t) -> Res.QHD
            rx("1920|FHD|Full\\s?HD|1080").has(t) -> Res.FHD
            else -> null
        }
        val hz = rx("(\\d{2,3})\\s?(Гц|Hz)").find(t)?.groupValues?.get(1)?.toIntOrNull()
        val panel = rx("\\b(OLED|IPS|VA|TN)\\b").find(t)?.groupValues?.get(1)?.uppercase()
        if (inches == null && res == null && hz == null) return null
        return MonitorSpec(inches, res, hz, panel)
    }

    fun keyboard(t: String): KeyboardSpec? =
        if (t.isBlank()) null
        else KeyboardSpec(
            mechanical = rx("механическ|mechanical|\\bmech").has(t),
            wireless = rx("беспровод|wireless|2[.,]4|bluetooth").has(t),
            layout = rx("\\b(TKL|60%|65%|75%|96%)").find(t)?.groupValues?.get(1)?.uppercase(),
        )

    fun mouse(t: String): MouseSpec? =
        if (t.isBlank()) null
        else MouseSpec(
            dpi = rx("(\\d{4,5})\\s?(dpi|cpi)").find(t)?.groupValues?.get(1)?.toIntOrNull(),
            wireless = rx("беспровод|wireless|2[.,]4|bluetooth").has(t),
            grams = rx("(\\d{2,3})\\s?(г|g)\\b").find(t)?.groupValues?.get(1)?.toIntOrNull(),
        )

    /**
     * Распознаёт деталь: сначала по названию товара с Озона (это то, что реально выбрано),
     * и только если там модели не видно — по названию, введённому руками.
     */
    fun <T> pick(part: Part, f: (String) -> T?): T? {
        if (part.status == Status.NONE) return null
        part.offer?.title?.takeIf { it.isNotBlank() }?.let { f(it) }?.let { return it }
        return part.name.takeIf { it.isNotBlank() }?.let { f(it) }
    }

    fun specs(b: Build) = Specs(
        cpu = pick(b[Slot.CPU], ::cpu), gpu = pick(b[Slot.GPU], ::gpu), board = pick(b[Slot.MOTHERBOARD], ::board),
        ram = pick(b[Slot.RAM], ::ram), psu = pick(b[Slot.PSU], ::psu), ssd = pick(b[Slot.SSD], ::ssd),
        hdd = pick(b[Slot.HDD], ::hdd), cooler = pick(b[Slot.COOLER], ::cooler), case = pick(b[Slot.CASE], ::case),
        monitor = pick(b[Slot.MONITOR], ::monitor), keyboard = pick(b[Slot.KEYBOARD], ::keyboard), mouse = pick(b[Slot.MOUSE], ::mouse),
    )

    /** Строки «ключ — значение» для экрана детали. */
    fun details(slot: Slot, part: Part): List<Pair<String, String>> {
        fun gb(v: Int?) = when {
            v == null -> "?"
            v >= 1000 -> "${(v / 100) / 10.0} ТБ".replace(".0 ", " ")
            else -> "$v ГБ"
        }
        return when (slot) {
            Slot.CPU -> pick(part, ::cpu)?.let { listOf("Модель" to it.name, "Сокет" to it.socket, "Ядра" to "${it.cores} / ${it.threads}", "TDP" to "${it.tdp} Вт") }
            Slot.GPU -> pick(part, ::gpu)?.let { listOf("Модель" to it.name, "Видеопамять" to "${it.vram} ГБ", "TDP" to "${it.tdp} Вт", "Рек. БП" to "${it.psu} Вт") }
            Slot.MOTHERBOARD -> pick(part, ::board)?.let { listOf("Чипсет" to it.chip, "Сокет" to it.socket, "Формат" to it.form, "Память" to it.mem) }
            Slot.RAM -> pick(part, ::ram)?.let { listOf("Объём" to (it.size?.let { s -> "$s ГБ" } ?: "?"), "Частота" to (it.speed?.let { s -> "$s МГц" } ?: "?"), "Тайминг" to (it.cl?.let { c -> "CL$c" } ?: "?"), "Профиль" to when (it.expo) { true -> "EXPO"; false -> "XMP"; null -> "?" }) }
            Slot.PSU -> pick(part, ::psu)?.let { listOf("Мощность" to (it.watts?.let { w -> "$w Вт" } ?: "?"), "Сертификат" to (it.cert ?: "?"), "ATX 3.x" to if (it.atx3) "да" else "не видно") }
            Slot.SSD -> pick(part, ::ssd)?.let { listOf("Объём" to gb(it.sizeGb), "Интерфейс" to (it.gen ?: if (it.nvme) "NVMe" else "?")) }
            Slot.HDD -> pick(part, ::hdd)?.let { listOf("Объём" to gb(it.sizeGb), "Скорость" to (it.rpm?.let { r -> "$r об/мин" } ?: "?")) }
            Slot.COOLER -> pick(part, ::cooler)?.let { listOf("Тип" to it.type) }
            Slot.CASE -> pick(part, ::case)?.let { listOf("Формат" to it.form) }
            Slot.MONITOR -> pick(part, ::monitor)?.let { listOf("Диагональ" to (it.inches?.let { i -> "$i″" } ?: "?"), "Разрешение" to (it.res?.label ?: "?"), "Частота" to (it.hz?.let { h -> "$h Гц" } ?: "?"), "Матрица" to (it.panel ?: "?")) }
            Slot.KEYBOARD -> pick(part, ::keyboard)?.let { listOf("Тип" to if (it.mechanical) "Механическая" else "—", "Подключение" to if (it.wireless) "Беспроводная" else "Провод", "Формат" to (it.layout ?: "—")) }
            Slot.MOUSE -> pick(part, ::mouse)?.let { listOf("DPI" to (it.dpi?.toString() ?: "?"), "Подключение" to if (it.wireless) "Беспроводная" else "Провод", "Вес" to (it.grams?.let { g -> "$g г" } ?: "?")) }
        } ?: emptyList()
    }
}

// ---------------- размеры ----------------

/** Откуда взято значение: введено руками, найдено в названии или типичное для модели. */
enum class Src(val label: String) { MANUAL("вручную"), TITLE("из названия"), TYPICAL("типично") }

data class Mm(val v: Int, val src: Src)

data class BuildDims(
    val gpuLen: Mm?, val aio: Mm?, val coolerH: Mm?,
    val caseGpuMax: Mm?, val caseCoolerMax: Mm?, val caseRadMax: Mm?, val caseChosen: Boolean,
) {
    val gpuFits get() = gpuLen == null || caseGpuMax == null || gpuLen.v <= caseGpuMax.v
    val coolerFits get() = coolerH == null || caseCoolerMax == null || coolerH.v <= caseCoolerMax.v
    val aioFits get() = aio == null || caseRadMax == null || aio.v <= caseRadMax.v
}

private fun mmIn(t: String, range: IntRange): Int? =
    rx("(\\d{2,3})\\s?(мм|mm)").findAll(t).mapNotNull { it.groupValues[1].toIntOrNull() }.firstOrNull { it in range }

fun dimsOf(b: Build, s: Specs = Detect.specs(b)): BuildDims {
    val gpuPart = b[Slot.GPU]
    val gpuText = listOfNotNull(gpuPart.offer?.title, gpuPart.name).joinToString(" ")
    val gpuLen = when {
        gpuPart.status == Status.NONE -> null
        gpuPart.dims["len"] != null -> Mm(gpuPart.dims.getValue("len"), Src.MANUAL)
        mmIn(gpuText, 150..420) != null -> Mm(mmIn(gpuText, 150..420)!!, Src.TITLE)
        else -> Mm(typicalGpuLen(gpuText, s.gpu), Src.TYPICAL)
    }

    val coolPart = b[Slot.COOLER]
    val coolText = listOfNotNull(coolPart.offer?.title, coolPart.name).joinToString(" ")
    var aio: Mm? = null
    var coolerH: Mm? = null
    if (coolPart.status != Status.NONE && coolText.isNotBlank()) {
        if (s.cooler?.type == "СЖО") {
            aio = coolPart.dims["rad"]?.let { Mm(it, Src.MANUAL) }
                ?: rx("(?<!\\d)(120|240|280|360|420)(?!\\d)").find(coolText)?.groupValues?.get(1)?.toIntOrNull()?.let { Mm(it, Src.TITLE) }
                ?: Mm(240, Src.TYPICAL)
        } else {
            coolerH = coolPart.dims["h"]?.let { Mm(it, Src.MANUAL) }
                ?: mmIn(coolText, 100..190)?.let { Mm(it, Src.TITLE) }
                ?: Mm(155, Src.TYPICAL)
        }
    }

    val casePart = b[Slot.CASE]
    val form = s.case?.form ?: "ATX"
    val (g, c, r) = when (form) { "Mini-ITX" -> Triple(300, 70, 240); "mATX" -> Triple(330, 160, 280); else -> Triple(380, 170, 360) }
    val chosen = casePart.status != Status.NONE
    fun lim(key: String, def: Int) = casePart.dims[key]?.let { Mm(it, Src.MANUAL) } ?: if (chosen) Mm(def, Src.TYPICAL) else null
    return BuildDims(gpuLen, aio, coolerH, lim("gpuMax", g), lim("coolerMax", c), lim("radMax", r), chosen)
}

private fun typicalGpuLen(t: String, g: GpuSpec?): Int = when {
    rx("2X|Dual|Twin|Ventus 2|Windforce 2|Compact|SFF|\\bITX").has(t) -> 242
    rx("3X|Trio|TUF|Strix|Aorus|Eagle|Gaming OC|Windforce|Suprim|Gaming X|Nitro|Phantom|Gamerock").has(t) -> 305
    else -> when (g?.name) {
        "GeForce RTX 5090" -> 340; "GeForce RTX 5080" -> 304; "GeForce RTX 5070 Ti" -> 300; "GeForce RTX 5070" -> 250
        "GeForce RTX 5060 Ti" -> 230; "GeForce RTX 5060" -> 200; "GeForce RTX 4090" -> 330; "GeForce RTX 4080 Super" -> 310
        "Radeon RX 9070 XT" -> 300; "Radeon RX 9070" -> 280; else -> 270
    }
}

// ---------------- деньги ----------------

data class Totals(val bought: Double, val left: Double, val unknown: Int, val boughtCount: Int, val chosen: Int) {
    val total get() = bought + left
}

fun totals(b: Build): Totals {
    var bought = 0.0; var left = 0.0; var unknown = 0; var bc = 0; var chosen = 0
    for (s in Slot.entries) {
        val p = b[s]
        if (p.status == Status.NONE) continue
        chosen++
        val v = p.price
        if (p.status == Status.BOUGHT) { bc++; bought += v ?: 0.0 }
        else if (v == null) unknown++ else left += v
    }
    return Totals(bought, left, unknown, bc, chosen)
}

fun sumOf(b: Build, slots: Set<Slot>): Pair<Double, Int> {
    var sum = 0.0; var missing = 0
    for (s in slots) {
        val v = b[s].offer?.price ?: b[s].price
        if (v == null) missing++ else sum += v
    }
    return sum to missing
}

fun formatAmd(v: Double?, currency: String = "AMD"): String {
    if (v == null || v.isNaN()) return "—"
    val sym = when (currency) { "AMD" -> "֏"; "RUB" -> "₽"; "KZT" -> "₸"; else -> currency }
    val s = v.roundToInt().toString().reversed().chunked(3).joinToString(" ").reversed()
    return "$s $sym"
}

// ---------------- питание ----------------

data class Power(val typical: Int, val recommended: Int)

fun power(s: Specs): Power {
    val cpu = s.cpu?.tdp ?: 0
    val gpu = s.gpu?.tdp ?: 0
    val rest = 75 + (if (s.hdd != null) 8 else 0)
    val typical = (cpu * 0.85 + gpu + rest).roundToInt()
    val rec = max(s.gpu?.psu ?: 0, (ceil(typical * 1.4 / 50.0) * 50).toInt())
    return Power(typical, rec)
}

// ---------------- совместимость ----------------

enum class Level { OK, INFO, WARN, ERROR }
data class Check(val level: Level, val title: String, val text: String)

fun compatibility(b: Build, s: Specs = Detect.specs(b)): List<Check> {
    val r = mutableListOf<Check>()
    val cpu = s.cpu; val mb = s.board; val ram = s.ram; val gpu = s.gpu; val psu = s.psu

    if (cpu != null && mb != null) {
        r += if (cpu.socket != mb.socket) Check(Level.ERROR, "Сокет не совпадает", "${cpu.name} — ${cpu.socket}, а плата на ${mb.chip} — ${mb.socket}. Процессор не встанет.")
        else Check(Level.OK, "Сокет ${cpu.socket}", "${cpu.name} подходит к плате на ${mb.chip}.")
    }
    if (cpu != null && ram != null && ram.type != cpu.mem) r += Check(Level.ERROR, "Тип памяти", "${cpu.name} работает с ${cpu.mem}, а выбрана ${ram.type}.")
    if (mb != null && ram != null) {
        r += if (mb.mem != ram.type) Check(Level.ERROR, "Тип памяти", "Плата поддерживает ${mb.mem}, а память ${ram.type}.")
        else Check(Level.OK, ram.type, "Память подходит к плате.")
    }
    if (cpu != null && ram?.speed != null && cpu.socket == "AM5") {
        val sp = ram.speed
        when {
            sp > 6400 -> r += Check(Level.WARN, "$sp МГц на AM5", "Выше 6400 контроллер уходит в режим 1:2 — обычно медленнее, чем 6000 CL30.")
            sp > 6000 -> r += Check(Level.INFO, "$sp МГц — лотерея 1:1", "Не каждый Ryzen держит 1:1 на этой частоте. Если нестабильно — поставь 6000 вручную.")
            sp == 6000 && (ram.cl ?: 99) <= 30 -> r += Check(Level.OK, "6000 CL30", "Оптимум для Ryzen 7000/9000.")
        }
        if (ram.expo == false) r += Check(Level.INFO, "Только XMP", "Нет профиля EXPO. На AM5 XMP обычно включается, но без гарантии.")
    }
    if (ram?.size != null && ram.size < 32) r += Check(Level.INFO, "${ram.size} ГБ ОЗУ", "Для игр комфортный минимум — 32 ГБ.")

    val pw = power(s)
    if (psu?.watts != null && (cpu != null || gpu != null)) {
        val w = psu.watts
        r += when {
            w < pw.typical * 1.1 -> Check(Level.ERROR, "Слабый блок питания", "$w Вт при нагрузке ~${pw.typical} Вт. Нужно от ${pw.recommended} Вт.")
            w < pw.recommended -> Check(Level.WARN, "Блок питания впритык", "Лучше от ${pw.recommended} Вт (сейчас $w Вт).")
            else -> Check(Level.OK, "БП $w Вт", "Нагрузка ~${pw.typical} Вт — запас ${((1 - pw.typical.toDouble() / w) * 100).roundToInt()}%.")
        }
        if (gpu != null && gpu.tdp >= 250 && !psu.atx3) r += Check(Level.INFO, "Разъём 12V-2x6", "Не видно ATX 3.x — может понадобиться переходник для видеокарты.")
    }
    if (cpu != null && b[Slot.COOLER].status == Status.NONE) r += Check(Level.WARN, "Нет кулера", "${cpu.name} продаётся без кулера (или с простым) — добавь охлаждение.")
    if (s.cooler != null && cpu != null && cpu.tdp >= 170 && s.cooler.type != "СЖО") r += Check(Level.INFO, "Горячий процессор", "Для этого CPU лучше мощная башня или СЖО 280–360 мм.")
    if (mb != null && s.case != null) {
        val order = mapOf("Mini-ITX" to 0, "mATX" to 1, "ATX" to 2)
        r += if ((order[mb.form] ?: 2) > (order[s.case.form] ?: 2)) Check(Level.ERROR, "Плата не влезет", "Плата ${mb.form}, а корпус под ${s.case.form}.")
        else Check(Level.OK, "Формат ${mb.form}", "Плата влезает в корпус ${s.case.form}.")
    }
    if (b[Slot.SSD].status == Status.NONE && b[Slot.HDD].status != Status.NONE) r += Check(Level.WARN, "Нет SSD", "Систему и игры лучше ставить на SSD, а HDD оставить под хранение.")
    if (b[Slot.SSD].status == Status.NONE && b[Slot.HDD].status == Status.NONE && cpu != null) r += Check(Level.WARN, "Нет накопителя", "Добавь SSD — без него системе некуда встать.")
    val d = dimsOf(b, s)
    if (d.caseChosen) {
        d.gpuLen?.let { len ->
            val max = d.caseGpuMax!!.v
            r += when {
                len.v > max -> Check(Level.ERROR, "Видеокарта не влезет", "${len.v} мм (${len.src.label}), а корпус берёт до $max мм.")
                len.v > max - 15 -> Check(Level.WARN, "Видеокарта впритык", "${len.v} мм при лимите $max мм — запас меньше 15 мм, кабелю питания может не хватить места.")
                else -> Check(Level.OK, "Видеокарта ${len.v} мм", "Влезает: корпус до $max мм.")
            }
        }
        d.coolerH?.let { h ->
            val max = d.caseCoolerMax!!.v
            r += if (h.v > max) Check(Level.ERROR, "Кулер не влезет", "Высота ${h.v} мм (${h.src.label}), а корпус — до $max мм. Боковая крышка не закроется.")
            else Check(Level.OK, "Кулер ${h.v} мм", "Влезает: корпус до $max мм.")
        }
        d.aio?.let { a ->
            val max = d.caseRadMax!!.v
            r += if (a.v > max) Check(Level.ERROR, "Радиатор не влезет", "СЖО ${a.v} мм, а корпус берёт радиатор до $max мм.")
            else Check(Level.OK, "СЖО ${a.v} мм", "Радиатор влезает: корпус до $max мм.")
        }
    }
    val mon = s.monitor
    if (mon?.res != null && gpu != null) {
        if (mon.res == Res.UHD && gpu.perf < 130) r += Check(Level.INFO, "4K-монитор", "${gpu.name} в 4K тянет тяжёлые игры с ${gpu.up.substringBefore(' ')} — включай апскейлинг.")
        if (mon.res == Res.FHD && gpu.perf >= 130) r += Check(Level.INFO, "1080p-монитор", "Для ${gpu.name} это мало — раскроется на 1440p или 4K.")
    }
    if (mon?.hz != null && mon.hz >= 144) r += Check(Level.OK, "${mon.hz} Гц", "Монитор покажет высокий FPS — в играх ориентируйся на эту цифру.")
    return r.sortedBy { listOf(Level.ERROR, Level.WARN, Level.INFO, Level.OK).indexOf(it.level) }
}

// ---------------- игры ----------------

data class Game(val id: String, val name: String, val preset: String, val gpu: Double, val cpu: Double, val cap: Int? = null, val esport: Boolean = false, val rt: Boolean = false)

/** Игры, которые показываются всегда (если не включено «только мои»). */
val GAMES = listOf(
    Game("cs2", "Counter-Strike 2", "Высокие", 420.0, 620.0, esport = true),
    Game("valorant", "Valorant", "Высокие", 650.0, 820.0, esport = true),
    Game("fortnite", "Fortnite", "Эпик, без RT", 135.0, 330.0),
    Game("apex", "Apex Legends", "Высокие", 230.0, 300.0, cap = 300),
    Game("cyberpunk", "Cyberpunk 2077", "Ультра, без RT", 92.0, 190.0),
    Game("cyberpunk-rt", "Cyberpunk 2077", "RT Ультра", 48.0, 150.0, rt = true),
    Game("rdr2", "Red Dead Redemption 2", "Высокие", 105.0, 200.0),
    Game("bg3", "Baldur's Gate 3", "Ультра", 125.0, 140.0),
    Game("wukong", "Black Myth: Wukong", "Высокие", 68.0, 160.0),
    Game("eldenring", "Elden Ring", "Максимум", 95.0, 140.0, cap = 60),
)

/** Библиотека для «Добавить игру». Значения — грубая оценка: 1440p, RTX 5070 / 9800X3D. */
val LIBRARY = GAMES + listOf(
    Game("gta5", "GTA V", "Высокие", 160.0, 220.0, cap = 187),
    Game("minecraft", "Minecraft (Java)", "Без шейдеров", 400.0, 350.0, esport = true),
    Game("dota2", "Dota 2", "Высокие", 300.0, 350.0, esport = true),
    Game("lol", "League of Legends", "Высокие", 500.0, 600.0, esport = true),
    Game("pubg", "PUBG", "Высокие", 170.0, 260.0),
    Game("warzone", "Call of Duty: Warzone", "Высокие", 140.0, 220.0),
    Game("bf6", "Battlefield 6", "Высокие", 115.0, 190.0),
    Game("rivals", "Marvel Rivals", "Высокие", 120.0, 220.0),
    Game("tarkov", "Escape from Tarkov", "Высокие", 110.0, 120.0),
    Game("rust", "Rust", "Высокие", 110.0, 130.0),
    Game("helldivers2", "Helldivers 2", "Высокие", 95.0, 130.0),
    Game("forza5", "Forza Horizon 5", "Экстрим", 140.0, 220.0),
    Game("witcher3", "The Witcher 3 Next-Gen", "Ультра, без RT", 110.0, 170.0),
    Game("hogwarts", "Hogwarts Legacy", "Ультра, без RT", 80.0, 140.0),
    Game("spiderman2", "Marvel's Spider-Man 2", "Высокие", 85.0, 150.0),
    Game("indiana", "Indiana Jones and the Great Circle", "Высокие", 90.0, 180.0),
    Game("acshadows", "Assassin's Creed Shadows", "Высокие", 65.0, 120.0),
    Game("starfield", "Starfield", "Высокие", 70.0, 110.0),
    Game("alanwake2", "Alan Wake 2", "Высокие, без RT", 55.0, 150.0),
    Game("stalker2", "S.T.A.L.K.E.R. 2", "Высокие", 60.0, 90.0),
    Game("mhwilds", "Monster Hunter Wilds", "Высокие", 65.0, 100.0),
    Game("poe2", "Path of Exile 2", "Высокие", 120.0, 150.0),
    Game("msfs2024", "Microsoft Flight Simulator 2024", "Высокие", 60.0, 55.0),
    Game("warhammer3", "Total War: Warhammer III", "Высокие", 90.0, 110.0),
)

/** Профили нагрузки для своей игры, которой нет в библиотеке. */
enum class GameProfile(val id: String, val label: String, val hint: String, val gpu: Double, val cpu: Double, val esport: Boolean = false, val rt: Boolean = false) {
    ESPORT("esport", "Киберспорт", "CS2, Valorant, Dota", 500.0, 650.0, esport = true),
    LIGHT("light", "Лёгкая / инди", "Hades, Stardew, Terraria", 300.0, 400.0),
    ONLINE("online", "Онлайн-шутер", "Warzone, PUBG, Apex", 160.0, 250.0),
    AAA("aaa", "Современная AAA", "RDR2, Witcher 3, Forza", 95.0, 180.0),
    HEAVY("heavy", "Тяжёлая AAA (UE5)", "Wukong, Stalker 2", 60.0, 120.0),
    RT("rt", "С трассировкой лучей", "Cyberpunk RT, Alan Wake 2 RT", 45.0, 140.0, rt = true),
    CPU("cpu", "Стратегия / симулятор", "Total War, MSFS, Factorio", 140.0, 90.0);

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** Игра для расчёта по записи пользователя. */
fun gameFor(id: String, name: String, profile: String?): Game? {
    LIBRARY.firstOrNull { it.id == id }?.let { return it }
    val p = GameProfile.byId(profile) ?: return null
    return Game(id, name, p.label, p.gpu, p.cpu, esport = p.esport, rt = p.rt)
}

enum class Limit(val label: String) { GPU("GPU"), CPU("CPU"), CAP("ЛИМИТ") }
data class Fps(val fps: Int, val limit: Limit)

fun estimateFps(s: Specs, g: Game, res: Res, upscale: Boolean): Fps? {
    val cpu = s.cpu ?: return null
    val gpu = s.gpu ?: return null
    val up = if (!upscale) 1.0 else when (res) { Res.FHD -> 1.2; Res.UHD -> 1.65; else -> 1.45 }
    val rtPenalty = if (g.rt && gpu.name.startsWith("Radeon")) (if (gpu.name.contains("90")) 0.8 else 0.55) else 1.0
    val vramK = if (gpu.vram <= 8 && !g.esport && res != Res.FHD) 0.82 else 1.0
    val gpuFps = g.gpu * gpu.perf / 100.0 * res.gpu * up * rtPenalty * vramK
    val cpuFps = g.cpu * cpu.game / 100.0 * ramFactor(s.ram, cpu)
    var fps = min(gpuFps, cpuFps)
    g.cap?.let { fps = min(fps, it.toDouble()) }
    val limit = when {
        g.cap != null && fps >= g.cap -> Limit.CAP
        gpuFps <= cpuFps -> Limit.GPU
        else -> Limit.CPU
    }
    return Fps(fps.roundToInt(), limit)
}

private fun ramFactor(ram: RamSpec?, cpu: CpuSpec): Double {
    if (ram == null) return 0.97
    var k = 1.0
    if (ram.type == "DDR5" && ram.speed != null) {
        val sens = if (cpu.x3d) 0.35 else 1.0
        if (ram.speed < 6000) k -= (6000 - ram.speed) / 1000.0 * 0.05 * sens
        if (ram.cl != null && ram.cl > 30) k -= (ram.cl - 30) / 6.0 * 0.02 * sens
        if (cpu.socket == "AM5" && ram.speed > 6400) k -= 0.04 * sens
    }
    if (ram.size != null && ram.size < 32) k -= 0.03
    return k
}

fun fpsTier(fps: Int) = when {
    fps >= 144 -> "Ультра-плавно"
    fps >= 90 -> "Очень плавно"
    fps >= 60 -> "Плавно"
    fps >= 40 -> "Играбельно"
    else -> "Тяжело"
}
