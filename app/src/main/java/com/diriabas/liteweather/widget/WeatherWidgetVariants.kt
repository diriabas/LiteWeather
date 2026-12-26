package com.diriabas.liteweather.widget

import com.diriabas.liteweather.R

class WeatherWidgetSmall : BaseWeatherWidget(
    layoutRes = R.layout.widget_weather_small,
    transparent = false,
    large = false,
    compact = true,
)

class WeatherWidgetLarge : BaseWeatherWidget(
    layoutRes = R.layout.widget_weather_large,
    transparent = false,
    large = true,
    compact = false,
)

class WeatherWidgetTransparent : BaseWeatherWidget(
    layoutRes = R.layout.widget_weather,
    transparent = true,
    large = false,
    compact = false,
)

class WeatherWidgetSmallTransparent : BaseWeatherWidget(
    layoutRes = R.layout.widget_weather_small,
    transparent = true,
    large = false,
    compact = true,
)

class WeatherWidgetLargeTransparent : BaseWeatherWidget(
    layoutRes = R.layout.widget_weather_large,
    transparent = true,
    large = true,
    compact = false,
)
