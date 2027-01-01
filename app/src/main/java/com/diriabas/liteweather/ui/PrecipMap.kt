package com.diriabas.liteweather.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

private const val TILE_DP = 256f
private const val USER_AGENT = "LiteWeather/0.1.18 (https://github.com/diriabas/LiteWeather)"
private const val GRID_N = 3
private const val STEP_LAT = 0.25

private val http = OkHttpClient()

private class Cell(val lat: Double, val lon: Double, val precip: List<Double>, val code: List<Int>)

private class Forecast(val times: List<String>, val cells: List<Cell>, val stepLon: Double)

private fun lonToN(lon: Double): Double = (lon + 180.0) / 360.0

private fun latToN(lat: Double): Double {
    val r = Math.toRadians(lat)
    return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0
}

private fun precipColor(mm: Double, code: Int): Color? {
    if (mm < 0.1) return null
    if (code >= 95) return Color(0xFFE91E63)
    val snow = (code in 71..77) || code == 85 || code == 86
    return if (snow) {
        when {
            mm < 0.5 -> Color(0xFFE0F7FA)
            mm < 2.0 -> Color(0xFF80DEEA)
            mm < 5.0 -> Color(0xFF26C6DA)
            else -> Color(0xFF00838F)
        }
    } else {
        when {
            mm < 0.5 -> Color(0xFF81D4FA)
            mm < 2.0 -> Color(0xFF29B6F6)
            mm < 5.0 -> Color(0xFF1565C0)
            else -> Color(0xFF6A1B9A)
        }
    }
}

private fun fetchForecast(lat: Double, lon: Double): Forecast {
    val stepLon = STEP_LAT / cos(Math.toRadians(lat))
    val lats = ArrayList<Double>()
    val lons = ArrayList<Double>()
    for (i in -GRID_N..GRID_N) {
        for (j in -GRID_N..GRID_N) {
            lats.add(lat + i * STEP_LAT)
            lons.add(lon + j * stepLon)
        }
    }
    val latParam = lats.joinToString(",") { String.format(Locale.US, "%.3f", it) }
    val lonParam = lons.joinToString(",") { String.format(Locale.US, "%.3f", it) }
    val url = "https://api.open-meteo.com/v1/forecast?latitude=" + latParam +
        "&longitude=" + lonParam +
        "&hourly=precipitation,weather_code&forecast_hours=4&timezone=auto"
    val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
    val body = http.newCall(request).execute().use { r ->
        if (!r.isSuccessful) throw IllegalStateException("HTTP " + r.code)
        r.body?.string().orEmpty()
    }
    val trimmed = body.trim()
    val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().put(JSONObject(trimmed))
    var times: List<String> = emptyList()
    val cells = ArrayList<Cell>()
    for (idx in 0 until arr.length()) {
        val hourly = arr.getJSONObject(idx).getJSONObject("hourly")
        val t = hourly.getJSONArray("time")
        val p = hourly.getJSONArray("precipitation")
        val c = hourly.getJSONArray("weather_code")
        if (idx == 0) times = List(t.length()) { t.getString(it) }
        cells.add(
            Cell(
                lat = lats[idx],
                lon = lons[idx],
                precip = List(p.length()) { p.optDouble(it, 0.0) },
                code = List(c.length()) { c.optInt(it, 0) },
            ),
        )
    }
    return Forecast(times, cells, stepLon)
}

