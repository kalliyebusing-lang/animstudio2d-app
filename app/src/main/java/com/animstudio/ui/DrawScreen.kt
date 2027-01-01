package com.animstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.LayerType
import com.animstudio.engine.NO_PARENT
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.rig.AppMode

internal enum class ColorTarget { CONTORNO, PREENCHIMENTO, COR2 }

/** Ferramenta e estilo de desenho, partilhados com o resto da app. */
internal class DrawUi {
    var tool by mutableStateOf(Tool.PENCIL)
    var strokeColor by mutableStateOf(Color.Black)
    var fillColor by mutableStateOf(Color(0xFF1E88E5))
    var fillColor2 by mutableStateOf(Color(0xFFFDD835))
    var fillMode by mutableStateOf(FillMode.NONE)
    var hasStroke by mutableStateOf(true)
    var width by mutableFloatStateOf(6f)
    var opacity by mutableFloatStateOf(1f)
    var sides by mutableIntStateOf(5)
    var brush by mutableIntStateOf(0)
    var colorTarget by mutableStateOf(ColorTarget.CONTORNO)
}

private enum class Popup { NONE, MENU, TOOL, COLOR }

private val swatches = listOf(
    Color.Black, Color.White, Color(0xFF2563EB), Color(0xFFEF4444), Color(0xFF10B981),
    Color(0xFFF59E0B), Color(0xFFFDD835), Color(0xFF8E24AA), Color(0xFF6D4C41)
)

private val gradients = listOf(
    Color(0xFF2563EB) to Color(0xFF38BDF8),
    Color(0xFFF59E0B) to Color(0xFFEC4899),
    Color(0xFF131B2E) to Color(0xFF2563EB)
)

private val shapeTools = listOf(
    Triple(Tool.LINE, "Linha", Ico.LINE),
    Triple(Tool.RECT, "Retângulo", Ico.RECT),
    Triple(Tool.ELLIPSE, "Elipse", Ico.ELLIPSE),
    Triple(Tool.POLYGON, "Polígono", Ico.POLYGON),
    Triple(Tool.STAR, "Estrela", Ico.STAR)
)

private fun toolTitle(t: Tool): String = when (t) {
    Tool.PENCIL -> "Lápis"
    Tool.ERASER -> "Borracha"
    Tool.BUCKET -> "Balde"
    Tool.PICK -> "Conta-gotas"
    Tool.PEN -> "Caneta"
    Tool.EDIT -> "Editar"
    Tool.MOVE -> "Mover"
    else -> "Formas"
}

