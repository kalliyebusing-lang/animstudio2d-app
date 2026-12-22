package com.animstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Tool
import com.animstudio.rig.AppMode
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.PendingAction
import com.animstudio.rig.addChildBone
import com.animstudio.rig.addIk
import com.animstudio.rig.addParentBone
import com.animstudio.rig.addPin
import com.animstudio.rig.bindActiveLayer
import com.animstudio.rig.deleteBone
import com.animstudio.rig.duplicateBone
import com.animstudio.rig.removeChain
import com.animstudio.rig.reparentBone
import com.animstudio.rig.resetPose
import com.animstudio.rig.unbindActiveLayer

private enum class RigTab { OSSO, POSE, IK, LIMITES, CADEIA, PONTOS, SMART, MALHA, CAMADAS }

internal val rigToolList = listOf(
    Tool.BONE_CREATE to "Criar osso",
    Tool.BONE_EDIT to "Editar osso",
    Tool.BONE_POSE to "Pose",
    Tool.MESH_MOVE to "Vértices",
    Tool.MESH_PAINT to "Pesos",
    Tool.PT_EDIT to "Pontos",
    Tool.BONE_CHAIN to "Cadeia mole"
)

@Composable
internal fun ModeBar(mode: AppMode, onMode: (AppMode) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ModeButton("DESENHAR", mode == AppMode.DRAW, Modifier.weight(1f)) { onMode(AppMode.DRAW) }
        ModeButton("RIG", mode == AppMode.RIG, Modifier.weight(1f)) { onMode(AppMode.RIG) }
        ModeButton("ANIMAR", mode == AppMode.ANIMATE, Modifier.weight(1f)) { onMode(AppMode.ANIMATE) }
    }
}

@Composable
private fun ModeButton(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pad = PaddingValues(vertical = 10.dp)
    if (selected) {
        Button(onClick = onClick, modifier = modifier, contentPadding = pad) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, contentPadding = pad) { Text(text) }
    }
}

private fun tabLabel(t: RigTab): String = when (t) {
    RigTab.OSSO -> "Osso"
    RigTab.POSE -> "Pose"
    RigTab.IK -> "IK, pin e alvo"
    RigTab.LIMITES -> "Limites"
    RigTab.CADEIA -> "Cadeia mole"
    RigTab.PONTOS -> "Pontos"
    RigTab.SMART -> "Smart Bones"
    RigTab.MALHA -> "Malha"
    RigTab.CAMADAS -> "Camadas"
}

