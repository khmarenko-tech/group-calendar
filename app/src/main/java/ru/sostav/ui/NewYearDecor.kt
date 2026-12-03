package ru.sostav.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

private data class Flake(val x: Float, val size: Float, val speed: Float, val phase: Float, val sway: Float)

private val flakes = listOf(
    Flake(0.04f, 3.4f, 0.62f, 0.05f, 10f),
    Flake(0.12f, 5.2f, 0.48f, 0.42f, -14f),
    Flake(0.19f, 2.6f, 0.80f, 0.18f, 8f),
    Flake(0.27f, 4.4f, 0.55f, 0.73f, -6f),
    Flake(0.34f, 3.0f, 0.70f, 0.31f, 16f),
    Flake(0.41f, 6.0f, 0.40f, 0.88f, -12f),
    Flake(0.48f, 2.8f, 0.90f, 0.12f, 6f),
    Flake(0.55f, 4.8f, 0.52f, 0.57f, -18f),
    Flake(0.63f, 3.6f, 0.66f, 0.24f, 12f),
    Flake(0.70f, 5.4f, 0.44f, 0.66f, -8f),
    Flake(0.77f, 2.4f, 0.84f, 0.09f, 14f),
    Flake(0.84f, 4.2f, 0.58f, 0.47f, -10f),
    Flake(0.91f, 3.2f, 0.72f, 0.81f, 8f),
    Flake(0.08f, 2.2f, 0.95f, 0.63f, -16f),
    Flake(0.23f, 4.0f, 0.50f, 0.36f, 10f),
    Flake(0.38f, 2.6f, 0.76f, 0.92f, -8f),
    Flake(0.52f, 5.0f, 0.46f, 0.15f, 18f),
    Flake(0.67f, 3.4f, 0.68f, 0.54f, -12f),
    Flake(0.81f, 2.8f, 0.86f, 0.28f, 6f),
    Flake(0.96f, 4.6f, 0.42f, 0.77f, -14f),
)

fun newYearSeason(today: LocalDate = LocalDate.now()): Boolean {
    return today.monthValue == 12 || (today.monthValue == 1 && today.dayOfMonth <= 14)
}

@Composable
fun NewYearDecor() {
    if (!newYearSeason()) return
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 76.dp
    Box(
        Modifier
            .fillMaxSize()
            .semantics { hideFromAccessibility() },
    ) {
        if (reduceMotion) Snow(progress = 0f, frozen = true) else FallingSnow()
        Icicles(Modifier.fillMaxSize(), reduceMotion)
        Tree(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = bottom).size(width = 156.dp, height = 148.dp))
    }
}

@Composable
private fun FallingSnow() {
    val transition = rememberInfiniteTransition(label = "snow")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 14_000, easing = LinearEasing)),
        label = "snow-fall",
    )
    Snow(progress = progress, frozen = false)
}