@Composable
internal fun DrawScreen(
    state: DrawingState,
    view: ViewTransform,
    ui: DrawUi,
    style: ShapeStyle,
    hint: String,
    recentColors: List<Color>,
    projectActions: List<Pair<String, () -> Unit>>,
    dark: Boolean,
    onTheme: () -> Unit,
    onMode: (AppMode) -> Unit,
    onSelectTool: (Tool) -> Unit,
    onColor: (Color, Boolean) -> Unit,
    onExportImage: () -> Unit,
    onImport: (Boolean) -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNewText: () -> Unit,
    onNotice: (String) -> Unit
) {
    var popup by remember { mutableStateOf(Popup.NONE) }
    var layersOpen by remember { mutableStateOf(false) }
    var lastShape by remember { mutableStateOf(Tool.RECT) }
    val tool = ui.tool
    val colors = MaterialTheme.colorScheme

    fun pick(t: Tool) {
        if (ui.tool == t && popup == Popup.TOOL) {
            popup = Popup.NONE
        } else {
            onSelectTool(t)
            popup = Popup.TOOL
        }
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        StudioTopBar(
            state = state,
            mode = AppMode.DRAW,
            menuOpen = popup == Popup.MENU,
            onMenu = { popup = if (popup == Popup.MENU) Popup.NONE else Popup.MENU },
            onMode = onMode,
            onExport = {
                popup = Popup.NONE
                onExportImage()
            }
        )

        Row(Modifier.fillMaxWidth().weight(1f)) {
            // Barra de ferramentas
            Column(
                Modifier.width(40.dp).fillMaxHeight().background(colors.surface).padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val cell = Modifier.weight(1f)
                Box(
                    cell.width(32.dp).clickable {
                        popup = if (popup == Popup.COLOR) Popup.NONE else Popup.COLOR
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(18.dp).clip(CircleShape).background(ui.strokeColor)
                            .border(1.dp, colors.onSurface, CircleShape)
                    )
                }
                RailKey(Ico.PENCIL, tool == Tool.PENCIL, cell) { pick(Tool.PENCIL) }
                RailKey(Ico.ERASER, tool == Tool.ERASER, cell) { pick(Tool.ERASER) }
                RailKey(Ico.BUCKET, tool == Tool.BUCKET, cell) { pick(Tool.BUCKET) }
                RailKey(Ico.DROPPER, tool == Tool.PICK, cell) { pick(Tool.PICK) }
                RailKey(Ico.PEN, tool == Tool.PEN, cell) { pick(Tool.PEN) }
                RailKey(Ico.POINTS, tool == Tool.EDIT, cell) { pick(Tool.EDIT) }
                val isShape = shapeTools.any { it.first == tool }
                RailKey(Ico.POLYGON, isShape, cell) { pick(if (isShape) tool else lastShape) }
                RailKey(Ico.MOVE, tool == Tool.MOVE, cell) { pick(Tool.MOVE) }
            }

            // Palco, com os submenus ao lado das ferramentas
            Box(Modifier.weight(1f).fillMaxHeight()) {
                DrawingCanvas(
                    state = state,
                    view = view,
                    tool = tool,
                    style = style,
                    brushWidth = ui.width,
                    sides = ui.sides,
                    onPick = { c -> onColor(c, true) },
                    onNotice = onNotice,
                    modifier = Modifier.fillMaxSize().clipToBounds()
                )
                if (hint.isNotEmpty()) {
                    Text(
                        hint,
                        fontSize = 11.sp,
                        color = colors.onSurface,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                            .clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainerHigh)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                when (popup) {
                    Popup.MENU -> Submenu("Menu", { popup = Popup.NONE }) {
                        Grid(projectActions.map { (label, action) ->
                            label to { popup = Popup.NONE; action() }
                        })
                        Grid(
                            listOf(
                                "Limpar camada" to { state.clearActiveLayer() },
                                "Repor vista" to { view.reset() },
                                (if (dark) "Tema claro" else "Tema escuro") to onTheme
                            )
                        )
                    }
                    Popup.TOOL -> Submenu(toolTitle(tool), { popup = Popup.NONE }) {
                        ToolOptions(state, ui, style, onSelectTool = { t ->
                            lastShape = t
                            onSelectTool(t)
                        })
                    }
                    Popup.COLOR -> Submenu("Cores e gradiente", { popup = Popup.NONE }) {
                        ColorPanel(ui, onColor)
                    }
                    Popup.NONE -> {}
                }
            }

            if (layersOpen) {
                LayerDock(state, { layersOpen = false }, onRename, onEditText, onNotice)
            }
        }

        // Faixa inferior: cores (com o painel de cores aberto) ou camadas e atalhos
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(colors.surface).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (popup == Popup.COLOR) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Chip("Cores", selected = true) { popup = Popup.NONE }
                    (swatches + recentColors).forEach { c -> Swatch(c) { onColor(c, false) } }
                    Text("Gradiente", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    gradients.forEach { (a, b) ->
                        Box(
                            Modifier.size(width = 30.dp, height = 20.dp).clip(RoundedCornerShape(4.dp))
                                .background(Brush.horizontalGradient(listOf(a, b)))
                                .clickable {
                                    ui.fillColor = a
                                    ui.fillColor2 = b
                                    ui.fillMode = FillMode.GRADIENT
                                }
                        )
                    }
                }
                Chip("Sólido", selected = ui.fillMode == FillMode.SOLID) { ui.fillMode = FillMode.SOLID }
            } else {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.displayList().forEach { (l, _) ->
                        val active = l.id == state.activeId
                        Box(
                            Modifier.size(width = 58.dp, height = 44.dp).clip(RoundedCornerShape(7.dp))
                                .background(if (l.visible) Color(0xFFFFFFFF) else Color(0xFF9AA0B5))
                                .border(
                                    if (active) 3.dp else 1.dp,
                                    if (active) colors.primary else colors.outlineVariant,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    if (active) layersOpen = !layersOpen else state.setActive(l.id)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "C" + (state.layers.indexOfFirst { it.id == l.id } + 1),
                                fontSize = 16.sp,
                                color = Color(0xFF131B2E)
                            )
                        }
                    }
                    IconKey(Ico.PLUS, side = 44.dp) {
                        if (!state.addLayer(LayerType.VECTOR)) onNotice("Limite de camadas atingido.")
                    }
                    IconKey(Ico.LAYERS, selected = layersOpen, side = 44.dp) { layersOpen = !layersOpen }
                }
                Shortcut(Ico.IMAGE, "Importar imagem") { onImport(false) }
                Shortcut(Ico.REFERENCE, "Referência") { onImport(true) }
                Shortcut(Ico.TEXT, "Texto") { onNewText() }
            }
        }
    }
}

