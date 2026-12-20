package github.shkesar.tictactoe

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun AnimatedGameBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ambientBackground")
    val drift by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse),
        label = "ambientDrift",
    )
    val glow by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200), RepeatMode.Reverse),
        label = "ambientGlow",
    )

    Canvas(modifier) {
        val width = size.width
        val height = size.height
        val minDimension = size.minDimension
        val driftX = drift * width * 0.045f
        val glowRadius = minDimension * 0.72f
        val cyanCenter = Offset(width * 0.08f + driftX, height * 0.2f)
        val magentaCenter = Offset(width * 0.92f - driftX, height * 0.78f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Neon.Cyan.copy(alpha = 0.14f * glow), Neon.Cyan.copy(alpha = 0.035f), Color.Transparent),
                center = cyanCenter,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = cyanCenter,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Neon.Magenta.copy(alpha = 0.11f * glow), Neon.Purple.copy(alpha = 0.035f), Color.Transparent),
                center = magentaCenter,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = magentaCenter,
        )

        val boardSize = minDimension * 0.42f
        val boardLeft = width - boardSize * 0.76f + driftX
        val boardTop = height - boardSize * 0.82f
        val boardColor = Neon.Cyan.copy(alpha = 0.055f)
        drawRoundRect(
            color = boardColor,
            topLeft = Offset(boardLeft, boardTop),
            size = Size(boardSize, boardSize),
            cornerRadius = CornerRadius(boardSize * 0.08f),
            style = Stroke(width = 2.dp.toPx()),
        )
        for (division in 1..2) {
            val offset = boardSize * division / 3f
            drawLine(
                color = boardColor,
                start = Offset(boardLeft + offset, boardTop),
                end = Offset(boardLeft + offset, boardTop + boardSize),
                strokeWidth = 2.dp.toPx(),
            )
            drawLine(
                color = boardColor,
                start = Offset(boardLeft, boardTop + offset),
                end = Offset(boardLeft + boardSize, boardTop + offset),
                strokeWidth = 2.dp.toPx(),
            )
        }

        val markSize = boardSize * 0.18f
        drawGhostX(
            center = Offset(boardLeft + boardSize / 6f, boardTop + boardSize / 6f),
            extent = markSize,
            color = Neon.Cyan,
        )
        drawGhostO(
            center = Offset(boardLeft + boardSize / 2f, boardTop + boardSize / 2f),
            extent = markSize,
            color = Neon.Magenta,
        )
        drawGhostX(
            center = Offset(boardLeft + boardSize * 5f / 6f, boardTop + boardSize * 5f / 6f),
            extent = markSize,
            color = Neon.Cyan,
        )

        val spacing = 52.dp.toPx()
        val columns = (width / spacing).toInt()
        val rows = (height / spacing).toInt()
        for (column in 0..columns) {
            for (row in 0..rows) {
                val x = column * spacing + spacing * 0.5f
                val y = row * spacing + spacing * 0.5f
                drawCircle(
                    color = if ((column + row) % 2 == 0) Neon.Cyan.copy(alpha = 0.035f) else Neon.Magenta.copy(alpha = 0.028f),
                    radius = 1.2.dp.toPx(),
                    center = Offset(x, y + drift * 2.dp.toPx()),
                )
            }
        }
    }
}

private fun DrawScope.drawGhostX(center: Offset, extent: Float, color: Color) {
    val half = extent / 2f
    val startTopLeft = Offset(center.x - half, center.y - half)
    val endBottomRight = Offset(center.x + half, center.y + half)
    val startTopRight = Offset(center.x + half, center.y - half)
    val endBottomLeft = Offset(center.x - half, center.y + half)
    val stroke = extent * 0.12f
    drawLine(color.copy(alpha = 0.07f), startTopLeft, endBottomRight, strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color.copy(alpha = 0.07f), startTopRight, endBottomLeft, strokeWidth = stroke, cap = StrokeCap.Round)
}

private fun DrawScope.drawGhostO(center: Offset, extent: Float, color: Color) {
    drawCircle(
        color = color.copy(alpha = 0.07f),
        center = center,
        radius = extent / 2f,
        style = Stroke(width = extent * 0.12f),
    )
}