@Composable
internal fun RigPanel(state: DrawingState, onTool: (Tool) -> Unit = {}) {
    var tab by remember { mutableStateOf(RigTab.OSSO) }
    var chainLen by remember { mutableIntStateOf(2) }
    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    val sel = state.bones.firstOrNull { it.id == state.selectedBone }
    val chain = if (sel != null) state.ikChains.firstOrNull { it.tipId == sel.id } else null
    val parentName = if (sel != null) state.bones.firstOrNull { it.id == sel.parentId }?.name else null

    val info = when {
        state.recording != null ->
            "A gravar a ação " + (state.recording?.name ?: "") +
                ". Usa Pose, camadas e vértices; depois toca em Guardar ação (separador Smart Bones)."
        state.rigPending == PendingAction.REPARENT -> "Toca no osso que será o novo pai."
        state.rigPending == PendingAction.AIM -> "Toca no osso para onde este osso vai olhar."
        state.rigPending == PendingAction.DRIVER -> "Toca no osso que vai comandar este."
        sel == null -> "Toca num osso para o selecionar. Com Criar osso, arrasta no palco para desenhar um."
        else -> "Osso: " + sel.name +
            (if (parentName != null) " (filho de " + parentName + ")" else " (raiz)") +
            (if (chain != null) (if (chain.pinned) " · Pin" else " · IK") else "")
    }

    Column(Modifier.fillMaxWidth()) {
        Text(info, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        if (state.rigNotice.isNotEmpty()) {
            Text(state.rigNotice, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
        ScrollRow {
            RigTab.entries.forEach { t ->
                ToolButton(tabLabel(t), selected = tab == t) { tab = t }
            }
            if (state.rigPending != PendingAction.NONE) {
                ToolButton("Cancelar") { state.rigPending = PendingAction.NONE }
            }
        }

        if (tab == RigTab.MALHA) {
            MeshTab(state)
        }

        if (tab == RigTab.SMART) {
            SmartTab(state, onTool)
        }

        if (tab == RigTab.CADEIA) {
            ChainTab(state, onTool)
        }

        if (tab == RigTab.PONTOS) {
            PointsTab(state, onTool)
        }

        if (sel != null && tab != RigTab.MALHA && tab != RigTab.SMART && tab != RigTab.PONTOS && tab != RigTab.CADEIA) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (tab) {
                    RigTab.OSSO -> {
                        ScrollRow {
                            ToolButton("Filho") {
                                if (state.addChildBone(sel.id) < 0) state.rigNotice = "Não foi possível criar o filho."
                            }
                            ToolButton("Pai novo") { state.addParentBone(sel.id) }
                            ToolButton("Mudar pai") {
                                state.rigNotice = ""
                                state.rigPending = PendingAction.REPARENT
                            }
                            ToolButton("Sem pai", enabled = sel.parentId != NO_BONE) {
                                state.reparentBone(sel.id, NO_BONE)
                            }
                            ToolButton("Duplicar") { state.duplicateBone(sel.id) }
                            ToolButton("Eliminar") { state.deleteBone(sel.id) }
                        }
                        ScrollRow {
                            ToolButton("Renomear") {
                                renameText = sel.name
                                renameOpen = true
                            }
                            ToolButton(if (sel.visible) "Ocultar" else "Mostrar") {
                                state.updateBone(sel.id) { it.copy(visible = !it.visible) }
                            }
                            ToolButton(if (sel.locked) "Desbloquear" else "Bloquear") {
                                state.updateBone(sel.id) { it.copy(locked = !it.locked) }
                            }
                            ToolButton(if (sel.control) "Controlo: sim" else "Controlo: não") {
                                state.updateBone(sel.id) { it.copy(control = !it.control) }
                            }
                            ToolButton(if (sel.shy) "Shy: sim" else "Shy: não") {
                                state.updateBone(sel.id) { it.copy(shy = !it.shy) }
                            }
                            ToolButton(if (state.showShy) "Bones shy: visíveis" else "Bones shy: ocultos") {
                                state.showShy = !state.showShy
                            }
                            ToolButton("Cor do osso") {
                                state.updateBone(sel.id) { it.copy(color = (it.color + 1) % 8) }
                            }
                            ToolButton("Grupo: " + (if (sel.group.isEmpty()) "-" else sel.group)) {
                                val gl = listOf("", "Cabeça", "Tronco", "Braço", "Perna", "Rosto", "Extra")
                                val gi = gl.indexOf(sel.group)
                                state.updateBone(sel.id) { it.copy(group = gl[(gi + 1) % gl.size]) }
                            }
                            ToolButton(
                                if (sel.independent) "Ângulo independente: sim" else "Ângulo independente: não"
                            ) {
                                state.updateBone(sel.id) { it.copy(independent = !it.independent) }
                            }
                        }
                    }
                    RigTab.POSE -> {
                        SliderRow(
                            "Ângulo", sel.poseAngle, -180f..180f,
                            sel.poseAngle.toInt().toString() + "°",
                            onFinished = { state.endCoalesce() }
                        ) { v -> state.updateBone(sel.id, true) { it.copy(poseAngle = v) } }
                        SliderRow(
                            "Escala", sel.poseScale, 0.2f..3f,
                            "%.2f".format(sel.poseScale),
                            onFinished = { state.endCoalesce() }
                        ) { v -> state.updateBone(sel.id, true) { it.copy(poseScale = v) } }
                        SliderRow(
                            "Posição X", sel.poseX, -400f..400f,
                            sel.poseX.toInt().toString(),
                            onFinished = { state.endCoalesce() }
                        ) { v -> state.updateBone(sel.id, true) { it.copy(poseX = v) } }
                        SliderRow(
                            "Posição Y", sel.poseY, -400f..400f,
                            sel.poseY.toInt().toString(),
                            onFinished = { state.endCoalesce() }
                        ) { v -> state.updateBone(sel.id, true) { it.copy(poseY = v) } }
                        ScrollRow {
                            ToolButton("Repor este osso") {
                                state.updateBone(sel.id) {
                                    it.copy(poseX = 0f, poseY = 0f, poseAngle = 0f, poseScale = 1f)
                                }
                            }
                            ToolButton("Repor pose toda") { state.resetPose() }
                        }
                    }
                    RigTab.IK -> {
                        ScrollRow {
                            Text("Cadeia: $chainLen")
                            ToolButton("-", enabled = chainLen > 2) { chainLen -= 1 }
                            ToolButton("+", enabled = chainLen < 6) { chainLen += 1 }
                            ToolButton("IK + alvo", enabled = chain == null) {
                                state.rigNotice = state.addIk(sel.id, chainLen) ?: ""
                            }
                            ToolButton("Pin", enabled = chain == null) {
                                state.rigNotice = state.addPin(sel.id, chainLen) ?: ""
                            }
                        }
                        if (chain != null) {
                            SliderRow(
                                "IK / FK", chain.blend, 0f..1f,
                                (chain.blend * 100).toInt().toString() + "%",
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateChain(chain.id, true) { it.copy(blend = v) } }
                            ScrollRow {
                                ToolButton(if (chain.pinned) "Remover pin" else "Remover IK") {
                                    state.removeChain(chain.id)
                                }
                                ToolButton(if (chain.enabled) "Desativar" else "Ativar") {
                                    state.updateChain(chain.id) { it.copy(enabled = !it.enabled) }
                                }
                                if (!chain.pinned) {
                                    ToolButton("Selecionar alvo") { state.selectedBone = chain.targetBoneId }
                                }
                            }
                        }
                        ScrollRow {
                            ToolButton("Olhar para...") {
                                state.rigNotice = ""
                                state.rigPending = PendingAction.AIM
                            }
                            ToolButton("Parar de olhar", enabled = sel.aimTargetId != NO_BONE) {
                                state.updateBone(sel.id) { it.copy(aimTargetId = NO_BONE) }
                            }
                        }
                    }
                    RigTab.LIMITES -> {
                        ScrollRow {
                            ToolButton(if (sel.limitRot) "Limite de rotação: sim" else "Limite de rotação: não") {
                                state.updateBone(sel.id) { it.copy(limitRot = !it.limitRot) }
                            }
                        }
                        if (sel.limitRot) {
                            SliderRow(
                                "Mínimo", sel.minRot, -180f..0f,
                                sel.minRot.toInt().toString() + "°",
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateBone(sel.id, true) { it.copy(minRot = v) } }
                            SliderRow(
                                "Máximo", sel.maxRot, 0f..180f,
                                sel.maxRot.toInt().toString() + "°",
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateBone(sel.id, true) { it.copy(maxRot = v) } }
                        }
                        ScrollRow {
                            ToolButton(if (sel.limitScale) "Limite de escala: sim" else "Limite de escala: não") {
                                state.updateBone(sel.id) { it.copy(limitScale = !it.limitScale) }
                            }
                        }
                        if (sel.limitScale) {
                            SliderRow(
                                "Mínima", sel.minScale, 0.1f..1f,
                                "%.2f".format(sel.minScale),
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateBone(sel.id, true) { it.copy(minScale = v) } }
                            SliderRow(
                                "Máxima", sel.maxScale, 1f..4f,
                                "%.2f".format(sel.maxScale),
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateBone(sel.id, true) { it.copy(maxScale = v) } }
                        }
                        ScrollRow {
                            ToolButton(if (sel.limitPos) "Limite de posição: sim" else "Limite de posição: não") {
                                state.updateBone(sel.id) { it.copy(limitPos = !it.limitPos) }
                            }
                        }
                        if (sel.limitPos) {
                            SliderRow(
                                "Distância", sel.maxPos, 0f..500f,
                                sel.maxPos.toInt().toString(),
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateBone(sel.id, true) { it.copy(maxPos = v) } }
                        }
                        ScrollRow {
                            ToolButton("Seguir osso...") {
                                state.rigNotice = ""
                                state.rigPending = PendingAction.DRIVER
                            }
                            ToolButton("Largar", enabled = sel.driverId != NO_BONE) {
                                state.updateBone(sel.id) { it.copy(driverId = NO_BONE) }
                            }
                        }
                        if (sel.driverId != NO_BONE) {
                            SliderRow(
                                "Fator", sel.driverFactor, -2f..2f,
                                "%.2f".format(sel.driverFactor),
                                onFinished = { state.endCoalesce() }
                            ) { v -> state.updateBone(sel.id, true) { it.copy(driverFactor = v) } }
                        }
                    }
                    RigTab.CADEIA -> {
                    }
                    RigTab.PONTOS -> {
                    }
                    RigTab.SMART -> {
                    }
                    RigTab.MALHA -> {
                    }
                    RigTab.CAMADAS -> {
                        val layer = state.active
                        val boundName = if (layer != null) {
                            state.bones.firstOrNull { it.id == layer.boundBoneId }?.name
                        } else {
                            null
                        }
                        Text(
                            "Camada ativa: " + (layer?.name ?: "-") +
                                (if (boundName != null) " → ligada a " + boundName else " (sem osso)"),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        ScrollRow {
                            ToolButton("Ligar camada ao osso") {
                                state.rigNotice = state.bindActiveLayer(sel.id) ?: ""
                            }
                            ToolButton("Desligar", enabled = layer != null && layer.boundBoneId != NO_BONE) {
                                state.unbindActiveLayer()
                            }
                        }
                        Text(
                            "Escolhe a camada na lista de Camadas. Ligação de camada inteira (Layer Binding). " +
                                "Region e Flexi-Binding chegam com a malha.",
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }

    if (renameOpen && sel != null) {
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) {
                        state.updateBone(sel.id) { it.copy(name = renameText.take(30)) }
                    }
                    renameOpen = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { renameOpen = false }) { Text("Cancelar") }
            },
            title = { Text("Renomear osso") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true
                )
            }
        )
    }
}
