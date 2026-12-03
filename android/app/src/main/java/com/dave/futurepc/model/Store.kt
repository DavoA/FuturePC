package com.dave.futurepc.model

import android.content.Context
import org.json.JSONObject

/** Сборка хранится на телефоне (SharedPreferences, JSON). */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("futurepc", Context.MODE_PRIVATE)

    fun load(): Build {
        val raw = prefs.getString(KEY, null) ?: return Build.DEFAULT
        return try {
            val o = JSONObject(raw)
            // версия 1 (из WebView-приложения) — те же поля, просто без новых слотов
            Build.fromJson(o)
        } catch (e: Exception) {
            Build.DEFAULT
        }
    }

    fun save(build: Build) {
        prefs.edit().putString(KEY, build.toJson().toString()).apply()
    }

    private companion object {
        // ключ «build» использовала WebView-версия — подхватываем её данные
        const val KEY = "build"
    }
}
