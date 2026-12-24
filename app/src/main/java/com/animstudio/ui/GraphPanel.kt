package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.AnimEval
import com.animstudio.rig.Channel
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Ease
import com.animstudio.rig.Key
import com.animstudio.rig.gotoFrame
import com.animstudio.rig.maxFrame
import kotlin.math.roundToInt

private class Plot(
    val w: Float,
    val h: Float,
    val pad: Float,
    val maxF: Int,
    val lo: Float,
    val hi: Float
) {
    fun x(f: Float): Float = pad + f / maxF * (w - 2f * pad)
    fun y(v: Float): Float = h - pad - (v - lo) / (hi - lo) * (h - 2f * pad)
    fun frame(px: Float): Float = (px - pad) / (w - 2f * pad) * maxF
    fun value(py: Float): Float = lo + (h - pad - py) / (h - 2f * pad) * (hi - lo)
}

private fun rangeOf(keys: List<Key>): Pair<Float, Float> {
    var lo = keys.minOf { it.value }
    var hi = keys.maxOf { it.value }
    if (hi - lo < 0.001f) {
        lo -= 1f
        hi += 1f
    }
    val extra = (hi - lo) * 0.2f
    return Pair(lo - extra, hi + extra)
}

private fun keysOf(state: DrawingState, ref: ChannelRef): List<Key> =
    state.animation.tracks.firstOrNull { it.ref == ref }?.keys ?: emptyList()

private fun replaceKeys(state: DrawingState, ref: ChannelRef, keys: List<Key>) {
    val a = state.animation
    state.animation = a.copy(tracks = a.tracks.map { if (it.ref == ref) it.copy(keys = keys) else it })
    state.revision += 1
}

private fun handlePoint(p: Plot, a: Key, b: Key, x: Float, y: Float): Offset =
    Offset(p.x(a.frame + x * (b.frame - a.frame)), p.y(a.value + y * (b.value - a.value)))

private fun channelName(c: Channel): String = when (c) {
    Channel.ANGLE -> "Ângulo"
    Channel.X, Channel.TX -> "X"
    Channel.Y, Channel.TY -> "Y"
    Channel.SCALE, Channel.LSCALE -> "Escala"
    Channel.BENDY -> "Bendy"
    Channel.ROTATION -> "Rotação"
    Channel.OPACITY -> "Opacidade"
    Channel.VISIBLE -> "Visível"
}

