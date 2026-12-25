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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlin.math.sin
import kotlin.random.Random

private class Particle(
    val x: Float,
    val y: Float,
    val speed: Float,
    val size: Float,
    val phase: Float,
)

private class CloudSpec(val y: Float, val scale: Float, val speed: Float, val offset: Float)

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

private val leafColors = listOf(
    Color(0xFFE65100),
    Color(0xFFBF360C),
    Color(0xFFF9A825),
    Color(0xFF8D6E63),
)

private val cloudSpecs = listOf(
    CloudSpec(0.12f, 60f, 0.010f, 0.10f),
    CloudSpec(0.22f, 80f, 0.007f, 0.50f),
    CloudSpec(0.08f, 50f, 0.013f, 0.80f),
    CloudSpec(0.30f, 70f, 0.009f, 0.30f),
    CloudSpec(0.18f, 90f, 0.006f, 0.95f),
)

private fun skyColors(effect: WeatherEffect, dim: Boolean): List<Color> = if (dim) {
    when (effect) {
        WeatherEffect.NONE, WeatherEffect.CLEAR -> listOf(Color(0xFF0B1026), Color(0xFF1A3A6B))
        WeatherEffect.PARTLY -> listOf(Color(0xFF0F1A33), Color(0xFF28446B))
        WeatherEffect.CLOUDY -> listOf(Color(0xFF1C2431), Color(0xFF2E3A4A))
        WeatherEffect.FOG -> listOf(Color(0xFF263238), Color(0xFF37474F))
        WeatherEffect.DRIZZLE, WeatherEffect.RAIN -> listOf(Color(0xFF10161D), Color(0xFF263238))
        WeatherEffect.SNOW -> listOf(Color(0xFF0D1B2A), Color(0xFF1B3A57))
        WeatherEffect.STORM -> listOf(Color(0xFF0A0D12), Color(0xFF1C242B))
    }
} else {
    when (effect) {
        WeatherEffect.NONE, WeatherEffect.CLEAR -> listOf(Color(0xFF4FC3F7), Color(0xFFE1F5FE))
        WeatherEffect.PARTLY -> listOf(Color(0xFF81D4FA), Color(0xFFECEFF1))
        WeatherEffect.CLOUDY -> listOf(Color(0xFFB0BEC5), Color(0xFFECEFF1))
        WeatherEffect.FOG -> listOf(Color(0xFFCFD8DC), Color(0xFFF5F5F5))
        WeatherEffect.DRIZZLE, WeatherEffect.RAIN -> listOf(Color(0xFF90A4AE), Color(0xFFCFD8DC))
        WeatherEffect.SNOW -> listOf(Color(0xFFCFE8FF), Color(0xFFEAF4FF))
        WeatherEffect.STORM -> listOf(Color(0xFF607D8B), Color(0xFF90A4AE))
    }
}

