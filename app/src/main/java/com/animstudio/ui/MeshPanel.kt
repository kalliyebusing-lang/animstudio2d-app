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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.LayerType
import com.animstudio.rig.MeshOps
import com.animstudio.rig.autoWeights
import com.animstudio.rig.clearWeights
import com.animstudio.rig.createMesh
import com.animstudio.rig.removeMesh

@Composable
internal fun MeshTab(state: DrawingState) {
    var cols by remember { mutableIntStateOf(8) }
    var rows by remember { mutableIntStateOf(8) }
    val layer = state.active
    val mesh = layer?.mesh
    val isImage = layer != null && (layer.type == LayerType.IMAGE || layer.type == LayerType.REFERENCE)
    val count = MeshOps.vertexCount(cols, rows)

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 230.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (!isImage) {
            Text(
                "A malha só se aplica a camadas de imagem. Importa uma imagem e escolhe-a na lista de Camadas.",
                fontSize = 12.sp,
                modifier = Modifier.padding(12.dp)
            )
        } else {
            ScrollRow {
                Text("Colunas: $cols")
                ToolButton("-", enabled = cols > 1) { cols -= 1 }
                ToolButton("+", enabled = cols < 30) { cols += 1 }
                Text("Linhas: $rows")
                ToolButton("-", enabled = rows > 1) { rows -= 1 }
                ToolButton("+", enabled = rows < 30) { rows += 1 }
            }
            ScrollRow {
                Text("Vértices: $count de ${MeshOps.MAX_VERTICES}")
                ToolButton(
                    if (mesh == null) "Criar malha" else "Recriar malha",
                    enabled = count <= MeshOps.MAX_VERTICES
                ) { state.rigNotice = state.createMesh(cols, rows) ?: "" }
            }
            if (mesh != null) {
                Text(
                    "Escolhe o osso cujos pesos vais ver ou pintar:",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                ScrollRow {
                    state.bones.filter { !it.control }.forEach { b ->
                        ToolButton(b.name, selected = b.id == state.selectedBone) {
                            state.selectedBone = b.id
                        }
                    }
                }
                ScrollRow {
                    ToolButton("Auto-pesos suaves") { state.rigNotice = state.autoWeights(true) ?: "" }
                    ToolButton("Auto-pesos rígidos") { state.rigNotice = state.autoWeights(false) ?: "" }
                    ToolButton("Limpar pesos") { state.clearWeights() }
                    ToolButton("Remover malha") { state.removeMesh() }
                }
                SliderRow("Raio", state.brushRadius, 10f..150f, state.brushRadius.toInt().toString()) {
                    state.brushRadius = it
                }
                SliderRow("Força", state.brushStrength, 0.05f..1f, "%.2f".format(state.brushStrength)) {
                    state.brushStrength = it
                }
                ScrollRow {
                    ToolButton(
                        when (state.paintMode) {
                            1 -> "Pincel: apagar"
                            2 -> "Pincel: suavizar"
                            else -> "Pincel: pintar"
                        }
                    ) { state.paintMode = (state.paintMode + 1) % 3 }
                }
                Text(
                    "Vértices: arrasta pontos da malha. Pesos: pinta o osso escolhido. " +
                        "Vermelho 100%, amarelo 50%, azul 0%.",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}
