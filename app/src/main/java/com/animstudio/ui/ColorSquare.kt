package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private val hues = List(7) { Color.hsv((it * 60f).coerceAtMost(359.9f), 1f, 1f) }

/** Quadrado de saturação e brilho com barra de matiz. */
@Composable
internal fun ColorSquare(color: Color, onChange: (Color) -> Unit, onDone: (Color) -> Unit) {
    val start = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
    }
    var h by remember { mutableFloatStateOf(start[0]) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var v by remember { mutableFloatStateOf(start[2]) }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)

    fun now() = Color.hsv(h.coerceIn(0f, 359.9f), s, v)

    fun Modifier.touch(set: (Float, Float) -> Unit) = pointerInput(Unit) {
        awaitEachGesture {
            var p = awaitFirstDown()
            while (true) {
                set(
                    (p.position.x / size.width).coerceIn(0f, 1f),
                    (p.position.y / size.height).coerceIn(0f, 1f)
                )
                change(now())
                p.consume()
                val next = awaitPointerEvent().changes.firstOrNull { it.id == p.id } ?: break
                if (!next.pressed) break
                p = next
            }
            done(now())
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(120.dp).touch { x, y -> s = x; v = 1f - y }) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h.coerceIn(0f, 359.9f), 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            drawCircle(
                Color.White, radius = 7.dp.toPx(),
                center = Offset(s * size.width, (1f - v) * size.height), style = Stroke(2.dp.toPx())
            )
        }
        Canvas(
            Modifier.fillMaxWidth().padding(top = 8.dp).height(22.dp).touch { x, _ -> h = x * 359.9f }
        ) {
            drawRect(Brush.horizontalGradient(hues))
            val x = h / 360f * size.width
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4.dp.toPx())
        }
    }
}
