package com.dave.futurepc.model

import android.content.Context
import org.json.JSONArray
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

    fun loadSettings(): Settings {
        val games = try {
            JSONArray(prefs.getString("games", "[]")).objects().mapNotNull { MyGame.fromJson(it) }
        } catch (e: Exception) { emptyList() }
        return Settings(
            dark = prefs.getBoolean("dark", false),
            rgb = prefs.getBoolean("rgb", false),
            cables = prefs.getBoolean("cables", true),
            games = games,
            onlyMyGames = prefs.getBoolean("onlyMyGames", false),
        )
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putBoolean("dark", s.dark).putBoolean("rgb", s.rgb).putBoolean("cables", s.cables)
            .putBoolean("onlyMyGames", s.onlyMyGames)
            .putString("games", JSONArray().also { a -> s.games.forEach { a.put(it.toJson()) } }.toString())
            .apply()
    }

    private companion object {
        // ключ «build» использовала WebView-версия — подхватываем её данные
        const val KEY = "build"
    }
}
