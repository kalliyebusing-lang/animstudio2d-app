package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class Ico {
    MENU, UNDO, REDO, EXPORT, PENCIL, ERASER, DROPPER, BUCKET, LINE, RECT, ELLIPSE, POLYGON, STAR,
    PEN, CURSOR, MOVE, BONE, BONE_ADD, POSE, GRID, BRUSH, POINTS, CHAIN, ONION, PLAY, PAUSE, FIT,
    PALETTE, LAYERS, SLIDERS, FOLDER, TIMELINE, EYE, LOCK, PLUS, COPY, TRASH, TEXT, IMAGE, UP, DOWN, SAVE, STAGE, THEME, REFERENCE
}

/** Ícones próprios, desenhados numa grelha de 24 unidades. */
@Composable
internal fun Glyph(icon: Ico, tint: Color, side: Dp = 22.dp) {
    Canvas(Modifier.size(side)) {
        val u = size.minDimension / 24f
        val w = 1.8f * u

        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        fun l(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, o(x1, y1), o(x2, y2), strokeWidth = w, cap = StrokeCap.Round)
        }
        fun shape(close: Boolean, vararg v: Float) {
            val p = Path()
            p.moveTo(v[0] * u, v[1] * u)
            var i = 2
            while (i + 1 < v.size) {
                p.lineTo(v[i] * u, v[i + 1] * u)
                i += 2
            }
            if (close) p.close()
            drawPath(p, tint, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        fun dot(x: Float, y: Float, r: Float) {
            drawCircle(tint, radius = r * u, center = o(x, y))
        }
        fun ring(x: Float, y: Float, r: Float) {
            drawCircle(tint, radius = r * u, center = o(x, y), style = Stroke(width = w))
        }
        fun bone() {
            l(8f, 16f, 16f, 8f)
            ring(6f, 16f, 2.2f)
            ring(8f, 18f, 2.2f)
            ring(16f, 6f, 2.2f)
            ring(18f, 8f, 2.2f)
        }

        when (icon) {
            Ico.REFERENCE -> {
                shape(true, 8f, 4f, 16f, 4f, 15f, 10f, 18f, 14f, 6f, 14f, 9f, 10f)
                l(12f, 14f, 12f, 21f)
            }
            Ico.EYE -> {
                shape(true, 3f, 12f, 7f, 7f, 12f, 6f, 17f, 7f, 21f, 12f, 17f, 17f, 12f, 18f, 7f, 17f)
                dot(12f, 12f, 3f)
            }
            Ico.LOCK -> {
                shape(true, 6f, 11f, 18f, 11f, 18f, 20f, 6f, 20f)
                shape(false, 8f, 11f, 8f, 7f, 10f, 4f, 14f, 4f, 16f, 7f, 16f, 11f)
            }
            Ico.PLUS -> {
                l(12f, 5f, 12f, 19f)
                l(5f, 12f, 19f, 12f)
            }
            Ico.COPY -> {
                shape(true, 9f, 9f, 20f, 9f, 20f, 20f, 9f, 20f)
                shape(false, 15f, 5f, 4f, 5f, 4f, 16f)
            }
            Ico.TRASH -> {
                l(4f, 7f, 20f, 7f)
                shape(false, 6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f)
                shape(false, 9f, 7f, 9f, 4f, 15f, 4f, 15f, 7f)
            }
            Ico.TEXT -> {
                l(5f, 5f, 19f, 5f)
                l(12f, 5f, 12f, 20f)
            }
            Ico.IMAGE -> {
                shape(true, 4f, 5f, 20f, 5f, 20f, 19f, 4f, 19f)
                shape(false, 5f, 18f, 10f, 11f, 14f, 15f, 16f, 13f, 19f, 17f)
                dot(16f, 9f, 1.5f)
            }
            Ico.UP -> shape(false, 6f, 15f, 12f, 8f, 18f, 15f)
            Ico.DOWN -> shape(false, 6f, 9f, 12f, 16f, 18f, 9f)
            Ico.SAVE -> {
                shape(true, 4f, 4f, 16f, 4f, 20f, 8f, 20f, 20f, 4f, 20f)
                shape(false, 8f, 20f, 8f, 13f, 16f, 13f, 16f, 20f)
            }
            Ico.STAGE -> {
                shape(true, 3f, 6f, 21f, 6f, 21f, 18f, 3f, 18f)
                l(8f, 21f, 16f, 21f)
            }
            Ico.THEME -> {
                ring(12f, 12f, 5f)
                l(12f, 2f, 12f, 4f)
                l(12f, 20f, 12f, 22f)
                l(2f, 12f, 4f, 12f)
                l(20f, 12f, 22f, 12f)
            }
            Ico.MENU -> {
                l(4f, 7f, 20f, 7f)
                l(4f, 12f, 20f, 12f)
                l(4f, 17f, 20f, 17f)
            }
            Ico.UNDO -> {
                shape(false, 9f, 5f, 4f, 10f, 9f, 15f)
                shape(false, 4f, 10f, 16f, 10f, 20f, 14f, 20f, 19f)
            }
            Ico.REDO -> {
                shape(false, 15f, 5f, 20f, 10f, 15f, 15f)
                shape(false, 20f, 10f, 8f, 10f, 4f, 14f, 4f, 19f)
            }
            Ico.EXPORT -> {
                shape(false, 8f, 8f, 12f, 4f, 16f, 8f)
                l(12f, 4f, 12f, 15f)
                shape(false, 5f, 14f, 5f, 20f, 19f, 20f, 19f, 14f)
            }
            Ico.PENCIL -> {
                shape(true, 4f, 20f, 5f, 15f, 16f, 4f, 20f, 8f, 9f, 19f)
                l(14f, 6f, 18f, 10f)
            }
            Ico.ERASER -> {
                shape(true, 4f, 15f, 13f, 6f, 20f, 13f, 14f, 19f, 8f, 19f)
                l(9f, 10f, 16f, 17f)
            }
            Ico.DROPPER -> {
                shape(true, 4f, 20f, 5f, 16f, 13f, 8f, 16f, 11f, 8f, 19f)
                l(12f, 6f, 18f, 12f)
                dot(17f, 7f, 2.8f)
            }
            Ico.BUCKET -> {
                shape(true, 4f, 12f, 12f, 4f, 19f, 11f, 11f, 19f)
                l(4f, 12f, 19f, 11f)
                dot(20f, 18f, 2f)
            }
            Ico.LINE -> {
                l(6f, 18f, 18f, 6f)
                dot(5f, 19f, 2f)
                dot(19f, 5f, 2f)
            }
            Ico.RECT -> shape(true, 4f, 6f, 20f, 6f, 20f, 18f, 4f, 18f)
            Ico.ELLIPSE -> ring(12f, 12f, 8f)
            Ico.POLYGON -> shape(true, 12f, 3f, 20f, 9f, 17f, 19f, 7f, 19f, 4f, 9f)
            Ico.STAR -> shape(
                true, 12f, 3f, 14.5f, 9f, 21f, 9.5f, 16f, 14f, 17.5f, 20f,
                12f, 16.5f, 6.5f, 20f, 8f, 14f, 3f, 9.5f, 9.5f, 9f
            )
            Ico.PEN -> {
                shape(true, 12f, 3f, 18f, 13f, 14f, 19f, 10f, 19f, 6f, 13f)
                l(12f, 4f, 12f, 11f)
                ring(12f, 13f, 1.5f)
            }
            Ico.CURSOR -> shape(true, 6f, 3f, 19f, 12f, 13f, 13f, 16f, 20f, 13f, 21f, 10f, 14f, 6f, 18f)
            Ico.MOVE -> {
                l(12f, 3f, 12f, 21f)
                l(3f, 12f, 21f, 12f)
                shape(false, 9f, 6f, 12f, 3f, 15f, 6f)
                shape(false, 9f, 18f, 12f, 21f, 15f, 18f)
                shape(false, 6f, 9f, 3f, 12f, 6f, 15f)
                shape(false, 18f, 9f, 21f, 12f, 18f, 15f)
            }
            Ico.BONE -> bone()
            Ico.BONE_ADD -> {
                bone()
                l(18f, 15f, 18f, 21f)
                l(15f, 18f, 21f, 18f)
            }
            Ico.POSE -> {
                ring(12f, 5f, 2.4f)
                l(12f, 8f, 12f, 14f)
                shape(false, 5f, 7f, 12f, 10f, 19f, 8f)
                shape(false, 7f, 21f, 12f, 14f, 17f, 21f)
            }
            Ico.GRID -> {
                shape(true, 4f, 4f, 20f, 4f, 20f, 20f, 4f, 20f)
                l(12f, 4f, 12f, 20f)
                l(4f, 12f, 20f, 12f)
            }
            Ico.BRUSH -> {
                l(19f, 4f, 11f, 12f)
                shape(true, 10f, 12f, 13f, 15f, 9f, 20f, 4f, 20f, 6f, 17f, 6f, 14f)
            }
            Ico.POINTS -> {
                shape(false, 4f, 18f, 9f, 8f, 15f, 16f, 20f, 6f)
                dot(4f, 18f, 2.4f)
                dot(9f, 8f, 2.4f)
                dot(15f, 16f, 2.4f)
                dot(20f, 6f, 2.4f)
            }
            Ico.CHAIN -> {
                shape(false, 4f, 16f, 9f, 9f, 15f, 14f, 20f, 7f)
                ring(4f, 17f, 2f)
                ring(9f, 9f, 2f)
                ring(15f, 14f, 2f)
                ring(20f, 7f, 2f)
            }
            Ico.ONION -> {
                ring(9f, 12f, 6f)
                ring(15f, 12f, 6f)
            }
            Ico.PLAY -> shape(true, 8f, 5f, 19f, 12f, 8f, 19f)
            Ico.PAUSE -> {
                l(9f, 6f, 9f, 18f)
                l(15f, 6f, 15f, 18f)
            }
            Ico.FIT -> {
                shape(false, 4f, 9f, 4f, 4f, 9f, 4f)
                shape(false, 15f, 4f, 20f, 4f, 20f, 9f)
                shape(false, 20f, 15f, 20f, 20f, 15f, 20f)
                shape(false, 9f, 20f, 4f, 20f, 4f, 15f)
            }
            Ico.PALETTE -> {
                ring(12f, 12f, 9f)
                dot(8f, 10f, 1.6f)
                dot(12f, 7f, 1.6f)
                dot(16f, 10f, 1.6f)
                dot(10f, 16f, 1.6f)
            }
            Ico.LAYERS -> {
                shape(true, 12f, 4f, 21f, 9f, 12f, 14f, 3f, 9f)
                shape(false, 3f, 13f, 12f, 18f, 21f, 13f)
            }
            Ico.SLIDERS -> {
                l(4f, 7f, 20f, 7f)
                l(4f, 17f, 20f, 17f)
                dot(9f, 7f, 2.6f)
                dot(15f, 17f, 2.6f)
            }
            Ico.FOLDER -> shape(true, 3f, 6f, 9f, 6f, 11f, 9f, 21f, 9f, 21f, 19f, 3f, 19f)
            Ico.TIMELINE -> {
                l(3f, 12f, 21f, 12f)
                shape(true, 8f, 8f, 11f, 12f, 8f, 16f, 5f, 12f)
                shape(true, 17f, 8f, 20f, 12f, 17f, 16f, 14f, 12f)
            }
        }
    }
}
