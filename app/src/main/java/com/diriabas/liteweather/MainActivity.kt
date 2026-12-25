package com.diriabas.liteweather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.diriabas.liteweather.ui.LiteWeatherTheme
import com.diriabas.liteweather.ui.WeatherScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LiteWeatherTheme {
                Surface(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                    WeatherScreen()
                }
            }
        }
    }
}
