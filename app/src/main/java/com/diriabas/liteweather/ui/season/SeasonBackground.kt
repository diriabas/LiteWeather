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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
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

private fun gradientFor(season: Season, dark: Boolean): List<Color> = when (season) {
    Season.WINTER -> if (dark) listOf(Color(0xFF0D1B2A), Color(0xFF1B3A57)) else listOf(Color(0xFFCFE8FF), Color(0xFFEAF4FF))
    Season.SPRING -> if (dark) listOf(Color(0xFF14261A), Color(0xFF2A1A25)) else listOf(Color(0xFFDFF5E1), Color(0xFFFDE8F0))
    Season.SUMMER -> if (dark) listOf(Color(0xFF0B2A4A), Color(0xFF3A2F0B)) else listOf(Color(0xFF8FD3FF), Color(0xFFFFF3C4))
    Season.AUTUMN -> if (dark) listOf(Color(0xFF2B1A0E), Color(0xFF3E2410)) else listOf(Color(0xFFFFE0B2), Color(0xFFFFF3E0))
}

@Composable
fun SeasonBackground(
    season: Season,
    effect: WeatherEffect,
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

    val seasonal = remember(season, effect) {
        val n = if (effect == WeatherEffect.NONE) 50 else 25
        when (season) {
            Season.WINTER -> makeParticles(n, 1, 0.03f, 0.08f, 2f, 5f)
            Season.SPRING -> makeParticles(n, 2, 0.04f, 0.09f, 4f, 7f)
            Season.SUMMER -> makeParticles(n, 3, 0.01f, 0.03f, 3f, 8f)
            Season.AUTUMN -> makeParticles(n, 4, 0.05f, 0.11f, 7f, 12f)
        }
    }
    val rain = remember { makeParticles(110, 10, 0.9f, 1.5f, 1f, 2f) }
    val snow = remember { makeParticles(90, 11, 0.06f, 0.14f, 2f, 6f) }

    Box(modifier = modifier.background(Brush.verticalGradient(gradientFor(season, dark)))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = time.longValue / 1_000_000_000f
            drawSeason(season, seasonal, t, dark)
            when (effect) {
                WeatherEffect.RAIN -> drawRain(rain, t, heavy = false)
                WeatherEffect.STORM -> {
                    drawRain(rain, t, heavy = true)
                    drawLightning(t)
                }
                WeatherEffect.SNOW -> drawSnow(snow, t)
                WeatherEffect.FOG -> drawFog(t, dark)
                WeatherEffect.NONE -> Unit
            }
        }
    }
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

        Season.SUMMER -> {
            val sun = Offset(w * 0.85f, h * 0.08f)
            val radius = w * 0.5f * (1f + 0.05f * sin(t * 1.5f))
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0x66FFD54F), Color.Transparent), center = sun, radius = radius),
                radius = radius,
                center = sun,
            )
            rotate(degrees = t * 6f, pivot = sun) {
                repeat(12) { i ->
                    rotate(degrees = i * 30f, pivot = sun) {
                        drawLine(
                            color = Color(0x33FFE082),
                            start = sun + Offset(w * 0.12f, 0f),
                            end = sun + Offset(w * 0.6f, 0f),
                            strokeWidth = 6f * d,
                        )
                    }
                }
            }
            ps.forEach { p ->
                val y = h - ((p.y + p.speed * t) % 1f) * h
                val x = (p.x + sin(t * 0.5f + p.phase) * 0.03f) * w
                drawCircle(Color(0x44FFF59D), p.size * 1.5f * d, Offset(x, y))
            }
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

private fun DrawScope.drawRain(ps: List<Particle>, t: Float, heavy: Boolean) {
    val w = size.width
    val h = size.height
    val d = density
    val color = (if (heavy) Color(0xFF64B5F6) else Color(0xFF90CAF9)).copy(alpha = if (heavy) 0.75f else 0.55f)
    ps.forEach { p ->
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

private fun DrawScope.drawFog(t: Float, dark: Boolean) {
    val w = size.width
    val h = size.height
    val color = if (dark) Color(0xFFB0BEC5) else Color.White
    drawRect(color.copy(alpha = 0.25f))
    repeat(3) { i ->
        val x = ((t * 0.02f * (i + 1) + i * 0.37f) % 1.4f - 0.2f) * w
        drawOval(color.copy(alpha = 0.18f), Offset(x, h * (0.2f + 0.25f * i)), Size(w * 0.7f, h * 0.12f))
    }
}
