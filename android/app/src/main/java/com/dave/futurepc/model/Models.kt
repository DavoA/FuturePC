package com.dave.futurepc.model

import org.json.JSONArray
import org.json.JSONObject

/** Слоты сборки. inCase — деталь внутри корпуса (для 3D-сцены и энергопотребления). */
enum class Slot(val id: String, val label: String, val short: String, val inCase: Boolean, val searchHint: String) {
    CPU("cpu", "Процессор", "CPU", true, "процессор"),
    COOLER("cooler", "Охлаждение", "COOL", true, "кулер для процессора"),
    MOTHERBOARD("motherboard", "Материнская плата", "MB", true, "материнская плата"),
    RAM("ram", "Оперативная память", "RAM", true, "оперативная память DDR5"),
    GPU("gpu", "Видеокарта", "GPU", true, "видеокарта"),
    SSD("ssd", "SSD", "SSD", true, "SSD M.2 NVMe"),
    HDD("hdd", "Жёсткий диск", "HDD", true, "жесткий диск HDD 3.5"),
    PSU("psu", "Блок питания", "PSU", true, "блок питания"),
    CASE("case", "Корпус", "CASE", true, "корпус для ПК"),
    MONITOR("monitor", "Монитор", "MON", false, "монитор"),
    KEYBOARD("keyboard", "Клавиатура", "KEY", false, "клавиатура"),
    MOUSE("mouse", "Мышь", "MOUSE", false, "мышь игровая");

    companion object {
        fun byId(id: String): Slot? = entries.firstOrNull { it.id == id }
    }
}

enum class Status(val id: String, val label: String) {
    NONE("none", "Не выбрано"),
    PLANNED("planned", "Хочу купить"),
    BOUGHT("bought", "Куплено");

    companion object {
        fun byId(id: String?): Status = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** Карточка товара с Озона. */
data class Offer(
    val sku: String,
    val url: String,
    val title: String,
    val price: Double?,
    val currency: String = "AMD",
    val available: Boolean? = null,
    val image: String? = null,
    val fetchedAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("sku", sku).put("url", url).put("title", title)
        .put("price", price ?: JSONObject.NULL).put("currency", currency)
        .put("available", available ?: JSONObject.NULL).put("image", image ?: JSONObject.NULL)
        .put("fetchedAt", fetchedAt)

    companion object {
        fun fromJson(o: JSONObject?): Offer? {
            if (o == null) return null
            return Offer(
                sku = o.optString("sku"),
                url = o.optString("url"),
                title = o.optString("title"),
                price = if (o.isNull("price") || !o.has("price")) null else o.optDouble("price"),
                currency = o.optString("currency").ifBlank { "AMD" },
                available = if (o.isNull("available") || !o.has("available")) null else o.optBoolean("available"),
                image = if (o.isNull("image")) null else o.optString("image").ifBlank { null },
                fetchedAt = o.optLong("fetchedAt", System.currentTimeMillis()),
            )
        }
    }
}

data class Part(
    val status: Status = Status.NONE,
    val name: String = "",
    val sku: String = "",
    val paid: Double? = null,
    val offer: Offer? = null,
    /** Размеры, введённые вручную (мм): len — длина видеокарты, h — высота кулера,
     *  rad — радиатор СЖО, gpuMax/coolerMax/radMax — ограничения корпуса. */
    val dims: Map<String, Int> = emptyMap(),
) {
    /** Цена для подсчётов: для купленного — сколько заплатил, иначе цена Озона. */
    val price: Double?
        get() = when (status) {
            Status.NONE -> null
            Status.BOUGHT -> paid ?: offer?.price
            Status.PLANNED -> offer?.price ?: paid
        }

    val displayName: String
        get() = name.ifBlank { offer?.title.orEmpty() }.ifBlank { "Без названия" }

    fun toJson(): JSONObject = JSONObject()
        .put("status", status.id).put("name", name).put("sku", sku)
        .put("paid", paid ?: JSONObject.NULL).put("offer", offer?.toJson() ?: JSONObject.NULL)
        .put("dims", JSONObject().also { o -> dims.forEach { (k, v) -> o.put(k, v) } })

    companion object {
        fun fromJson(o: JSONObject?): Part {
            if (o == null) return Part()
            return Part(
                status = Status.byId(o.optString("status")),
                name = o.optString("name"),
                sku = o.optString("sku"),
                paid = if (o.isNull("paid") || !o.has("paid")) null else o.optDouble("paid"),
                offer = Offer.fromJson(o.optJSONObject("offer")),
                dims = o.optJSONObject("dims")?.let { d -> d.keys().asSequence().associateWith { d.optInt(it) }.filterValues { it > 0 } } ?: emptyMap(),
            )
        }
    }
}

data class Build(
    val name: String = "Мой будущий ПК",
    val parts: Map<Slot, Part> = Slot.entries.associateWith { Part() },
) {
    operator fun get(slot: Slot): Part = parts[slot] ?: Part()

    fun with(slot: Slot, part: Part): Build = copy(parts = parts + (slot to part))

    fun toJson(): JSONObject {
        val p = JSONObject()
        Slot.entries.forEach { p.put(it.id, get(it).toJson()) }
        return JSONObject().put("name", name).put("parts", p).put("version", 2)
    }

    companion object {
        fun fromJson(o: JSONObject?): Build {
            if (o == null) return DEFAULT
            val p = o.optJSONObject("parts") ?: return DEFAULT
            val parts = Slot.entries.associateWith { s ->
                if (p.has(s.id)) Part.fromJson(p.optJSONObject(s.id)) else DEFAULT[s]
            }
            return Build(name = o.optString("name").ifBlank { DEFAULT.name }, parts = parts)
        }

        /** Стартовая сборка — то, что уже выбрано. */
        val DEFAULT = Build(
            parts = Slot.entries.associateWith { Part() } + mapOf(
                Slot.CPU to Part(Status.PLANNED, "AMD Ryzen 7 9800X3D"),
                Slot.MOTHERBOARD to Part(Status.PLANNED, "Gigabyte X870M Aorus Elite WiFi7", "3117051557"),
                Slot.RAM to Part(Status.PLANNED, "Silicon Power XPOWER Zenith DDR5 6000 МГц CL30 2 x 16 ГБ", "1637461565"),
                Slot.GPU to Part(Status.PLANNED, "NVIDIA GeForce RTX 5070 12 ГБ"),
                Slot.PSU to Part(Status.PLANNED, "Formula FV-850GM 850W Gold Gen.5", "3602760079"),
            ),
        )
    }
}

/** Результат поиска на Озоне. */
data class SearchItem(
    val sku: String,
    val title: String,
    val price: Double?,
    val currency: String,
    val url: String,
    val image: String?,
)

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

/** Своя игра: либо из библиотеки (id), либо придуманная по профилю нагрузки. */
data class MyGame(val id: String, val name: String, val profile: String? = null) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("profile", profile ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject): MyGame? {
            val id = o.optString("id").ifBlank { return null }
            return MyGame(id, o.optString("name"), if (o.isNull("profile")) null else o.optString("profile").ifBlank { null })
        }
    }
}

/** Настройки вида. */
data class Settings(
    val dark: Boolean = false,
    val rgb: Boolean = false,
    val cables: Boolean = true,
    val games: List<MyGame> = emptyList(),
    val onlyMyGames: Boolean = false,
)
