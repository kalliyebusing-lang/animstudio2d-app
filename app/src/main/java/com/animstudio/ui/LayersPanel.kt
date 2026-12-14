package com.animstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Layer
import com.animstudio.engine.LayerType
import com.animstudio.engine.NO_PARENT

private const val LIMIT = "Limite de camadas atingido."

private fun typeTag(l: Layer): String = when (l.type) {
    LayerType.VECTOR -> ""
    LayerType.GROUP -> "[Grupo] "
    LayerType.IMAGE -> "[Imagem] "
    LayerType.TEXT -> "[Texto] "
    LayerType.REFERENCE -> "[Ref.] "
}

@Composable
internal fun LayersPanel(
    state: DrawingState,
    onImport: (Boolean) -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNewText: () -> Unit,
    onNotice: (String) -> Unit
) {
    val a = state.active

    Column(Modifier.fillMaxWidth()) {
        ScrollRow {
            ToolButton("+ Vetorial") {
                if (!state.addLayer(LayerType.VECTOR)) onNotice(LIMIT)
            }
            ToolButton("+ Grupo") {
                if (!state.addLayer(LayerType.GROUP)) onNotice(LIMIT)
            }
            ToolButton("+ Texto") { onNewText() }
            ToolButton("Imagem") { onImport(false) }
            ToolButton("Referência") { onImport(true) }
            ToolButton("Duplicar", enabled = a != null) {
                if (!state.duplicateActive()) onNotice(LIMIT)
            }
            ToolButton("Eliminar", enabled = a != null) { state.deleteActive() }
        }
        ScrollRow {
            ToolButton("Subir", enabled = a != null) { state.moveActive(true) }
            ToolButton("Descer", enabled = a != null) { state.moveActive(false) }
            ToolButton(
                "Agrupar",
                enabled = a != null && a.type != LayerType.GROUP && a.parentId == NO_PARENT
            ) {
                if (!state.groupActive()) onNotice(LIMIT)
            }
            ToolButton(
                "Desagrupar",
                enabled = a != null && (a.type == LayerType.GROUP || a.parentId != NO_PARENT)
            ) { state.ungroupActive() }
            ToolButton("Renomear", enabled = a != null) { onRename() }
            ToolButton("Editar texto", enabled = a != null && a.type == LayerType.TEXT) { onEditText() }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 150.dp)
                .verticalScroll(rememberScrollState())
        ) {
            state.displayList().forEach { (l, depth) ->
                val isActive = l.id == state.activeId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        )
                        .padding(start = (8 + 20 * depth).dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (l.visible) "Ver" else "Oculta",
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clickable { state.toggleVisible(l.id) }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                    )
                    Text(
                        typeTag(l) + l.name,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { state.setActive(l.id) }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                    )
                    Text(
                        if (l.locked) "Bloq." else "Livre",
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clickable { state.toggleLocked(l.id) }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (a != null) {
            SliderRow(
                "Opac. camada", a.opacity, 0f..1f,
                (a.opacity * 100).toInt().toString() + "%",
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(opacity = v) } }
            SliderRow(
                "Rotação", a.rotation, -180f..180f,
                a.rotation.toInt().toString() + "°",
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(rotation = v) } }
            SliderRow(
                "Escala", a.scale, 0.1f..4f,
                "%.2f".format(a.scale),
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(scale = v) } }
        }
    }
}
