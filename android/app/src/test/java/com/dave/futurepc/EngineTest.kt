package com.dave.futurepc

import com.dave.futurepc.engine.Detect
import com.dave.futurepc.engine.GAMES
import com.dave.futurepc.engine.Level
import com.dave.futurepc.engine.Limit
import com.dave.futurepc.engine.Res
import com.dave.futurepc.engine.compatibility
import com.dave.futurepc.engine.dimsOf
import com.dave.futurepc.engine.gameFor
import com.dave.futurepc.engine.Src
import com.dave.futurepc.engine.estimateFps
import com.dave.futurepc.engine.formatAmd
import com.dave.futurepc.engine.sumOf
import com.dave.futurepc.model.Build
import com.dave.futurepc.model.Offer
import com.dave.futurepc.model.Part
import com.dave.futurepc.model.Slot
import com.dave.futurepc.model.Status
import com.dave.futurepc.ozon.OzonClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    @Test fun boardFirstChipsetAndMatx() {
        val b = Detect.board("Gigabyte X870M A ELITE WF7 AMD X870E AM5 DDR5 Материнская плата")!!
        assertEquals("X870", b.chip); assertEquals("AM5", b.socket); assertEquals("mATX", b.form); assertEquals("Wi-Fi 7", b.wifi)
    }

    @Test fun ramKit() {
        val r = Detect.ram("Patriot Memory Оперативная память Viper Xtreme 5 MPOWER DDR5, 6400 МГц, 2 x 16 ГБ (PVXR532G64C32KM)")!!
        assertEquals(32, r.size); assertEquals(6400, r.speed); assertEquals(32, r.cl); assertEquals(false, r.expo)
    }

    @Test fun psu() {
        val p = Detect.psu("Блок питания Formula ATX 850W FV-850GM Gen.5 80+ gold (20+4pin)")!!
        assertEquals(850, p.watts); assertEquals("Gold", p.cert); assertTrue(p.atx3)
    }

    @Test fun monitorAndHdd() {
        val m = Detect.monitor("Монитор 27\" MSI MAG 274QRF 2560x1440 IPS 180 Гц")!!
        assertEquals(Res.QHD, m.res); assertEquals(180, m.hz); assertEquals("IPS", m.panel); assertEquals(27.0, m.inches!!, 0.01)
        val h = Detect.hdd("Жесткий диск Seagate BarraCuda 4 ТБ 5400 rpm")!!
        assertEquals(4000, h.sizeGb); assertEquals(5400, h.rpm)
    }

    /** Главный баг прошлой версии: выбранный товар с Озона должен перебивать старое название. */
    @Test fun offerTitleWinsOverName() {
        val part = Part(Status.PLANNED, name = "NVIDIA GeForce RTX 5070 12 ГБ",
            offer = Offer("1", "u", "Видеокарта Palit GeForce RTX 4060 Ti 8 ГБ", 200000.0))
        assertEquals("GeForce RTX 4060 Ti", Detect.pick(part, Detect::gpu)!!.name)
    }

    @Test fun socketMismatch() {
        val b = Build.DEFAULT.with(Slot.MOTHERBOARD, Part(Status.PLANNED, "ASUS TUF GAMING B860M-PLUS WIFI"))
        assertTrue(compatibility(b).any { it.level == Level.ERROR && it.title.contains("Сокет") })
    }

    @Test fun fps() {
        val s = Detect.specs(Build.DEFAULT)
        val r = estimateFps(s, GAMES.first { it.name.startsWith("Cyberpunk") && !it.rt }, Res.UHD, false)
        assertNotNull(r); assertTrue(r!!.fps in 30..80); assertEquals(Limit.GPU, r.limit)
    }

    @Test fun selectionSum() {
        val b = Build.DEFAULT
            .with(Slot.GPU, Part(Status.PLANNED, "RTX 5070", offer = Offer("1", "u", "RTX 5070", 300000.0)))
            .with(Slot.MOUSE, Part(Status.BOUGHT, "Мышь", paid = 20000.0))
        val (sum, missing) = sumOf(b, setOf(Slot.GPU, Slot.MOUSE, Slot.CPU))
        assertEquals(320000.0, sum, 0.1); assertEquals(1, missing)
    }

    @Test fun money() = assertEquals("1 238 663 ֏", formatAmd(1238663.0))

    @Test fun ozonInput() {
        assertEquals("3117051557", OzonClient.normalize("3117051557").first)
        assertEquals("1637461565", OzonClient.normalize("Посмотри https://am.ozon.com/product/foo-1637461565/?x=1").first)
        assertEquals("3117051557", OzonClient.skuFromUrl("https://am.ozon.com/product/gigabyte-x870m-3117051557/"))
    }

    @Test fun dimsAndFit() {
        val b = Build.DEFAULT
            .with(Slot.GPU, Part(Status.PLANNED, "MSI GeForce RTX 5070 VENTUS 3X OC 12 ГБ"))
            .with(Slot.CASE, Part(Status.PLANNED, "Корпус mATX Mini-Tower", dims = mapOf("gpuMax" to 290)))
            .with(Slot.COOLER, Part(Status.PLANNED, "Система водяного охлаждения DeepCool LE360"))
        val d = dimsOf(b)
        assertEquals(305, d.gpuLen!!.v); assertEquals(Src.TYPICAL, d.gpuLen!!.src)
        assertEquals(360, d.aio!!.v)
        assertEquals(290, d.caseGpuMax!!.v); assertEquals(280, d.caseRadMax!!.v)
        val c = compatibility(b)
        assertTrue(c.any { it.level == Level.ERROR && it.title.contains("Видеокарта не влезет") })
        assertTrue(c.any { it.level == Level.ERROR && it.title.contains("Радиатор") })
    }

    @Test fun customGames() {
        assertEquals("GTA V", gameFor("gta5", "", null)!!.name)
        val g = gameFor("custom-x", "Моя игра", "heavy")!!
        assertNotNull(estimateFps(Detect.specs(Build.DEFAULT), g, Res.QHD, false))
    }
}
