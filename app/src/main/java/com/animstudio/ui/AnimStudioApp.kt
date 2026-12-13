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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform

private val palette = listOf(
    Color.Black, Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFDD835),
    Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFF8E24AA), Color(0xFF6D4C41)
)

@Composable
fun AnimStudioApp() {
    val system = isSystemInDarkTheme()
    var dark by remember { mutableStateOf(system) }
    val state = remember { DrawingState() }
    val view = remember { ViewTransform() }
    var tool by remember { mutableStateOf(Tool.PENCIL) }
    var color by remember { mutableStateOf(Color.Black) }
    var width by remember { mutableFloatStateOf(6f) }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolButton("Lápis", selected = tool == Tool.PENCIL) { tool = Tool.PENCIL }
                    ToolButton("Borracha", selected = tool == Tool.ERASER) { tool = Tool.ERASER }
                    ToolButton("Desfazer", enabled = state.strokes.isNotEmpty()) { state.undo() }
                    ToolButton("Refazer", enabled = state.redoStack.isNotEmpty()) { state.redo() }
                    ToolButton("Limpar", enabled = state.strokes.isNotEmpty()) { state.clear() }
                    ToolButton("Repor vista") { view.reset() }
                    ToolButton(if (dark) "Tema claro" else "Tema escuro") { dark = !dark }
                }

                DrawingCanvas(
                    state = state,
                    view = view,
                    tool = tool,
                    color = color,
                    width = width,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    palette.forEach { c ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    BorderStroke(
                                        if (c == color) 3.dp else 1.dp,
                                        if (c == color) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline
                                    ),
                                    CircleShape
                                )
                                .clickable { color = c }
                        )
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Espessura")
                    Slider(
                        value = width,
                        onValueChange = { width = it },
                        valueRange = 1f..40f,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    )
                    Text(width.toInt().toString())
                }
            }
        }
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
