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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
    onImport: (Boolean) -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onNewText: () -> Unit,
    onNotice: (String) -> Unit
) {
    val a = state.active
    val c = MaterialTheme.colorScheme
    var filter by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(emptySet<Int>()) }

    val animated = state.animation.tracks.filter { !it.ref.channel.isBone }.map { it.ref.id }.toSet()
    val rows = state.displayList().filter { (l, _) ->
        val hidden = l.parentId != NO_PARENT && l.parentId in closed
        !hidden && when (filter) {
            1 -> l.type != LayerType.GROUP
            2 -> l.id in animated || l.boundBoneId >= 0 || l.mesh != null
            else -> true
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            listOf("Todas", "Desenho", "Animação").forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (filter == i) c.primary else c.surfaceVariant)
                        .clickable { filter = i }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, fontSize = 11.sp, color = if (filter == i) c.onPrimary else c.onSurface)
                }
            }
        }

        rows.forEach { (l, depth) ->
            val on = l.id == state.activeId
            val ink = if (on) c.onPrimary else c.onSurface
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = (4 + 12 * depth).dp, end = 4.dp, top = 1.dp, bottom = 1.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) c.primary else c.surfaceVariant.copy(alpha = 0.5f))
                    .clickable { state.setActive(l.id) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.clickable { state.toggleVisible(l.id) }.padding(7.dp)) {
                    Glyph(Ico.EYE, if (l.visible) ink else ink.copy(alpha = 0.25f))
                }
                Box(Modifier.width(42.dp).height(34.dp), contentAlignment = Alignment.Center) {
                    if (l.type == LayerType.GROUP) Glyph(Ico.FOLDER, ink) else LayerThumb(state, l)
                }
                Text(
                    l.name,
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = ink,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                )
                if (l.type == LayerType.GROUP) {
                    Text(
                        if (l.id in closed) "⌄" else "⌃",
                        color = ink,
                        modifier = Modifier
                            .clickable { closed = if (l.id in closed) closed - l.id else closed + l.id }
                            .padding(6.dp)
                    )
                }
                Box(Modifier.clickable { state.toggleLocked(l.id) }.padding(6.dp)) {
                    Glyph(Ico.LOCK, if (l.locked) ink else ink.copy(alpha = 0.25f))
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Action(Ico.PLUS, "Nova", adding, Modifier.weight(1f)) { adding = !adding; config = false }
            Action(Ico.COPY, "Duplicar", false, Modifier.weight(1f)) {
                if (a != null && !state.duplicateActive()) onNotice(LIMIT)
            }
            Action(Ico.TRASH, "Eliminar", false, Modifier.weight(1f)) { if (a != null) state.deleteActive() }
            Action(Ico.SLIDERS, "Config.", config, Modifier.weight(1f)) { config = !config; adding = false }
        }

        if (adding) {
            MenuRow(Ico.PENCIL, "Camada vetorial") {
                if (!state.addLayer(LayerType.VECTOR)) onNotice(LIMIT)
                adding = false
            }
            MenuRow(Ico.FOLDER, "Grupo") {
                if (!state.addLayer(LayerType.GROUP)) onNotice(LIMIT)
                adding = false
            }
            MenuRow(Ico.TEXT, "Texto") { adding = false; onNewText() }
            MenuRow(Ico.IMAGE, "Imagem") { adding = false; onImport(false) }
            MenuRow(Ico.IMAGE, "Referência") { adding = false; onImport(true) }
        }

        if (config && a != null) {
            MenuRow(Ico.TEXT, "Renomear") { onRename() }
            if (a.type == LayerType.TEXT) MenuRow(Ico.PENCIL, "Editar texto") { onEditText() }
            MenuRow(Ico.UP, "Subir") { state.moveActive(true) }
            MenuRow(Ico.DOWN, "Descer") { state.moveActive(false) }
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

        if (a != null) {
            SliderRow(
                "Opacidade", a.opacity, 0f..1f,
                (a.opacity * 100).toInt().toString() + "%",
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateActiveCoalesced { it.copy(opacity = v) } }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bloquear", fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = a.locked, onCheckedChange = { state.toggleLocked(a.id) })
            }
            val grouped = a.type == LayerType.GROUP || a.parentId != NO_PARENT
            MenuRow(Ico.FOLDER, if (grouped) "Desagrupar" else "Agrupar") {
                if (grouped) state.ungroupActive() else if (!state.groupActive()) onNotice(LIMIT)
            }
        }
    }
}

@Composable
private fun LayerThumb(state: DrawingState, l: Layer) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val image = remember(l, state.settings) {
        miniature(state, density, 96) { drawLayerContent(state, l, measurer) }
    }
    Image(
        image,
        contentDescription = null,
        modifier = Modifier.size(42.dp, 34.dp).background(Color.White, RoundedCornerShape(5.dp))
    )
}

@Composable
private fun Action(icon: Ico, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ink = if (selected) c.onPrimary else c.onSurface
    Column(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) c.primary else c.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Glyph(icon, ink)
        Text(label, fontSize = 9.sp, maxLines = 1, color = ink)
    }
}
