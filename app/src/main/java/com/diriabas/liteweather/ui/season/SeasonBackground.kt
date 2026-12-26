package com.diriabas.liteweather.ui.season

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val PIF = 3.1415927f

private class Particle(
    val x: Float,
    val y: Float,
    val speed: Float,
    val size: Float,
    val phase: Float,
)

private class CloudBlob(val dx: Float, val dy: Float, val r: Float)

private class CloudSpec(
    val y: Float,
    val scale: Float,
    val speed: Float,
    val offset: Float,
    val alpha: Float,
    val blobs: List<CloudBlob>,
)

private fun makeParticles(
    count: Int,
    seed: Int,
    minSpeed: Float,
    maxSpeed: Float,
    minSize: Float,
    maxSize: Float,
): List<Particle> {
    val r = Random(seed)
    return List(count) {
        Particle(
            x = r.nextFloat(),
            y = r.nextFloat(),
            speed = minSpeed + r.nextFloat() * (maxSpeed - minSpeed),
            size = minSize + r.nextFloat() * (maxSize - minSize),
            phase = r.nextFloat() * 6.2832f,
        )
    }
}

private fun makeClouds(count: Int, seed: Int): List<CloudSpec> {
    val r = Random(seed)
    return List(count) {
        val blobs = List(7) { i ->
            val dx = (i - 3) * 0.42f + (r.nextFloat() - 0.5f) * 0.2f
            val rad = (0.95f - abs(dx) * 0.28f) * (0.75f + r.nextFloat() * 0.4f)
            val dy = -0.15f + (r.nextFloat() - 0.5f) * 0.3f - (1f - min(abs(dx), 1f)) * 0.12f
            CloudBlob(dx, dy, rad)
        }
        CloudSpec(
            y = 0.05f + r.nextFloat() * 0.38f,
            scale = 70f + r.nextFloat() * 70f,
            speed = 0.004f + r.nextFloat() * 0.008f,
            offset = r.nextFloat(),
            alpha = 0.45f + r.nextFloat() * 0.4f,
            blobs = blobs,
        )
    }
}

private val leafColors = listOf(
    Color(0xFFE65100),
    Color(0xFFBF360C),
    Color(0xFFF9A825),
    Color(0xFF8D6E63),
)

private val nightTop = Color(0xFF050A1C)
private val nightBottom = Color(0xFF12264A)
private val twiTop = Color(0xFF34477E)
private val twiBottom = Color(0xFFFF9A62)
private val dayTop = Color(0xFF2F8FE8)
private val dayBottom = Color(0xFFBDE5FF)

private fun skyPair(x: Float): Pair<Color, Color> = when {
    x <= -40f -> nightTop to nightBottom
    x < 0f -> {
        val f = (x + 40f) / 40f
        lerp(nightTop, twiTop, f) to lerp(nightBottom, twiBottom, f)
    }
    x < 60f -> {
        val f = x / 60f
        lerp(twiTop, dayTop, f) to lerp(twiBottom, dayBottom, f)
    }
    else -> dayTop to dayBottom
}

private fun desaturate(c: Color): Color {
    val l = c.luminance().coerceIn(0f, 1f).pow(0.45f)
    return Color(l * 0.96f, l * 0.99f, (l * 1.04f).coerceAtMost(1f))
}

private fun overcast(effect: WeatherEffect): Float = when (effect) {
    WeatherEffect.NONE, WeatherEffect.CLEAR -> 0f
    WeatherEffect.PARTLY -> 0.25f
    WeatherEffect.CLOUDY -> 0.75f
    WeatherEffect.FOG -> 0.8f
    WeatherEffect.DRIZZLE -> 0.8f
    WeatherEffect.RAIN -> 0.9f
    WeatherEffect.SNOW -> 0.75f
    WeatherEffect.STORM -> 0.95f
}

private fun minutesOf(iso: String, default: Int): Int = runCatching {
    iso.substring(11, 13).toInt() * 60 + iso.substring(14, 16).toInt()
}.getOrDefault(default)

private fun celestialPos(p: Float, w: Float, h: Float): Offset =
    Offset(w * (0.12f + 0.76f * p), h * (0.36f - 0.26f * sin(PIF * p)))

