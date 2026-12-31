package com.animstudio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Layer
import com.animstudio.engine.LayerType
import com.animstudio.engine.NO_PARENT

private const val LIMIT = "Limite de camadas atingido."

@Composable
internal fun LayersPanel(
    state: DrawingState,
    adding: Boolean,
    onAdded: () -> Unit,
    onImport: (Boolean) -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNewText: () -> Unit,
    onNotice: (String) -> Unit
) {
    val a = state.active
    val c = MaterialTheme.colorScheme
    var menuFor by remember { mutableIntStateOf(-1) }
    var transform by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(emptySet<Int>()) }

    Column(Modifier.fillMaxWidth()) {
        if (adding) {
            MenuRow(Ico.PENCIL, "Camada vetorial") {
                if (!state.addLayer(LayerType.VECTOR)) onNotice(LIMIT)
                onAdded()
            }
            MenuRow(Ico.FOLDER, "Grupo") {
                if (!state.addLayer(LayerType.GROUP)) onNotice(LIMIT)
                onAdded()
            }
            MenuRow(Ico.TEXT, "Texto") { onAdded(); onNewText() }
            MenuRow(Ico.IMAGE, "Imagem") { onAdded(); onImport(false) }
            MenuRow(Ico.IMAGE, "Referência") { onAdded(); onImport(true) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.outline))
        }

        state.displayList()
            .filter { (l, _) -> l.parentId == NO_PARENT || l.parentId !in closed }
            .forEach { (l, depth) ->
                val on = l.id == state.activeId
                val ink = if (on) c.onPrimary else c.onSurface
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = (4 + 12 * depth).dp, end = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) c.primary else Color.Transparent)
                        .clickable { state.setActive(l.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clickable { state.toggleVisible(l.id) }.padding(6.dp)) {
                        Glyph(Ico.EYE, if (l.visible) ink else ink.copy(alpha = 0.25f))
                    }
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        if (l.type == LayerType.GROUP) {
                            Box(
                                Modifier.clickable {
                                    closed = if (l.id in closed) closed - l.id else closed + l.id
                                }
                            ) { Glyph(Ico.FOLDER, if (l.id in closed) ink.copy(alpha = 0.5f) else ink) }
                        } else {
                            LayerThumb(state, l)
                        }
                    }
                    Text(
                        l.name,
                        fontSize = 13.sp,
                        maxLines = 1,
                        color = ink,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    if (l.locked) Glyph(Ico.LOCK, ink)
                    Box {
                        Text(
                            "⋮",
                            fontSize = 20.sp,
                            color = ink,
                            modifier = Modifier
                                .clickable {
                                    state.setActive(l.id)
                                    menuFor = l.id
                                }
                                .padding(horizontal = 8.dp)
                        )
                        DropdownMenu(expanded = menuFor == l.id, onDismissRequest = { menuFor = -1 }) {
                            @Composable
                            fun item(icon: Ico, text: String, action: () -> Unit) {
                                DropdownMenuItem(
                                    text = { Text(text, fontSize = 13.sp) },
                                    leadingIcon = { Glyph(icon, c.onSurface) },
                                    onClick = {
                                        menuFor = -1
                                        action()
                                    }
                                )
                            }
                            item(Ico.TEXT, "Renomear", onRename)
                            if (l.type == LayerType.TEXT) item(Ico.PENCIL, "Editar texto", onEditText)
                            item(Ico.COPY, "Duplicar") { if (!state.duplicateActive()) onNotice(LIMIT) }
                            item(Ico.UP, "Subir") { state.moveActive(true) }
                            item(Ico.DOWN, "Descer") { state.moveActive(false) }
                            item(Ico.LOCK, if (l.locked) "Desbloquear" else "Bloquear") {
                                state.toggleLocked(l.id)
                            }
                            val grouped = l.type == LayerType.GROUP || l.parentId != NO_PARENT
                            item(Ico.FOLDER, if (grouped) "Desagrupar" else "Agrupar") {
                                if (grouped) state.ungroupActive() else if (!state.groupActive()) onNotice(LIMIT)
                            }
                            item(Ico.SLIDERS, "Rodar e escalar") { transform = !transform }
                            item(Ico.TRASH, "Eliminar") { state.deleteActive() }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(c.surfaceVariant))
            }

        if (a != null) {
            SliderRow(
                "Opacidade", a.opacity, 0f..1f,
                (a.opacity * 100).toInt().toString() + "%",
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(opacity = v) } }
            if (transform) {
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
}

@Composable
internal fun LayerThumb(state: DrawingState, l: Layer) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val image = remember(l, state.settings) {
        miniature(state, density, 96) { drawLayerContent(state, l, measurer) }
    }
    Image(
        image,
        contentDescription = null,
        modifier = Modifier.size(40.dp).background(Color.White, RoundedCornerShape(5.dp))
    )
}
