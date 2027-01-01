package com.diriabas.liteweather.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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

private val windNames = listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
private val windArrows = listOf("↑", "↗", "→", "↘", "↓", "↙", "←", "↖")

private fun windDirText(deg: Double): String {
    val from = ((deg + 22.5) / 45.0).toInt() % 8
    val toward = ((((deg + 180.0) % 360.0) + 22.5) / 45.0).toInt() % 8
    return "${windNames[from]} ${windArrows[toward]}"
}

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
    var themeOpen by remember { mutableStateOf(false) }
    var weekOpen by remember { mutableStateOf(false) }
    var mapOpen by remember { mutableStateOf(false) }
    val iconsHidden = remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }
    val season = remember(state.city.latitude) { seasonFor(LocalDate.now(), state.city.latitude) }
    val effect = effectFor(state.current?.weatherCode)
    val isDay = state.current?.isDay ?: true
    val theme = state.theme
    val themed = theme != AppTheme.AUTO
    val glass = theme.glass
    val ru = remember { Locale.forLanguageTag("ru") }
    val timeStr = state.current?.time.orEmpty()
    val today = remember(timeStr) {
        runCatching { LocalDate.parse(timeStr.take(10)) }.getOrElse { LocalDate.now() }
    }
    val dateText = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", ru)).replaceFirstChar { it.uppercase() }
    }
    val shortFmt = remember { DateTimeFormatter.ofPattern("d MMMM", ru) }
    val dim = if (themed) theme.lightText else (dark || !isDay)
    val contentColor = if (dim) Color.White else Color(0xFF0B1B26)
    val panelColor = when {
        glass -> Color.White.copy(alpha = 0.30f)
        dim -> Color.Black.copy(alpha = 0.40f)
        else -> Color.White.copy(alpha = 0.55f)
    }
    val errorColor = if (dim) Color(0xFFFF8A80) else Color(0xFFB00020)
    val panelShape = RoundedCornerShape(20.dp)
    val panelMod = if (glass) {
        Modifier
            .background(
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.15f))),
                panelShape,
            )
            .border(1.dp, Color.White.copy(alpha = 0.7f), panelShape)
    } else {
        Modifier.background(panelColor, panelShape)
    }
    val spacing = 12.dp
    val searchButtonSize = 48.dp
    val scroll = rememberScrollState()
    val currentCode = state.current?.weatherCode
    val stormText: String? = when {
        currentCode != null && currentCode >= 95 -> "⚡ Сейчас гроза"
        else -> state.hourly.take(4).firstOrNull { it.weatherCode >= 95 }
            ?.let { "⚡ Гроза ожидается около ${it.time.takeLast(5)}" }
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) focusRequester.requestFocus()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SeasonBackground(
            season = season, effect = effect, isDay = isDay, dark = dark,
            modifier = Modifier.fillMaxSize(), localTime = timeStr,
            sunrise = state.current?.sunrise.orEmpty(), sunset = state.current?.sunset.orEmpty(),
            skyTop = theme.top, skyBottom = theme.bottom, skyDark = theme.lightText,
        )

        CompositionLocalProvider(LocalContentColor provides contentColor) {
            BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
                val scrollContentMinHeight = if (!searchOpen && state.current != null) {
                    maxHeight + searchButtonSize + spacing
                } else {
                    0.dp
                }
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(scroll)
                        .heightIn(min = scrollContentMinHeight).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    if (searchOpen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                label = { Text("Город, область") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = contentColor, unfocusedTextColor = contentColor,
                                    focusedBorderColor = contentColor,
                                    unfocusedBorderColor = contentColor.copy(alpha = 0.7f),
                                    focusedLabelColor = contentColor,
                                    unfocusedLabelColor = contentColor.copy(alpha = 0.85f),
                                    cursorColor = contentColor,
                                    focusedContainerColor = panelColor, unfocusedContainerColor = panelColor,
                                ),
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { vm.search(query) }) { Text("Найти") }
                            IconButton(onClick = { searchOpen = false; query = "" }) {
                                Text("✕", color = contentColor)
                            }
                        }
                    } else if (!iconsHidden.value) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { mapOpen = true; themeOpen = false },
                                modifier = Modifier.size(searchButtonSize).background(panelColor, CircleShape),
                            ) { Text("🌧") }
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = { themeOpen = !themeOpen },
                                modifier = Modifier.size(searchButtonSize).background(panelColor, CircleShape),
                            ) { Text("🎨") }
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = { searchOpen = true; themeOpen = false },
                                modifier = Modifier.size(searchButtonSize).background(panelColor, CircleShape),
                            ) { Text("🔍") }
                        }
                    }

                    if (themeOpen && !searchOpen && !iconsHidden.value) {
                        Column(Modifier.fillMaxWidth().then(panelMod).padding(8.dp)) {
                            AppTheme.entries.forEach { t ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable { vm.setTheme(t); themeOpen = false }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.size(24.dp).background(
                                            Brush.verticalGradient(
                                                listOf(t.top ?: Color(0xFF4FC3F7), t.bottom ?: Color(0xFF12264A)),
                                            ),
                                            CircleShape,
                                        ),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(t.title, modifier = Modifier.weight(1f))
                                    if (t == theme) Text("✓")
                                }
                            }
                        }
                    }

                    if (searchOpen && state.results.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().then(panelMod).padding(8.dp)) {
                            state.results.forEach { city ->
                                TextButton(
                                    onClick = { vm.select(city); searchOpen = false; query = "" },
                                    colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                                ) {
                                    Text(
                                        listOfNotNull(city.name, city.region, city.country)
                                            .distinct().joinToString(", "),
                                    )
                                }
                            }
                        }
                    }

                    state.error?.let {
                        Text(it, color = errorColor, modifier = Modifier.then(panelMod).padding(12.dp))
                    }
                    if (state.loading) CircularProgressIndicator(color = contentColor)

                    stormText?.let {
                        Text(
                            text = it,
                            color = Color(0xFF1B1B1B),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.fillMaxWidth()
                                .background(Color(0xFFFFC107).copy(alpha = 0.95f), panelShape)
                                .padding(14.dp),
                        )
                    }

                    state.current?.let { w ->
                        Column(Modifier.fillMaxWidth().then(panelMod).padding(16.dp)) {
                            Text(state.city.name, style = MaterialTheme.typography.headlineMedium)
                            state.city.region?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
                            Text(dateText, style = MaterialTheme.typography.titleMedium)
                            Text("${w.temperature.roundToInt()}°", style = MaterialTheme.typography.displayLarge)
                            Text("${WeatherCodes.emoji(w.weatherCode)} ${WeatherCodes.describe(w.weatherCode)}")
                            Text("Ощущается как ${w.apparent.roundToInt()}°")
                            Text("Ветер ${"%.1f".format(w.windSpeed)} м/с · ${windDirText(state.windDirection)}")
                            Text("Влажность ${state.humidity}%")
                            if (w.sunrise.length >= 16 && w.sunset.length >= 16) {
                                Text("Восход ${w.sunrise.takeLast(5)} · Закат ${w.sunset.takeLast(5)}")
                            }
                        }
                    }

                    if (state.hourly.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.hourly) { h ->
                                Card(colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        glass -> Color.White.copy(alpha = 0.35f)
                                        dim -> Color(0xFF1B2733).copy(alpha = 0.80f)
                                        else -> Color.White.copy(alpha = 0.75f)
                                    },
                                    contentColor = contentColor,
                                )) {
                                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
                            Modifier.fillMaxWidth().then(panelMod)
                                .animateContentSize().clickable { weekOpen = !weekOpen }.padding(16.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Прогноз на неделю", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(if (weekOpen) "▲" else "▼")
                            }
                            if (weekOpen) {
                                Spacer(Modifier.height(8.dp))
                                state.daily.forEach { d ->
                                    val date = runCatching { LocalDate.parse(d.date) }.getOrNull()
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(if (date != null) dayLabel(date, today, ru) else d.date)
                                            if (date != null) Text(date.format(shortFmt), style = MaterialTheme.typography.labelMedium)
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
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .systemBarsPadding()
                    .fillMaxHeight()
                    .width(36.dp)
                    .pointerInput(Unit) {
                        var total = 0f
                        var fired = false
                        val threshold = 40.dp.toPx()
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f; fired = false },
                            onDragEnd = { total = 0f; fired = false },
                            onDragCancel = { total = 0f; fired = false },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                total += dy
                                if (!fired && total >= threshold) {
                                    fired = true
                                    iconsHidden.value = !iconsHidden.value
                                    themeOpen = false
                                }
                            },
                        )
                    },
            ) {
                Box(
                    Modifier.align(Alignment.Center).width(3.dp).height(48.dp)
                        .background(contentColor.copy(alpha = 0.25f), CircleShape),
                )
            }

            Text(
                text = "v$version",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(8.dp)
                    .background(panelColor, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        if (mapOpen) {
            PrecipMapScreen(
                latitude = state.city.latitude,
                longitude = state.city.longitude,
                onClose = { mapOpen = false },
            )
        }
    }
}
