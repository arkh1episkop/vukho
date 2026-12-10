package app.vukho.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

enum class Glyph { Bars, ChevronDown, ChevronLeft, Check, Bell, Layers, Mic, Grid }

@Composable
fun IconBadge(color: Color, glyph: Glyph, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(30.dp)
            .background(color, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        GlyphMark(glyph, Color.White, Modifier.size(16.dp))
    }
}

@Composable
fun GlyphMark(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (glyph) {
            Glyph.Bars -> {
                val widths = floatArrayOf(0.12f, 0.12f, 0.12f, 0.12f, 0.12f)
                val heights = floatArrayOf(0.38f, 0.62f, 1f, 0.62f, 0.38f)
                val gap = w / widths.size
                widths.indices.forEach { index ->
                    val bh = h * heights[index]
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(gap * index + gap * 0.25f, (h - bh) / 2f),
                        size = Size(gap * 0.5f, bh),
                        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    )
                }
            }
            Glyph.ChevronDown -> {
                drawLine(tint, Offset(w * 0.18f, h * 0.38f), Offset(w * 0.5f, h * 0.68f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.68f), Offset(w * 0.82f, h * 0.38f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
            }
            Glyph.ChevronLeft -> {
                drawLine(tint, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.32f, h * 0.5f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.32f, h * 0.5f), Offset(w * 0.62f, h * 0.82f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
            }
            Glyph.Check -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.52f), Offset(w * 0.4f, h * 0.76f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.4f, h * 0.76f), Offset(w * 0.84f, h * 0.26f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
            }
            Glyph.Bell -> {
                drawCircle(tint, radius = w * 0.28f, center = Offset(w / 2f, h * 0.42f), style = Stroke(w * 0.1f))
                drawLine(tint, Offset(w * 0.28f, h * 0.62f), Offset(w * 0.72f, h * 0.62f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.07f, center = Offset(w / 2f, h * 0.78f))
            }
            Glyph.Layers -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.18f), Size(w * 0.68f, h * 0.28f), CornerRadius(w * 0.08f), style = Stroke(w * 0.08f))
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.54f), Size(w * 0.68f, h * 0.28f), CornerRadius(w * 0.08f), style = Stroke(w * 0.08f))
            }
            Glyph.Mic -> {
                drawRoundRect(tint, Offset(w * 0.32f, h * 0.08f), Size(w * 0.36f, h * 0.48f), CornerRadius(w * 0.18f, w * 0.18f))
                drawArc(
                    tint,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.28f),
                    size = Size(w * 0.64f, h * 0.5f),
                    style = Stroke(w * 0.08f, cap = StrokeCap.Round),
                )
                drawLine(tint, Offset(w / 2f, h * 0.78f), Offset(w / 2f, h * 0.92f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
            }
            Glyph.Grid -> {
                val s = w * 0.28f
                val positions = listOf(0.12f to 0.12f, 0.6f to 0.12f, 0.12f to 0.6f, 0.6f to 0.6f)
                positions.forEach { (x, y) ->
                    drawRoundRect(tint, Offset(w * x, h * y), Size(s, s), CornerRadius(w * 0.06f))
                }
            }
        }
    }
}