@Composable
internal fun GraphEditor(state: DrawingState, isBone: Boolean, id: Int) {
    var channel by remember(isBone) { mutableStateOf(if (isBone) Channel.ANGLE else Channel.OPACITY) }
    var selected by remember(id, channel) { mutableStateOf(-1) }
    var frozen by remember(id, channel) { mutableStateOf<Pair<Float, Float>?>(null) }
    val ref = ChannelRef(id, channel)

    ScrollRow {
        Channel.entries.filter { it.isBone == isBone }.forEach { c ->
            ToolButton(channelName(c), selected = c == channel) { channel = c }
        }
    }
    val keys = keysOf(state, ref)
    if (keys.isEmpty()) {
        Text("Sem chaves neste canal.", fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        return
    }
    val range = frozen ?: rangeOf(keys)
    val ink = MaterialTheme.colorScheme.onSurface
    Text(
        "Valor de " + "%.1f".format(range.first) + " a " + "%.1f".format(range.second) +
            ". Para alças, escolhe a curva Bezier na chave selecionada.",
        fontSize = 11.sp,
        modifier = Modifier.padding(horizontal = 12.dp)
    )

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .pointerInput(ref) {
                detectTapGestures { pos ->
                    val list = keysOf(state, ref)
                    if (list.isEmpty()) return@detectTapGestures
                    val r = rangeOf(list)
                    val p = Plot(
                        size.width.toFloat(), size.height.toFloat(), 14.dp.toPx(),
                        state.maxFrame.coerceAtLeast(1), r.first, r.second
                    )
                    val hit = list.minByOrNull { (Offset(p.x(it.frame.toFloat()), p.y(it.value)) - pos).getDistance() }
                    if (hit != null &&
                        (Offset(p.x(hit.frame.toFloat()), p.y(hit.value)) - pos).getDistance() < 24.dp.toPx()
                    ) {
                        selected = hit.frame
                        state.playing = false
                        state.gotoFrame(hit.frame)
                    } else {
                        selected = -1
                    }
                }
            }
            .pointerInput(ref) {
                var kind = 0
                var index = -1
                detectDragGestures(
                    onDragStart = { pos ->
                        kind = 0
                        val list = keysOf(state, ref)
                        if (list.isNotEmpty()) {
                            val r = rangeOf(list)
                            val p = Plot(
                                size.width.toFloat(), size.height.toFloat(), 14.dp.toPx(),
                                state.maxFrame.coerceAtLeast(1), r.first, r.second
                            )
                            val reach = 28.dp.toPx()
                            val s = list.indexOfFirst { it.frame == selected }
                            if (s >= 0 && s < list.size - 1 && list[s].ease == Ease.BEZIER) {
                                val a = list[s]
                                val b = list[s + 1]
                                if ((handlePoint(p, a, b, a.x1, a.y1) - pos).getDistance() < reach) {
                                    kind = 2
                                    index = s
                                } else if ((handlePoint(p, a, b, a.x2, a.y2) - pos).getDistance() < reach) {
                                    kind = 3
                                    index = s
                                }
                            }
                            if (kind == 0) {
                                var best = reach
                                for (i in list.indices) {
                                    val d = (Offset(p.x(list[i].frame.toFloat()), p.y(list[i].value)) - pos).getDistance()
                                    if (d < best) {
                                        best = d
                                        index = i
                                        kind = 1
                                    }
                                }
                                if (kind == 1) selected = list[index].frame
                            }
                            if (kind != 0) {
                                state.playing = false
                                state.beginEdit()
                                frozen = r
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        val list = keysOf(state, ref)
                        val r = frozen
                        if (kind != 0 && r != null && index >= 0 && index < list.size) {
                            change.consume()
                            val p = Plot(
                                size.width.toFloat(), size.height.toFloat(), 14.dp.toPx(),
                                state.maxFrame.coerceAtLeast(1), r.first, r.second
                            )
                            val next = list.toMutableList()
                            val k = list[index]
                            if (kind == 1) {
                                val min = if (index > 0) list[index - 1].frame + 1 else 0
                                val max = if (index < list.size - 1) list[index + 1].frame - 1 else state.maxFrame
                                val f = if (min <= max) {
                                    p.frame(change.position.x).roundToInt().coerceIn(min, max)
                                } else {
                                    k.frame
                                }
                                next[index] = k.copy(frame = f, value = p.value(change.position.y))
                                selected = f
                                replaceKeys(state, ref, next)
                                state.gotoFrame(f)
                            } else if (index < list.size - 1) {
                                val b = list[index + 1]
                                val span = (b.frame - k.frame).toFloat()
                                val hx = ((p.frame(change.position.x) - k.frame) / span).coerceIn(0f, 1f)
                                val dv = b.value - k.value
                                val old = if (kind == 2) k.y1 else k.y2
                                val hy = if (dv > 0.001f || dv < -0.001f) {
                                    ((p.value(change.position.y) - k.value) / dv).coerceIn(-1f, 2f)
                                } else {
                                    old
                                }
                                next[index] = if (kind == 2) k.copy(x1 = hx, y1 = hy) else k.copy(x2 = hx, y2 = hy)
                                replaceKeys(state, ref, next)
                            }
                        }
                    },
                    onDragEnd = {
                        kind = 0
                        frozen = null
                    },
                    onDragCancel = {
                        kind = 0
                        frozen = null
                    }
                )
            }
    ) {
        val p = Plot(
            size.width, size.height, 14.dp.toPx(),
            state.maxFrame.coerceAtLeast(1), range.first, range.second
        )
        drawRect(ink.copy(alpha = 0.06f))
        for (f in 0..state.maxFrame step state.settings.fps) {
            val x = p.x(f.toFloat())
            drawLine(ink.copy(alpha = 0.2f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        }
        if (range.first < 0f && range.second > 0f) {
            drawLine(ink.copy(alpha = 0.4f), Offset(0f, p.y(0f)), Offset(size.width, p.y(0f)), strokeWidth = 1f)
        }
        val curve = Path()
        for (f in 0..state.maxFrame) {
            val x = p.x(f.toFloat())
            val y = p.y(AnimEval.value(keys, f))
            if (f == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
        }
        drawPath(curve, Color(0xFF1E88E5), style = Stroke(width = 2.dp.toPx()))
        for (k in keys) {
            val c = Offset(p.x(k.frame.toFloat()), p.y(k.value))
            drawCircle(if (k.frame == selected) Color(0xFFFF9800) else Color(0xFF1E88E5), radius = 6.dp.toPx(), center = c)
        }
        val s = keys.indexOfFirst { it.frame == selected }
        if (s >= 0 && s < keys.size - 1 && keys[s].ease == Ease.BEZIER) {
            val a = keys[s]
            val b = keys[s + 1]
            val h1 = handlePoint(p, a, b, a.x1, a.y1)
            val h2 = handlePoint(p, a, b, a.x2, a.y2)
            val pa = Offset(p.x(a.frame.toFloat()), p.y(a.value))
            val pb = Offset(p.x(b.frame.toFloat()), p.y(b.value))
            drawLine(Color(0xFFFF9800), pa, h1, strokeWidth = 1.dp.toPx())
            drawLine(Color(0xFFFF9800), pb, h2, strokeWidth = 1.dp.toPx())
            drawCircle(Color(0xFFFF9800), radius = 5.dp.toPx(), center = h1, style = Stroke(width = 2.dp.toPx()))
            drawCircle(Color(0xFFFF9800), radius = 5.dp.toPx(), center = h2, style = Stroke(width = 2.dp.toPx()))
        }
        val px = p.x(state.frame.toFloat())
        drawLine(Color(0xFFE53935), Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
    }
    if (selected >= 0) {
        ScrollRow {
            Text("Chave " + selected + ":")
            listOf(Ease.LINEAR, Ease.EASE_IN_OUT, Ease.BEZIER, Ease.STEP).forEach { e ->
                ToolButton(e.label, selected = keys.firstOrNull { it.frame == selected }?.ease == e) {
                    state.beginEdit()
                    replaceKeys(state, ref, keys.map { if (it.frame == selected) it.copy(ease = e) else it })
                }
            }
        }
    }
}