@Composable
private fun ToolOptions(
    state: DrawingState,
    ui: DrawUi,
    style: ShapeStyle,
    onSelectTool: (Tool) -> Unit
) {
    when (ui.tool) {
        Tool.PENCIL -> {
            Grid(
                listOf("Redondo", "Quadrado", "Pontilhado").mapIndexed { i, name ->
                    name to { ui.brush = i }
                },
                selected = ui.brush
            )
            SizeSlider(ui)
            OpacitySlider(ui)
        }
        Tool.ERASER -> SizeSlider(ui)
        Tool.BUCKET -> {
            Note("Toca numa zona fechada para a preencher.")
            FillChoice(ui)
            OpacitySlider(ui)
        }
        Tool.PICK -> {
            Note("Toca no palco para copiar a cor para:")
            TargetChoice(ui)
        }
        Tool.PEN -> {
            Grid(
                listOf(
                    "Concluir" to { state.commitPen(false, style) },
                    "Fechar" to { state.commitPen(true, style) },
                    "Cancelar" to { state.cancelPen() }
                )
            )
            SizeSlider(ui)
            OpacitySlider(ui)
            StrokeChoice(ui)
            FillChoice(ui)
        }
        Tool.EDIT -> {
            Note("Toca numa forma para a selecionar e arrasta os pontos.")
            val shape = state.selected >= 0
            val node = state.selectedNode >= 0
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Chip("Aplicar estilo", enabled = shape, modifier = Modifier.weight(1f)) {
                    state.applyStyleToSelected(style)
                }
                Chip("Eliminar", enabled = shape, modifier = Modifier.weight(1f)) { state.deleteSelected() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Chip("+ Ponto", enabled = node, modifier = Modifier.weight(1f)) { state.addNodeAfterSelected() }
                Chip("- Ponto", enabled = node, modifier = Modifier.weight(1f)) { state.removeSelectedNode() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Chip("Suavizar", enabled = node, modifier = Modifier.weight(1f)) { state.smoothSelectedNode() }
                Chip("Canto", enabled = node, modifier = Modifier.weight(1f)) { state.cornerSelectedNode() }
            }
            Chip("Abrir/Fechar", enabled = shape, modifier = Modifier.fillMaxWidth()) {
                state.toggleClosedSelected()
            }
            SizeSlider(ui)
            OpacitySlider(ui)
        }
        Tool.MOVE -> Note("Arrasta no palco para mover a camada ativa.")
        else -> {
            shapeTools.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEach { (t, name, _) ->
                        Chip(name, selected = ui.tool == t, modifier = Modifier.weight(1f)) { onSelectTool(t) }
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
            if (ui.tool == Tool.POLYGON || ui.tool == Tool.STAR) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        (if (ui.tool == Tool.STAR) "Pontas: " else "Lados: ") + ui.sides,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Chip("-", enabled = ui.sides > 3) { ui.sides -= 1 }
                    Chip("+", enabled = ui.sides < 12) { ui.sides += 1 }
                }
            }
            SizeSlider(ui)
            OpacitySlider(ui)
            StrokeChoice(ui)
            FillChoice(ui)
        }
    }
}

