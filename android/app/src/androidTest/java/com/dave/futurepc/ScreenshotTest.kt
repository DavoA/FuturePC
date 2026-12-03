package com.dave.futurepc

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Проверка на эмуляторе в CI: интерфейс загрузился, редактор открывается,
 * плюс попытка достать цену с Озона. Скриншоты и результат — в Download/FuturePCShots.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext

    private fun save(name: String, mime: String, write: (java.io.OutputStream) -> Unit) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FuturePCShots")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return
        ctx.contentResolver.openOutputStream(uri)?.use(write)
    }

    private fun shot(name: String) {
        Thread.sleep(400)
        val bmp = inst.uiAutomation.takeScreenshot() ?: return
        save("$name.png", "image/png") { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun js(a: MainActivity, code: String): String {
        var out = ""
        val latch = CountDownLatch(1)
        inst.runOnMainSync { a.ui.evaluateJavascript(code) { out = it ?: ""; latch.countDown() } }
        latch.await(10, TimeUnit.SECONDS)
        return out
    }

    @Test fun screens() {
        val intent = Intent(Intent.ACTION_MAIN).setClassName(ctx, MainActivity::class.java.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val a = inst.startActivitySync(intent) as MainActivity
        Thread.sleep(7000)
        shot("1_main")

        val rows = js(a, "document.querySelectorAll('.part-row').length")
        assertTrue("интерфейс не загрузился: $rows", rows == "8")

        js(a, "document.querySelector('.tab[data-tab=games]').click(); document.querySelector('.tabs-wrap').scrollIntoView()")
        Thread.sleep(2000)
        shot("2_games")

        js(a, "window.scrollTo(0,0); document.querySelector('.part-row[data-slot=gpu]').click()")
        Thread.sleep(1500)
        shot("3_editor")
        js(a, "window.__fpcBack()")

        // Озон: реальный запрос из эмулятора (в CI может упереться в антибот/регион — не валим тест)
        var result = "нет ответа"
        val latch = CountDownLatch(1)
        inst.runOnMainSync {
            a.ozon.fetch("3117051557", true) { r ->
                result = r.fold({ it.toString(2) }, { "ОШИБКА: ${it.message}" })
                latch.countDown()
            }
        }
        latch.await(80, TimeUnit.SECONDS)
        save("ozon.txt", "text/plain") { it.write(result.toByteArray()) }
        inst.runOnMainSync { a.showOzonCheck("https://am.ozon.com/product/3117051557/") }
        Thread.sleep(6000)
        shot("4_ozon_page")
    }
}
