package com.dave.futurepc

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dave.futurepc.model.Slot
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith

/** Скриншоты основных экранов + реальный поиск на Озоне (результат — в ozon.txt). */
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
        Thread.sleep(500)
        val bmp = inst.uiAutomation.takeScreenshot() ?: return
        save("$name.png", "image/png") { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun screens() {
        val intent = Intent(Intent.ACTION_MAIN).setClassName(ctx, MainActivity::class.java.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val a = inst.startActivitySync(intent) as MainActivity
        Thread.sleep(4000)
        shot("1_main")

        inst.runOnMainSync { a.state.editing = Slot.GPU }
        Thread.sleep(2000)
        shot("2_editor")
        inst.runOnMainSync { a.state.editing = null }
        Thread.sleep(800)

        inst.runOnMainSync { a.state.selecting = true; a.state.picked = Slot.entries.filter { it.inCase }.toSet() }
        Thread.sleep(1500)
        shot("3_selecting")
        inst.runOnMainSync { a.state.selecting = false; a.state.picked = emptySet() }

        // пошаговая сборка с кабелями и RGB
        inst.runOnMainSync { if (!a.state.settings.rgb) a.state.toggleRgb(); a.camera.startAssembly() }
        Thread.sleep(6500)
        shot("5_assembly")
        Thread.sleep(9000)
        shot("6_assembled_rgb")
        // тёмная тема + стол
        inst.runOnMainSync { a.state.toggleDark(); a.camera.desk = true }
        Thread.sleep(2500)
        shot("7_dark_desk")
        inst.runOnMainSync { a.state.toggleDark(); a.camera.desk = false; a.state.toggleRgb() }

        val log = StringBuilder()
        runBlocking {
            withContext(Dispatchers.Main) {
                log.append("search: ").append(a.state.search("видеокарта RTX 5070").fold({ items -> items.take(5).joinToString("\n") { "${it.sku} | ${it.price} | ${it.title}" } }, { "ОШИБКА ${it.message}" })).append("\n\n")
                log.append("product: ").append(a.state.lookup(Slot.MOTHERBOARD, "3117051557").fold({ "${it.sku} | ${it.price} | ${it.available} | ${it.title}" }, { "ОШИБКА ${it.message}" }))
            }
        }
        save("ozon.txt", "text/plain") { it.write(log.toString().toByteArray()) }
        Thread.sleep(1500)
        shot("4_after_ozon")
    }
}