@Composable
private fun ColorPanel(ui: DrawUi, onColor: (Color, Boolean) -> Unit) {
    val target = when (ui.colorTarget) {
        ColorTarget.CONTORNO -> ui.strokeColor
        ColorTarget.PREENCHIMENTO -> ui.fillColor
        ColorTarget.COR2 -> ui.fillColor2
    }
    var h by remember { mutableFloatStateOf(0f) }
    var s by remember { mutableFloatStateOf(0f) }
    var v by remember { mutableFloatStateOf(0f) }
    var emitted by remember { mutableStateOf<Color?>(null) }
    val send by rememberUpdatedState(onColor)

    LaunchedEffect(target) {
        if (target != emitted) {
            val a = FloatArray(3)
            android.graphics.Color.colorToHSV(target.toArgb(), a)
            h = a[0]
            s = a[1]
            v = a[2]
            emitted = target
        }
    }

    fun current(): Color = Color.hsv(h.coerceIn(0f, 359.9f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    fun emit(save: Boolean) {
        val c = current()
        emitted = c
        send(c, save)
    }

    TargetChoice(ui)
    // Saturação (horizontal) e brilho (vertical)
    Canvas(
        Modifier.fillMaxWidth().height(80.dp).pointerInput(Unit) {
            awaitEachGesture {
                fun apply(p: Offset) {
                    s = (p.x / size.width).coerceIn(0f, 1f)
                    v = 1f - (p.y / size.height).coerceIn(0f, 1f)
                    emit(false)
                }
                val down = awaitFirstDown()
                down.consume()
                apply(down.position)
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach {
                        if (it.pressed) {
                            apply(it.position)
                            it.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
                emit(true)
            }
        }
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h.coerceIn(0f, 359.9f), 1f, 1f))))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        drawCircle(
            Color.White,
            radius = 6.dp.toPx(),
            center = Offset(s * size.width, (1f - v) * size.height),
            style = Stroke(2.dp.toPx())
        )
    }
    // Matiz
    Canvas(
        Modifier.fillMaxWidth().height(18.dp).pointerInput(Unit) {
            awaitEachGesture {
                fun apply(p: Offset) {
                    h = (p.x / size.width).coerceIn(0f, 1f) * 359.9f
                    emit(false)
                }
                val down = awaitFirstDown()
                down.consume()
                apply(down.position)
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach {
                        if (it.pressed) {
                            apply(it.position)
                            it.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
                emit(true)
            }
        }
    ) {
        drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 59.9f, 1f, 1f) }))
        drawCircle(
            Color.White,
            radius = 7.dp.toPx(),
            center = Offset(h / 359.9f * size.width, size.height / 2f),
            style = Stroke(2.dp.toPx())
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(width = 24.dp, height = 16.dp).background(target))
        Text(String.format("#%06X", 0xFFFFFF and target.toArgb()), fontSize = 12.sp)
    }
    StrokeChoice(ui)
    FillChoice(ui)
}

