package com.animstudio.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.io.ImageLoader
import com.animstudio.io.ProjectStore
import com.animstudio.rig.AppMode
import com.animstudio.rig.PendingAction
import com.animstudio.rig.cancelAction
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread

private enum class ColorTarget { CONTORNO, PREENCHIMENTO, COR2 }

private enum class Panel { NONE, COLOR, BRUSH, LAYERS, PROJECT, RIG, TIMELINE, POSES }

private class RailItem(val label: String, val icon: Ico, val selected: Boolean, val onClick: () -> Unit)

private val palette = listOf(
    Color.Black, Color.White, Color(0xFF9E9E9E), Color(0xFF546E7A), Color(0xFF1565C0),
    Color(0xFF1E88E5), Color(0xFF90CAF9), Color(0xFF26C6DA), Color(0xFF00897B),
    Color(0xFF43A047), Color(0xFFFDD835), Color(0xFFFB8C00), Color(0xFFE53935),
    Color(0xFFEC407A), Color(0xFF8E24AA), Color(0xFF5D4037), Color(0xFFA1887F), Color(0xFFFFCCA8)
)

private val drawTools = listOf(
    Triple(Tool.PENCIL, "Lápis", Ico.PENCIL),
    Triple(Tool.ERASER, "Borracha", Ico.ERASER),
    Triple(Tool.BUCKET, "Balde", Ico.BUCKET),
    Triple(Tool.PICK, "Captar", Ico.DROPPER),
    Triple(Tool.PEN, "Caneta", Ico.PEN),
    Triple(Tool.EDIT, "Editar", Ico.CURSOR),
    Triple(Tool.LINE, "Linha", Ico.LINE),
    Triple(Tool.RECT, "Retâng.", Ico.RECT),
    Triple(Tool.ELLIPSE, "Elipse", Ico.ELLIPSE),
    Triple(Tool.POLYGON, "Polígono", Ico.POLYGON),
    Triple(Tool.STAR, "Estrela", Ico.STAR),
    Triple(Tool.MOVE, "Mover", Ico.MOVE)
)

private fun rigIcon(t: Tool): Ico = when (t) {
    Tool.BONE_CREATE -> Ico.BONE_ADD
    Tool.BONE_EDIT -> Ico.BONE
    Tool.BONE_POSE -> Ico.POSE
    Tool.MESH_MOVE -> Ico.GRID
    Tool.MESH_PAINT -> Ico.BRUSH
    Tool.PT_EDIT -> Ico.POINTS
    else -> Ico.CHAIN
}

private val darkScheme = darkColorScheme(
    primary = Color(0xFF1E6BFF), onPrimary = Color.White,
    primaryContainer = Color(0xFF17335F), onPrimaryContainer = Color(0xFFE6EEFF),
    background = Color(0xFF0A0F2A), onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF10163A), onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF1B2352), onSurfaceVariant = Color(0xFFB8C1D6),
    outline = Color(0xFF343F7A)
)

private val lightScheme = lightColorScheme(primary = Color(0xFF1F66E5))

