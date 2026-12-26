package com.diriabas.liteweather.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.SystemClock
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
import kotlin.math.roundToInt

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            requestUpdate(context)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onEnabled(context: Context) {
        schedule(context)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(refreshIntent(context))
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        schedule(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val city = CityStore(context).load() ?: DEFAULT_CITY
                val theme = AppTheme.fromKey(ThemeStore(context).load())
                val views = RemoteViews(context.packageName, R.layout.widget_weather)
                applyStyle(views, theme)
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

    private fun applyStyle(views: RemoteViews, theme: AppTheme) {
        val darkText = theme == AppTheme.LIGHT || theme == AppTheme.GRAY || theme == AppTheme.GLASS
        val bg = when (theme) {
            AppTheme.AUTO -> R.drawable.widget_bg
            AppTheme.LIGHT -> R.drawable.widget_bg_light
            AppTheme.DARK -> R.drawable.widget_bg_dark
            AppTheme.GRAY -> R.drawable.widget_bg_gray
            AppTheme.BLUE -> R.drawable.widget_bg_blue
            AppTheme.SUNSET -> R.drawable.widget_bg_sunset
            AppTheme.GLASS -> R.drawable.widget_bg_glass
        }
        val main = if (darkText) Color.parseColor("#FF0B1B26") else Color.parseColor("#FFFFFFFF")
        val sub = if (darkText) Color.parseColor("#B30B1B26") else Color.parseColor("#CCFFFFFF")
        views.setInt(R.id.widget_root, "setBackgroundResource", bg)
        views.setTextColor(R.id.widget_city, main)
        views.setTextColor(R.id.widget_temp, main)
        views.setTextColor(R.id.widget_desc, main)
        views.setTextColor(R.id.widget_range, sub)
    }

    companion object {
        private const val ACTION_REFRESH = "com.diriabas.liteweather.widget.REFRESH"
        private const val INTERVAL_MS = 5 * 60 * 1000L

        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, WeatherWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, WeatherWidgetProvider::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun schedule(context: Context) {
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + INTERVAL_MS,
                refreshIntent(context),
            )
        }
    }
}
