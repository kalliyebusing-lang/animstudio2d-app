package com.animstudio.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.rig.AnimEval
import com.animstudio.rig.AppMode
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

private enum class AnimTab(val label: String) {
    KEYS("Chaves"), VALUES("Valores"), GRAPH("Gráfico"), TIME("Tempo"), LAYERS("Camadas"), POSES("Poses")
}

@Composable
internal fun AnimateScreen(
    state: DrawingState,
    view: ViewTransform,
    tool: Tool,
    style: ShapeStyle,
    brushWidth: Float,
    sides: Int,
    notice: String,
    projectActions: List<Pair<String, () -> Unit>>,
    dark: Boolean,
    onTheme: () -> Unit,
    onMode: (AppMode) -> Unit,
    onColor: (Color) -> Unit,
    onExportImage: () -> Unit,
    onImport: (Boolean) -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNewText: () -> Unit,
    onNotice: (String) -> Unit
) {
    var tab by remember { mutableStateOf(AnimTab.KEYS) }
    // O painel começa fechado para a timeline e o palco terem mais espaço.
    var dockOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // 0 = folha de chaves escondida, 1 = normal, 2 = grande
    var sheetSize by remember { mutableIntStateOf(1) }
    var selection by remember { mutableStateOf<Set<Cell>>(emptySet()) }
    var clip by remember { mutableStateOf<List<Pair<ChannelRef, Key>>>(emptyList()) }
    val colors = MaterialTheme.colorScheme
    Playback(state)

    val anim = state.animation
    val bone = state.bones.firstOrNull { it.id == state.selectedBone }
    val layer = state.active
    val rows = state.bones
        .filter { b -> b.id == state.selectedBone || anim.tracks.any { it.ref.channel.isBone && it.ref.id == b.id } }
        .map { SheetRow(true, it.id, it.name) } +
        state.layers
            .filter { l -> l.id == state.activeId || anim.tracks.any { !it.ref.channel.isBone && it.ref.id == l.id } }
            .map { SheetRow(false, it.id, it.name) }

    fun seek(f: Int) {
        state.playing = false
        state.gotoFrame(f)
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        StudioTopBar(
            state = state,
            mode = AppMode.ANIMATE,
            menuOpen = menuOpen,
            onMenu = { menuOpen = !menuOpen },
            onMode = onMode,
            onExport = {
                menuOpen = false
                onExportImage()
            }
        )

        Row(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    // Atalhos (escondidos com a timeline grande, por falta de altura)
                    if (sheetSize != 2) Column(
                        Modifier.width(40.dp).fillMaxHeight().background(colors.surface).padding(vertical = 2.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val cell = Modifier.height(30.dp)
                        RailKey(Ico.POSE, tool == Tool.BONE_POSE, cell) {
                            tab = AnimTab.VALUES
                            dockOpen = true
                        }
                        RailKey(Ico.BONE_ADD, false, cell) {
                            if (bone != null) state.keyNow(true, bone.id) else onNotice("Toca num osso primeiro.")
                        }
                        RailKey(Ico.TIMELINE, false, cell) {
                            if (layer != null) state.keyNow(false, layer.id)
                        }
                        RailKey(Ico.ONION, state.onionSkin, cell) { state.onionSkin = !state.onionSkin }
                        RailKey(Ico.FIT, false, cell) { view.reset() }
                    }

                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        DrawingCanvas(
                            state = state,
                            view = view,
                            tool = tool,
                            style = style,
                            brushWidth = brushWidth,
                            sides = sides,
                            onPick = onColor,
                            onNotice = onNotice,
                            modifier = Modifier.fillMaxSize().clipToBounds()
                        )
                        Text(
                            "Quadro " + state.frame + " / " + state.maxFrame,
                            fontSize = 11.sp,
                            color = colors.onSurface,
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                                .clip(RoundedCornerShape(5.dp)).background(colors.surface)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        val message = if (state.rigNotice.isNotEmpty()) state.rigNotice else notice
                        if (message.isNotEmpty()) {
                            Text(
                                message,
                                fontSize = 11.sp,
                                color = colors.onSurface,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainerHigh)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (!dockOpen) {
                            Box(
                                Modifier.align(Alignment.CenterEnd)
                                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .clickable { dockOpen = true }
                                    .padding(horizontal = 10.dp, vertical = 16.dp)
                            ) { Text("‹", fontSize = 18.sp, color = colors.onSurface) }
                        }
                        if (menuOpen) {
                            Submenu("Menu", { menuOpen = false }) {
                                Grid(projectActions.map { (label, action) ->
                                    label to {
                                        menuOpen = false
                                        action()
                                    }
                                })
                                Grid(
                                    listOf(
                                        "Repor vista" to { view.reset() },
                                        (if (dark) "Tema claro" else "Tema escuro") to onTheme
                                    )
                                )
                            }
                        }
                    }
                }

                TransportBar(state, sheetSize, { seek(it) }) { sheetSize = (sheetSize + 1) % 3 }
                if (sheetSize > 0) {
                    DopeSheet(
                        state, rows, selection, { selection = it },
                        Modifier.fillMaxWidth().height(if (sheetSize == 1) 136.dp else 184.dp)
                    )
                }
            }

            // Painel do lado direito
            if (dockOpen && tab == AnimTab.LAYERS) {
                LayerDock(state, { dockOpen = false }, onRename, onEditText, onNotice, width = 214.dp) {
                    AnimTabs(tab) { tab = it }
                    Section("Acrescentar") {
                        Tiles(
                            TileItem("Imagem", Ico.IMAGE) { onImport(false) },
                            TileItem("Referência", Ico.REFERENCE) { onImport(true) },
                            TileItem("Texto", Ico.TEXT) { onNewText() }
                        )
                    }
                }
            } else if (dockOpen) {
                Column(
                    Modifier.width(if (tab == AnimTab.GRAPH) 280.dp else 214.dp)
                        .fillMaxHeight().background(colors.surface)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(Modifier.weight(1f)) { AnimTabs(tab) { tab = it } }
                        Chip("›") { dockOpen = false }
                    }
                    CompositionLocalProvider(LocalDock provides true) {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            if (tab == AnimTab.POSES) {
                                PosePanel(state)
                            } else {
                                Column(
                                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    when (tab) {
                                        AnimTab.KEYS -> KeysTab(
                                            state, selection, clip,
                                            onSelection = { selection = it },
                                            onClip = { clip = it }
                                        )
                                        AnimTab.VALUES -> ValuesTab(state)
                                        AnimTab.GRAPH -> GraphTab(state)
                                        AnimTab.TIME -> TimeTab(state)
                                        else -> {}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimTabs(current: AnimTab, onPick: (AnimTab) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        AnimTab.entries.forEach { t ->
            Chip(t.label, selected = t == current, plain = true) { onPick(t) }
        }
    }
}

// ---------- Barra de reprodução ----------

@Composable
private fun TransportBar(state: DrawingState, sheetSize: Int, seek: (Int) -> Unit, onSize: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val anim = state.animation
    val fps = state.settings.fps
    BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp).background(colors.surface)) {
    // Com o painel largo aberto há menos espaço: saem os botões de início e fim.
    val narrow = maxWidth < 380.dp
    Row(
        Modifier.fillMaxSize().padding(horizontal = if (narrow) 3.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (narrow) 3.dp else 5.dp)
    ) {
        // Grupo de reprodução
        Row(
            Modifier.clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerHigh)
                .padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!narrow) TransportKey(Transport.START) { seek(state.animation.loopStart) }
            TransportKey(Transport.PREVIOUS) { seek(state.frame - 1) }
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(colors.primary)
                    .clickable { state.playing = !state.playing },
                contentAlignment = Alignment.Center
            ) { Glyph(if (state.playing) Ico.PAUSE else Ico.PLAY, colors.onPrimary, 18.dp) }
            TransportKey(Transport.NEXT) { seek(state.frame + 1) }
            if (!narrow) TransportKey(Transport.END) { seek(state.maxFrame) }
        }
        // Contador
        Column(
            Modifier.width(if (narrow) 54.dp else 66.dp).clip(RoundedCornerShape(6.dp)).background(colors.background)
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                state.frame.toString().padStart(3, '0') + " / " + state.maxFrame,
                fontSize = 11.sp, color = colors.onSurface, maxLines = 1
            )
            Text(
                "%.2f".format(state.frame.toFloat() / fps) + " s",
                fontSize = 9.sp, color = colors.primary, maxLines = 1
            )
        }
        // Com a timeline escondida, este deslizante serve para percorrer os quadros.
        Box(Modifier.weight(1f)) {
            if (sheetSize == 0) {
                Slider(
                    value = state.frame.toFloat(),
                    onValueChange = { seek(it.toInt()) },
                    valueRange = 0f..state.maxFrame.coerceAtLeast(1).toFloat()
                )
            }
        }
        Chip("Auto", selected = state.autoKey) { state.autoKey = !state.autoKey }
        Chip("Loop", selected = anim.loop) { state.editAnimation(false) { it.copy(loop = !it.loop) } }
        Chip(
            when (sheetSize) {
                0 -> "▴"
                1 -> "▴▴"
                else -> "▾"
            }
        ) { onSize() }
    }
    }
}

private enum class Transport { START, PREVIOUS, NEXT, END }

@Composable
private fun TransportKey(kind: Transport, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(12.dp)) {
            val w = size.width
            val h = size.height
            val forward = kind == Transport.NEXT || kind == Transport.END
            val bar = kind == Transport.START || kind == Transport.END
            val tip = if (forward) w * 0.85f else w * 0.15f
            val base = if (forward) w * 0.15f else w * 0.85f
            val arrow = Path()
            arrow.moveTo(base, h * 0.1f)
            arrow.lineTo(tip, h * 0.5f)
            arrow.lineTo(base, h * 0.9f)
            arrow.close()
            drawPath(arrow, ink)
            if (bar) drawLine(ink, Offset(tip, h * 0.1f), Offset(tip, h * 0.9f), strokeWidth = 2.dp.toPx())
        }
    }
}