@Composable
private fun Snow(progress: Float, frozen: Boolean) {
    val dark = isSystemInDarkTheme()
    Canvas(Modifier.fillMaxSize()) {
        flakes.forEach { flake ->
            val travel = if (frozen) flake.phase else (progress * flake.speed + flake.phase) % 1f
            val y = travel * (size.height + 24f) - 12f
            val x = flake.x * size.width + sin((travel + flake.phase) * 6.28f) * flake.sway
            val radius = flake.size * 2.8f
            val color = if (dark) Color.White.copy(alpha = 0.92f) else Color(0xFF38BDF8)
            rotate(degrees = flake.phase * 60f, pivot = Offset(x, y)) {
                snowflake(Offset(x, y), radius, color)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.snowflake(center: Offset, radius: Float, color: Color) {
    val stroke = (radius * 0.16f).coerceAtLeast(1.4f)
    repeat(6) { arm ->
        val angle = Math.toRadians((arm * 60).toDouble())
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        drawLine(color, center, Offset(center.x + dx * radius, center.y + dy * radius), stroke, cap = StrokeCap.Round)
        val origin = Offset(center.x + dx * radius * 0.62f, center.y + dy * radius * 0.62f)
        val branch = radius * 0.34f
        listOf(0.6, -0.6).forEach { turn ->
            val turned = angle + turn
            drawLine(
                color,
                origin,
                Offset(origin.x + cos(turned).toFloat() * branch, origin.y + sin(turned).toFloat() * branch),
                stroke * 0.75f,
                cap = StrokeCap.Round,
            )
        }
    }
}

private val garland = listOf(
    Color(0xFF38BDF8),
    Color(0xFFFACC15),
    Color(0xFFFB7185),
    Color(0xFF4ADE80),
)

@Composable
private fun Icicles(modifier: Modifier, reduceMotion: Boolean) {
    val start = remember { System.nanoTime() }
    var frame by remember { mutableLongStateOf(start) }
    if (!reduceMotion) {
        LaunchedEffect(Unit) {
            while (isActive) {
                withFrameNanos { frame = it }
            }
        }
    }
    Canvas(modifier) {
        val elapsed = if (reduceMotion) 0f else (frame - start) / 1_000_000_000f
        val count = (size.width / 18f).toInt().coerceIn(12, 28)
        val step = size.width / count
        val cycle = 3.4f
        val active = if (count == 0) 0 else ((elapsed / cycle).toInt()) % count
        val local = elapsed % cycle
        for (index in 0 until count) {
            val base = 16f + ((index * 17) % 22)
            val color = garland[index % garland.size]
            val phase = (elapsed * 1.6f + index * 0.15f) % 1f
            val wave = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
            var alpha = if (reduceMotion) 0.95f else 0.35f + 0.65f * wave
            var height = base
            var angle = 0f
            var drop = 0f
            if (!reduceMotion && index == active) {
                when {
                    local < 1.25f -> angle = sin(local / 1.25f * Math.PI * 3).toFloat() * 12f
                    local < 2.45f -> {
                        val fall = (local - 1.25f) / 1.2f
                        drop = fall * fall * size.height * 0.92f
                        angle = 8f * fall
                        if (fall > 0.82f) alpha *= (1f - fall) / 0.18f
                    }
                    else -> height = base * ((local - 2.45f) / (cycle - 2.45f))
                }
            }
            val left = index * step + step * 0.15f
            val centerX = left + step * 0.35f
            val pivot = if (drop == 0f) Offset(centerX, 0f) else Offset(centerX, drop + height * 0.5f)
            rotate(angle, pivot) {
                val path = Path().apply {
                    moveTo(left, drop)
                    lineTo(left + step * 0.7f, drop)
                    lineTo(left + step * 0.35f, drop + height)
                    close()
                }
                drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
            }
        }
    }
}

@Composable
private fun Tree(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun px(v: Float) = w * v
        fun py(v: Float) = h * v
        drawOval(Color.White, Offset(px(0.16f), py(0.84f)), Size(px(0.68f), py(0.14f)))
        fun gift(left: Float, top: Float, width: Float, height: Float, degrees: Float) {
            val center = Offset(px(left + width / 2f), py(top + height / 2f))
            rotate(degrees, center) {
                drawRoundRect(
                    Color(0xFFDC2626),
                    Offset(px(left), py(top)),
                    Size(px(width), py(height)),
                    CornerRadius(4f, 4f),
                )
                drawRect(
                    Color(0xFFFBBF24),
                    Offset(px(left + width / 2f - 0.012f), py(top)),
                    Size(px(0.024f), py(height)),
                )
                drawRect(
                    Color(0xFFFBBF24),
                    Offset(px(left), py(top + height * 0.42f)),
                    Size(px(width), py(height * 0.16f)),
                )
            }
        }
        gift(0.02f, 0.68f, 0.18f, 0.14f, -16f)
        gift(0.78f, 0.74f, 0.20f, 0.15f, 0f)
        drawRoundRect(
            Color(0xFF92400E),
            topLeft = Offset(px(0.42f), py(0.86f)),
            size = Size(px(0.16f), py(0.08f)),
            cornerRadius = CornerRadius(4f, 4f),
        )
        fun layer(top: Float, bottom: Float, inset: Float, color: Color) {
            val path = Path().apply {
                moveTo(px(0.5f), py(top))
                lineTo(px(1f - inset), py(bottom))
                lineTo(px(inset), py(bottom))
                close()
            }
            drawPath(path, color)
        }
        layer(0.42f, 0.70f, 0.18f, Color(0xFF166534))
        layer(0.26f, 0.56f, 0.26f, Color(0xFF16A34A))
        layer(0.12f, 0.40f, 0.34f, Color(0xFF4ADE80))
        val star = Path().apply {
            moveTo(px(0.50f), py(0.02f))
            lineTo(px(0.56f), py(0.12f))
            lineTo(px(0.68f), py(0.12f))
            lineTo(px(0.58f), py(0.19f))
            lineTo(px(0.62f), py(0.30f))
            lineTo(px(0.50f), py(0.23f))
            lineTo(px(0.38f), py(0.30f))
            lineTo(px(0.42f), py(0.19f))
            lineTo(px(0.32f), py(0.12f))
            lineTo(px(0.44f), py(0.12f))
            close()
        }
        drawPath(star, Color(0xFFFBBF24))
        listOf(
            0.38f to 0.36f,
            0.58f to 0.40f,
            0.32f to 0.52f,
            0.62f to 0.56f,
            0.46f to 0.66f,
            0.28f to 0.70f,
            0.70f to 0.68f,
        ).forEachIndexed { index, (cx, cy) ->
            val color = listOf(Color(0xFFDC2626), Color(0xFFFBBF24), Color(0xFF2563EB), Color(0xFFF472B6))[index % 4]
            drawCircle(color, w * 0.045f, Offset(px(cx), py(cy)))
        }
    }
}
