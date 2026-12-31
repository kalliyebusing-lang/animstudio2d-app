package com.animstudio.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.AppMode
import com.animstudio.rig.PendingAction
import com.animstudio.rig.cancelAction
import com.animstudio.engine.FillMode
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.io.ImageLoader
import com.animstudio.io.ProjectStore
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread

private enum class ColorTarget { CONTORNO, PREENCHIMENTO, COR2 }

private val palette = listOf(
    Color.Black, Color.White, Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFDD835),
    Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFF8E24AA), Color(0xFF6D4C41)
)

private val toolList = listOf(
    Tool.PENCIL to "Lápis",
    Tool.ERASER to "Borracha",
    Tool.PICK to "Conta-gotas",
    Tool.BUCKET to "Balde",
    Tool.LINE to "Linha",
    Tool.RECT to "Retângulo",
    Tool.ELLIPSE to "Elipse",
    Tool.POLYGON to "Polígono",
    Tool.STAR to "Estrela",
    Tool.PEN to "Caneta",
    Tool.EDIT to "Editar",
    Tool.MOVE to "Mover"
)

@Composable
fun AnimStudioApp() {
    val system = isSystemInDarkTheme()
    var dark by remember { mutableStateOf(system) }
    val state = remember { DrawingState() }
    val view = remember { ViewTransform() }
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val auto = remember { IntArray(1) { -2 } }

    var tool by remember { mutableStateOf(Tool.PENCIL) }
    var strokeColor by remember { mutableStateOf(Color.Black) }
    var fillColor by remember { mutableStateOf(Color(0xFF1E88E5)) }
    var fillColor2 by remember { mutableStateOf(Color(0xFFFDD835)) }
    var fillMode by remember { mutableStateOf(FillMode.NONE) }
    var hasStroke by remember { mutableStateOf(true) }
    var width by remember { mutableFloatStateOf(6f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var sides by remember { mutableIntStateOf(5) }
    var brush by remember { mutableIntStateOf(0) }
    var showColorPicker by remember { mutableStateOf(false) }
    val recentColors = remember { mutableStateListOf<Color>() }
    var colorTarget by remember { mutableStateOf(ColorTarget.CONTORNO) }
    var panelOpen by remember { mutableStateOf(true) }
    var layersOpen by remember { mutableStateOf(false) }
    var posesOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var projectOpen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var dialogMode by remember { mutableIntStateOf(0) }
    var dialogText by remember { mutableStateOf("") }
    var importAsReference by remember { mutableStateOf(false) }
    var showOpen by remember { mutableStateOf(false) }
    var showStage by remember { mutableStateOf(false) }
    var projectFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var recoverOffer by remember { mutableStateOf(ProjectStore.autosaveFile(context).exists()) }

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
                    val outStream = context.contentResolver.openOutputStream(uri)
                    if (outStream == null) {
                        mainHandler.post { notice = "Não foi possível escrever o ficheiro." }
                    } else {
                        outStream.use { ProjectStore.writeTo(it, name, doc, bytes) }
                        mainHandler.post { notice = "Projeto exportado." }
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
        state.mode = m
        state.rigPending = PendingAction.NONE
        state.rigNotice = ""
        state.posedView = false
        state.cancelAction()
        tool = when (m) {
            AppMode.RIG -> Tool.BONE_EDIT
            AppMode.ANIMATE -> Tool.BONE_POSE
            else -> Tool.PENCIL
        }
        state.posedView = m == AppMode.ANIMATE
        state.playing = false
        state.overrides = emptyMap()
        notice = ""
    }

    fun selectTool(t: Tool) {
        if (tool == Tool.PEN && t != Tool.PEN) {
            state.commitPen(false, style)
        }
        tool = t
        notice = ""
        if (t == Tool.BUCKET) colorTarget = ColorTarget.PREENCHIMENTO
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
            while (recentColors.size > 8) recentColors.removeAt(recentColors.lastIndex)
        }
    }

    val hint = when {
        tool == Tool.MOVE && !state.canMove -> "A camada ativa está oculta ou bloqueada."
        state.mode == AppMode.DRAW && tool != Tool.MOVE && tool != Tool.PICK && !state.canDraw -> "Para desenhar, ativa uma camada vetorial visível e livre."
        else -> notice
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "AnimStudio 2D v12-export · " + state.projectName + (if (state.dirty) " *" else ""),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
                ModeBar(state.mode) { m -> switchMode(m) }
                if (state.mode == AppMode.DRAW) {
                    ScrollRow {
                        toolList.forEach { (t, label) ->
                            ToolButton(label, selected = tool == t) { selectTool(t) }
                        }
                    }
                } else if (state.mode == AppMode.RIG) {
                    ScrollRow {
                        rigToolList.forEach { (t, label) ->
                            ToolButton(label, selected = tool == t) {
                                tool = t
                                state.posedView = (t == Tool.BONE_POSE)
                                state.rigPending = PendingAction.NONE
                                state.rigNotice = ""
                                notice = ""
                            }
                        }
                    }
                }
                ScrollRow {
                    ToolButton("Desfazer", enabled = state.canUndo && state.recording == null) { state.undo() }
                    ToolButton("Refazer", enabled = state.canRedo && state.recording == null) { state.redo() }
                    ToolButton(
                        "Limpar camada",
                        enabled = state.mode == AppMode.DRAW && state.elements.isNotEmpty()
                    ) { state.clearActiveLayer() }
                    ToolButton("Repor vista") { view.reset() }
                    ToolButton(if (projectOpen) "Ocultar projeto" else "Projeto") { projectOpen = !projectOpen }
                    ToolButton(if (layersOpen) "Ocultar camadas" else "Camadas") { layersOpen = !layersOpen }
                    if (state.mode != AppMode.DRAW) {
                        ToolButton(if (posesOpen) "Ocultar poses" else "Poses") { posesOpen = !posesOpen }
                        if (state.mode == AppMode.ANIMATE) {
                            ToolButton("Exportar imagem/vídeo") {
                                state.playing = false
                                exportOpen = true
                            }
                        }
                    }
                    ToolButton(if (panelOpen) "Ocultar estilo" else "Mostrar estilo") { panelOpen = !panelOpen }
                    ToolButton(if (dark) "Tema claro" else "Tema escuro") { dark = !dark }
                }

                if (projectOpen) {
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
                                dialogText = if (state.projectName == "Sem título") "" else state.projectName
                                dialogMode = 4
                            }
                        }
                        ToolButton("Guardar como") {
                            dialogText = if (state.projectName == "Sem título") "" else state.projectName
                            dialogMode = 4
                        }
                        ToolButton("Palco") { showStage = true }
                        ToolButton("Exportar") {
                            exportLauncher.launch(ProjectStore.safeName(state.projectName) + ".anim")
                        }
                        ToolButton("Importar") {
                            guard { importLauncher.launch(arrayOf("*/*")) }
                        }
                    }
                }

                when (tool) {
                    Tool.PEN -> {
                        ScrollRow {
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
                    }
                    Tool.EDIT -> {
                        ScrollRow {
                            ToolButton("Aplicar estilo", enabled = state.selected >= 0) {
                                state.applyStyleToSelected(style)
                            }
                            ToolButton("Eliminar", enabled = state.selected >= 0) {
                                state.deleteSelected()
                            }
                            ToolButton("+ Ponto", enabled = state.selectedNode >= 0) {
                                state.addNodeAfterSelected()
                            }
                            ToolButton("- Ponto", enabled = state.selectedNode >= 0) {
                                state.removeSelectedNode()
                            }
                            ToolButton("Suavizar", enabled = state.selectedNode >= 0) {
                                state.smoothSelectedNode()
                            }
                            ToolButton("Canto", enabled = state.selectedNode >= 0) {
                                state.cornerSelectedNode()
                            }
                            ToolButton("Abrir/Fechar", enabled = state.selected >= 0) {
                                state.toggleClosedSelected()
                            }
                        }
                    }
                    Tool.POLYGON, Tool.STAR -> {
                        ScrollRow {
                            Text(if (tool == Tool.STAR) "Pontas: $sides" else "Lados: $sides")
                            ToolButton("-", enabled = sides > 3) { sides -= 1 }
                            ToolButton("+", enabled = sides < 12) { sides += 1 }
                        }
                    }
                    else -> {
                    }
                }

                if (hint.isNotEmpty()) {
                    Text(hint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
                }

                DrawingCanvas(
                    state = state,
                    view = view,
                    tool = tool,
                    style = style,
                    brushWidth = width,
                    sides = sides,
                    onPick = { c -> setTargetColor(c, true) },
                    onNotice = { notice = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                if (layersOpen) {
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

                if (exportOpen && state.mode == AppMode.ANIMATE) {
                    ExportDialog(state) { exportOpen = false }
                }

                if (posesOpen && state.mode != AppMode.DRAW) {
                    PosePanel(state)
                }

                if (state.mode == AppMode.ANIMATE && !posesOpen) {
                    TimelinePanel(state)
                }

                if (state.mode == AppMode.RIG && !posesOpen) {
                    RigPanel(state) { t ->
                        tool = t
                        state.posedView = (t == Tool.BONE_POSE)
                    }
                }

                if (panelOpen && state.mode == AppMode.DRAW) {
                    ScrollRow {
                        ToolButton("Mais cores") { showColorPicker = true }
                        ToolButton(
                            when (brush) {
                                1 -> "Pincel: quadrado"
                                2 -> "Pincel: pontilhado"
                                else -> "Pincel: redondo"
                            }
                        ) { brush = (brush + 1) % 3 }
                        ToolButton("Contorno", selected = colorTarget == ColorTarget.CONTORNO) {
                            colorTarget = ColorTarget.CONTORNO
                        }
                        ToolButton("Preenchimento", selected = colorTarget == ColorTarget.PREENCHIMENTO) {
                            colorTarget = ColorTarget.PREENCHIMENTO
                        }
                        ToolButton("Cor 2", selected = colorTarget == ColorTarget.COR2) {
                            colorTarget = ColorTarget.COR2
                        }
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
                    ScrollRow {
                        (palette + recentColors).forEach { c ->
                            val chosen = c == targetColor
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        BorderStroke(
                                            if (chosen) 3.dp else 1.dp,
                                            if (chosen) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline
                                        ),
                                        CircleShape
                                    )
                                    .clickable { setTargetColor(c, false) }
                            )
                        }
                    }
                    SliderRow("Espessura", width, 1f..40f, width.toInt().toString()) { width = it }
                    SliderRow("Opacidade", opacity, 0.05f..1f, (opacity * 100).toInt().toString() + "%") {
                        opacity = it
                    }
                }
            }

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
                    dismissButton = {
                        TextButton(onClick = { dialogMode = 0 }) { Text("Cancelar") }
                    },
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
                                Text(
                                    "Já existe um projeto com este nome. Será substituído.",
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                )
            }

            if (showColorPicker) {
                ColorPickerDialog(
                    initial = targetColor,
                    onPick = { c -> setTargetColor(c, true) },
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
                    dismissButton = {
                        TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") }
                    },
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
                    dismissButton = {
                        TextButton(onClick = { pending = null }) { Text("Cancelar") }
                    },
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