@Composable
fun SeasonBackground(
    season: Season,
    effect: WeatherEffect,
    isDay: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
    localTime: String = "",
    sunrise: String = "",
    sunset: String = "",
    skyTop: Color? = null,
    skyBottom: Color? = null,
    skyDark: Boolean = false,
) {
    val context = LocalContext.current
    val animate = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val time = remember { mutableLongStateOf(0L) }
    if (animate) {
        LaunchedEffect(Unit) {
            var start = 0L
            while (true) {
                withFrameNanos { now ->
                    if (start == 0L) start = now
                    time.longValue = now - start
                }
            }
        }
    }

    val themed = skyTop != null && skyBottom != null
    val minutes = minutesOf(localTime, if (isDay) 720 else 0)
    val rise = minutesOf(sunrise, 360)
    val set = minutesOf(sunset, 1080)
    val epochDay = remember(localTime) {
        runCatching { LocalDate.parse(localTime.take(10)).toEpochDay() }
            .getOrElse { LocalDate.now().toEpochDay() }
    }

    val x = if (themed) {
        if (skyDark) -100f else 100f
    } else {
        min(minutes - rise, set - minutes).toFloat()
    }
    val g = overcast(effect)
    val dayF = ((x + 40f) / 100f).coerceIn(0f, 1f)
    val twF = (1f - abs(x - 10f) / 50f).coerceIn(0f, 1f)

    val (top0, bottom0) = if (skyTop != null && skyBottom != null) skyTop to skyBottom else skyPair(x)
    val gs = if (themed) g * 0.5f else g
    var top = lerp(top0, desaturate(top0), gs)
    var bottom = lerp(bottom0, desaturate(bottom0), gs)
    val darken = when (effect) {
        WeatherEffect.STORM -> 0.35f
        WeatherEffect.RAIN, WeatherEffect.DRIZZLE -> 0.15f
        else -> 0f
    }
    if (darken > 0f) {
        top = lerp(top, Color.Black, darken)
        bottom = lerp(bottom, Color.Black, darken * 0.7f)
    }
    if (dark && isDay && !themed) {
        top = lerp(top, Color.Black, 0.5f)
        bottom = lerp(bottom, Color.Black, 0.5f)
    }

    val nightLit = Color(0xFF8798B2)
    var lit = lerp(lerp(nightLit, Color.White, dayF), Color(0xFFFFC09A), twF * 0.6f)
    val grayTarget = lerp(Color(0xFF2B3440), Color(0xFFB4BDC7), dayF)
    lit = lerp(lit, grayTarget, g * 0.6f)
    if (effect == WeatherEffect.STORM) lit = lerp(lit, Color(0xFF3A444F), 0.5f)
    val shade = lerp(lerp(lit, Color(0xFF55637A), 0.35f), grayTarget, g * 0.6f)

    val sunP = ((minutes - rise).toFloat() / (set - rise).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val sunVis = if (themed) 0f else (((x + 15f) / 45f).coerceIn(0f, 1f) * (1f - g * 0.85f)).coerceIn(0f, 1f)
    val nightLen = (1440 - set + rise).coerceAtLeast(1)
    val moonQ = (if (minutes >= set) (minutes - set).toFloat() / nightLen else (minutes + 1440 - set).toFloat() / nightLen)
        .coerceIn(0f, 1f)
    val moonVis = if (themed) 0f else ((1f - dayF) * (1f - g * 0.9f)).coerceIn(0f, 1f)
    val starVis = ((1f - dayF) * (1f - g)).coerceIn(0f, 1f)
    val phase = (epochDay - 10962.76) / 29.530588
    val moonFrac = (phase - floor(phase)).toFloat()
    val illum = 0.5f * (1f - cos(2f * PIF * moonFrac))

    val seasonal = remember(season) {
        when (season) {
            Season.WINTER -> makeParticles(18, 1, 0.03f, 0.08f, 2f, 5f)
            Season.SPRING -> makeParticles(18, 2, 0.04f, 0.09f, 4f, 7f)
            Season.SUMMER -> makeParticles(18, 3, 0.01f, 0.03f, 3f, 8f)
            Season.AUTUMN -> makeParticles(16, 4, 0.05f, 0.11f, 7f, 12f)
        }
    }
    val stars = remember { makeParticles(80, 20, 0f, 0f, 0.8f, 2.2f) }
    val rain = remember { makeParticles(170, 10, 0.9f, 1.5f, 1f, 2.2f) }
    val snow = remember { makeParticles(110, 11, 0.05f, 0.12f, 2f, 6f) }
    val clouds = remember { makeClouds(9, 8) }

    val cloudCount = when (effect) {
        WeatherEffect.NONE, WeatherEffect.CLEAR -> 1
        WeatherEffect.PARTLY -> 3
        WeatherEffect.CLOUDY -> 8
        WeatherEffect.FOG -> 3
        WeatherEffect.DRIZZLE, WeatherEffect.RAIN -> 8
        WeatherEffect.SNOW -> 7
        WeatherEffect.STORM -> 8
    }
    val cloudAlpha = (0.55f + 0.4f * g).coerceIn(0f, 1f)
    val scaleMul = 1f + g * 0.5f
    val calm = effect == WeatherEffect.NONE || effect == WeatherEffect.CLEAR ||
        effect == WeatherEffect.PARTLY || effect == WeatherEffect.CLOUDY
    val fogColor = lerp(Color(0xFF8C9AA8), Color.White, dayF)

    Box(modifier = modifier.background(Brush.verticalGradient(listOf(top, bottom)))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = time.longValue / 1_000_000_000f
            val w = size.width
            val h = size.height

            if (starVis > 0.02f) {
                stars.forEach { p ->
                    val a = starVis * (0.3f + 0.7f * (0.5f + 0.5f * sin(t * 1.3f + p.phase)))
                    drawCircle(
                        Color.White.copy(alpha = a.coerceIn(0f, 1f)),
                        p.size * density * 0.8f,
                        Offset(p.x * w, p.y * h * 0.65f),
                    )
                }
                drawShootingStar(t, starVis)
            }

            if (sunVis > 0.01f) {
                val low = (1f - sin(PIF * sunP)).pow(3)
                drawSun(celestialPos(sunP, w, h), low, sunVis, t)
            }
            if (moonVis > 0.02f) {
                drawGlow(
                    celestialPos(moonQ, w, h),
                    w * 0.3f,
                    Color(0xFFCFE0FF).copy(alpha = 0.22f * moonVis),
                )
            }
            if (calm && season != Season.WINTER) drawSeason(season, seasonal, t, dayF < 0.5f)
        }

        if (moonVis > 0.02f) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = moonVis, compositingStrategy = CompositingStrategy.Offscreen),
            ) {
                val r = (size.width * 0.045f).coerceAtMost(60f * density)
                val m = celestialPos(moonQ, size.width, size.height)
                drawCircle(Color(0xFFF4F1DE), r, m)
                drawCircle(Color(0x22000000), r * 0.22f, m + Offset(-r * 0.3f, -r * 0.2f))
                drawCircle(Color(0x1A000000), r * 0.16f, m + Offset(r * 0.35f, r * 0.1f))
                drawCircle(Color(0x1A000000), r * 0.12f, m + Offset(-r * 0.1f, r * 0.45f))
                val shift = 2f * r * illum
                val dir = if (moonFrac < 0.5f) -1f else 1f
                drawCircle(Color.Black, r * 1.03f, m + Offset(dir * shift, 0f), blendMode = BlendMode.Clear)
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = time.longValue / 1_000_000_000f
            val w = size.width
            val h = size.height
            if (g > 0.4f) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(shade.copy(alpha = (0.6f * g).coerceIn(0f, 1f)), Color.Transparent),
                        endY = h * 0.6f,
                    ),
                )
            }
            for (i in 0 until cloudCount) {
                val c = clouds[i]
                val cx = ((t * c.speed + c.offset) % 1.5f - 0.25f) * w
                drawCloud(c, cx, c.y * h, c.scale * density * scaleMul, lit, shade, c.alpha * cloudAlpha)
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = time.longValue / 1_000_000_000f
            when (effect) {
                WeatherEffect.DRIZZLE -> drawRain(rain, t, count = 55, heavy = false)
                WeatherEffect.RAIN -> drawRain(rain, t, count = 130, heavy = false)
                WeatherEffect.STORM -> {
                    drawRain(rain, t, count = 170, heavy = true)
                    drawLightning(t)
                }
                WeatherEffect.SNOW -> drawSnow(snow, t)
                WeatherEffect.FOG -> drawFog(t, fogColor)
                else -> Unit
            }
        }
    }
}

