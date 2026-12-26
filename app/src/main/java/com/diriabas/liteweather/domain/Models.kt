package com.diriabas.liteweather.domain

data class City(
    val name: String,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
    val region: String? = null,
)

data class CurrentWeather(
    val temperature: Double,
    val apparent: Double,
    val windSpeed: Double,
    val weatherCode: Int,
    val isDay: Boolean = true,
    val time: String = "",
    val sunrise: String = "",
    val sunset: String = "",
)

data class HourlyPoint(
    val time: String,
    val temperature: Double,
    val weatherCode: Int,
)

data class DailyPoint(
    val date: String,
    val min: Double,
    val max: Double,
    val weatherCode: Int,
)

object WeatherCodes {
    fun describe(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2 -> "Малооблачно"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        in 51..57 -> "Морось"
        in 61..67 -> "Дождь"
        in 71..77 -> "Снег"
        in 80..82 -> "Ливень"
        85, 86 -> "Снегопад"
        in 95..99 -> "Гроза"
        else -> "—"
    }

    fun emoji(code: Int): String = when (code) {
        0 -> "☀️"
        1, 2 -> "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..57 -> "🌦️"
        in 61..67 -> "🌧️"
        in 71..77 -> "❄️"
        in 80..82 -> "🌧️"
        85, 86 -> "🌨️"
        in 95..99 -> "⛈️"
        else -> "❔"
    }
}
