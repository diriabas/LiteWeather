package com.diriabas.liteweather.ui

import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private const val TILE_DP = 256f
private const val USER_AGENT = "LiteWeather/0.1.21 (https://github.com/diriabas/LiteWeather)"
private const val GRID_N = 4
private const val GRID_SIZE = 2 * GRID_N + 1
private const val STEP_LAT = 0.8
private const val CELL_DP = 12f
private const val CACHE_MS = 30L * 60L * 1000L
private const val FORECAST_HOURS = 25
private const val START_ZOOM = 6
private const val FINE = 4

private val http = OkHttpClient()

private class Forecast(
    val times: List<String>,
    val baseLat: Double,
    val baseLon: Double,
    val stepLon: Double,
    val precip: List<DoubleArray>,
    val cloud: List<DoubleArray>,
    val pressure: List<DoubleArray>,
    val code: List<IntArray>,
)

private val forecastCache = HashMap<String, Pair<Long, Forecast>>()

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
            mm < 0.5 -> Color(0xFFB2EBF2)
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
        "&hourly=precipitation,cloud_cover,pressure_msl,weather_code" +
        "&forecast_hours=" + FORECAST_HOURS + "&timezone=auto"
    val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
    val body = http.newCall(request).execute().use { r ->
        if (!r.isSuccessful) throw IllegalStateException("HTTP " + r.code)
        r.body?.string().orEmpty()
    }
    val trimmed = body.trim()
    val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().put(JSONObject(trimmed))
    var times: List<String> = emptyList()
    val precip = ArrayList<DoubleArray>()
    val cloud = ArrayList<DoubleArray>()
    val pressure = ArrayList<DoubleArray>()
    val code = ArrayList<IntArray>()
    for (idx in 0 until arr.length()) {
        val hourly = arr.getJSONObject(idx).getJSONObject("hourly")
        val t = hourly.getJSONArray("time")
        val p = hourly.getJSONArray("precipitation")
        val c = hourly.getJSONArray("cloud_cover")
        val pr = hourly.getJSONArray("pressure_msl")
        val wc = hourly.getJSONArray("weather_code")
        if (idx == 0) times = List(t.length()) { t.getString(it) }
        precip.add(DoubleArray(p.length()) { p.optDouble(it, 0.0) })
        cloud.add(DoubleArray(c.length()) { c.optDouble(it, 0.0) })
        pressure.add(DoubleArray(pr.length()) { pr.optDouble(it, 1013.0) })
        code.add(IntArray(wc.length()) { wc.optInt(it, 0) })
    }
    if (precip.size != GRID_SIZE * GRID_SIZE) throw IllegalStateException("grid")
    return Forecast(times, lat, lon, stepLon, precip, cloud, pressure, code)
}

