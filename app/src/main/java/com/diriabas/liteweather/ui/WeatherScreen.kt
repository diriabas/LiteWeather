package com.diriabas.liteweather.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.diriabas.liteweather.domain.WeatherCodes
import com.diriabas.liteweather.ui.season.SeasonBackground
import com.diriabas.liteweather.ui.season.effectFor
import com.diriabas.liteweather.ui.season.seasonFor
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun WeatherScreen(vm: WeatherViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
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

    Box(modifier = Modifier.fillMaxSize()) {
        SeasonBackground(
            season = season,
            effect = effect,
            isDay = isDay,
            dark = dark,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Город") },
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { vm.search(query) }) { Text("Найти") }
            }

            state.results.forEach { city ->
                TextButton(onClick = { vm.select(city) }) {
                    Text(listOfNotNull(city.name, city.country).joinToString(", "))
                }
            }

            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.loading) CircularProgressIndicator()

            state.current?.let { w ->
                Text(state.city.name, style = MaterialTheme.typography.headlineMedium)
                Text("${w.temperature.roundToInt()}°", style = MaterialTheme.typography.displayLarge)
                Text("${WeatherCodes.emoji(w.weatherCode)} ${WeatherCodes.describe(w.weatherCode)}")
                Text("Ощущается как ${w.apparent.roundToInt()}° · Ветер ${w.windSpeed.roundToInt()} км/ч")
            }

            if (state.hourly.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.hourly) { h ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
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

            Text(
                text = "v$version",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}
