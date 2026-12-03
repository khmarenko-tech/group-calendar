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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
        Icicles(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(34.dp))
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = bottom),
            verticalAlignment = Alignment.Bottom,
        ) {
            Tree(Modifier.size(width = 74.dp, height = 100.dp))
            DedMoroz(Modifier.size(width = 86.dp, height = 116.dp))
        }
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

@Composable
private fun Icicles(modifier: Modifier) {
    val dark = isSystemInDarkTheme()
    Canvas(modifier) {
        val ice = if (dark) Color.White.copy(alpha = 0.82f) else Color(0xFF7DD3FC)
        val tip = if (dark) Color(0xFFBAE6FD) else Color(0xFF0284C7)
        val count = (size.width / 18f).toInt().coerceIn(12, 40)
        val step = size.width / count
        for (index in 0 until count) {
            val height = size.height * (0.45f + ((index * 37) % 10) / 16f)
            val left = index * step + step * 0.15f
            val path = Path().apply {
                moveTo(left, 0f)
                lineTo(left + step * 0.7f, 0f)
                lineTo(left + step * 0.35f, height)
                close()
            }
            drawPath(path, ice)
            drawPath(path, tip, style = Stroke(width = 1.2f))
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
        drawRoundRect(
            Color(0xFF92400E),
            topLeft = Offset(px(0.42f), py(0.88f)),
            size = Size(px(0.16f), py(0.12f)),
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
        layer(0.46f, 0.72f, 0.08f, Color(0xFF166534))
        layer(0.30f, 0.58f, 0.16f, Color(0xFF15803D))
        layer(0.16f, 0.42f, 0.24f, Color(0xFF16A34A))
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

@Composable
private fun DedMoroz(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun px(v: Float) = w * v
        fun py(v: Float) = h * v
        drawLine(
            Color(0xFF1D4ED8),
            Offset(px(0.84f), py(0.30f)),
            Offset(px(0.84f), py(0.96f)),
            strokeWidth = w * 0.045f,
            cap = StrokeCap.Round,
        )
        drawCircle(Color(0xFFE0F2FE), w * 0.075f, Offset(px(0.84f), py(0.24f)))
        drawCircle(Color(0xFF0284C7), w * 0.075f, Offset(px(0.84f), py(0.24f)), style = Stroke(w * 0.02f))
        val coat = Path().apply {
            moveTo(px(0.30f), py(0.50f))
            lineTo(px(0.14f), py(0.96f))
            lineTo(px(0.76f), py(0.96f))
            lineTo(px(0.62f), py(0.50f))
            quadraticTo(px(0.46f), py(0.58f), px(0.30f), py(0.50f))
            close()
        }
        drawPath(coat, Color(0xFF1E40AF))
        drawRoundRect(
            Color.White,
            Offset(px(0.16f), py(0.90f)),
            Size(px(0.58f), py(0.07f)),
            CornerRadius(8f, 8f),
        )
        drawRoundRect(
            Color(0xFFFBBF24),
            Offset(px(0.26f), py(0.70f)),
            Size(px(0.40f), py(0.05f)),
            CornerRadius(4f, 4f),
        )
        drawCircle(Color(0xFFFDE68A), w * 0.04f, Offset(px(0.46f), py(0.725f)))
        drawOval(Color.White, Offset(px(0.28f), py(0.46f)), Size(px(0.36f), py(0.28f)))
        drawCircle(Color(0xFFFDBA74), w * 0.15f, Offset(px(0.46f), py(0.40f)))
        drawCircle(Color(0xFFFDA4AF), w * 0.035f, Offset(px(0.38f), py(0.43f)))
        drawCircle(Color(0xFFFDA4AF), w * 0.035f, Offset(px(0.54f), py(0.43f)))
        drawCircle(Color(0xFF1E293B), w * 0.018f, Offset(px(0.41f), py(0.39f)))
        drawCircle(Color(0xFF1E293B), w * 0.018f, Offset(px(0.51f), py(0.39f)))
        drawCircle(Color(0xFFFB7185), w * 0.022f, Offset(px(0.46f), py(0.43f)))
        drawOval(Color.White, Offset(px(0.36f), py(0.44f)), Size(px(0.20f), py(0.045f)))
        val hat = Path().apply {
            moveTo(px(0.30f), py(0.34f))
            lineTo(px(0.34f), py(0.14f))
            quadraticTo(px(0.46f), py(0.06f), px(0.58f), py(0.14f))
            lineTo(px(0.62f), py(0.34f))
            close()
        }
        drawPath(hat, Color(0xFF1E40AF))
        drawRoundRect(
            Color.White,
            Offset(px(0.28f), py(0.32f)),
            Size(px(0.36f), py(0.06f)),
            CornerRadius(8f, 8f),
        )
    }
}