private fun loadForecast(lat: Double, lon: Double): Forecast {
    val key = String.format(Locale.US, "%.2f,%.2f", lat, lon)
    synchronized(forecastCache) {
        val hit = forecastCache[key]
        if (hit != null && System.currentTimeMillis() - hit.first < CACHE_MS) return hit.second
    }
    val f = fetchForecast(lat, lon)
    synchronized(forecastCache) {
        forecastCache[key] = Pair(System.currentTimeMillis(), f)
    }
    return f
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

private fun gridAt(src: List<DoubleArray>, k: Int): Array<DoubleArray> =
    Array(GRID_SIZE) { i -> DoubleArray(GRID_SIZE) { j -> src[i * GRID_SIZE + j].getOrElse(k) { 0.0 } } }

private fun sample(g: Array<DoubleArray>, fi: Double, fj: Double): Double {
    val i0 = floor(fi).toInt().coerceIn(0, GRID_SIZE - 2)
    val j0 = floor(fj).toInt().coerceIn(0, GRID_SIZE - 2)
    val ti = fi - i0
    val tj = fj - j0
    val a = g[i0][j0] * (1 - tj) + g[i0][j0 + 1] * tj
    val b = g[i0 + 1][j0] * (1 - tj) + g[i0 + 1][j0 + 1] * tj
    return a * (1 - ti) + b * ti
}

private fun cubic(p0: Double, p1: Double, p2: Double, p3: Double, t: Double): Double =
    p1 + 0.5 * t * (p2 - p0 + t * (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3 + t * (3.0 * (p1 - p2) + p3 - p0)))

private fun smoothGrid(g: Array<DoubleArray>, factor: Int): Array<DoubleArray> {
    val n = g.size
    val m = (n - 1) * factor + 1
    fun at(i: Int, j: Int): Double = g[i.coerceIn(0, n - 1)][j.coerceIn(0, n - 1)]
    return Array(m) { fi ->
        val i = fi / factor
        val ti = (fi % factor).toDouble() / factor
        DoubleArray(m) { fj ->
            val j = fj / factor
            val tj = (fj % factor).toDouble() / factor
            val rows = DoubleArray(4) { r ->
                val ii = i - 1 + r
                cubic(at(ii, j - 1), at(ii, j), at(ii, j + 1), at(ii, j + 2), tj)
            }
            cubic(rows[0], rows[1], rows[2], rows[3], ti)
        }
    }
}

private fun isobars(
    g: Array<DoubleArray>,
    step: Double,
    emit: (Int, Double, Double, Double, Double) -> Unit,
) {
    val n = g.size
    var mn = Double.MAX_VALUE
    var mx = -Double.MAX_VALUE
    for (row in g) {
        for (v in row) {
            if (v < mn) mn = v
            if (v > mx) mx = v
        }
    }
    var level = ceil(mn / step) * step
    while (level <= mx) {
        val lv = level
        val lvInt = lv.roundToInt()
        for (i in 0 until n - 1) {
            for (j in 0 until n - 1) {
                val a = g[i][j]
                val b = g[i][j + 1]
                val c = g[i + 1][j + 1]
                val d = g[i + 1][j]
                val idx = (if (a > lv) 1 else 0) or (if (b > lv) 2 else 0) or
                    (if (c > lv) 4 else 0) or (if (d > lv) 8 else 0)
                if (idx == 0 || idx == 15) continue
                val tab = (lv - a) / (b - a)
                val tbc = (lv - b) / (c - b)
                val tdc = (lv - d) / (c - d)
                val tad = (lv - a) / (d - a)
                val e1 = Pair(i.toDouble(), j + tab)
                val e2 = Pair(i + tbc, (j + 1).toDouble())
                val e3 = Pair((i + 1).toDouble(), j + tdc)
                val e4 = Pair(i + tad, j.toDouble())
                when (idx) {
                    1, 14 -> emit(lvInt, e4.first, e4.second, e1.first, e1.second)
                    2, 13 -> emit(lvInt, e1.first, e1.second, e2.first, e2.second)
                    3, 12 -> emit(lvInt, e4.first, e4.second, e2.first, e2.second)
                    4, 11 -> emit(lvInt, e2.first, e2.second, e3.first, e3.second)
                    6, 9 -> emit(lvInt, e1.first, e1.second, e3.first, e3.second)
                    7, 8 -> emit(lvInt, e3.first, e3.second, e4.first, e4.second)
                    5 -> {
                        emit(lvInt, e1.first, e1.second, e2.first, e2.second)
                        emit(lvInt, e3.first, e3.second, e4.first, e4.second)
                    }
                    10 -> {
                        emit(lvInt, e4.first, e4.second, e1.first, e1.second)
                        emit(lvInt, e2.first, e2.second, e3.first, e3.second)
                    }
                }
            }
        }
        level += step
    }
}

@Composable
private fun LegendItem(color: Color, name: String, textColor: Color) {
    Box(Modifier.size(7.dp).background(color, RoundedCornerShape(2.dp)))
    Spacer(Modifier.width(2.dp))
    Text(name, color = textColor, fontSize = 9.sp, maxLines = 1, softWrap = false)
    Spacer(Modifier.width(6.dp))
}

@Composable
fun PrecipMapScreen(latitude: Double, longitude: Double, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val density = LocalDensity.current.density
    val tilePx = TILE_DP * density
    var zoom by remember { mutableStateOf(START_ZOOM) }
    var cx by remember { mutableStateOf(lonToN(longitude)) }
    var cy by remember { mutableStateOf(latToN(latitude)) }
    var zoomAcc by remember { mutableStateOf(1f) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val tiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    val pending = remember { ConcurrentHashMap.newKeySet<String>() }
    var forecast by remember { mutableStateOf<Forecast?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var hour by remember { mutableStateOf(0f) }
    var playing by remember { mutableStateOf(false) }
    var tileFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val textPaint = remember(density) {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#263238")
            textSize = 11f * density
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val haloPaint = remember(density) {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textSize = 11f * density
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            style = Paint.Style.STROKE
            strokeWidth = 3f * density
        }
    }

    LaunchedEffect(latitude, longitude) {
        try {
            forecast = withContext(Dispatchers.IO) { loadForecast(latitude, longitude) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = "Не удалось загрузить прогноз"
        }
    }

    LaunchedEffect(playing, forecast) {
        val data = forecast ?: return@LaunchedEffect
        if (!playing) return@LaunchedEffect
        val maxK = (data.times.size - 1).coerceAtLeast(1)
        while (true) {
            delay(700)
            val cur = hour.roundToInt()
            hour = if (cur >= maxK) 0f else (cur + 1).toFloat()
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
    val maxK = if (f != null) (f.times.size - 1).coerceAtLeast(1) else 1
    val k = hour.roundToInt().coerceIn(0, maxK)
    val fine = remember(f, k) {
        if (f != null) smoothGrid(gridAt(f.pressure, k), FINE) else null
    }
    val summary = if (f == null) {
        errorText ?: "Загрузка прогноза..."
    } else {
        val t = f.times.getOrElse(k) { "" }
        val nextDay = if (t.take(10) != f.times.first().take(10)) " (завтра)" else ""
        val p = f.pressure[GRID_N * GRID_SIZE + GRID_N].getOrElse(k) { 0.0 }
        (if (k == 0) "Сейчас " else "+$k ч · ") + t.takeLast(5) + nextDay +
            " · " + p.roundToInt() + " гПа"
    }
    val textColor = Color(0xFF0B1B26)
    val isobarColor = Color(0xFF37474F)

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
                        } else if (zoomAcc < 0.625f && zoom > 4) {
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
                val kk = hour.roundToInt().coerceIn(0, (data.times.size - 1).coerceAtLeast(1))
                val cloudG = gridAt(data.cloud, kk)
                val precG = gridAt(data.precip, kk)
                val cell = CELL_DP * density
                val w = this.size.width
                val h = this.size.height
                val cloudBase = Color(0xFF8FA3B8)
                var py = 0f
                while (py < h) {
                    var px = 0f
                    while (px < w) {
                        val nx = (left + px + cell / 2.0) / world
                        val ny = (top + py + cell / 2.0) / world
                        val lon = nx * 360.0 - 180.0
                        val lat = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * ny))))
                        val fi = (lat - data.baseLat) / STEP_LAT + GRID_N
                        val fj = (lon - data.baseLon) / data.stepLon + GRID_N
                        if (fi >= 0.0 && fi <= (GRID_SIZE - 1).toDouble() && fj >= 0.0 && fj <= (GRID_SIZE - 1).toDouble()) {
                            val cl = sample(cloudG, fi, fj).coerceIn(0.0, 100.0)
                            if (cl > 5.0) {
                                drawRect(
                                    color = cloudBase.copy(alpha = (cl / 100.0 * 0.5).toFloat()),
                                    topLeft = Offset(px, py),
                                    size = Size(cell + 1f, cell + 1f),
                                )
                            }
                            val mm = sample(precG, fi, fj)
                            val ci = fi.roundToInt().coerceIn(0, GRID_SIZE - 1)
                            val cj = fj.roundToInt().coerceIn(0, GRID_SIZE - 1)
                            val wc = data.code[ci * GRID_SIZE + cj].getOrElse(kk) { 0 }
                            val pc = precipColor(mm, wc)
                            if (pc != null) {
                                drawRect(
                                    color = pc.copy(alpha = 0.7f),
                                    topLeft = Offset(px, py),
                                    size = Size(cell + 1f, cell + 1f),
                                )
                            }
                        }
                        px += cell
                    }
                    py += cell
                }

                val fineGrid = fine
                if (fineGrid != null) {
                    val labels = ArrayList<FloatArray>()
                    val counters = HashMap<Int, Int>()
                    val minDist = 170f * density
                    val margin = 24f * density
                    isobars(fineGrid, 4.0) { lvl, fi1, fj1, fi2, fj2 ->
                        val lat1 = data.baseLat + (fi1 / FINE - GRID_N) * STEP_LAT
                        val lon1 = data.baseLon + (fj1 / FINE - GRID_N) * data.stepLon
                        val lat2 = data.baseLat + (fi2 / FINE - GRID_N) * STEP_LAT
                        val lon2 = data.baseLon + (fj2 / FINE - GRID_N) * data.stepLon
                        val x1p = sx(lonToN(lon1))
                        val y1p = sy(latToN(lat1))
                        val x2p = sx(lonToN(lon2))
                        val y2p = sy(latToN(lat2))
                        drawLine(
                            color = isobarColor.copy(alpha = 0.85f),
                            start = Offset(x1p, y1p),
                            end = Offset(x2p, y2p),
                            strokeWidth = 1.5f * density,
                            cap = StrokeCap.Round,
                        )
                        val cnt = (counters[lvl] ?: 0) + 1
                        counters[lvl] = cnt
                        if (cnt % 14 == 7) {
                            val lx = (x1p + x2p) / 2f
                            val ly = (y1p + y2p) / 2f
                            if (lx > margin && lx < w - margin && ly > margin && ly < h - margin &&
                                labels.none { hypot((it[0] - lx).toDouble(), (it[1] - ly).toDouble()) < minDist }
                            ) {
                                labels.add(floatArrayOf(lx, ly, lvl.toFloat()))
                            }
                        }
                    }
                    drawIntoCanvas { canvas ->
                        for (l in labels) {
                            val text = l[2].roundToInt().toString()
                            val ty = l[1] + textPaint.textSize / 3f
                            canvas.nativeCanvas.drawText(text, l[0], ty, haloPaint)
                            canvas.nativeCanvas.drawText(text, l[0], ty, textPaint)
                        }
                    }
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
                .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { playing = !playing },
                    enabled = f != null,
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFFE3EAF2), CircleShape),
                ) {
                    Text(if (playing) "⏸" else "▶", color = textColor, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        summary,
                        color = textColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Slider(
                        value = hour.coerceIn(0f, maxK.toFloat()),
                        onValueChange = {
                            hour = it.roundToInt().toFloat()
                            playing = false
                        },
                        valueRange = 0f..maxK.toFloat(),
                        enabled = f != null,
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                    )
                }
            }
            if (tileFailed && tiles.isEmpty()) {
                Text("Основа карты не загружается", color = Color(0xFFB00020), fontSize = 10.sp)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendItem(Color(0xFF8FA3B8), "облака", textColor)
                LegendItem(Color(0xFF81D4FA), "слаб.", textColor)
                LegendItem(Color(0xFF29B6F6), "умер.", textColor)
                LegendItem(Color(0xFF1565C0), "сильн.", textColor)
                LegendItem(Color(0xFF6A1B9A), "оч. сильн.", textColor)
                LegendItem(Color(0xFF80DEEA), "снег", textColor)
                LegendItem(Color(0xFFE91E63), "гроза", textColor)
                LegendItem(isobarColor, "изобары (гПа)", textColor)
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

        IconButton(
            onClick = {
                cx = lonToN(longitude)
                cy = latToN(latitude)
                zoom = START_ZOOM
                zoomAcc = 1f
            },
            modifier = Modifier
                .systemBarsPadding()
                .align(Alignment.TopEnd)
                .padding(top = 60.dp, end = 12.dp)
                .size(36.dp)
                .background(Color.White.copy(alpha = 0.95f), CircleShape),
        ) {
            Text("⌖", color = Color.Black, fontSize = 18.sp)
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