private fun DrawScope.drawGlow(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            listOf(color, color.copy(alpha = color.alpha * 0.55f), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawCloud(
    spec: CloudSpec,
    cx: Float,
    cy: Float,
    s: Float,
    lit: Color,
    shade: Color,
    alpha: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    spec.blobs.forEach { b ->
        val c = Offset(cx + b.dx * s, cy + b.dy * s)
        val base = if (b.dy > -0.1f) shade else lit
        drawGlow(c, b.r * s, base.copy(alpha = a))
    }
}

private fun DrawScope.drawSun(pos: Offset, low: Float, vis: Float, t: Float) {
    val w = size.width
    val core = lerp(Color(0xFFFFF6D0), Color(0xFFFF9A4D), low)
    val pulse = 1f + 0.03f * sin(t * 0.7f)
    drawGlow(pos, w * 0.9f * pulse, core.copy(alpha = 0.28f * vis))
    drawGlow(pos, w * 0.32f * pulse, core.copy(alpha = 0.55f * vis))
    drawCircle(core.copy(alpha = vis), w * 0.05f, pos)
    drawCircle(Color.White.copy(alpha = 0.9f * vis), w * 0.035f, pos)
}

private fun DrawScope.drawShootingStar(t: Float, vis: Float) {
    val period = 14f
    val n = (t / period).toInt()
    val k = t % period
    if (k > 0.9f) return
    val r = Random(n)
    val p = k / 0.9f
    val w = size.width
    val h = size.height
    val x0 = 0.2f + r.nextFloat() * 0.6f
    val y0 = 0.05f + r.nextFloat() * 0.2f
    val head = Offset(w * (x0 + 0.25f * p), h * (y0 + 0.12f * p))
    val tail = head - Offset(w * 0.08f, h * 0.04f)
    drawLine(
        brush = Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = (1f - p) * vis)), start = tail, end = head),
        start = tail,
        end = head,
        strokeWidth = 2f * density,
    )
}

