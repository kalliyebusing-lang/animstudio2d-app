package com.animstudio.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.layout.height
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

private enum class Panel { NONE, COLOR, LAYERS, PROJECT, RIG, TIMELINE, POSES }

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
    primary = Color(0xFFFF6B4A), onPrimary = Color(0xFF1A0E0A),
    primaryContainer = Color(0xFF4A2A22), onPrimaryContainer = Color(0xFFFFDBD1),
    background = Color(0xFF17181C), onBackground = Color(0xFFECEDF0),
    surface = Color(0xFF23252B), onSurface = Color(0xFFECEDF0),
    surfaceVariant = Color(0xFF2F323A), onSurfaceVariant = Color(0xFFAEB3BD),
    outline = Color(0xFF454954)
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
    var showBar by remember { mutableStateOf(true) }
    var showTabs by remember { mutableStateOf(true) }
    var showProps by remember { mutableStateOf(false) }
    var showHome by remember { mutableStateOf(true) }
    var swatchTick by remember { mutableIntStateOf(0) }
    var colorTab by remember { mutableIntStateOf(0) }
    var layerAdding by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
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
        val preview = stagePreview(state, measurer, density)
        thread {
            try {
                ProjectStore.write(file, name, doc, bytes)
                previewFile(file).outputStream().use { preview.compress(Bitmap.CompressFormat.PNG, 100, it) }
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
        panel = if (panel == Panel.TIMELINE) panel else Panel.NONE
        showProps = if (tool == t) !showProps else true
        if (tool == Tool.PEN && t != Tool.PEN) state.commitPen(false, style)
        tool = t
        notice = ""
        if (t == Tool.BUCKET) colorTarget = ColorTarget.PREENCHIMENTO
    }

    fun selectRigTool(t: Tool) {
        panel = if (panel == Panel.TIMELINE) panel else Panel.NONE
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
            while (recentColors.size > 6) recentColors.removeAt(recentColors.lastIndex)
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
        AppMode.DRAW -> listOf(
            RailItem("Cor", Ico.PALETTE, panel == Panel.COLOR) {
                showProps = false
                panel = if (panel == Panel.COLOR) Panel.NONE else Panel.COLOR
            }
        ) + drawTools.map { (t, label, icon) -> RailItem(label, icon, tool == t) { selectTool(t) } }
        AppMode.RIG -> rigToolList.map { (t, label) ->
            val short = label.replace(" osso", "").replace(" mole", "")
            RailItem(short, rigIcon(t), tool == t) { selectRigTool(t) }
        }
        AppMode.ANIMATE -> listOf(
            RailItem("Pose", Ico.POSE, true) { selectRigTool(Tool.BONE_POSE) },
            RailItem("Onion", Ico.ONION, state.onionSkin) { state.onionSkin = !state.onionSkin }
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
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButtonBox(Ico.MENU, true) {
                            showProps = false
                            panel = if (panel == Panel.PROJECT) Panel.NONE else Panel.PROJECT
                        }
                        listOf(
                            Triple(AppMode.DRAW, "Desenhar", Ico.PENCIL),
                            Triple(AppMode.RIG, "Rig", Ico.BONE),
                            Triple(AppMode.ANIMATE, "Animar", Ico.PLAY)
                        ).forEach { (m, label, icon) ->
                            val on = state.mode == m
                            Column(
                                Modifier
                                    .width(78.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (on) c.primary else c.surfaceVariant)
                                    .clickable { switchMode(m) }
                                    .padding(vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Glyph(icon, if (on) c.onPrimary else c.onSurface)
                                Text(label, fontSize = 10.sp, maxLines = 1, color = if (on) c.onPrimary else c.onSurface)
                            }
                        }
                        Box(Modifier.weight(1f))
                        IconButtonBox(Ico.UNDO, state.canUndo && state.recording == null) { state.undo() }
                        IconButtonBox(Ico.REDO, state.canRedo && state.recording == null) { state.redo() }
                        IconButtonBox(Ico.FIT, true) { view.reset() }
                        IconButtonBox(Ico.EXPORT, true) {
                            switchMode(AppMode.ANIMATE)
                            state.playing = false
                            exportOpen = true
                        }
                    }
                }

                // ---------- Palco ----------
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (showBar) {
                        ToolRail(rail) {
                            showBar = false
                            showProps = false
                            if (panel == Panel.COLOR) panel = Panel.NONE
                        }
                    } else {
                        HideTab("›", Modifier.align(Alignment.CenterVertically)) { showBar = true }
                    }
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
                            if (showTop) "⌃" else "⌄  Barra de cima",
                            Modifier.align(Alignment.TopCenter)
                        ) { showTop = !showTop }
                        Text(
                            "v20 · " + state.projectName + (if (state.dirty) " *" else ""),
                            fontSize = 9.sp,
                            maxLines = 1,
                            color = c.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).width(120.dp)
                        )
                        if (state.mode == AppMode.ANIMATE) {
                            Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                                IconButtonBox(if (state.playing) Ico.PAUSE else Ico.PLAY, true) {
                                    state.playing = !state.playing
                                }
                            }
                        }

                        val flyMod = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 4.dp, top = 4.dp, bottom = 4.dp)
                            .width(216.dp)

                        if (showBar && showProps && state.mode == AppMode.RIG) {
                            SideMenu("Rig", flyMod, { showProps = false }) {
                                RigPanel(state) { t ->
                                    tool = t
                                    state.posedView = (t == Tool.BONE_POSE)
                                }
                            }
                        }

                        if (showBar && showProps && state.mode == AppMode.DRAW) {
                            val name = drawTools.firstOrNull { it.first == tool }?.second ?: "Ferramenta"
                            val shapes = tool == Tool.LINE || tool == Tool.RECT || tool == Tool.ELLIPSE ||
                                tool == Tool.POLYGON || tool == Tool.STAR || tool == Tool.PEN
                            val colored = shapes || tool == Tool.PENCIL || tool == Tool.BUCKET || tool == Tool.EDIT
                            SideMenu(name, flyMod, { showProps = false }) {
                                    if (tool == Tool.PENCIL) {
                                        listOf("Redondo", "Quadrado", "Pontilhado").forEachIndexed { i, label ->
                                            BrushRow(label, i, brush == i) { brush = i }
                                        }
                                    }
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
                                    if (colored) {
                                        ScrollRow {
                                            ToolButton("Contorno", selected = colorTarget == ColorTarget.CONTORNO) {
                                                colorTarget = ColorTarget.CONTORNO
                                            }
                                            ToolButton("Preench.", selected = colorTarget == ColorTarget.PREENCHIMENTO) {
                                                colorTarget = ColorTarget.PREENCHIMENTO
                                            }
                                        }
                                        PaletteGrid(
                                            (palette.take(12 - recentColors.size) + recentColors),
                                            targetColor,
                                            { showColorPicker = true }
                                        ) { setTargetColor(it, false) }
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

                        // Submenus da barra de baixo, abertos ao lado
                        if (panel != Panel.NONE && panel != Panel.TIMELINE) {
                            val title = when (panel) {
                                Panel.COLOR -> "Cor"
                                Panel.LAYERS -> "Camadas"
                                Panel.POSES -> "Poses"
                                else -> "Projeto"
                            }
                            val sideMod = Modifier
                                .align(
                                    when (panel) {
                                        Panel.LAYERS -> Alignment.BottomStart
                                        Panel.POSES -> Alignment.BottomEnd
                                        else -> Alignment.TopStart
                                    }
                                )
                                .padding(4.dp)
                                .width(216.dp)
                            val header: (@Composable RowScope.() -> Unit)? = when (panel) {
                                Panel.COLOR -> {
                                    {
                                        HeaderTab("Cor", colorTab == 0, Modifier.weight(1f)) { colorTab = 0 }
                                        HeaderTab("Pincéis", colorTab == 1, Modifier.weight(1f)) { colorTab = 1 }
                                    }
                                }
                                Panel.LAYERS -> {
                                    {
                                        Text(
                                            "Camadas",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "+",
                                            fontSize = 24.sp,
                                            modifier = Modifier
                                                .clickable { layerAdding = !layerAdding }
                                                .padding(horizontal = 10.dp)
                                        )
                                    }
                                }
                                else -> null
                            }
                            SideMenu(title, sideMod, { panel = Panel.NONE }, header) {
                                when (panel) {
                                    Panel.COLOR -> if (colorTab == 0) {
                                        ScrollRow {
                                            ToolButton("Traço", selected = colorTarget == ColorTarget.CONTORNO) {
                                                colorTarget = ColorTarget.CONTORNO
                                            }
                                            ToolButton("Cor 1", selected = colorTarget == ColorTarget.PREENCHIMENTO) {
                                                colorTarget = ColorTarget.PREENCHIMENTO
                                            }
                                            ToolButton("Cor 2", selected = colorTarget == ColorTarget.COR2) {
                                                colorTarget = ColorTarget.COR2
                                            }
                                        }
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            key(colorTarget, swatchTick) {
                                                ColorWheel(
                                                    targetColor,
                                                    { setTargetColor(it, false) },
                                                    { setTargetColor(it, false) }
                                                )
                                            }
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(Modifier.clickable { selectTool(Tool.PICK) }.padding(4.dp)) {
                                                    Glyph(Ico.DROPPER, c.onSurface)
                                                }
                                                listOf(Color.Black, Color.White, targetColor).forEach { dot ->
                                                    Box(
                                                        Modifier
                                                            .size(28.dp)
                                                            .clip(CircleShape)
                                                            .background(dot)
                                                            .border(1.dp, c.outline, CircleShape)
                                                            .clickable {
                                                                setTargetColor(dot, false)
                                                                swatchTick++
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                        PaletteGrid(
                                            (palette.take(12 - recentColors.size) + recentColors),
                                            targetColor,
                                            { setTargetColor(targetColor, true) }
                                        ) {
                                            setTargetColor(it, false)
                                            swatchTick++
                                        }
                                    } else {
                                        listOf("Redondo", "Quadrado", "Pontilhado").forEachIndexed { i, label ->
                                            BrushRow(label, i, brush == i) { brush = i }
                                        }
                                        SliderRow("Espessura", width, 1f..40f, width.toInt().toString()) { width = it }
                                        SliderRow(
                                            "Opacidade", opacity, 0.05f..1f,
                                            (opacity * 100).toInt().toString() + "%"
                                        ) { opacity = it }
                                    }
                                    Panel.LAYERS -> LayersPanel(
                                        state = state,
                                        adding = layerAdding,
                                        onAdded = { layerAdding = false },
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
                                    Panel.PROJECT -> {
                                        MenuRow(Ico.FOLDER, "Ecrã inicial") {
                                            projectFiles = ProjectStore.list(context)
                                            showHome = true
                                        }
                                        MenuRow(Ico.PLUS, "Novo") {
                                            guard {
                                                state.newDocument()
                                                view.reset()
                                                ProjectStore.autosaveFile(context).delete()
                                                notice = "Novo projeto."
                                            }
                                        }
                                        MenuRow(Ico.FOLDER, "Abrir") {
                                            projectFiles = ProjectStore.list(context)
                                            showOpen = true
                                        }
                                        MenuRow(Ico.SAVE, "Guardar") {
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
                                        MenuRow(Ico.SAVE, "Guardar como") {
                                            dialogText =
                                                if (state.projectName == "Sem título") "" else state.projectName
                                            dialogMode = 4
                                        }
                                        MenuRow(Ico.STAGE, "Palco") { showStage = true }
                                        MenuRow(Ico.EXPORT, "Exportar cópia") {
                                            exportLauncher.launch(ProjectStore.safeName(state.projectName) + ".anim")
                                        }
                                        MenuRow(Ico.IMAGE, "Importar") {
                                            guard { importLauncher.launch(arrayOf("*/*")) }
                                        }
                                        MenuRow(
                                            Ico.TRASH, "Limpar camada",
                                            enabled = state.mode == AppMode.DRAW && state.elements.isNotEmpty()
                                        ) { state.clearActiveLayer() }
                                        MenuRow(Ico.THEME, if (dark) "Tema claro" else "Tema escuro") { dark = !dark }
                                    }
                                    Panel.POSES -> if (state.mode != AppMode.DRAW) PosePanel(state)
                                    else -> {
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

                // ---------- Timeline ----------
                if (panel == Panel.TIMELINE && state.mode == AppMode.ANIMATE) {
                    HideTab("⌄  Ocultar Timeline", Modifier.align(Alignment.CenterHorizontally)) {
                        panel = Panel.NONE
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .background(c.surface)
                            .padding(vertical = 4.dp)
                    ) {
                        TimelinePanel(state)
                    }
                }

                // ---------- Barra de baixo ----------
                HideTab(
                    if (showTabs) "⌄" else "⌃  Atalhos",
                    Modifier.align(Alignment.CenterHorizontally)
                ) { showTabs = !showTabs }
                if (showTabs) Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Pill {
                        IconButtonBox(Ico.UNDO, state.canUndo && state.recording == null) { state.undo() }
                        IconButtonBox(Ico.REDO, state.canRedo && state.recording == null) { state.redo() }
                    }
                    Column(
                        Modifier
                            .width(96.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .clickable {
                                showProps = false
                                layerAdding = false
                                panel = if (panel == Panel.LAYERS) Panel.NONE else Panel.LAYERS
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            state.active?.name ?: "Camada",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            color = Color(0xFF10163A)
                        )
                        Text(
                            state.displayList().size.toString() + " camadas",
                            fontSize = 10.sp,
                            maxLines = 1,
                            color = Color(0xFF6B7199)
                        )
                    }
                    Column(
                        Modifier
                            .width(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .clickable {
                                switchMode(AppMode.ANIMATE)
                                showProps = false
                                panel = Panel.TIMELINE
                            }
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(state.settings.fps.toString(), fontSize = 14.sp, color = Color(0xFF10163A))
                        Text("FPS", fontSize = 9.sp, color = Color(0xFF6B7199))
                    }
                    Box(
                        Modifier
                            .width(54.dp)
                            .height(42.dp)
                            .border(1.dp, c.outline, RoundedCornerShape(12.dp))
                            .clickable {
                                showProps = false
                                layerAdding = true
                                panel = Panel.LAYERS
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Glyph(Ico.PLUS, c.onSurface)
                    }
                    Pill {
                        Shortcut(Ico.IMAGE, "Imagem") {
                            importAsReference = false
                            picker.launch("image/*")
                        }
                        Shortcut(Ico.REFERENCE, "Referência") {
                            importAsReference = true
                            picker.launch("image/*")
                        }
                        Shortcut(Ico.TEXT, "Texto") {
                            dialogText = ""
                            dialogMode = 3
                        }
                    }
                    Pill {
                        Shortcut(Ico.COPY, "Duplicar") {
                            if (!state.duplicateActive()) notice = "Limite de camadas atingido."
                        }
                        when (state.mode) {
                            AppMode.DRAW -> Shortcut(Ico.STAGE, "Palco") { showStage = true }
                            AppMode.RIG -> Shortcut(Ico.POSE, "Poses") {
                                showProps = false
                                panel = if (panel == Panel.POSES) Panel.NONE else Panel.POSES
                            }
                            AppMode.ANIMATE -> {
                                Shortcut(Ico.TIMELINE, "Timeline") {
                                    showProps = false
                                    panel = if (panel == Panel.TIMELINE) Panel.NONE else Panel.TIMELINE
                                }
                                Shortcut(Ico.POSE, "Poses") {
                                    showProps = false
                                    panel = if (panel == Panel.POSES) Panel.NONE else Panel.POSES
                                }
                            }
                        }
                    }
                }
            }

            if (showHome) {
                val recent = remember(projectFiles) { ProjectStore.list(context) }
                HomeScreen(
                    files = recent,
                    onNew = {
                        guard {
                            state.newDocument()
                            view.reset()
                            ProjectStore.autosaveFile(context).delete()
                            showHome = false
                        }
                    },
                    onOpen = {
                        projectFiles = ProjectStore.list(context)
                        showOpen = true
                        showHome = false
                    },
                    onImport = {
                        showHome = false
                        guard { importLauncher.launch(arrayOf("*/*")) }
                    },
                    onOpenFile = { f ->
                        showHome = false
                        guard { openProject(f, true) }
                    },
                    onContinue = { showHome = false }
                )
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
                            previewFile(dt).delete()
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
    val ink = if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.3f)
    val label = when (icon) {
        Ico.MENU -> "Projeto"
        Ico.UNDO -> "Desfazer"
        Ico.REDO -> "Refazer"
        Ico.FIT -> "Ajustar"
        Ico.EXPORT -> "Exportar"
        else -> null
    }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    Column(
        Modifier
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Glyph(icon, ink)
        if (wide && label != null) Text(label, fontSize = 9.sp, maxLines = 1, color = ink)
    }
}

private fun groupOf(icon: Ico): String = when (icon) {
    Ico.PALETTE, Ico.PENCIL, Ico.ERASER, Ico.BUCKET, Ico.DROPPER -> "Pintar"
    Ico.PEN, Ico.CURSOR, Ico.MOVE -> "Vetor"
    Ico.LINE, Ico.RECT, Ico.ELLIPSE, Ico.POLYGON, Ico.STAR -> "Formas"
    else -> "Rig"
}

/** Paleta ao estilo Moho: ferramentas por grupos; 3 colunas na horizontal, 2 na vertical. */
@Composable
private fun ToolRail(items: List<RailItem>, onHide: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val config = LocalConfiguration.current
    val cols = if (config.screenWidthDp > config.screenHeightDp) 3 else 2
    Column(
        Modifier
            .width((cols * 46 + 8).dp)
            .fillMaxHeight()
            .background(c.surface)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            items.groupBy { groupOf(it.icon) }.forEach { (group, list) ->
                Text(group, fontSize = 10.sp, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 2.dp))
                list.chunked(cols).forEach { line ->
                    Row {
                        line.forEach { item ->
                            val ink = if (item.selected) c.onPrimary else c.onSurface
                            Column(
                                Modifier
                                    .width(46.dp)
                                    .padding(1.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (item.selected) c.primary else c.surfaceVariant)
                                    .clickable(onClick = item.onClick)
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Glyph(item.icon, ink)
                                Text(item.label, fontSize = 8.sp, maxLines = 1, color = ink)
                            }
                        }
                        repeat(cols - line.size) { Box(Modifier.width(46.dp)) }
                    }
                }
            }
        }
        Text("‹ Ocultar", fontSize = 11.sp, color = c.primary,
            modifier = Modifier.clickable(onClick = onHide).padding(8.dp))
    }
}

@Composable
private fun Pill(content: @Composable RowScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceVariant)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun Shortcut(icon: Ico, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(62.dp)
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Glyph(icon, c.onSurface)
        Text(label, fontSize = 9.sp, maxLines = 1, color = c.onSurface)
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
private fun BrushRow(label: String, kind: Int, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ink = if (selected) c.onPrimary else c.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.width(70.dp).height(18.dp)) {
            val w = 7.dp.toPx()
            drawLine(
                ink,
                Offset(w, size.height * 0.75f),
                Offset(size.width - w, size.height * 0.25f),
                strokeWidth = w,
                cap = if (kind == 1) StrokeCap.Square else StrokeCap.Round,
                pathEffect = if (kind == 2) PathEffect.dashPathEffect(floatArrayOf(1f, w * 1.6f)) else null
            )
        }
        Text(label, fontSize = 13.sp, color = ink, modifier = Modifier.padding(start = 10.dp))
    }
}