@Composable
private fun TargetChoice(ui: DrawUi) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Chip("Contorno", selected = ui.colorTarget == ColorTarget.CONTORNO, modifier = Modifier.weight(1f)) {
                ui.colorTarget = ColorTarget.CONTORNO
            }
            Chip("Cor 2", selected = ui.colorTarget == ColorTarget.COR2, modifier = Modifier.weight(1f)) {
                ui.colorTarget = ColorTarget.COR2
            }
        }
        Chip(
            "Preenchimento",
            selected = ui.colorTarget == ColorTarget.PREENCHIMENTO,
            modifier = Modifier.fillMaxWidth()
        ) { ui.colorTarget = ColorTarget.PREENCHIMENTO }
    }
}

@Composable
private fun StrokeChoice(ui: DrawUi) {
    Chip(if (ui.hasStroke) "Contorno: sim" else "Contorno: não", modifier = Modifier.fillMaxWidth()) {
        ui.hasStroke = !ui.hasStroke
    }
}

@Composable
private fun FillChoice(ui: DrawUi) {
    val name = when (ui.fillMode) {
        FillMode.NONE -> "nenhum"
        FillMode.SOLID -> "sólido"
        FillMode.GRADIENT -> "gradiente"
    }
    Chip("Preench.: $name", modifier = Modifier.fillMaxWidth()) {
        ui.fillMode = FillMode.entries[(ui.fillMode.ordinal + 1) % FillMode.entries.size]
    }
}

@Composable
private fun SizeSlider(ui: DrawUi) {
    Labeled("Tamanho", ui.width.toInt().toString() + " px", ui.width, 1f..40f) { ui.width = it }
}

@Composable
private fun OpacitySlider(ui: DrawUi) {
    Labeled("Opacidade", (ui.opacity * 100).toInt().toString() + "%", ui.opacity, 0.05f..1f) { ui.opacity = it }
}

@Composable
private fun LayerDock(
    state: DrawingState,
    onClose: () -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNotice: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val a = state.active
    val limit = "Limite de camadas atingido."
    Column(
        Modifier.width(176.dp).fillMaxHeight().background(colors.surface)
            .verticalScroll(rememberScrollState()).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Camadas ${state.layers.size}/20", fontSize = 13.sp, modifier = Modifier.weight(1f))
            Chip("›") { onClose() }
        }
        state.displayList().forEach { (l, depth) ->
            val active = l.id == state.activeId
            Row(
                Modifier.fillMaxWidth().padding(start = (10 * depth).dp).clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, if (active) colors.primary else Color.Transparent, RoundedCornerShape(6.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    l.name,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { state.setActive(l.id) }
                        .padding(horizontal = 6.dp, vertical = 9.dp)
                )
                Box(Modifier.clickable { state.toggleVisible(l.id) }.padding(3.dp)) {
                    Glyph(Ico.EYE, if (l.visible) colors.onSurface else colors.outlineVariant)
                }
                Box(Modifier.clickable { state.toggleLocked(l.id) }.padding(3.dp)) {
                    Glyph(Ico.LOCK, if (l.locked) colors.error else colors.outlineVariant)
                }
            }
        }
        if (a != null) {
            Labeled(
                "Opacidade", (a.opacity * 100).toInt().toString() + "%", a.opacity, 0f..1f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(opacity = v) } }
        }
        Grid(
            listOf(
                "Duplicar" to { if (!state.duplicateActive()) onNotice(limit) },
                "Renomear" to { onRename() },
                "Baixar" to { state.moveActive(false) },
                "Subir" to { state.moveActive(true) },
                "+ Grupo" to { if (!state.addLayer(LayerType.GROUP)) onNotice(limit) }
            )
        )
        if (a != null && a.type != LayerType.GROUP && a.parentId == NO_PARENT) {
            Chip("Agrupar", modifier = Modifier.fillMaxWidth()) {
                if (!state.groupActive()) onNotice(limit)
            }
        }
        if (a != null && (a.type == LayerType.GROUP || a.parentId != NO_PARENT)) {
            Chip("Desagrupar", modifier = Modifier.fillMaxWidth()) { state.ungroupActive() }
        }
        if (a != null && a.type == LayerType.TEXT) {
            Chip("Editar texto", modifier = Modifier.fillMaxWidth()) { onEditText() }
        }
        Chip("Eliminar", enabled = a != null, modifier = Modifier.fillMaxWidth()) { state.deleteActive() }
        if (a != null) {
            Labeled(
                "Rotação", a.rotation.toInt().toString() + "°", a.rotation, -180f..180f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(rotation = v) } }
            Labeled(
                "Escala", "%.2f".format(a.scale), a.scale, 0.1f..4f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(scale = v) } }
        }
    }
}