@Composable
fun AnimStudioApp() {
    var dark by remember { mutableStateOf(true) }
    val state = remember { DrawingState() }
    val view = remember { ViewTransform() }
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val auto = remember { IntArray(1) { -2 } }

    var tool by remember { mutableStateOf(Tool.PENCIL) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var strokeColor by remember { mutableStateOf(Color.Black) }
    var fillColor by remember { mutableStateOf(Color(0xFF1E88E5)) }
    var fillColor2 by remember { mutableStateOf(Color(0xFFFDD835)) }
    var fillMode by remember { mutableStateOf(FillMode.NONE) }
    var hasStroke by remember { mutableStateOf(true) }
    var width by remember { mutableFloatStateOf(6f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var sides by remember { mutableIntStateOf(5) }
    var brush by remember { mutableIntStateOf(0) }
    var colorTarget by remember { mutableStateOf(ColorTarget.CONTORNO) }
    var notice by remember { mutableStateOf("") }
    var dialogMode by remember { mutableIntStateOf(0) }
    var dialogText by remember { mutableStateOf("") }
    var importAsReference by remember { mutableStateOf(false) }
    var showOpen by remember { mutableStateOf(false) }
    var showStage by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var showTop by remember { mutableStateOf(true) }
    var showRail by remember { mutableStateOf(true) }
    var showBar by remember { mutableStateOf(true) }
    var showProps by remember { mutableStateOf(false) }
    var projectFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var recoverOffer by remember { mutableStateOf(ProjectStore.autosaveFile(context).exists()) }
    val recentColors = remember { mutableStateListOf<Color>() }

    fun guard(action: () -> Unit) {
        if (state.dirty) pending = action else action()
    }

    fun saveProject(rawName: String) {
        val name = ProjectStore.safeName(rawName)
        val file = ProjectStore.fileFor(context, name)
        val doc = state.snapshotDocument()
        val bytes = state.imageBytesCopy()
        val rev = state.revision
        state.projectName = name
        thread {
            try {
                ProjectStore.write(file, name, doc, bytes)
                mainHandler.post {
                    state.savedRevision = rev
                    ProjectStore.autosaveFile(context).delete()
                    notice = "Projeto guardado: " + name
                }
            } catch (e: Exception) {
                mainHandler.post { notice = "Erro ao guardar o projeto." }
            }
        }
    }

    fun openProject(file: File, clean: Boolean) {
        thread {
            try {
                val loaded = ProjectStore.read(file)
                mainHandler.post {
                    state.loadDocument(loaded.doc, loaded.images, loaded.bytes, loaded.name, clean)
                    view.reset()
                    if (clean) ProjectStore.autosaveFile(context).delete()
                    notice = "Projeto aberto: " + loaded.name
                }
            } catch (e: Exception) {
                mainHandler.post { notice = "Não foi possível abrir o projeto." }
            }
        }
    }

    fun autosave(sync: Boolean) {
        if (!state.dirty || state.revision == auto[0]) return
        val doc = state.snapshotDocument()
        val bytes = state.imageBytesCopy()
        val rev = state.revision
        val name = state.projectName
        val file = ProjectStore.autosaveFile(context)
        val job = {
            try {
                ProjectStore.write(file, name, doc, bytes)
                auto[0] = rev
            } catch (e: Exception) {
            }
        }
        if (sync) job() else thread { job() }
    }

    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                autosave(false)
                handler.postDelayed(this, 15000L)
            }
        }
        handler.postDelayed(tick, 15000L)
        AppHooks.onStop = { autosave(true) }
        onDispose {
            handler.removeCallbacks(tick)
            AppHooks.onStop = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val asRef = importAsReference
            thread {
                val bmp = ImageLoader.load(context.contentResolver, uri, 1280)
                if (bmp == null) {
                    mainHandler.post { notice = "Não foi possível abrir a imagem." }
                } else {
                    val out = ByteArrayOutputStream()
                    if (bmp.hasAlpha()) {
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } else {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    val bytes = out.toByteArray()
                    mainHandler.post {
                        val ok = state.addImageLayer(
                            bmp.asImageBitmap(), bytes,
                            if (asRef) "Referência" else "Imagem", asRef
                        )
                        if (!ok) notice = "Limite de camadas ou de imagens atingido."
                    }
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            val name = state.projectName
            val doc = state.snapshotDocument()
            val bytes = state.imageBytesCopy()
            thread {
                try {
                    val out = context.contentResolver.openOutputStream(uri)
                    if (out == null) {
                        mainHandler.post { notice = "Não foi possível escrever o ficheiro." }
                    } else {
                        out.use { ProjectStore.writeTo(it, name, doc, bytes) }
                        mainHandler.post { notice = "Cópia do projeto exportada." }
                    }
                } catch (e: Exception) {
                    mainHandler.post { notice = "Erro ao exportar o projeto." }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            thread {
                try {
                    val input = context.contentResolver.openInputStream(uri)
                    if (input == null) {
                        mainHandler.post { notice = "Não foi possível abrir o ficheiro." }
                    } else {
                        val loaded = input.use { ProjectStore.readFrom(it) }
                        mainHandler.post {
                            state.loadDocument(loaded.doc, loaded.images, loaded.bytes, loaded.name, false)
                            view.reset()
                            notice = "Projeto importado. Guarda-o para o manter na app."
                        }
                    }
                } catch (e: Exception) {
                    mainHandler.post { notice = "O ficheiro não é um projeto AnimStudio válido." }
                }
            }
        }
    }

    val style = ShapeStyle(
        strokeColor = strokeColor,
        strokeWidth = if (hasStroke) width else 0f,
        fillMode = fillMode,
        fillColor = fillColor,
        fillColor2 = fillColor2,
        opacity = opacity,
        brush = brush
    )

    fun switchMode(m: AppMode) {
        if (m == state.mode) return
        autosave(true)
        state.cancelPen()
        state.cancelAction()
        state.mode = m
        state.rigPending = PendingAction.NONE
        state.rigNotice = ""
        state.playing = false
        state.overrides = emptyMap()
        tool = when (m) {
            AppMode.RIG -> Tool.BONE_EDIT
            AppMode.ANIMATE -> Tool.BONE_POSE
            else -> Tool.PENCIL
        }
        state.posedView = m == AppMode.ANIMATE
        showProps = m == AppMode.RIG
        panel = when (m) {
            AppMode.RIG -> Panel.NONE
            AppMode.ANIMATE -> Panel.TIMELINE
            else -> Panel.NONE
        }
        notice = ""
    }

    fun selectTool(t: Tool) {
        showProps = if (tool == t) !showProps else true
        if (tool == Tool.PEN && t != Tool.PEN) state.commitPen(false, style)
        tool = t
        notice = ""
        if (t == Tool.BUCKET) colorTarget = ColorTarget.PREENCHIMENTO
    }

    fun selectRigTool(t: Tool) {
        showProps = if (tool == t) !showProps else true
        tool = t
        state.posedView = (t == Tool.BONE_POSE)
        state.rigPending = PendingAction.NONE
        state.rigNotice = ""
        notice = ""
    }

    val targetColor = when (colorTarget) {
        ColorTarget.CONTORNO -> strokeColor
        ColorTarget.PREENCHIMENTO -> fillColor
        ColorTarget.COR2 -> fillColor2
    }

    fun setTargetColor(c: Color, save: Boolean) {
        when (colorTarget) {
            ColorTarget.CONTORNO -> strokeColor = c
            ColorTarget.PREENCHIMENTO -> fillColor = c
            ColorTarget.COR2 -> fillColor2 = c
        }
        if (save && c !in palette) {
            recentColors.remove(c)
            recentColors.add(0, c)
            while (recentColors.size > 9) recentColors.removeAt(recentColors.lastIndex)
        }
    }

    val hint = when {
        state.mode == AppMode.DRAW && tool == Tool.MOVE && !state.canMove ->
            "A camada ativa está oculta ou bloqueada."
        state.mode == AppMode.DRAW && tool != Tool.MOVE && tool != Tool.PICK && !state.canDraw ->
            "Para desenhar, ativa uma camada vetorial visível e livre."
        else -> notice
    }

    val rail: List<RailItem> = when (state.mode) {
        AppMode.DRAW -> drawTools.map { (t, label, icon) -> RailItem(label, icon, tool == t) { selectTool(t) } }
        AppMode.RIG -> rigToolList.map { (t, label) ->
            val short = label.replace(" osso", "").replace(" mole", "")
            RailItem(short, rigIcon(t), tool == t) { selectRigTool(t) }
        }
        AppMode.ANIMATE -> listOf(
            RailItem("Pose", Ico.POSE, true) { selectRigTool(Tool.BONE_POSE) },
            RailItem("Onion", Ico.ONION, state.onionSkin) { state.onionSkin = !state.onionSkin }
        )
    }

    val tabs: List<Triple<Panel, String, Ico>> = when (state.mode) {
        AppMode.DRAW -> listOf(
            Triple(Panel.COLOR, "Cor", Ico.PALETTE),
            Triple(Panel.BRUSH, "Pincel", Ico.SLIDERS),
            Triple(Panel.LAYERS, "Camadas", Ico.LAYERS),
            Triple(Panel.PROJECT, "Projeto", Ico.FOLDER)
        )
        AppMode.RIG -> listOf(
            
            Triple(Panel.LAYERS, "Camadas", Ico.LAYERS),
            Triple(Panel.POSES, "Poses", Ico.POSE),
            Triple(Panel.PROJECT, "Projeto", Ico.FOLDER)
        )
        AppMode.ANIMATE -> listOf(
            Triple(Panel.TIMELINE, "Timeline", Ico.TIMELINE),
            Triple(Panel.LAYERS, "Camadas", Ico.LAYERS),
            Triple(Panel.POSES, "Poses", Ico.POSE),
            Triple(Panel.PROJECT, "Projeto", Ico.FOLDER)
        )
    }

    MaterialTheme(colorScheme = if (dark) darkScheme else lightScheme) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val c = MaterialTheme.colorScheme
            if (state.mode == AppMode.ANIMATE) Playback(state)

            Column(Modifier.fillMaxSize()) {
                // ---------- Barra de cima ----------
                if (showTop) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButtonBox(Ico.MENU, true) {
                        panel = if (panel == Panel.PROJECT) Panel.NONE else Panel.PROJECT
                    }
                    Column(Modifier.weight(1f)) {
                        Text("AnimStudio 2D v14", fontSize = 15.sp, color = c.onSurface)
                        Text(
                            state.projectName + (if (state.dirty) " *" else ""),
                            fontSize = 11.sp,
                            maxLines = 1,
                            color = c.primary
                        )
                    }
                    IconButtonBox(Ico.UNDO, state.canUndo && state.recording == null) { state.undo() }
                    IconButtonBox(Ico.REDO, state.canRedo && state.recording == null) { state.redo() }
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.primary)
                            .clickable {
                                switchMode(AppMode.ANIMATE)
                                state.playing = false
                                exportOpen = true
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Glyph(Ico.EXPORT, c.onPrimary)
                        Text("Exportar", fontSize = 13.sp, color = c.onPrimary)
                    }
                }

                // ---------- Modos ----------
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple(AppMode.DRAW, "Desenhar", Ico.PENCIL),
                        Triple(AppMode.RIG, "Rig", Ico.BONE),
                        Triple(AppMode.ANIMATE, "Animar", Ico.PLAY)
                    ).forEach { (m, label, icon) ->
                        val on = state.mode == m
                        Row(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) c.primary else c.surfaceVariant)
                                .clickable { switchMode(m) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Glyph(icon, if (on) c.onPrimary else c.onSurfaceVariant)
                            Text(
                                label,
                                fontSize = 13.sp,
                                color = if (on) c.onPrimary else c.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }

                }
                // ---------- Palco ----------
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (showRail) ToolRail(rail, Modifier.fillMaxHeight().padding(3.dp))
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        DrawingCanvas(
                            state = state,
                            view = view,
                            tool = tool,
                            style = style,
                            brushWidth = width,
                            sides = sides,
                            onPick = { picked -> setTargetColor(picked, true) },
                            onNotice = { notice = it },
                            modifier = Modifier.fillMaxSize()
                        )
                        HideTab(
                            if (showTop) "⌃ topo" else "⌄ topo",
                            Modifier.align(Alignment.TopCenter)
                        ) { showTop = !showTop }
                        HideTab(
                            if (showRail) "‹" else "›",
                            Modifier.align(Alignment.CenterStart)
                        ) { showRail = !showRail }
                        Column(
                            Modifier.align(Alignment.TopEnd).padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButtonBox(Ico.FIT, true) { view.reset() }
                            if (state.mode == AppMode.ANIMATE) {
                                IconButtonBox(if (state.playing) Ico.PAUSE else Ico.PLAY, true) {
                                    state.playing = !state.playing
                                }
                            }
                        }

                        val flyMod = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 22.dp, end = 6.dp, top = 40.dp)
                            .widthIn(max = 250.dp)

                        if (showRail && showProps && state.mode == AppMode.RIG) {
                            Flyout("Rig", flyMod, { showProps = false }) {
                                Box(Modifier.heightIn(max = 270.dp)) {
                                    RigPanel(state) { t ->
                                        tool = t
                                        state.posedView = (t == Tool.BONE_POSE)
                                    }
                                }
                            }
                        }

                        if (showRail && showProps && state.mode == AppMode.DRAW) {
                            val name = drawTools.firstOrNull { it.first == tool }?.second ?: "Ferramenta"
                            val shapes = tool == Tool.LINE || tool == Tool.RECT || tool == Tool.ELLIPSE ||
                                tool == Tool.POLYGON || tool == Tool.STAR || tool == Tool.PEN
                            val colored = shapes || tool == Tool.PENCIL || tool == Tool.BUCKET || tool == Tool.EDIT
                            Flyout(name, flyMod, { showProps = false }) {
                                Column(
                                    Modifier.heightIn(max = 270.dp).verticalScroll(rememberScrollState())
                                ) {
                                    if (tool == Tool.PEN) ScrollRow {
                                        ToolButton("Concluir", enabled = state.penNodes.size >= 2) {
                                            state.commitPen(false, style)
                                        }
                                        ToolButton("Fechar", enabled = state.penNodes.size >= 3) {
                                            state.commitPen(true, style)
                                        }
                                        ToolButton("Cancelar", enabled = state.penNodes.isNotEmpty()) {
                                            state.cancelPen()
                                        }
                                    }
                                    if (tool == Tool.EDIT) {
                                        val hasShape = state.selected >= 0
                                        val hasNode = state.selectedNode >= 0
                                        ScrollRow {
                                            ToolButton("Aplicar estilo", enabled = hasShape) {
                                                state.applyStyleToSelected(style)
                                            }
                                            ToolButton("Eliminar", enabled = hasShape) { state.deleteSelected() }
                                            ToolButton("Abrir/Fechar", enabled = hasShape) {
                                                state.toggleClosedSelected()
                                            }
                                        }
                                        ScrollRow {
                                            ToolButton("+ Ponto", enabled = hasNode) { state.addNodeAfterSelected() }
                                            ToolButton("- Ponto", enabled = hasNode) { state.removeSelectedNode() }
                                            ToolButton("Suavizar", enabled = hasNode) { state.smoothSelectedNode() }
                                            ToolButton("Canto", enabled = hasNode) { state.cornerSelectedNode() }
                                        }
                                    }
                                    if (tool == Tool.POLYGON || tool == Tool.STAR) ScrollRow {
                                        ToolButton("-", enabled = sides > 3) { sides -= 1 }
                                        ToolButton((if (tool == Tool.STAR) "Pontas: " else "Lados: ") + sides) {}
                                        ToolButton("+", enabled = sides < 12) { sides += 1 }
                                    }
                                    if (shapes || tool == Tool.PENCIL || tool == Tool.ERASER || tool == Tool.EDIT) {
                                        SliderRow("Esp.", width, 1f..40f, width.toInt().toString()) { width = it }
                                    }
                                    if (colored) {
                                        SliderRow(
                                            "Opac.", opacity, 0.05f..1f,
                                            (opacity * 100).toInt().toString() + "%"
                                        ) { opacity = it }
                                    }
                                    if (tool == Tool.PENCIL) ScrollRow {
                                        listOf("Redondo", "Quadrado", "Pontilhado").forEachIndexed { i, label ->
                                            ToolButton(label, selected = brush == i) { brush = i }
                                        }
                                    }
                                    if (colored) {
                                        ScrollRow {
                                            ToolButton("Contorno", selected = colorTarget == ColorTarget.CONTORNO) {
                                                colorTarget = ColorTarget.CONTORNO
                                            }
                                            ToolButton("Preench.", selected = colorTarget == ColorTarget.PREENCHIMENTO) {
                                                colorTarget = ColorTarget.PREENCHIMENTO
                                            }
                                            ToolButton("+ Cor") { showColorPicker = true }
                                        }
                                        ScrollRow {
                                            (recentColors + palette).forEach { color ->
                                                Box(
                                                    Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                        .border(
                                                            if (color == targetColor) 3.dp else 1.dp,
                                                            if (color == targetColor) c.primary else c.outline,
                                                            CircleShape
                                                        )
                                                        .clickable { setTargetColor(color, false) }
                                                )
                                            }
                                        }
                                    }
                                    if (shapes) ScrollRow {
                                        ToolButton(if (hasStroke) "Contorno: sim" else "Contorno: não") {
                                            hasStroke = !hasStroke
                                        }
                                        ToolButton(
                                            when (fillMode) {
                                                FillMode.NONE -> "Preench.: nenhum"
                                                FillMode.SOLID -> "Preench.: sólido"
                                                FillMode.GRADIENT -> "Preench.: gradiente"
                                            }
                                        ) {
                                            fillMode = FillMode.entries[(fillMode.ordinal + 1) % FillMode.entries.size]
                                        }
                                    }
                                    if (tool == Tool.PICK || tool == Tool.MOVE) {
                                        Text(
                                            if (tool == Tool.PICK) "Toca no palco para captar uma cor."
                                            else "Arrasta no palco para mover a camada.",
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (hint.isNotEmpty()) {
                            Text(
                                hint,
                                fontSize = 12.sp,
                                color = c.onSurface,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surface.copy(alpha = 0.92f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // ---------- Painel ----------
                if (panel != Panel.NONE) {
                    HideTab(
                        "⌄  Ocultar " + (tabs.firstOrNull { it.first == panel }?.second ?: "painel"),
                        Modifier.align(Alignment.CenterHorizontally)
                    ) { panel = Panel.NONE }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .background(c.surface)
                            .padding(vertical = 4.dp)
                    ) {
                        when (panel) {
                            Panel.COLOR -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                ScrollRow {
                                    ToolButton("Contorno", selected = colorTarget == ColorTarget.CONTORNO) {
                                        colorTarget = ColorTarget.CONTORNO
                                    }
                                    ToolButton("Preench.", selected = colorTarget == ColorTarget.PREENCHIMENTO) {
                                        colorTarget = ColorTarget.PREENCHIMENTO
                                    }
                                    ToolButton("Cor 2", selected = colorTarget == ColorTarget.COR2) {
                                        colorTarget = ColorTarget.COR2
                                    }
                                    ToolButton("+ Cor") { showColorPicker = true }
                                }
                                (palette + recentColors).chunked(9).forEach { line ->
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        line.forEach { color ->
                                            Box(
                                                Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                                    .border(
                                                        if (color == targetColor) 3.dp else 1.dp,
                                                        if (color == targetColor) c.primary else c.outline,
                                                        CircleShape
                                                    )
                                                    .clickable { setTargetColor(color, false) }
                                            )
                                        }
                                    }
                                }
                                ScrollRow {
                                    ToolButton(if (hasStroke) "Contorno: sim" else "Contorno: não") {
                                        hasStroke = !hasStroke
                                    }
                                    ToolButton(
                                        when (fillMode) {
                                            FillMode.NONE -> "Preench.: nenhum"
                                            FillMode.SOLID -> "Preench.: sólido"
                                            FillMode.GRADIENT -> "Preench.: gradiente"
                                        }
                                    ) {
                                        fillMode = FillMode.entries[(fillMode.ordinal + 1) % FillMode.entries.size]
                                    }
                                }
                            }
                            Panel.BRUSH -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                SliderRow("Espessura", width, 1f..40f, width.toInt().toString()) { width = it }
                                SliderRow(
                                    "Opacidade", opacity, 0.05f..1f,
                                    (opacity * 100).toInt().toString() + "%"
                                ) { opacity = it }
                                ScrollRow {
                                    listOf("Redondo", "Quadrado", "Pontilhado").forEachIndexed { i, label ->
                                        ToolButton(label, selected = brush == i) { brush = i }
                                    }
                                }
                            }
                            Panel.LAYERS -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                LayersPanel(
                                    state = state,
                                    onImport = { asRef ->
                                        importAsReference = asRef
                                        picker.launch("image/*")
                                    },
                                    onRename = {
                                        dialogText = state.active?.name ?: ""
                                        dialogMode = 1
                                    },
                                    onEditText = {
                                        dialogText = state.active?.text ?: ""
                                        dialogMode = 2
                                    },
                                    onNewText = {
                                        dialogText = ""
                                        dialogMode = 3
                                    },
                                    onNotice = { notice = it }
                                )
                            }
                            Panel.PROJECT -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                ScrollRow {
                                    ToolButton("Novo") {
                                        guard {
                                            state.newDocument()
                                            view.reset()
                                            ProjectStore.autosaveFile(context).delete()
                                            notice = "Novo projeto."
                                        }
                                    }
                                    ToolButton("Abrir") {
                                        projectFiles = ProjectStore.list(context)
                                        showOpen = true
                                    }
                                    ToolButton("Guardar") {
                                        if (state.projectName != "Sem título" &&
                                            ProjectStore.fileFor(context, state.projectName).exists()
                                        ) {
                                            saveProject(state.projectName)
                                        } else {
                                            dialogText =
                                                if (state.projectName == "Sem título") "" else state.projectName
                                            dialogMode = 4
                                        }
                                    }
                                    ToolButton("Guardar como") {
                                        dialogText = if (state.projectName == "Sem título") "" else state.projectName
                                        dialogMode = 4
                                    }
                                }
                                ScrollRow {
                                    ToolButton("Palco") { showStage = true }
                                    ToolButton("Exportar cópia") {
                                        exportLauncher.launch(ProjectStore.safeName(state.projectName) + ".anim")
                                    }
                                    ToolButton("Importar") { guard { importLauncher.launch(arrayOf("*/*")) } }
                                }
                                ScrollRow {
                                    ToolButton(
                                        "Limpar camada",
                                        enabled = state.mode == AppMode.DRAW && state.elements.isNotEmpty()
                                    ) { state.clearActiveLayer() }
                                    ToolButton(if (dark) "Tema claro" else "Tema escuro") { dark = !dark }
                                }
                            }
                            Panel.RIG -> if (state.mode == AppMode.RIG) {
                                RigPanel(state) { t ->
                                    tool = t
                                    state.posedView = (t == Tool.BONE_POSE)
                                }
                            }
                            Panel.TIMELINE -> if (state.mode == AppMode.ANIMATE) TimelinePanel(state)
                            Panel.POSES -> if (state.mode != AppMode.DRAW) PosePanel(state)
                            Panel.NONE -> {
                            }
                        }
                    }
                }

                // ---------- Barra de baixo ----------
                HideTab(
                    if (showBar) "⌄  Ocultar barra" else "⌃  Mostrar barra",
                    Modifier.align(Alignment.CenterHorizontally)
                ) { showBar = !showBar }
                if (showBar) Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface)
                        .padding(vertical = 6.dp)
                ) {
                    tabs.forEach { (p, label, icon) ->
                        val on = panel == p
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable { panel = if (on) Panel.NONE else p },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Glyph(icon, if (on) c.primary else c.onSurfaceVariant)
                            Text(label, fontSize = 11.sp, color = if (on) c.primary else c.onSurfaceVariant)
                        }
                    }
                }
            }

            // ---------- Diálogos ----------
            if (dialogMode != 0) {
                AlertDialog(
                    onDismissRequest = { dialogMode = 0 },
                    confirmButton = {
                        TextButton(onClick = {
                            when (dialogMode) {
                                1 -> {
                                    state.renameActive(dialogText)
                                }
                                2 -> {
                                    state.setActiveText(dialogText)
                                }
                                4 -> {
                                    if (dialogText.isBlank()) {
                                        notice = "Escreve um nome para o projeto."
                                    } else {
                                        saveProject(dialogText)
                                    }
                                }
                                else -> {
                                    if (!state.addTextLayer(dialogText, strokeColor)) {
                                        notice = "Escreve um texto (e verifica o limite de camadas)."
                                    }
                                }
                            }
                            dialogMode = 0
                        }) { Text("OK") }
                    },
                    dismissButton = { TextButton(onClick = { dialogMode = 0 }) { Text("Cancelar") } },
                    title = {
                        Text(
                            when (dialogMode) {
                                1 -> "Renomear camada"
                                2 -> "Editar texto"
                                4 -> "Guardar projeto como"
                                else -> "Novo texto"
                            }
                        )
                    },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = dialogText,
                                onValueChange = { dialogText = it },
                                singleLine = true
                            )
                            if (dialogMode == 4 && dialogText.isNotBlank() &&
                                ProjectStore.fileFor(context, dialogText).exists()
                            ) {
                                Text("Já existe um projeto com este nome. Será substituído.", fontSize = 12.sp)
                            }
                        }
                    }
                )
            }

            if (exportOpen && state.mode == AppMode.ANIMATE) {
                ExportDialog(state) { exportOpen = false }
            }

            if (showColorPicker) {
                ColorPickerDialog(
                    initial = targetColor,
                    onPick = { picked -> setTargetColor(picked, true) },
                    onDismiss = { showColorPicker = false }
                )
            }

            if (showStage) {
                StageDialog(
                    current = state.settings,
                    onChange = { state.updateSettings(it) },
                    onDismiss = {
                        showStage = false
                        view.reset()
                    }
                )
            }

            if (showOpen) {
                OpenProjectDialog(
                    files = projectFiles,
                    onOpen = { f ->
                        showOpen = false
                        guard { openProject(f, true) }
                    },
                    onDelete = { f -> deleteTarget = f },
                    onDismiss = { showOpen = false }
                )
            }

            val dt = deleteTarget
            if (dt != null) {
                AlertDialog(
                    onDismissRequest = { deleteTarget = null },
                    confirmButton = {
                        TextButton(onClick = {
                            dt.delete()
                            projectFiles = ProjectStore.list(context)
                            deleteTarget = null
                        }) { Text("Eliminar") }
                    },
                    dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") } },
                    title = { Text("Eliminar projeto") },
                    text = { Text("Eliminar " + dt.name.removeSuffix(".anim") + "? Não é possível desfazer.") }
                )
            }

            val pend = pending
            if (pend != null) {
                AlertDialog(
                    onDismissRequest = { pending = null },
                    confirmButton = {
                        TextButton(onClick = {
                            pending = null
                            pend()
                        }) { Text("Continuar") }
                    },
                    dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancelar") } },
                    title = { Text("Alterações não guardadas") },
                    text = { Text("Se continuares, perdes as alterações que ainda não guardaste.") }
                )
            }

            if (recoverOffer) {
                AlertDialog(
                    onDismissRequest = { },
                    confirmButton = {
                        TextButton(onClick = {
                            recoverOffer = false
                            openProject(ProjectStore.autosaveFile(context), false)
                        }) { Text("Recuperar") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            recoverOffer = false
                            ProjectStore.autosaveFile(context).delete()
                        }) { Text("Descartar") }
                    },
                    title = { Text("Recuperar trabalho") },
                    text = { Text("Foi encontrado trabalho que não chegou a ser guardado. Queres recuperá-lo?") }
                )
            }
        }
    }
}

@Composable
private fun IconButtonBox(icon: Ico, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(c.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Glyph(icon, if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.3f))
    }
}

@Composable
private fun ToolRail(items: List<RailItem>, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .width(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .verticalScroll(rememberScrollState())
            .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            val ink = if (item.selected) c.onPrimary else c.onSurface
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (item.selected) c.primary else c.surfaceVariant)
                    .clickable(onClick = item.onClick)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Glyph(item.icon, ink)
                Text(item.label, fontSize = 9.sp, maxLines = 1, color = ink)
            }
        }
    }
}

@Composable
private fun HideTab(text: String, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surface.copy(alpha = 0.92f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(text, fontSize = 12.sp, color = c.primary)
    }
}

@Composable
private fun Flyout(
    title: String,
    modifier: Modifier,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        shadowElevation = 8.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 13.sp, color = c.primary, modifier = Modifier.weight(1f))
                Text(
                    "×",
                    fontSize = 22.sp,
                    modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 8.dp)
                )
            }
            content()
        }
    }
}
