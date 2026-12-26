package com.diriabas.liteweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.diriabas.liteweather.MainActivity
import com.diriabas.liteweather.R
import com.diriabas.liteweather.data.CityStore
import com.diriabas.liteweather.data.Network
import com.diriabas.liteweather.data.ThemeStore
import com.diriabas.liteweather.domain.WeatherCodes
import com.diriabas.liteweather.ui.AppTheme
import com.diriabas.liteweather.ui.DEFAULT_CITY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

abstract class BaseWeatherWidget(
    private val layoutRes: Int,
    private val transparent: Boolean,
    private val large: Boolean,
    private val compact: Boolean,
) : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WidgetUpdater.ACTION_REFRESH) {
            WidgetUpdater.requestUpdate(context)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.schedule(context)
    }

    override fun onDisabled(context: Context) {
        if (!WidgetUpdater.hasWidgets(context)) WidgetUpdater.cancel(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.schedule(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val city = CityStore(context).load() ?: DEFAULT_CITY
                val theme = AppTheme.fromKey(ThemeStore(context).load())
                val views = RemoteViews(context.packageName, layoutRes)
                applyStyle(views, theme)
                views.setTextViewText(R.id.widget_city, city.name)
                try {
                    val r = Network.weather.forecast(city.latitude, city.longitude)
                    val code = r.current.weatherCode
                    val temp = "${r.current.temperature.roundToInt()}°"
                    views.setTextViewText(
                        R.id.widget_temp,
                        if (compact) "${WeatherCodes.emoji(code)} $temp" else temp,
                    )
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
                    if (large) {
                        val ru = Locale.forLanguageTag("ru")
                        val lines = mutableListOf("Ветер ${"%.1f".format(r.current.windSpeed)} м/с")
                        for (i in 1..4) {
                            if (i < r.daily.time.size) {
                                val day = LocalDate.parse(r.daily.time[i])
                                    .dayOfWeek.getDisplayName(TextStyle.SHORT, ru)
                                    .replaceFirstChar { it.uppercase() }
                                lines += "$day ${WeatherCodes.emoji(r.daily.weatherCode[i])} " +
                                    "${r.daily.max[i].roundToInt()}° / ${r.daily.min[i].roundToInt()}°"
                            }
                        }
                        views.setTextViewText(R.id.widget_days, lines.joinToString("\n"))
                    }
                } catch (e: Exception) {
                    views.setTextViewText(R.id.widget_temp, "—")
                    views.setTextViewText(R.id.widget_desc, "Нет данных")
                    views.setTextViewText(R.id.widget_range, "")
                    if (large) views.setTextViewText(R.id.widget_days, "")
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

    private fun applyStyle(views: RemoteViews, theme: AppTheme) {
        val darkText = !transparent &&
            (theme == AppTheme.LIGHT || theme == AppTheme.GRAY || theme == AppTheme.GLASS)
        val main = if (darkText) Color.parseColor("#FF0B1B26") else Color.parseColor("#FFFFFFFF")
        val sub = if (darkText) Color.parseColor("#B30B1B26") else Color.parseColor("#CCFFFFFF")
        if (transparent) {
            views.setInt(R.id.widget_root, "setBackgroundColor", Color.TRANSPARENT)
        } else {
            val bg = when (theme) {
                AppTheme.AUTO -> R.drawable.widget_bg
                AppTheme.LIGHT -> R.drawable.widget_bg_light
                AppTheme.DARK -> R.drawable.widget_bg_dark
                AppTheme.GRAY -> R.drawable.widget_bg_gray
                AppTheme.BLUE -> R.drawable.widget_bg_blue
                AppTheme.SUNSET -> R.drawable.widget_bg_sunset
                AppTheme.GLASS -> R.drawable.widget_bg_glass
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bg)
        }
        views.setTextColor(R.id.widget_city, main)
        views.setTextColor(R.id.widget_temp, main)
        views.setTextColor(R.id.widget_desc, main)
        views.setTextColor(R.id.widget_range, sub)
        if (large) views.setTextColor(R.id.widget_days, main)
    }
}
