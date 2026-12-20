package com.animstudio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.LayerType
import com.animstudio.engine.Tool
import com.animstudio.rig.ptAddAfter
import com.animstudio.rig.ptAuto
import com.animstudio.rig.ptAvgWeight
import com.animstudio.rig.ptCorner
import com.animstudio.rig.ptDelete
import com.animstudio.rig.ptLink
import com.animstudio.rig.ptRegion
import com.animstudio.rig.ptSelectLayer
import com.animstudio.rig.ptSelectShape
import com.animstudio.rig.ptSetWeight
import com.animstudio.rig.ptSmooth
import com.animstudio.rig.ptUnlink
import com.animstudio.rig.setGroupVisible

@Composable
internal fun PointsTab(state: DrawingState, onTool: (Tool) -> Unit) {
    var groupFilter by remember { mutableStateOf("") }
    val layer = state.active
    val isVector = layer != null && layer.type == LayerType.VECTOR
    val sel = state.ptSelection
    val list = state.bones.filter { !it.control && (groupFilter.isEmpty() || it.group == groupFilter) }
    val groups = state.bones.map { it.group }.filter { it.isNotEmpty() }.distinct()
    val chosen = state.bones.firstOrNull { it.id == state.selectedBone }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 270.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (!isVector) {
            Text(
                "Ativa uma camada vetorial (lista de Camadas) para ligar os seus pontos aos ossos.",
                fontSize = 12.sp,
                modifier = Modifier.padding(12.dp)
            )
        } else {
            ScrollRow {
                ToolButton("Ferramenta Pontos") { onTool(Tool.PT_EDIT) }
                ToolButton(if (state.ptMulti) "Multi: sim" else "Multi: não") { state.ptMulti = !state.ptMulti }
                ToolButton("Todos da forma", enabled = sel.isNotEmpty()) { state.ptSelectShape() }
                ToolButton("Todos da camada") { state.ptSelectLayer() }
                ToolButton("Limpar seleção", enabled = sel.isNotEmpty()) { state.ptSelection = emptyList() }
            }
            Text(
                "Pontos selecionados: " + sel.size +
                    ". Toca num ponto, ou arrasta no vazio para selecionar vários.",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            ScrollRow {
                ToolButton("+ Ponto", enabled = sel.size == 1) { state.rigNotice = state.ptAddAfter() ?: "" }
                ToolButton("- Ponto", enabled = sel.isNotEmpty()) { state.rigNotice = state.ptDelete() ?: "" }
                ToolButton("Suavizar", enabled = sel.isNotEmpty()) { state.ptSmooth() }
                ToolButton("Canto", enabled = sel.isNotEmpty()) { state.ptCorner() }
            }

            if (groups.isNotEmpty()) {
                ScrollRow {
                    ToolButton("Todos os ossos", selected = groupFilter.isEmpty()) { groupFilter = "" }
                    groups.forEach { g ->
                        ToolButton(g, selected = groupFilter == g) { groupFilter = g }
                    }
                    if (groupFilter.isNotEmpty()) {
                        ToolButton("Ocultar grupo") { state.setGroupVisible(groupFilter, false) }
                        ToolButton("Mostrar grupo") { state.setGroupVisible(groupFilter, true) }
                    }
                }
            }
            Text(
                "Osso escolhido: " + (chosen?.name ?: "nenhum"),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            ScrollRow {
                list.forEach { b ->
                    ToolButton(b.name, selected = b.id == state.selectedBone) { state.selectedBone = b.id }
                }
            }
            ScrollRow {
                ToolButton("Ligar ao osso (100%)", enabled = sel.isNotEmpty() && chosen != null) {
                    state.rigNotice = state.ptLink(state.selectedBone) ?: ""
                }
                ToolButton("Desligar", enabled = sel.isNotEmpty()) { state.rigNotice = state.ptUnlink() ?: "" }
                ToolButton("Flexi (suave)") { state.rigNotice = state.ptAuto(true) ?: "" }
                ToolButton("Rígido (mais próximo)") { state.rigNotice = state.ptAuto(false) ?: "" }
            }
            Text(
                "Flexi e Rígido aplicam-se aos pontos selecionados, ou a todos se não houver seleção.",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            if (sel.isNotEmpty()) {
                Text(
                    "Peso de cada osso nos pontos selecionados:",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
                list.forEach { b ->
                    val avg = state.ptAvgWeight(b.id)
                    SliderRow(
                        b.name.take(9), avg, 0f..1f,
                        (avg * 100).toInt().toString() + "%",
                        onFinished = { state.endCoalesce() }
                    ) { v -> state.ptSetWeight(b.id, v, true) }
                }
            }

            Text(
                "Região de influência do osso escolhido:",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
            SliderRow("Raio", state.regionRadius, 10f..400f, state.regionRadius.toInt().toString()) {
                state.regionRadius = it
            }
            SliderRow("Queda", state.regionFalloff, 0.5f..4f, "%.1f".format(state.regionFalloff)) {
                state.regionFalloff = it
            }
            if (chosen != null) {
                SliderRow(
                    "Força", chosen.strength, 0.2f..3f, "%.2f".format(chosen.strength),
                    onFinished = { state.endCoalesce() }
                ) { v -> state.updateBone(chosen.id, true) { it.copy(strength = v) } }
            }
            ScrollRow {
                ToolButton(if (state.regionPreview) "Região: visível" else "Região: oculta") {
                    state.regionPreview = !state.regionPreview
                }
                ToolButton("Aplicar região", enabled = chosen != null) {
                    state.rigNotice = state.ptRegion(state.selectedBone) ?: ""
                }
            }
            Text(
                "Pontos: cinzento sem osso; azul 0%, amarelo 50%, vermelho 100% do osso escolhido.",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}
