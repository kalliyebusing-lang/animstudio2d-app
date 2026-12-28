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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.AnimEval
import com.animstudio.rig.Cell
import com.animstudio.rig.Channel
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Ease
import com.animstudio.rig.Key
import com.animstudio.rig.currentValue
import com.animstudio.rig.gotoFrame
import com.animstudio.rig.keyNow
import com.animstudio.rig.maxFrame
import com.animstudio.rig.setValue
import kotlin.math.roundToInt

private data class SheetRow(val isBone: Boolean, val id: Int, val name: String)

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
private fun DopeSheet(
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
        Column(Modifier.width(96.dp)) {
            Box(Modifier.height(30.dp)) { Text("Quadros", fontSize = 11.sp, modifier = Modifier.padding(6.dp)) }
            rows.forEach { r ->
                Box(
                    Modifier
                        .height(30.dp)
                        .clickable { if (r.isBone) state.selectedBone = r.id else state.setActive(r.id) }
                ) {
                    Text(r.name, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(6.dp))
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
                    .height((30 * (rows.size + 1)).dp)
                    .pointerInput(rows, frames) {
                        detectTapGestures { pos ->
                            val col = (pos.x / 14.dp.toPx()).toInt().coerceIn(0, frames - 1)
                            val ri = (pos.y / 30.dp.toPx()).toInt() - 1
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
                val rh = 30.dp.toPx()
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

@Composable
private fun ChannelSlider(
    state: DrawingState,
    label: String,
    id: Int,
    channel: Channel,
    range: ClosedFloatingPointRange<Float>
) {
    val ref = ChannelRef(id, channel)
    val v = state.currentValue(ref)
    SliderRow(
        label, v.coerceIn(range.start, range.endInclusive), range, "%.1f".format(v),
        onFinished = { state.endCoalesce() }
    ) {
        state.playing = false
        state.setValue(ref, it)
    }
}

@Composable
internal fun TimelinePanel(state: DrawingState) {
    var selection by remember { mutableStateOf<Set<Cell>>(emptySet()) }
    var graph by remember { mutableStateOf(0) }
    var clip by remember { mutableStateOf<List<Pair<ChannelRef, Key>>>(emptyList()) }

    val anim = state.animation
    val bone = state.bones.firstOrNull { it.id == state.selectedBone }
    val layer = state.active
    val rows = state.bones
        .filter { b -> b.id == state.selectedBone || anim.tracks.any { it.ref.channel.isBone && it.ref.id == b.id } }
        .map { SheetRow(true, it.id, it.name) } +
        state.layers
            .filter { l -> l.id == state.activeId || anim.tracks.any { !it.ref.channel.isBone && it.ref.id == l.id } }
            .map { SheetRow(false, it.id, it.name) }
    val fps = state.settings.fps
    val seconds = (state.settings.durationFrames / fps).coerceAtLeast(1)

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState())
    ) {
        ScrollRow {
            ToolButton(if (state.playing) "Pausa" else "Reproduzir") { state.playing = !state.playing }
            ToolButton("Parar") {
                state.playing = false
                state.gotoFrame(state.animation.loopStart)
            }
            ToolButton("<") {
                state.playing = false
                state.gotoFrame(state.frame - 1)
            }
            ToolButton(">") {
                state.playing = false
                state.gotoFrame(state.frame + 1)
            }
            Text("" + state.frame + " / " + state.maxFrame)
            ToolButton(if (state.autoKey) "Auto-key: sim" else "Auto-key: não") { state.autoKey = !state.autoKey }
            ToolButton(if (anim.loop) "Loop: sim" else "Loop: não") {
                state.editAnimation(false) { it.copy(loop = !it.loop) }
            }
        }
        SliderRow(
            "Quadro", state.frame.toFloat(), 0f..state.maxFrame.coerceAtLeast(1).toFloat(),
            state.frame.toString()
        ) {
            state.playing = false
            state.gotoFrame(it.roundToInt())
        }
        FrameStrip(state)
        DopeSheet(state, rows, selection) { selection = it }
        ScrollRow {
            ToolButton(
                when (graph) {
                    1 -> "Gráfico: osso"
                    2 -> "Gráfico: camada"
                    else -> "Gráfico: não"
                }
            ) { graph = (graph + 1) % 3 }
            ToolButton(if (state.onionSkin) "Onion skin: sim" else "Onion skin: não") {
                state.onionSkin = !state.onionSkin
            }
            if (state.onionSkin) {
                Text("Passo: " + state.onionStep)
                ToolButton("-", enabled = state.onionStep > 1) { state.onionStep -= 1 }
                ToolButton("+", enabled = state.onionStep < 10) { state.onionStep += 1 }
            }
        }
        if (graph == 1 && bone != null) GraphEditor(state, true, bone.id)
        if (graph == 2 && layer != null) GraphEditor(state, false, layer.id)
        ScrollRow {
            ToolButton("Chave osso", enabled = bone != null) { if (bone != null) state.keyNow(true, bone.id) }
            ToolButton("Chave camada", enabled = layer != null) { if (layer != null) state.keyNow(false, layer.id) }
            ToolButton("Apagar", enabled = selection.isNotEmpty()) {
                state.editAnimation(false) { AnimEval.remove(it, selection) }
                selection = emptySet()
            }
            ToolButton("Mover -1", enabled = selection.isNotEmpty()) {
                val moved = AnimEval.move(state.animation, selection, -1, state.maxFrame)
                if (moved !== state.animation) {
                    state.editAnimation(false) { moved }
                    selection = selection.map { it.copy(frame = it.frame - 1) }.toSet()
                }
            }
            ToolButton("Mover +1", enabled = selection.isNotEmpty()) {
                val moved = AnimEval.move(state.animation, selection, 1, state.maxFrame)
                if (moved !== state.animation) {
                    state.editAnimation(false) { moved }
                    selection = selection.map { it.copy(frame = it.frame + 1) }.toSet()
                }
            }
            ToolButton("Copiar", enabled = selection.isNotEmpty()) {
                clip = AnimEval.copyKeys(state.animation, selection)
            }
            ToolButton("Colar aqui", enabled = clip.isNotEmpty()) {
                state.editAnimation(false) { AnimEval.paste(it, clip, state.frame, state.maxFrame) }
            }
            ToolButton("Duplicar", enabled = selection.isNotEmpty()) {
                val copy = AnimEval.copyKeys(state.animation, selection)
                val at = selection.maxOf { it.frame } + 1
                state.editAnimation(false) { AnimEval.paste(it, copy, at, state.maxFrame) }
            }
        }
        ScrollRow {
            Text(if (selection.isEmpty()) "Seleciona chaves para mudar a curva:" else "Curva:")
            Ease.entries.forEach { e ->
                ToolButton(e.label, enabled = selection.isNotEmpty()) {
                    state.editAnimation(false) { AnimEval.setEase(it, selection, e) }
                }
            }
        }

        if (bone != null) {
            Text("Osso: " + bone.name, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
            ChannelSlider(state, "Ângulo", bone.id, Channel.ANGLE, -360f..360f)
            ChannelSlider(state, "X", bone.id, Channel.X, -600f..600f)
            ChannelSlider(state, "Y", bone.id, Channel.Y, -600f..600f)
            ChannelSlider(state, "Escala", bone.id, Channel.SCALE, 0.1f..3f)
            if (bone.chainId != 0) ChannelSlider(state, "Bendy", bone.id, Channel.BENDY, 0f..1f)
        }
        if (layer != null) {
            Text("Camada: " + layer.name, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
            val visible = state.currentValue(ChannelRef(layer.id, Channel.VISIBLE)) >= 0.5f
            ScrollRow {
                ToolButton(if (visible) "Visível: sim" else "Visível: não") {
                    state.setValue(ChannelRef(layer.id, Channel.VISIBLE), if (visible) 0f else 1f)
                    state.endCoalesce()
                }
            }
            ChannelSlider(state, "X", layer.id, Channel.TX, -1280f..1280f)
            ChannelSlider(state, "Y", layer.id, Channel.TY, -1280f..1280f)
            ChannelSlider(state, "Escala", layer.id, Channel.LSCALE, 0.1f..4f)
            ChannelSlider(state, "Rotação", layer.id, Channel.ROTATION, -360f..360f)
            ChannelSlider(state, "Opacidade", layer.id, Channel.OPACITY, 0f..1f)
        }

        ScrollRow {
            Text("FPS:")
            listOf(12, 24, 30, 60).forEach { f ->
                ToolButton(f.toString(), selected = fps == f) {
                    state.playing = false
                    state.updateSettings(state.settings.copy(fps = f, durationFrames = seconds * f))
                }
            }
            Text("Duração: " + seconds + " s")
            ToolButton("-1s", enabled = seconds > 1) {
                state.updateSettings(state.settings.copy(durationFrames = (seconds - 1) * fps))
                state.gotoFrame(state.frame)
            }
            ToolButton("+1s", enabled = seconds < 60) {
                state.updateSettings(state.settings.copy(durationFrames = (seconds + 1) * fps))
            }
            ToolButton("Início do ciclo") {
                state.editAnimation(false) {
                    it.copy(loopStart = state.frame, loopEnd = if (it.loopEnd < state.frame) -1 else it.loopEnd)
                }
            }
            ToolButton("Fim do ciclo") {
                state.editAnimation(false) {
                    it.copy(loopEnd = state.frame, loopStart = minOf(it.loopStart, state.frame))
                }
            }
        }
    }
}
