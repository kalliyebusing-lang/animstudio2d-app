package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val wheelHues = List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) }

/** Metade do lado do quadrado interior, em fração do diâmetro. */
private const val HALF = 0.25f

/** Anel de matiz com quadrado de saturação e brilho no meio. */
@Composable
internal fun ColorWheel(color: Color, onChange: (Color) -> Unit, onDone: (Color) -> Unit) {
    val start = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
    }
    var h by remember { mutableFloatStateOf(start[0]) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var v by remember { mutableFloatStateOf(start[2]) }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)

    fun now() = Color.hsv(h.coerceIn(0f, 359.9f), s, v)

    Canvas(
        Modifier
            .size(140.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    var p = awaitFirstDown()
                    val d = size.width.toFloat()
                    val ring = hypot(p.position.x - d / 2f, p.position.y - d / 2f) > d * 0.37f
                    while (true) {
                        if (ring) {
                            val a = atan2(p.position.y - d / 2f, p.position.x - d / 2f) * 180f / PI.toFloat()
                            h = (a + 360f) % 360f
                        } else {
                            s = ((p.position.x - d * (0.5f - HALF)) / (d * HALF * 2f)).coerceIn(0f, 1f)
                            v = 1f - ((p.position.y - d * (0.5f - HALF)) / (d * HALF * 2f)).coerceIn(0f, 1f)
                        }
                        change(now())
                        p.consume()
                        val next = awaitPointerEvent().changes.firstOrNull { it.id == p.id } ?: break
                        if (!next.pressed) break
                        p = next
                    }
                    done(now())
                }
            }
    ) {
        val d = size.width
        val thick = d * 0.11f
        val radius = d / 2f - thick / 2f
        drawCircle(Brush.sweepGradient(wheelHues), radius = radius, style = Stroke(thick))

        val corner = Offset(d * (0.5f - HALF), d * (0.5f - HALF))
        val square = Size(d * HALF * 2f, d * HALF * 2f)
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.White, Color.hsv(h.coerceIn(0f, 359.9f), 1f, 1f)),
                startX = corner.x, endX = corner.x + square.width
            ),
            corner, square
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black),
                startY = corner.y, endY = corner.y + square.height
            ),
            corner, square
        )

        val a = h * PI.toFloat() / 180f
        drawCircle(
            Color.White, radius = thick / 2f,
            center = Offset(d / 2f + cos(a) * radius, d / 2f + sin(a) * radius), style = Stroke(2.dp.toPx())
        )
        drawCircle(
            Color.White, radius = 5.dp.toPx(),
            center = Offset(corner.x + s * square.width, corner.y + (1f - v) * square.height),
            style = Stroke(2.dp.toPx())
        )
    }
}
