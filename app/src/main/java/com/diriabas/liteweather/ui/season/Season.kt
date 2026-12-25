package com.diriabas.liteweather.ui.season

import java.time.LocalDate

enum class Season { WINTER, SPRING, SUMMER, AUTUMN }

enum class WeatherEffect { NONE, CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

fun seasonFor(date: LocalDate, latitude: Double): Season {
    var month = date.monthValue
    if (latitude < 0) month = (month + 5) % 12 + 1
    return when (month) {
        12, 1, 2 -> Season.WINTER
        3, 4, 5 -> Season.SPRING
        6, 7, 8 -> Season.SUMMER
        else -> Season.AUTUMN
    }
}

fun effectFor(weatherCode: Int?): WeatherEffect {
    val code = weatherCode ?: return WeatherEffect.NONE
    return when (code) {
        0 -> WeatherEffect.CLEAR
        1, 2 -> WeatherEffect.PARTLY
        3 -> WeatherEffect.CLOUDY
        45, 48 -> WeatherEffect.FOG
        in 51..57 -> WeatherEffect.DRIZZLE
        in 61..67 -> WeatherEffect.RAIN
        in 80..82 -> WeatherEffect.RAIN
        in 71..77 -> WeatherEffect.SNOW
        85, 86 -> WeatherEffect.SNOW
        in 95..99 -> WeatherEffect.STORM
        else -> WeatherEffect.CLOUDY
    }
}
