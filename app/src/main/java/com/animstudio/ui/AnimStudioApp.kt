package com.animstudio.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.animstudio.engine.FillMode
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.io.ImageLoader
import kotlin.concurrent.thread

private enum class ColorTarget { CONTORNO, PREENCHIMENTO, COR2 }

private val palette = listOf(
    Color.Black, Color.White, Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFDD835),
    Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFF8E24AA), Color(0xFF6D4C41)
)

private val toolList = listOf(
    Tool.PENCIL to "Lápis",
    Tool.ERASER to "Borracha",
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

    var tool by remember { mutableStateOf(Tool.PENCIL) }
    var strokeColor by remember { mutableStateOf(Color.Black) }
    var fillColor by remember { mutableStateOf(Color(0xFF1E88E5)) }
    var fillColor2 by remember { mutableStateOf(Color(0xFFFDD835)) }
    var fillMode by remember { mutableStateOf(FillMode.NONE) }
    var hasStroke by remember { mutableStateOf(true) }
    var width by remember { mutableFloatStateOf(6f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var sides by remember { mutableIntStateOf(5) }
    var colorTarget by remember { mutableStateOf(ColorTarget.CONTORNO) }
    var panelOpen by remember { mutableStateOf(true) }
    var layersOpen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var dialogMode by remember { mutableIntStateOf(0) }
    var dialogText by remember { mutableStateOf("") }
    var importAsReference by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val asRef = importAsReference
            thread {
                val bmp = ImageLoader.load(context.contentResolver, uri, 1280)
                Handler(Looper.getMainLooper()).post {
                    if (bmp == null) {
                        notice = "Não foi possível abrir a imagem."
                    } else if (!state.addImageLayer(bmp.asImageBitmap(), if (asRef) "Referência" else "Imagem", asRef)) {
                        notice = "Limite de camadas ou de imagens atingido."
                    }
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
        opacity = opacity
    )

    fun selectTool(t: Tool) {
        if (tool == Tool.PEN && t != Tool.PEN) {
            state.commitPen(false, style)
        }
        tool = t
        notice = ""
    }

    val targetColor = when (colorTarget) {
        ColorTarget.CONTORNO -> strokeColor
        ColorTarget.PREENCHIMENTO -> fillColor
        ColorTarget.COR2 -> fillColor2
    }

    val hint = when {
        tool == Tool.MOVE && !state.canMove -> "A camada ativa está oculta ou bloqueada."
        tool != Tool.MOVE && !state.canDraw -> "Para desenhar, ativa uma camada vetorial visível e livre."
        else -> notice
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                ScrollRow {
                    toolList.forEach { (t, label) ->
                        ToolButton(label, selected = tool == t) { selectTool(t) }
                    }
                }
                ScrollRow {
                    ToolButton("Desfazer", enabled = state.canUndo) { state.undo() }
                    ToolButton("Refazer", enabled = state.canRedo) { state.redo() }
                    ToolButton("Limpar camada", enabled = state.elements.isNotEmpty()) { state.clearActiveLayer() }
                    ToolButton("Repor vista") { view.reset() }
                    ToolButton(if (dark) "Tema claro" else "Tema escuro") { dark = !dark }
                    ToolButton(if (layersOpen) "Ocultar camadas" else "Camadas") { layersOpen = !layersOpen }
                    ToolButton(if (panelOpen) "Ocultar estilo" else "Mostrar estilo") { panelOpen = !panelOpen }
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

                if (panelOpen) {
                    ScrollRow {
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
                        palette.forEach { c ->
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
                                    .clickable {
                                        when (colorTarget) {
                                            ColorTarget.CONTORNO -> strokeColor = c
                                            ColorTarget.PREENCHIMENTO -> fillColor = c
                                            ColorTarget.COR2 -> fillColor2 = c
                                        }
                                    }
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
                                else -> "Novo texto"
                            }
                        )
                    },
                    text = {
                        OutlinedTextField(
                            value = dialogText,
                            onValueChange = { dialogText = it },
                            singleLine = true
                        )
                    }
                )
            }
        }
    }
}