private fun DrawScope.drawSeason(season: Season, ps: List<Particle>, t: Float, dark: Boolean) {
    val w = size.width
    val h = size.height
    val d = density
    when (season) {
        Season.WINTER -> ps.forEach { p ->
            val y = ((p.y + p.speed * t) % 1f) * h
            val x = (p.x + sin(t * 0.7f + p.phase) * 0.03f) * w
            drawCircle(Color.White.copy(alpha = 0.85f), p.size * d, Offset(x, y))
        }

        Season.SPRING -> {
            val petal = if (dark) Color(0xFFF48FB1) else Color(0xFFF8BBD0)
            ps.forEach { p ->
                val y = ((p.y + p.speed * t) % 1f) * h
                val x = (p.x + sin(t * 0.9f + p.phase) * 0.06f) * w
                val s = p.size * d
                val squash = 0.4f + 0.6f * abs(cos(t * 1.4f + p.phase))
                rotate(degrees = t * 60f + p.phase * 57f, pivot = Offset(x, y)) {
                    drawOval(petal.copy(alpha = 0.85f), Offset(x - s, y - s * 0.5f * squash), Size(s * 2f, s * squash))
                }
            }
        }

        Season.SUMMER -> ps.forEach { p ->
            val y = h - ((p.y + p.speed * t) % 1f) * h
            val x = (p.x + sin(t * 0.5f + p.phase) * 0.03f) * w
            val glow = 0.5f + 0.5f * sin(t * 1.2f + p.phase)
            drawCircle(Color(0x55FFF59D).copy(alpha = 0.15f + 0.3f * glow), p.size * 1.5f * d, Offset(x, y))
        }

        Season.AUTUMN -> ps.forEach { p ->
            val y = ((p.y + p.speed * t) % 1f) * h
            val x = (p.x + sin(t * 1.1f + p.phase) * 0.08f) * w
            val s = p.size * d
            val color = leafColors[(p.phase * 10f).toInt() % leafColors.size]
            val squash = 0.35f + 0.65f * abs(cos(t * 1.6f + p.phase))
            rotate(degrees = t * 70f + p.phase * 57f, pivot = Offset(x, y)) {
                drawOval(color.copy(alpha = 0.9f), Offset(x - s, y - s * 0.55f * squash), Size(s * 2f, s * 1.1f * squash))
            }
        }
    }
}