@Composable
fun SeasonBackground(
    season: Season,
    effect: WeatherEffect,
    isDay: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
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

    val dim = dark || !isDay
    val seasonal = remember(season) {
        when (season) {
            Season.WINTER -> makeParticles(20, 1, 0.03f, 0.08f, 2f, 5f)
            Season.SPRING -> makeParticles(20, 2, 0.04f, 0.09f, 4f, 7f)
            Season.SUMMER -> makeParticles(20, 3, 0.01f, 0.03f, 3f, 8f)
            Season.AUTUMN -> makeParticles(20, 4, 0.05f, 0.11f, 7f, 12f)
        }
    }
    val stars = remember { makeParticles(60, 20, 0f, 0f, 1f, 2.2f) }
    val rain = remember { makeParticles(110, 10, 0.9f, 1.5f, 1f, 2f) }
    val snow = remember { makeParticles(90, 11, 0.06f, 0.14f, 2f, 6f) }

    val cloudCount = when (effect) {
        WeatherEffect.PARTLY -> 2
        WeatherEffect.CLOUDY -> 5
        WeatherEffect.FOG, WeatherEffect.DRIZZLE, WeatherEffect.RAIN, WeatherEffect.SNOW -> 4
        WeatherEffect.STORM -> 5
        else -> 0
    }
    val cloudColor = when {
        effect == WeatherEffect.STORM -> if (dim) Color(0xFF37474F) else Color(0xFF546E7A)
        dim -> Color(0xFF9FB0BF)
        else -> Color.White
    }
    val calm = effect == WeatherEffect.NONE || effect == WeatherEffect.CLEAR ||
        effect == WeatherEffect.PARTLY || effect == WeatherEffect.CLOUDY

    Box(modifier = modifier.background(Brush.verticalGradient(skyColors(effect, dim)))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = time.longValue / 1_000_000_000f
            when (effect) {
                WeatherEffect.NONE, WeatherEffect.CLEAR, WeatherEffect.PARTLY -> {
                    if (isDay) drawSun(t) else drawMoonAndStars(stars, t)
                }
                else -> Unit
            }
            if (calm) drawSeason(season, seasonal, t, dark)
        }

        if (cloudCount > 0) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = 0.65f, compositingStrategy = CompositingStrategy.Offscreen),
            ) {
                val t = time.longValue / 1_000_000_000f
                for (i in 0 until cloudCount) {
                    val c = cloudSpecs[i]
                    val x = ((t * c.speed + c.offset) % 1.4f - 0.2f) * size.width
                    drawCloud(cloudColor, Offset(x, c.y * size.height), c.scale * density)
                }
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = time.longValue / 1_000_000_000f
            when (effect) {
                WeatherEffect.DRIZZLE -> drawRain(rain, t, count = 45, heavy = false)
                WeatherEffect.RAIN -> drawRain(rain, t, count = 110, heavy = false)
                WeatherEffect.STORM -> {
                    drawRain(rain, t, count = 110, heavy = true)
                    drawLightning(t)
                }
                WeatherEffect.SNOW -> drawSnow(snow, t)
                WeatherEffect.FOG -> drawFog(t, dim)
                else -> Unit
            }
        }
    }
}

private fun DrawScope.drawCloud(color: Color, center: Offset, s: Float) {
    val x = center.x
    val y = center.y
    drawCircle(color, s * 0.5f, Offset(x - s * 0.6f, y))
    drawCircle(color, s * 0.7f, Offset(x, y - s * 0.25f))
    drawCircle(color, s * 0.5f, Offset(x + s * 0.6f, y))
    drawRoundRect(color, Offset(x - s * 1.1f, y), Size(s * 2.2f, s * 0.5f), CornerRadius(s * 0.25f))
}

private fun DrawScope.drawSun(t: Float) {
    val w = size.width
    val sun = Offset(w * 0.85f, size.height * 0.08f)
    val radius = w * 0.5f * (1f + 0.05f * sin(t * 1.5f))
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x88FFD54F), Color.Transparent), center = sun, radius = radius),
        radius = radius,
        center = sun,
    )
    drawCircle(Color(0xFFFFEB3B), w * 0.07f, sun)
    rotate(degrees = t * 6f, pivot = sun) {
        repeat(12) { i ->
            rotate(degrees = i * 30f, pivot = sun) {
                drawLine(
                    color = Color(0x33FFE082),
                    start = sun + Offset(w * 0.1f, 0f),
                    end = sun + Offset(w * 0.6f, 0f),
                    strokeWidth = 6f * density,
                )
            }
        }
    }
}

private fun DrawScope.drawMoonAndStars(stars: List<Particle>, t: Float) {
    val w = size.width
    val h = size.height
    stars.forEach { p ->
        val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 1.5f + p.phase))
        drawCircle(Color.White.copy(alpha = a), p.size * density, Offset(p.x * w, p.y * h * 0.6f))
    }
    val moon = Offset(w * 0.85f, h * 0.1f)
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x55FFF9C4), Color.Transparent), center = moon, radius = w * 0.25f),
        radius = w * 0.25f,
        center = moon,
    )
    drawCircle(Color(0xFFFFF9C4), w * 0.06f, moon)
}