// ---------- Peças ----------

@Composable
internal fun StudioTopBar(
    state: DrawingState,
    mode: AppMode,
    menuOpen: Boolean,
    onMenu: () -> Unit,
    onMode: (AppMode) -> Unit,
    onExport: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val free = state.recording == null
    Row(
        Modifier.fillMaxWidth().height(36.dp).background(colors.surface).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconKey(Ico.MENU, selected = menuOpen) { onMenu() }
        Row(Modifier.clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainer).padding(2.dp)) {
            Chip("Desenhar", selected = mode == AppMode.DRAW, plain = true) { onMode(AppMode.DRAW) }
            Chip("Rig", selected = mode == AppMode.RIG, plain = true) { onMode(AppMode.RIG) }
            Chip("Animar", selected = mode == AppMode.ANIMATE, plain = true) { onMode(AppMode.ANIMATE) }
        }
        Text(
            state.projectName + (if (state.dirty) " *" else ""),
            fontSize = 11.sp,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
        )
        IconKey(Ico.UNDO, enabled = state.canUndo && free) { state.undo() }
        IconKey(Ico.REDO, enabled = state.canRedo && free) { state.redo() }
        Row(
            Modifier.height(28.dp).clip(RoundedCornerShape(6.dp)).background(colors.primary)
                .clickable { onExport() }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Glyph(Ico.EXPORT, colors.onPrimary)
            Text("Exportar", fontSize = 12.sp, color = colors.onPrimary)
        }
    }
}

@Composable
internal fun Submenu(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // O Surface impede que os toques passem para o palco.
    Surface(
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 6.dp,
        modifier = Modifier.padding(4.dp).width(200.dp)
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    "✕",
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { onClose() }.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) { content() }
        }
    }
}

@Composable
internal fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    plain: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val back = when {
        selected -> colors.primary
        plain -> Color.Transparent
        else -> colors.surfaceContainer
    }
    Box(
        modifier.height(28.dp).alpha(if (enabled) 1f else 0.35f).clip(RoundedCornerShape(5.dp))
            .background(back).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            maxLines = 1,
            color = if (selected) colors.onPrimary else colors.onSurface
        )
    }
}

/** Botões em duas colunas. */
@Composable
internal fun Grid(items: List<Pair<String, () -> Unit>>, selected: Int = -1) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEachIndexed { col, (label, action) ->
                    Chip(
                        label,
                        selected = row * 2 + col == selected,
                        modifier = Modifier.weight(1f),
                        onClick = action
                    )
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun IconKey(
    icon: Ico,
    selected: Boolean = false,
    enabled: Boolean = true,
    side: Dp = 28.dp,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(side).alpha(if (enabled) 1f else 0.35f).clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.primary else colors.surfaceContainer)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Glyph(icon, if (selected) colors.onPrimary else colors.onSurface)
    }
}

@Composable
internal fun RailKey(icon: Ico, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.width(32.dp).padding(vertical = 1.dp).clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.primary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Glyph(icon, if (selected) colors.onPrimary else colors.onSurfaceVariant)
    }
}

@Composable
internal fun Shortcut(icon: Ico, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainer)
            .clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Glyph(icon, colors.onSurface)
        Text(label, fontSize = 12.sp, color = colors.onSurface)
    }
}

@Composable
private fun Swatch(color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(color)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
    )
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Labeled(
    label: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onFinished: () -> Unit = {},
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row {
            Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(display, fontSize = 12.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}
