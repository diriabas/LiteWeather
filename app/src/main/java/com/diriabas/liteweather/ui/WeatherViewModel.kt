package com.diriabas.liteweather.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.diriabas.liteweather.data.CitySearch
import com.diriabas.liteweather.data.CityStore
import com.diriabas.liteweather.data.Network
import com.diriabas.liteweather.data.ThemeStore
import com.diriabas.liteweather.domain.City
import com.diriabas.liteweather.domain.CurrentWeather
import com.diriabas.liteweather.domain.DailyPoint
import com.diriabas.liteweather.domain.HourlyPoint
import com.diriabas.liteweather.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val DEFAULT_CITY = City("Amsterdam", "Нидерланды", 52.37, 4.89)

private const val AUTO_REFRESH_MS = 30_000L

data class WeatherUiState(
    val city: City = DEFAULT_CITY,
    val current: CurrentWeather? = null,
    val windDirection: Double = 0.0,
    val humidity: Int = 0,
    val hourly: List<HourlyPoint> = emptyList(),
    val daily: List<DailyPoint> = emptyList(),
    val results: List<City> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val theme: AppTheme = AppTheme.AUTO,
)

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val store = CityStore(application)
    private val themeStore = ThemeStore(application)
    private val _state = MutableStateFlow(
        WeatherUiState(
            city = store.load() ?: DEFAULT_CITY,
            theme = AppTheme.fromKey(themeStore.load()),
        ),
    )
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()
    private var forecastJob: Job? = null

    init {
        load(_state.value.city)
        viewModelScope.launch {
            _state.subscriptionCount.collectLatest { subscribers ->
                if (subscribers > 0) {
                    while (true) {
                        delay(AUTO_REFRESH_MS)
                        autoRefresh()
                    }
                }
            }
        }
    }

    fun setTheme(theme: AppTheme) {
        themeStore.save(theme.key)
        _state.update { it.copy(theme = theme) }
        WidgetUpdater.requestUpdate(getApplication())
    }

    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            try {
                val found = CitySearch.search(Network.geocoding, query)
                _state.update {
                    it.copy(results = found, error = if (found.isEmpty()) "Ничего не найдено" else null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = "Ошибка поиска") }
            }
        }
    }

    fun select(city: City) {
        store.save(city)
        _state.update { it.copy(results = emptyList()) }
        load(city)
        WidgetUpdater.requestUpdate(getApplication())
    }

    fun refresh() {
        if (forecastJob?.isActive == true) return
        load(_state.value.city, manualRefresh = true)
    }

    private fun autoRefresh() {
        if (forecastJob?.isActive == true) return
        load(_state.value.city, silent = true)
    }

    private fun load(city: City, manualRefresh: Boolean = false, silent: Boolean = false) {
        forecastJob?.cancel()
        if (!silent) {
            _state.update { previous ->
                val next = if (previous.city == city) previous else previous.copy(
                    city = city, current = null, hourly = emptyList(), daily = emptyList(),
                )
                next.copy(loading = !manualRefresh, refreshing = manualRefresh, error = null)
            }
        }
        forecastJob = viewModelScope.launch {
            try {
                val r = Network.weather.forecast(city.latitude, city.longitude)
                val nowHour = r.current.time.take(13)
                val hourly = r.hourly.time.indices
                    .filter { r.hourly.time[it].take(13) >= nowHour }
                    .take(24)
                    .map { HourlyPoint(r.hourly.time[it], r.hourly.temperature[it], r.hourly.weatherCode[it]) }
                val daily = r.daily.time.indices.map {
                    DailyPoint(r.daily.time[it], r.daily.min[it], r.daily.max[it], r.daily.weatherCode[it])
                }
                _state.update {
                    it.copy(
                        current = CurrentWeather(
                            temperature = r.current.temperature,
                            apparent = r.current.apparent,
                            windSpeed = r.current.windSpeed,
                            weatherCode = r.current.weatherCode,
                            isDay = r.current.isDay == 1,
                            time = r.current.time,
                            sunrise = r.daily.sunrise.getOrElse(0) { "" },
                            sunset = r.daily.sunset.getOrElse(0) { "" },
                        ),
                        windDirection = r.current.windDirection,
                        humidity = r.current.humidity.roundToInt(),
                        hourly = hourly,
                        daily = daily,
                        loading = false,
                        refreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!silent) {
                    _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = if (manualRefresh) "Не удалось обновить погоду" else "Не удалось загрузить погоду",
                        )
                    }
                }
            }
        }
    }
}
