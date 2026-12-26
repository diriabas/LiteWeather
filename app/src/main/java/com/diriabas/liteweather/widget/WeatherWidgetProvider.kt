package com.diriabas.liteweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.diriabas.liteweather.MainActivity
import com.diriabas.liteweather.R
import com.diriabas.liteweather.data.CityStore
import com.diriabas.liteweather.data.Network
import com.diriabas.liteweather.domain.WeatherCodes
import com.diriabas.liteweather.ui.DEFAULT_CITY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val city = CityStore(context).load() ?: DEFAULT_CITY
                val views = RemoteViews(context.packageName, R.layout.widget_weather)
                views.setTextViewText(R.id.widget_city, city.name)
                try {
                    val r = Network.weather.forecast(city.latitude, city.longitude)
                    val code = r.current.weatherCode
                    views.setTextViewText(R.id.widget_temp, "${r.current.temperature.roundToInt()}°")
                    views.setTextViewText(
                        R.id.widget_desc,
                        "${WeatherCodes.emoji(code)} ${WeatherCodes.describe(code)}",
                    )
                    val max = r.daily.max.firstOrNull()
                    val min = r.daily.min.firstOrNull()
                    views.setTextViewText(
                        R.id.widget_range,
                        if (max != null && min != null) "${max.roundToInt()}° / ${min.roundToInt()}°" else "",
                    )
                } catch (e: Exception) {
                    views.setTextViewText(R.id.widget_temp, "—")
                    views.setTextViewText(R.id.widget_desc, "Нет данных")
                    views.setTextViewText(R.id.widget_range, "")
                }
                val open = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.widget_root, open)
                appWidgetIds.forEach { manager.updateAppWidget(it, views) }
            } finally {
                pending.finish()
            }
        }
    }
}