// ---------- Chaves e curvas ----------

@Composable
private fun KeysTab(
    state: DrawingState,
    selection: Set<Cell>,
    clip: List<Pair<ChannelRef, Key>>,
    onSelection: (Set<Cell>) -> Unit,
    onClip: (List<Pair<ChannelRef, Key>>) -> Unit
) {
    val bone = state.bones.firstOrNull { it.id == state.selectedBone }
    val layer = state.active
    val some = selection.isNotEmpty()

    fun shift(by: Int) {
        val moved = AnimEval.move(state.animation, selection, by, state.maxFrame)
        if (moved !== state.animation) {
            state.editAnimation(false) { moved }
            onSelection(selection.map { it.copy(frame = it.frame + by) }.toSet())
        }
    }

    Section("Criar chave no quadro " + state.frame) {
        Tiles(
            TileItem("Osso", Ico.BONE, enabled = bone != null) { if (bone != null) state.keyNow(true, bone.id) },
            TileItem("Camada", Ico.LAYERS, enabled = layer != null) {
                if (layer != null) state.keyNow(false, layer.id)
            }
        )
    }
    Section(if (some) "Selecionadas: " + selection.size else "Toca numa chave na timeline") {
        Tiles(
            TileItem("Mover -1", enabled = some) { shift(-1) },
            TileItem("Mover +1", enabled = some) { shift(1) },
            TileItem("Copiar", Ico.COPY, enabled = some) {
                onClip(AnimEval.copyKeys(state.animation, selection))
            },
            TileItem("Colar aqui", enabled = clip.isNotEmpty()) {
                state.editAnimation(false) { AnimEval.paste(it, clip, state.frame, state.maxFrame) }
            },
            TileItem("Duplicar", enabled = some) {
                val copy = AnimEval.copyKeys(state.animation, selection)
                val at = selection.maxOf { it.frame } + 1
                state.editAnimation(false) { AnimEval.paste(it, copy, at, state.maxFrame) }
            },
            TileItem("Apagar", Ico.TRASH, enabled = some) {
                state.editAnimation(false) { AnimEval.remove(it, selection) }
                onSelection(emptySet())
            }
        )
    }
    Section("Curva") {
        Ease.entries.chunked(2).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                line.forEach { e ->
                    CurveCard(e, some, Modifier.weight(1f)) {
                        state.editAnimation(false) { AnimEval.setEase(it, selection, e) }
                    }
                }
                if (line.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** Botão com o desenho da própria curva. */
@Composable
private fun CurveCard(ease: Ease, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val keys = remember(ease) { listOf(Key(0, 0f, ease), Key(40, 1f)) }
    Column(
        modifier.alpha(if (enabled) 1f else 0.5f).clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainerHigh).clickable(enabled = enabled, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            fun y(v: Float): Float = size.height * (1f - (v + 0.2f) / 1.5f)
            val path = Path()
            for (f in 0..40) {
                val x = size.width * f / 40f
                val v = AnimEval.value(keys, f)
                if (f == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
            }
            drawLine(colors.outlineVariant, Offset(0f, y(0f)), Offset(size.width, y(0f)))
            drawLine(colors.outlineVariant, Offset(0f, y(1f)), Offset(size.width, y(1f)))
            drawPath(path, colors.primary, style = Stroke(width = 2.dp.toPx()))
        }
        Text(ease.label, fontSize = 10.sp, color = colors.onSurface, maxLines = 1)
    }
}

// ---------- Valores ----------

@Composable
private fun ChannelValue(
    state: DrawingState,
    label: String,
    id: Int,
    channel: Channel,
    range: ClosedFloatingPointRange<Float>
) {
    val ref = ChannelRef(id, channel)
    val v = state.currentValue(ref)
    Labeled(
        label, "%.2f".format(v), v.coerceIn(range.start, range.endInclusive), range,
        onFinished = { state.endCoalesce() }
    ) {
        state.playing = false
        state.setValue(ref, it)
    }
}

/** Círculo do ângulo; continua a contar para além de uma volta (até 360 graus). */
@Composable
private fun ChannelDial(state: DrawingState, id: Int, channel: Channel) {
    val ref = ChannelRef(id, channel)
    val v = state.currentValue(ref)
    fun set(value: Float) {
        state.playing = false
        state.setValue(ref, value.coerceIn(-360f, 360f))
    }
    AngleDial(
        v,
        { a ->
            var next = a + 360f * ((state.currentValue(ref) - a) / 360f).roundToInt()
            if (next > 360f) next -= 360f
            if (next < -360f) next += 360f
            set(next)
        }
    ) { state.endCoalesce() }
    Tiles(
        TileItem("-15°") {
            set(v - 15f)
            state.endCoalesce()
        },
        TileItem("0°") {
            set(0f)
            state.endCoalesce()
        },
        TileItem("+15°") {
            set(v + 15f)
            state.endCoalesce()
        },
        columns = 3
    )
}

@Composable
private fun ChannelPad(state: DrawingState, id: Int, cx: Channel, cy: Channel, range: Float) {
    val rx = ChannelRef(id, cx)
    val ry = ChannelRef(id, cy)
    val x = state.currentValue(rx)
    val y = state.currentValue(ry)
    Text(
        "Posição  X " + x.toInt() + "   Y " + y.toInt(),
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    PositionPad(
        x, y, range,
        onChange = { nx, ny ->
            state.playing = false
            state.setValue(rx, nx)
            state.setValue(ry, ny)
        }
    ) { state.endCoalesce() }
}

@Composable
private fun ValuesTab(state: DrawingState) {
    val bone = state.bones.firstOrNull { it.id == state.selectedBone }
    val layer = state.active

    if (bone != null) {
        Section("Osso: " + bone.name) {
            ChannelDial(state, bone.id, Channel.ANGLE)
            ChannelPad(state, bone.id, Channel.X, Channel.Y, 600f)
            ChannelValue(state, "Escala", bone.id, Channel.SCALE, 0.1f..3f)
            if (bone.chainId != 0) ChannelValue(state, "Bendy", bone.id, Channel.BENDY, 0f..1f)
        }
    } else {
        Text("Toca num osso para animar os seus valores.", fontSize = 11.sp)
    }
    if (layer != null) {
        Section("Camada: " + layer.name) {
            val ref = ChannelRef(layer.id, Channel.VISIBLE)
            val visible = state.currentValue(ref) >= 0.5f
            Toggle("Visível", visible) {
                state.setValue(ref, if (visible) 0f else 1f)
                state.endCoalesce()
            }
            ChannelPad(state, layer.id, Channel.TX, Channel.TY, 1280f)
            ChannelValue(state, "Escala", layer.id, Channel.LSCALE, 0.1f..4f)
            ChannelValue(state, "Opacidade", layer.id, Channel.OPACITY, 0f..1f)
            Text("Rotação", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChannelDial(state, layer.id, Channel.ROTATION)
        }
    }
}

// ---------- Gráfico ----------

@Composable
private fun GraphTab(state: DrawingState) {
    var ofBone by remember { mutableStateOf(true) }
    val bone = state.bones.firstOrNull { it.id == state.selectedBone }
    val layer = state.active

    Tiles(
        TileItem("Osso", Ico.BONE, selected = ofBone) { ofBone = true },
        TileItem("Camada", Ico.LAYERS, selected = !ofBone) { ofBone = false }
    )
    Section("") {
        if (ofBone && bone != null) {
            GraphEditor(state, true, bone.id)
        } else if (!ofBone && layer != null) {
            GraphEditor(state, false, layer.id)
        } else {
            Text("Toca num osso para ver o gráfico.", fontSize = 11.sp)
        }
    }
}

// ---------- Tempo ----------

@Composable
private fun TimeTab(state: DrawingState) {
    val anim = state.animation
    val fps = state.settings.fps
    val seconds = (state.settings.durationFrames / fps).coerceAtLeast(1)

    Section("Quadros por segundo") {
        TileList(
            listOf(12, 24, 30, 60).map { f ->
                TileItem(f.toString(), selected = fps == f) {
                    state.playing = false
                    state.updateSettings(state.settings.copy(fps = f, durationFrames = seconds * f))
                }
            },
            columns = 4
        )
    }
    Section("Duração") {
        Stepper("Segundos", seconds, seconds > 1, seconds < 60) {
            state.updateSettings(state.settings.copy(durationFrames = it * fps))
            state.gotoFrame(state.frame)
        }
    }
    Section("Ciclo: " + anim.loopStart + " a " + (if (anim.loopEnd < 0) state.maxFrame else anim.loopEnd)) {
        Toggle("Repetir (loop)", anim.loop) { state.editAnimation(false) { it.copy(loop = !it.loop) } }
        Tiles(
            TileItem("Começa aqui") {
                state.editAnimation(false) {
                    it.copy(loopStart = state.frame, loopEnd = if (it.loopEnd < state.frame) -1 else it.loopEnd)
                }
            },
            TileItem("Acaba aqui") {
                state.editAnimation(false) {
                    it.copy(loopEnd = state.frame, loopStart = minOf(it.loopStart, state.frame))
                }
            }
        )
    }
    Section("Ajudas") {
        Toggle("Auto-key", state.autoKey) { state.autoKey = !state.autoKey }
        Toggle("Onion skin", state.onionSkin) { state.onionSkin = !state.onionSkin }
        if (state.onionSkin) {
            Stepper("Passo", state.onionStep, state.onionStep > 1, state.onionStep < 10) { state.onionStep = it }
        }
    }
}