private fun DrawScope.drawRain(ps: List<Particle>, t: Float, count: Int, heavy: Boolean) {
    val w = size.width
    val h = size.height
    val d = density
    val base = if (heavy) Color(0xFFBBD6F2) else Color(0xFFC5DAF0)
    ps.take(count).forEach { p ->
        val depth = ((p.size - 1f) / 1.2f).coerceIn(0f, 1f)
        val sp = p.speed * (0.65f + 0.7f * depth) * (if (heavy) 1.15f else 1f)
        val y = ((p.y + sp * t) % 1f) * h
        val len = (14f + 26f * depth) * d * (if (heavy) 1.25f else 1f)
        val slant = len * (if (heavy) 0.28f else 0.14f)
        val alpha = ((0.18f + 0.4f * depth) * (if (heavy) 1.2f else 1f)).coerceIn(0f, 1f)
        val xx = p.x * w
        drawLine(
            color = base.copy(alpha = alpha),
            start = Offset(xx, y),
            end = Offset(xx - slant, y + len),
            strokeWidth = (0.8f + 1.0f * depth) * d,
            cap = StrokeCap.Round,
        )
    }
    ps.take(count / 6).forEach { p ->
        val k = (t * 1.4f + p.phase) % 1f
        val cx = p.x * w
        val cy = h * (0.90f + 0.09f * p.y)
        val rx = (6f + 18f * k) * d
        drawOval(
            color = base.copy(alpha = 0.3f * (1f - k)),
            topLeft = Offset(cx - rx, cy - rx * 0.25f),
            size = Size(rx * 2f, rx * 0.5f),
            style = Stroke(width = 1.2f * d),
        )
    }
}

private fun DrawScope.drawSnow(ps: List<Particle>, t: Float) {
    val w = size.width
    val h = size.height
    val d = density
    ps.forEach { p ->
        val depth = ((p.size - 2f) / 4f).coerceIn(0f, 1f)
        val y = ((p.y + p.speed * (0.6f + 0.8f * depth) * t) % 1f) * h
        var xf = p.x + sin(t * (0.5f + 0.4f * depth) + p.phase) * 0.03f
        xf = ((xf % 1f) + 1f) % 1f
        val r = p.size * d * (0.7f + 0.5f * depth)
        val c = Offset(xf * w, y)
        drawCircle(Color.White.copy(alpha = 0.18f + 0.2f * depth), r * 2.2f, c)
        drawCircle(Color.White.copy(alpha = 0.6f + 0.35f * depth), r, c)
    }
}

private fun DrawScope.drawLightning(t: Float) {
    val period = 7f
    val n = (t / period).toInt()
    val k = t % period
    if (k > 0.4f) return
    val r = Random(n)
    val w = size.width
    val h = size.height
    val flicker = if (k in 0.12f..0.18f) 0.25f else 1f
    val flash = 1f - k / 0.4f
    drawRect(Color.White.copy(alpha = (0.35f * flash * flash * flicker).coerceIn(0f, 1f)))
    if (k < 0.25f) {
        val path = Path()
        var px = w * (0.2f + 0.6f * r.nextFloat())
        var py = 0f
        path.moveTo(px, py)
        val steps = 9
        repeat(steps) {
            px += (r.nextFloat() - 0.5f) * w * 0.12f
            py += h * 0.5f / steps
            path.lineTo(px, py)
        }
        drawPath(
            path,
            Color(0xAAB3C8FF),
            style = Stroke(width = 10f * density, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path,
            Color.White,
            style = Stroke(width = 2.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawFog(t: Float, color: Color) {
    val w = size.width
    val h = size.height
    drawRect(color.copy(alpha = 0.28f))
    repeat(3) { i ->
        val y = h * (0.25f + 0.25f * i)
        repeat(6) { j ->
            val x = ((t * 0.012f * (i + 1) + j * 0.2f + i * 0.13f) % 1.3f - 0.15f) * w
            drawGlow(Offset(x, y), h * 0.16f, color.copy(alpha = 0.28f))
        }
    }
}