private fun DrawScope.drawSeason(season: Season, ps: List<Particle>, t: Float, dark: Boolean) {
    val w = size.width
    val h = size.height
    val d = density
    when (season) {
        Season.WINTER -> ps.forEach { p ->
            val y = ((p.y + p.speed * t) % 1f) * h
            val x = (p.x + sin(t * 0.7f + p.phase) * 0.03f) * w
            drawCircle(Color.White.copy(alpha = 0.9f), p.size * d, Offset(x, y))
        }

        Season.SPRING -> {
            val petal = if (dark) Color(0xFFF48FB1) else Color(0xFFF8BBD0)
            ps.forEach { p ->
                val y = ((p.y + p.speed * t) % 1f) * h
                val x = (p.x + sin(t * 0.9f + p.phase) * 0.06f) * w
                val s = p.size * d
                rotate(degrees = t * 60f + p.phase * 57f, pivot = Offset(x, y)) {
                    drawOval(petal.copy(alpha = 0.85f), Offset(x - s, y - s * 0.5f), Size(s * 2f, s))
                }
            }
        }

        Season.SUMMER -> ps.forEach { p ->
            val y = h - ((p.y + p.speed * t) % 1f) * h
            val x = (p.x + sin(t * 0.5f + p.phase) * 0.03f) * w
            drawCircle(Color(0x44FFF59D), p.size * 1.5f * d, Offset(x, y))
        }

        Season.AUTUMN -> ps.forEach { p ->
            val y = ((p.y + p.speed * t) % 1f) * h
            val x = (p.x + sin(t * 1.1f + p.phase) * 0.08f) * w
            val s = p.size * d
            val color = leafColors[(p.phase * 10f).toInt() % leafColors.size]
            rotate(degrees = t * 90f + p.phase * 57f, pivot = Offset(x, y)) {
                drawOval(color.copy(alpha = 0.9f), Offset(x - s, y - s * 0.55f), Size(s * 2f, s * 1.1f))
            }
        }
    }
}

private fun DrawScope.drawRain(ps: List<Particle>, t: Float, count: Int, heavy: Boolean) {
    val w = size.width
    val h = size.height
    val d = density
    val color = (if (heavy) Color(0xFF64B5F6) else Color(0xFF90CAF9)).copy(alpha = if (heavy) 0.75f else 0.55f)
    ps.take(count).forEach { p ->
        val y = ((p.y + p.speed * t) % 1f) * h
        val x = p.x * w
        val len = (if (heavy) 30f else 22f) * d * (0.7f + p.size / 3f)
        drawLine(color, Offset(x, y), Offset(x - 6f * d, y + len), strokeWidth = p.size * d)
    }
}

private fun DrawScope.drawSnow(ps: List<Particle>, t: Float) {
    val w = size.width
    val h = size.height
    val d = density
    ps.forEach { p ->
        val y = ((p.y + p.speed * t) % 1f) * h
        val x = (p.x + sin(t * 0.8f + p.phase) * 0.04f) * w
        drawCircle(Color.White.copy(alpha = 0.95f), p.size * d, Offset(x, y))
    }
}

private fun DrawScope.drawLightning(t: Float) {
    val cycle = t % 6f
    if (cycle < 0.25f) {
        val alpha = (1f - cycle / 0.25f) * 0.4f
        drawRect(Color.White.copy(alpha = alpha))
    }
}

private fun DrawScope.drawFog(t: Float, dim: Boolean) {
    val w = size.width
    val h = size.height
    val color = if (dim) Color(0xFFB0BEC5) else Color.White
    drawRect(color.copy(alpha = 0.25f))
    repeat(3) { i ->
        val x = ((t * 0.02f * (i + 1) + i * 0.37f) % 1.4f - 0.2f) * w
        drawOval(color.copy(alpha = 0.18f), Offset(x, h * (0.2f + 0.25f * i)), Size(w * 0.7f, h * 0.12f))
    }
}
