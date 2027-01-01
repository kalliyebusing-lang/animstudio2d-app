package com.animstudio.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.Cell
import com.animstudio.rig.Channel
import com.animstudio.rig.gotoFrame
import com.animstudio.rig.maxFrame

internal data class SheetRow(val isBone: Boolean, val id: Int, val name: String)

@Composable
internal fun Playback(state: DrawingState) {
    DisposableEffect(state.playing) {
        val handler = Handler(Looper.getMainLooper())
        val t0 = SystemClock.uptimeMillis()
        val f0 = state.frame
        val tick = object : Runnable {
            override fun run() {
                if (!state.playing) return
                val fps = state.settings.fps
                val last = state.maxFrame
                val a = state.animation
                val lo = a.loopStart.coerceIn(0, last)
                val hi = if (a.loopEnd < 0) last else a.loopEnd.coerceIn(lo, last)
                val n = f0.coerceIn(lo, hi) - lo + ((SystemClock.uptimeMillis() - t0) * fps / 1000L).toInt()
                if (a.loop) {
                    state.gotoFrame(lo + n % (hi - lo + 1))
                } else if (lo + n >= hi) {
                    state.gotoFrame(hi)
                    state.playing = false
                } else {
                    state.gotoFrame(lo + n)
                }
                handler.postDelayed(this, (1000L / fps).coerceAtLeast(8L))
            }
        }
        if (state.playing) handler.post(tick)
        onDispose { handler.removeCallbacks(tick) }
    }
}

@Composable
internal fun DopeSheet(
    state: DrawingState,
    rows: List<SheetRow>,
    selection: Set<Cell>,
    onSelect: (Set<Cell>) -> Unit
) {
    val frames = state.maxFrame + 1
    val selNow by rememberUpdatedState(selection)
    val selectNow by rememberUpdatedState(onSelect)
    val ink = MaterialTheme.colorScheme.onSurface
    val scroll = rememberScrollState()

    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.width(78.dp)) {
            Box(Modifier.height(24.dp)) { Text("Quadros", fontSize = 10.sp, modifier = Modifier.padding(5.dp)) }
            rows.forEach { r ->
                Box(
                    Modifier
                        .height(24.dp)
                        .clickable { if (r.isBone) state.selectedBone = r.id else state.setActive(r.id) }
                ) {
                    Text(r.name, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(5.dp))
                }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .horizontalScroll(scroll)
        ) {
            Canvas(
                Modifier
                    .width((frames * 14).dp)
                    .height((24 * (rows.size + 1)).dp)
                    .pointerInput(rows, frames) {
                        detectTapGestures { pos ->
                            val col = (pos.x / 14.dp.toPx()).toInt().coerceIn(0, frames - 1)
                            val ri = (pos.y / 24.dp.toPx()).toInt() - 1
                            state.playing = false
                            state.gotoFrame(col)
                            val r = rows.getOrNull(ri)
                            if (r != null) {
                                if (r.isBone) state.selectedBone = r.id else state.setActive(r.id)
                                val hasKey = state.animation.tracks.any { t ->
                                    t.ref.channel.isBone == r.isBone && t.ref.id == r.id && t.keys.any { it.frame == col }
                                }
                                val cell = Cell(r.isBone, r.id, col)
                                if (!hasKey) {
                                    selectNow(emptySet())
                                } else if (cell in selNow) {
                                    selectNow(selNow - cell)
                                } else {
                                    selectNow(selNow + cell)
                                }
                            }
                        }
                    }
            ) {
                val cw = 14.dp.toPx()
                val rh = 24.dp.toPx()
                val a = state.animation
                val hi = if (a.loopEnd < 0) frames - 1 else a.loopEnd
                drawRect(
                    Color(0x2243A047),
                    topLeft = Offset(a.loopStart * cw, 0f),
                    size = Size((hi - a.loopStart + 1) * cw, rh)
                )
                for (f in 0 until frames) {
                    val x = f * cw + cw / 2f
                    val h = if (f % state.settings.fps == 0) rh * 0.7f else rh * 0.3f
                    drawLine(ink.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                }
                rows.forEachIndexed { i, r ->
                    val cy = (i + 1) * rh + rh / 2f
                    drawLine(ink.copy(alpha = 0.15f), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1f)
                    val keyed = HashSet<Int>()
                    for (t in a.tracks) {
                        if (t.ref.channel.isBone == r.isBone && t.ref.id == r.id) {
                            for (k in t.keys) keyed.add(k.frame)
                        }
                    }
                    for (f in keyed) {
                        val cx = f * cw + cw / 2f
                        val d = cw * 0.45f
                        val path = Path()
                        path.moveTo(cx, cy - d)
                        path.lineTo(cx + d, cy)
                        path.lineTo(cx, cy + d)
                        path.lineTo(cx - d, cy)
                        path.close()
                        val on = Cell(r.isBone, r.id, f) in selection
                        drawPath(path, if (on) Color(0xFFFF9800) else Color(0xFF1E88E5))
                    }
                }
                val px = state.frame * cw + cw / 2f
                drawLine(Color(0xFFE53935), Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
            }
        }
    }
}
