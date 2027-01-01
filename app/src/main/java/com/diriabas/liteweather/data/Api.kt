package com.diriabas.liteweather.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class ForecastResponse(val current: CurrentDto, val hourly: HourlyDto, val daily: DailyDto)

@Serializable
data class CurrentDto(
    val time: String,
    @SerialName("temperature_2m") val temperature: Double,
    @SerialName("apparent_temperature") val apparent: Double,
    @SerialName("weather_code") val weatherCode: Int,
    @SerialName("wind_speed_10m") val windSpeed: Double,
    @SerialName("is_day") val isDay: Int = 1,
    @SerialName("relative_humidity_2m") val humidity: Double = 0.0,
    @SerialName("wind_direction_10m") val windDirection: Double = 0.0,
)

@Serializable
data class HourlyDto(
    val time: List<String>,
    @SerialName("temperature_2m") val temperature: List<Double>,
    @SerialName("weather_code") val weatherCode: List<Int>,
)

@Serializable
data class DailyDto(
    val time: List<String>,
    @SerialName("weather_code") val weatherCode: List<Int>,
    @SerialName("temperature_2m_max") val max: List<Double>,
    @SerialName("temperature_2m_min") val min: List<Double>,
    val sunrise: List<String> = emptyList(),
    val sunset: List<String> = emptyList(),
)

@Serializable
data class GeocodingResponse(val results: List<GeoDto> = emptyList())

@Serializable
data class GeoDto(
    val id: Long = 0,
    val name: String,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
    val admin1: String? = null,
    val admin2: String? = null,
    val admin3: String? = null,
    val population: Long? = null,
)

interface WeatherApi {
    @GET("v1/forecast")
    suspend fun forecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day,relative_humidity_2m,wind_direction_10m",
        @Query("hourly") hourly: String = "temperature_2m,weather_code",
        @Query("daily") daily: String = "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset",
        @Query("forecast_days") days: Int = 7,
        @Query("timezone") timezone: String = "auto",
        @Query("wind_speed_unit") windSpeedUnit: String = "ms",
    ): ForecastResponse
}

interface GeocodingApi {
    @GET("v1/search")
    suspend fun search(
        @Query("name") name: String,
        @Query("count") count: Int = 8,
        @Query("language") language: String = "ru",
    ): GeocodingResponse
}

object Network {
    private val json = Json { ignoreUnknownKeys = true }

    private fun retrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val weather: WeatherApi = retrofit("https://api.open-meteo.com/").create(WeatherApi::class.java)
    val geocoding: GeocodingApi = retrofit("https://geocoding-api.open-meteo.com/").create(GeocodingApi::class.java)
}