private fun fetchTile(z: Int, x: Int, y: Int): ImageBitmap? = runCatching {
    val request = Request.Builder()
        .url("https://tile.openstreetmap.org/$z/$x/$y.png")
        .header("User-Agent", USER_AGENT)
        .build()
    http.newCall(request).execute().use { r ->
        if (!r.isSuccessful) {
            null
        } else {
            val bytes = r.body?.bytes()
            if (bytes == null) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
}.getOrNull()

@Composable
fun PrecipMapScreen(latitude: Double, longitude: Double, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val density = LocalDensity.current.density
    val tilePx = TILE_DP * density
    var zoom by remember { mutableStateOf(8) }
    var cx by remember { mutableStateOf(lonToN(longitude)) }
    var cy by remember { mutableStateOf(latToN(latitude)) }
    var zoomAcc by remember { mutableStateOf(1f) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val tiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    val pending = remember { ConcurrentHashMap.newKeySet<String>() }
    var forecast by remember { mutableStateOf<Forecast?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var hour by remember { mutableStateOf(0f) }
    var tileFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(latitude, longitude) {
        try {
            forecast = withContext(Dispatchers.IO) { fetchForecast(latitude, longitude) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = "Не удалось загрузить прогноз"
        }
    }

    LaunchedEffect(zoom, cx, cy, viewSize) {
        if (viewSize.width == 0 || viewSize.height == 0) return@LaunchedEffect
        val n = 1 shl zoom
        val world = tilePx.toDouble() * n
        val left = cx * world - viewSize.width / 2.0
        val top = cy * world - viewSize.height / 2.0
        val x0 = floor(left / tilePx).toInt()
        val x1 = floor((left + viewSize.width) / tilePx).toInt()
        val y0 = floor(top / tilePx).toInt()
        val y1 = floor((top + viewSize.height) / tilePx).toInt()
        for (ty in y0..y1) {
            if (ty < 0 || ty >= n) continue
            for (tx in x0..x1) {
                val tx2 = ((tx % n) + n) % n
                val key = "$zoom/$tx2/$ty"
                if (tiles.containsKey(key) || !pending.add(key)) continue
                val z = zoom
                scope.launch(Dispatchers.IO) {
                    val bmp = fetchTile(z, tx2, ty)
                    if (bmp != null) {
                        if (tiles.size > 200) tiles.clear()
                        tiles[key] = bmp
                    } else {
                        tileFailed = true
                    }
                    pending.remove(key)
                }
            }
        }
    }

    val f = forecast
    val k = if (f != null) hour.roundToInt().coerceIn(0, (f.times.size - 1).coerceAtLeast(0)) else 0
    val any = f != null && f.cells.any {
        precipColor(it.precip.getOrElse(k) { 0.0 }, it.code.getOrElse(k) { 0 }) != null
    }
    val label = if (f == null) {
        errorText ?: "Загрузка прогноза..."
    } else {
        "Прогноз на " + f.times.getOrElse(k) { "" }.takeLast(5) +
            (if (k == 0) " (сейчас)" else " (+$k ч)") +
            (if (any) "" else " · осадков не ожидается")
    }
    val textColor = Color(0xFF0B1B26)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFDDE3EA))) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val world = tilePx.toDouble() * (1 shl zoom)
                        cx = (cx - pan.x / world).coerceIn(0.0, 1.0)
                        cy = (cy - pan.y / world).coerceIn(0.0, 1.0)
                        zoomAcc *= gestureZoom
                        if (zoomAcc > 1.6f && zoom < 10) {
                            zoom += 1
                            zoomAcc = 1f
                        } else if (zoomAcc < 0.625f && zoom > 5) {
                            zoom -= 1
                            zoomAcc = 1f
                        }
                    }
                },
        ) {
            val n = 1 shl zoom
            val world = tilePx.toDouble() * n
            val left = cx * world - this.size.width / 2.0
            val top = cy * world - this.size.height / 2.0
            drawRect(Color(0xFFDDE3EA))

            val x0 = floor(left / tilePx).toInt()
            val x1 = floor((left + this.size.width) / tilePx).toInt()
            val y0 = floor(top / tilePx).toInt()
            val y1 = floor((top + this.size.height) / tilePx).toInt()
            val tileInt = tilePx.toInt() + 1
            for (ty in y0..y1) {
                if (ty < 0 || ty >= n) continue
                for (tx in x0..x1) {
                    val tx2 = ((tx % n) + n) % n
                    val img = tiles["$zoom/$tx2/$ty"] ?: continue
                    drawImage(
                        image = img,
                        dstOffset = IntOffset(
                            floor(tx * tilePx - left).toInt(),
                            floor(ty * tilePx - top).toInt(),
                        ),
                        dstSize = IntSize(tileInt, tileInt),
                    )
                }
            }

            val sx = { nx: Double -> (nx * world - left).toFloat() }
            val sy = { ny: Double -> (ny * world - top).toFloat() }

            val data = forecast
            if (data != null) {
                val kk = hour.roundToInt().coerceIn(0, (data.times.size - 1).coerceAtLeast(0))
                for (c in data.cells) {
                    val col = precipColor(c.precip.getOrElse(kk) { 0.0 }, c.code.getOrElse(kk) { 0 }) ?: continue
                    val xl = sx(lonToN(c.lon - data.stepLon / 2.0))
                    val xr = sx(lonToN(c.lon + data.stepLon / 2.0))
                    val yt = sy(latToN(c.lat + STEP_LAT / 2.0))
                    val yb = sy(latToN(c.lat - STEP_LAT / 2.0))
                    drawRect(
                        color = col.copy(alpha = 0.55f),
                        topLeft = Offset(xl, yt),
                        size = Size(xr - xl, yb - yt),
                    )
                }
            }

            val mx = sx(lonToN(longitude))
            val my = sy(latToN(latitude))
            drawCircle(Color.White, radius = 9f * density, center = Offset(mx, my))
            drawCircle(Color(0xFFE53935), radius = 6f * density, center = Offset(mx, my))
        }

        Column(
            modifier = Modifier
                .systemBarsPadding()
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 8.dp, end = 64.dp)
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.95f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(label, color = textColor)
            if (tileFailed && tiles.isEmpty()) {
                Text("Основа карты не загружается", color = Color(0xFFB00020), fontSize = 12.sp)
            }
            Slider(
                value = hour,
                onValueChange = { hour = it },
                valueRange = 0f..3f,
                steps = 2,
                enabled = f != null,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val legend = listOf(
                    Color(0xFF81D4FA) to "слабые",
                    Color(0xFF29B6F6) to "умер.",
                    Color(0xFF1565C0) to "сильные",
                    Color(0xFF6A1B9A) to "оч. сильные",
                    Color(0xFF80DEEA) to "снег",
                    Color(0xFFE91E63) to "гроза",
                )
                legend.forEach { (color, name) ->
                    Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
                    Spacer(Modifier.width(3.dp))
                    Text(name, color = textColor, fontSize = 11.sp)
                    Spacer(Modifier.width(7.dp))
                }
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .systemBarsPadding()
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(44.dp)
                .background(Color.White.copy(alpha = 0.95f), CircleShape),
        ) {
            Text("✕", color = Color.Black)
        }

        Text(
            text = "© OpenStreetMap contributors",
            color = textColor,
            fontSize = 10.sp,
            modifier = Modifier
                .systemBarsPadding()
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .background(Color.White.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
