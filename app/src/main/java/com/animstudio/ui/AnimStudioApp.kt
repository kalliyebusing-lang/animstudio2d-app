package com.animstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform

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
    Tool.EDIT to "Editar"
)

@Composable
fun AnimStudioApp() {
    val system = isSystemInDarkTheme()
    var dark by remember { mutableStateOf(system) }
    val state = remember { DrawingState() }
    val view = remember { ViewTransform() }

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
    }

    val targetColor = when (colorTarget) {
        ColorTarget.CONTORNO -> strokeColor
        ColorTarget.PREENCHIMENTO -> fillColor
        ColorTarget.COR2 -> fillColor2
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
                    ToolButton("Limpar", enabled = state.elements.isNotEmpty()) { state.clear() }
                    ToolButton("Repor vista") { view.reset() }
                    ToolButton(if (dark) "Tema claro" else "Tema escuro") { dark = !dark }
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
        }
    }
}

@Composable
private fun ScrollRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        )
        Text(display)
    }
}

@Composable
private fun ToolButton(
    text: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val pad = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    if (selected) {
        Button(onClick = onClick, enabled = enabled, contentPadding = pad) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = pad) { Text(text) }
    }
}
