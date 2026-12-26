package com.diriabas.liteweather.ui

import androidx.compose.ui.graphics.Color

enum class AppTheme(
    val key: String,
    val title: String,
    val top: Color?,
    val bottom: Color?,
    val lightText: Boolean,
) {
    AUTO("auto", "Авто · по погоде", null, null, false),
    LIGHT("light", "Белая", Color(0xFFF8FAFC), Color(0xFFD5DEE8), false),
    DARK("dark", "Тёмная", Color(0xFF0A0E13), Color(0xFF1B242E), true),
    GRAY("gray", "Серая", Color(0xFFC3C9CF), Color(0xFF8A939C), false),
    BLUE("blue", "Синеватая", Color(0xFF1F3F73), Color(0xFF5F95CF), true),
    SUNSET("sunset", "Закатная", Color(0xFF2E2250), Color(0xFFE98A6A), true),
    ;

    companion object {
        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: AUTO
    }
}
