package com.diriabas.liteweather.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.diriabas.liteweather.domain.WeatherCodes
import com.diriabas.liteweather.ui.season.SeasonBackground
import com.diriabas.liteweather.ui.season.effectFor
import com.diriabas.liteweather.ui.season.seasonFor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private fun dayLabel(date: LocalDate, today: LocalDate, ru: Locale): String = when (date) {
    today -> "Сегодня"
    today.plusDays(1) -> "Завтра"
    else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, ru).replaceFirstChar { it.uppercase() }
}

@Composable
fun WeatherScreen(vm: WeatherViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var weekOpen by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()
    }
    val season = remember(state.city.latitude) { seasonFor(LocalDate.now(), state.city.latitude) }
    val effect = effectFor(state.current?.weatherCode)
    val isDay = state.current?.isDay ?: true

    val ru = remember { Locale.forLanguageTag("ru") }
    val timeStr = state.current?.time.orEmpty()
    val today = remember(timeStr) {
        runCatching { LocalDate.parse(timeStr.take(10)) }.getOrElse { LocalDate.now() }
    }
    val dateText = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", ru)).replaceFirstChar { it.uppercase() }
    }
    val shortFmt = remember { DateTimeFormatter.ofPattern("d MMMM", ru) }

    val dim = dark || !isDay
    val contentColor = if (dim) Color.White else Color(0xFF0B1B26)
    val panelColor = if (dim) Color.Black.copy(alpha = 0.40f) else Color.White.copy(alpha = 0.55f)
    val errorColor = if (dim) Color(0xFFFF8A80) else Color(0xFFB00020)
    val panelShape = RoundedCornerShape(20.dp)

    LaunchedEffect(searchOpen) {
        if (searchOpen) focusRequester.requestFocus()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SeasonBackground(
            season = season,
            effect = effect,
            isDay = isDay,
            dark = dark,
            modifier = Modifier.fillMaxSize(),
            localTime = timeStr,
            sunrise = state.current?.sunrise.orEmpty(),
            sunset = state.current?.sunset.orEmpty(),
        )

        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (searchOpen) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            label = { Text("Город") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = contentColor,
                                unfocusedTextColor = contentColor,
                                focusedBorderColor = contentColor,
                                unfocusedBorderColor = contentColor.copy(alpha = 0.7f),
                                focusedLabelColor = contentColor,
                                unfocusedLabelColor = contentColor.copy(alpha = 0.85f),
                                cursorColor = contentColor,
                                focusedContainerColor = panelColor,
                                unfocusedContainerColor = panelColor,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { vm.search(query) }) { Text("Найти") }
                        IconButton(onClick = {
                            searchOpen = false
                            query = ""
                        }) {
                            Text("✕", color = contentColor)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(
                            onClick = { searchOpen = true },
                            modifier = Modifier.background(panelColor, CircleShape),
                        ) {
                            Text("🔍")
                        }
                    }
                }

                if (searchOpen && state.results.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(panelColor, panelShape)
                            .padding(8.dp),
                    ) {
                        state.results.forEach { city ->
                            TextButton(
                                onClick = {
                                    vm.select(city)
                                    searchOpen = false
                                    query = ""
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                            ) {
                                Text(listOfNotNull(city.name, city.country).joinToString(", "))
                            }
                        }
                    }
                }

                state.error?.let {
                    Text(
                        text = it,
                        color = errorColor,
                        modifier = Modifier.background(panelColor, panelShape).padding(12.dp),
                    )
                }
                if (state.loading) CircularProgressIndicator(color = contentColor)

                state.current?.let { w ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(panelColor, panelShape)
                            .padding(16.dp),
                    ) {
                        Text(state.city.name, style = MaterialTheme.typography.headlineMedium)
                        Text(dateText, style = MaterialTheme.typography.titleMedium)
                        Text("${w.temperature.roundToInt()}°", style = MaterialTheme.typography.displayLarge)
                        Text("${WeatherCodes.emoji(w.weatherCode)} ${WeatherCodes.describe(w.weatherCode)}")
                        Text("Ощущается как ${w.apparent.roundToInt()}° · Ветер ${w.windSpeed.roundToInt()} км/ч")
                        if (w.sunrise.length >= 16 && w.sunset.length >= 16) {
                            Text("Восход ${w.sunrise.takeLast(5)} · Закат ${w.sunset.takeLast(5)}")
                        }
                    }
                }

                if (state.hourly.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.hourly) { h ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (dim) Color(0xFF1B2733).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.75f),
                                    contentColor = contentColor,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(h.time.takeLast(5))
                                    Text(WeatherCodes.emoji(h.weatherCode))
                                    Text("${h.temperature.roundToInt()}°")
                                }
                            }
                        }
                    }
                }

                if (state.daily.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(panelColor, panelShape)
                            .animateContentSize()
                            .clickable { weekOpen = !weekOpen }
                            .padding(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Прогноз на неделю",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(if (weekOpen) "▲" else "▼")
                        }
                        if (weekOpen) {
                            Spacer(Modifier.height(8.dp))
                            state.daily.forEach { d ->
                                val date = runCatching { LocalDate.parse(d.date) }.getOrNull()
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(if (date != null) dayLabel(date, today, ru) else d.date)
                                        if (date != null) {
                                            Text(date.format(shortFmt), style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Text(WeatherCodes.emoji(d.weatherCode), modifier = Modifier.padding(horizontal = 12.dp))
                                    Text("${d.min.roundToInt()}° / ${d.max.roundToInt()}°")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(48.dp))
            }

            Text(
                text = "v$version",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .systemBarsPadding()
                    .padding(8.dp)
                    .background(panelColor, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}
