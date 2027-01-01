package com.animstudio.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.Cell
import com.animstudio.rig.Ease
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

private val BONE_COLOR = Color(0xFF38BDF8)
private val LAYER_COLOR = Color(0xFFA78BFA)
private val PICK_COLOR = Color(0xFFF59E0B)
private val HEAD_COLOR = Color(0xFFFF4D6A)
private const val ROW_DP = 28
private const val RULER_DP = 28
private const val MIN_ROWS = 6

/** Folha de chaves: nomes à esquerda, régua em cima (arrasta para percorrer) e uma faixa por linha. */
@Composable
internal fun DopeSheet(
    state: DrawingState,
    rows: List<SheetRow>,
    selection: Set<Cell>,
    onSelect: (Set<Cell>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val frames = state.maxFrame + 1
    var frameDp by remember { mutableIntStateOf(16) }
    var viewWidth by remember { mutableIntStateOf(0) }
    val across = rememberScrollState()
    val down = rememberScrollState()
    val measurer = rememberTextMeasurer()
    val selNow by rememberUpdatedState(selection)
    val selectNow by rememberUpdatedState(onSelect)
    val contentWidth = (frames * frameDp).dp
    val trackRows = maxOf(rows.size, MIN_ROWS)
    val density = androidx.compose.ui.platform.LocalDensity.current

    // A vista acompanha o cursor de reprodução.
    LaunchedEffect(state.frame, frameDp, viewWidth) {
        val cw = with(density) { frameDp.dp.toPx() }
        val x = state.frame * cw
        if (viewWidth > 0 && (x < across.value || x + cw > across.value + viewWidth)) {
            across.scrollTo((x - viewWidth * 0.2f).toInt().coerceAtLeast(0))
        }
    }

    Row(modifier.background(colors.background)) {
        // Nomes
        Column(Modifier.width(100.dp).fillMaxHeight().background(colors.surface)) {
            Row(
                Modifier.fillMaxWidth().height(RULER_DP.dp).background(colors.surfaceContainerHigh)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Zoom", fontSize = 9.sp, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                ZoomKey("-", frameDp > 8) { frameDp -= 4 }
                ZoomKey("+", frameDp < 28) { frameDp += 4 }
            }
            Column(Modifier.weight(1f).verticalScroll(down)) {
                rows.forEachIndexed { i, r ->
                    val active = if (r.isBone) state.selectedBone == r.id else state.activeId == r.id
                    val tint = if (r.isBone) BONE_COLOR else LAYER_COLOR
                    Row(
                        Modifier.fillMaxWidth().height(ROW_DP.dp)
                            .background(
                                if (active) colors.surfaceContainerHigh
                                else if (i % 2 == 0) colors.surfaceContainer else colors.surface
                            )
                            .clickable { if (r.isBone) state.selectedBone = r.id else state.setActive(r.id) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(3.dp).fillMaxHeight().background(if (active) tint else Color.Transparent))
                        Box(Modifier.padding(horizontal = 4.dp)) {
                            Glyph(if (r.isBone) Ico.BONE else Ico.LAYERS, tint, 13.dp)
                        }
                        Text(
                            r.name,
                            fontSize = 10.sp,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                // Mesma altura que as faixas, para as duas colunas deslizarem juntas
                Box(Modifier.height((ROW_DP * (trackRows - rows.size)).dp))
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(colors.outlineVariant))

        // Régua e faixas
        Box(
            Modifier.weight(1f).fillMaxHeight()
                .onSizeChanged { viewWidth = it.width }
                .horizontalScroll(across)
        ) {
            Column(Modifier.width(contentWidth).fillMaxHeight()) {
                Canvas(
                    Modifier.width(contentWidth).height(RULER_DP.dp).pointerInput(frames, frameDp) {
                        awaitEachGesture {
                            fun seek(x: Float) {
                                state.playing = false
                                state.gotoFrame((x / frameDp.dp.toPx()).toInt().coerceIn(0, frames - 1))
                            }
                            val first = awaitFirstDown()
                            first.consume()
                            seek(first.position.x)
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach {
                                    if (it.pressed) {
                                        seek(it.position.x)
                                        it.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                ) {
                    val cw = frameDp.dp.toPx()
                    val a = state.animation
                    val fps = state.settings.fps
                    val lo = a.loopStart
                    val hi = if (a.loopEnd < 0) frames - 1 else a.loopEnd
                    drawRect(colors.surfaceContainerHigh)
                    // Zona do ciclo
                    drawRoundRect(
                        colors.primary.copy(alpha = 0.35f),
                        topLeft = Offset(lo * cw, size.height - 7.dp.toPx()),
                        size = Size((hi - lo + 1) * cw, 5.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                    val visible = visibleFrames(across.value, viewWidth, cw, frames)
                    val every = if (frameDp >= 12) 5 else 10
                    for (f in visible) {
                        val x = f * cw + cw / 2f
                        val second = f % fps == 0
                        val major = second || f % every == 0
                        drawLine(
                            colors.onSurfaceVariant.copy(alpha = if (major) 0.8f else 0.3f),
                            Offset(x, size.height - (if (major) 13.dp else 10.dp).toPx()),
                            Offset(x, size.height - 8.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                        val label = if (second) "" + (f / fps) + "s" else if (major) "" + f else null
                        // Num múltiplo encostado a um segundo, só se escreve o segundo.
                        val crowded = !second && (f % fps < 3 || f % fps > fps - 3)
                        if (label != null && !crowded) {
                            val text = measurer.measure(
                                AnnotatedString(label),
                                TextStyle(
                                    fontSize = 9.sp,
                                    color = if (second) colors.onSurface else colors.onSurfaceVariant
                                )
                            )
                            drawText(text, topLeft = Offset(x - text.size.width / 2f, 2.dp.toPx()))
                        }
                    }
                    // Cabeça do cursor, com o número do quadro
                    val px = state.frame * cw + cw / 2f
                    val head = measurer.measure(
                        AnnotatedString(state.frame.toString()),
                        TextStyle(fontSize = 10.sp, color = Color.White)
                    )
                    val hw = maxOf(head.size.width + 8.dp.toPx(), 20.dp.toPx())
                    val left = (px - hw / 2f).coerceIn(0f, maxOf(0f, size.width - hw))
                    drawRoundRect(
                        HEAD_COLOR,
                        topLeft = Offset(left, 1.dp.toPx()),
                        size = Size(hw, 17.dp.toPx()),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                    drawText(head, topLeft = Offset(left + (hw - head.size.width) / 2f, 2.dp.toPx()))
                    drawLine(HEAD_COLOR, Offset(px, 17.dp.toPx()), Offset(px, size.height), strokeWidth = 2.dp.toPx())
                }

                Box(Modifier.weight(1f).verticalScroll(down)) {
                    Canvas(
                        Modifier.width(contentWidth).height((ROW_DP * trackRows).dp)
                            .pointerInput(rows, frames, frameDp) {
                                detectTapGestures { pos ->
                                    val col = (pos.x / frameDp.dp.toPx()).toInt().coerceIn(0, frames - 1)
                                    val ri = (pos.y / ROW_DP.dp.toPx()).toInt()
                                    state.playing = false
                                    state.gotoFrame(col)
                                    val r = rows.getOrNull(ri)
                                    if (r != null) {
                                        if (r.isBone) state.selectedBone = r.id else state.setActive(r.id)
                                        val hasKey = state.animation.tracks.any { t ->
                                            t.ref.channel.isBone == r.isBone && t.ref.id == r.id &&
                                                t.keys.any { it.frame == col }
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
                        val cw = frameDp.dp.toPx()
                        val rh = ROW_DP.dp.toPx()
                        val a = state.animation
                        val fps = state.settings.fps
                        val lo = a.loopStart
                        val hi = if (a.loopEnd < 0) frames - 1 else a.loopEnd
                        val visible = visibleFrames(across.value, viewWidth, cw, frames)

                        // Faixas alternadas
                        for (i in 0 until trackRows) {
                            drawRect(
                                if (i % 2 == 0) colors.surfaceContainer else colors.background,
                                topLeft = Offset(0f, i * rh),
                                size = Size(size.width, rh)
                            )
                            drawLine(
                                colors.outlineVariant.copy(alpha = 0.5f),
                                Offset(0f, (i + 1) * rh),
                                Offset(size.width, (i + 1) * rh),
                                strokeWidth = 1f
                            )
                        }
                        // Grelha: linhas fortes a cada segundo
                        for (f in visible) {
                            if (f % fps == 0 || f % 5 == 0) {
                                drawLine(
                                    colors.outlineVariant.copy(alpha = if (f % fps == 0) 0.9f else 0.35f),
                                    Offset(f * cw + cw / 2f, 0f),
                                    Offset(f * cw + cw / 2f, size.height),
                                    strokeWidth = 1f
                                )
                            }
                        }
                        // Fora do ciclo fica escurecido
                        if (lo > 0) drawRect(Color(0x55000000), size = Size(lo * cw, size.height))
                        if (hi < frames - 1) {
                            drawRect(
                                Color(0x55000000),
                                topLeft = Offset((hi + 1) * cw, 0f),
                                size = Size(size.width - (hi + 1) * cw, size.height)
                            )
                        }

                        rows.forEachIndexed { i, r ->
                            val cy = i * rh + rh / 2f
                            val tint = if (r.isBone) BONE_COLOR else LAYER_COLOR
                            val keyed = HashMap<Int, Ease>()
                            for (t in a.tracks) {
                                if (t.ref.channel.isBone == r.isBone && t.ref.id == r.id) {
                                    for (k in t.keys) keyed.getOrPut(k.frame) { k.ease }
                                }
                            }
                            if (keyed.isEmpty()) return@forEachIndexed
                            // Barra que une a primeira à última chave
                            val from = keyed.keys.minOf { it }
                            val to = keyed.keys.maxOf { it }
                            if (to > from) {
                                drawRoundRect(
                                    tint.copy(alpha = 0.28f),
                                    topLeft = Offset(from * cw + cw / 2f, cy - 5.dp.toPx()),
                                    size = Size((to - from) * cw, 10.dp.toPx()),
                                    cornerRadius = CornerRadius(5.dp.toPx())
                                )
                            }
                            for ((f, ease) in keyed) {
                                val on = Cell(r.isBone, r.id, f) in selection
                                keyMark(Offset(f * cw + cw / 2f, cy), ease, if (on) PICK_COLOR else tint, on)
                            }
                        }
                        val px = state.frame * cw + cw / 2f
                        drawRect(
                            HEAD_COLOR.copy(alpha = 0.12f),
                            topLeft = Offset(state.frame * cw, 0f),
                            size = Size(cw, size.height)
                        )
                        drawLine(HEAD_COLOR, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }
    }
}

/** Só se desenham os quadros que estão à vista (o telemóvel agradece). */
private fun visibleFrames(scrolled: Int, width: Int, cw: Float, frames: Int): IntRange {
    val first = (scrolled / cw).toInt().coerceIn(0, frames - 1)
    val count = if (width > 0) (width / cw).toInt() + 3 else frames
    return first..minOf(frames - 1, first + count)
}

/** Losango: linear. Quadrado: step. Círculo: curvas suaves. */
private fun DrawScope.keyMark(c: Offset, ease: Ease, color: Color, selected: Boolean) {
    val d = 6.dp.toPx()
    val outline = if (selected) Color.White else Color(0xCC0B1326)
    val edge = Stroke((if (selected) 2.dp else 1.5.dp).toPx())
    when (ease) {
        Ease.LINEAR -> {
            val path = Path()
            path.moveTo(c.x, c.y - d * 1.2f)
            path.lineTo(c.x + d, c.y)
            path.lineTo(c.x, c.y + d * 1.2f)
            path.lineTo(c.x - d, c.y)
            path.close()
            drawPath(path, color)
            drawPath(path, outline, style = edge)
        }
        Ease.STEP -> {
            val corner = Offset(c.x - d * 0.85f, c.y - d * 0.85f)
            val box = Size(d * 1.7f, d * 1.7f)
            drawRect(color, topLeft = corner, size = box)
            drawRect(outline, topLeft = corner, size = box, style = edge)
        }
        else -> {
            drawCircle(color, radius = d, center = c)
            drawCircle(outline, radius = d, center = c, style = edge)
        }
    }
}

@Composable
private fun ZoomKey(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(colors.surfaceContainer)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 14.sp, color = if (enabled) colors.onSurface else colors.outlineVariant)
    }
}
