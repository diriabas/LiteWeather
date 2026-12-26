package com.diriabas.liteweather.data

import android.content.Context

class ThemeStore(context: Context) {
    private val prefs = context.getSharedPreferences("liteweather_theme", Context.MODE_PRIVATE)

    fun load(): String? = prefs.getString(KEY_THEME, null)

    fun save(key: String) {
        prefs.edit().putString(KEY_THEME, key).apply()
    }

    private companion object {
        const val KEY_THEME = "theme"
    }
}
