package com.animstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.animstudio.engine.LayerType
import com.animstudio.rig.MeshOps
import com.animstudio.rig.SmartChannel
import com.animstudio.rig.addBoneToChain
import com.animstudio.rig.autoWeights
import com.animstudio.rig.bindChain
import com.animstudio.rig.bindChainAll
import com.animstudio.rig.cancelAction
import com.animstudio.rig.chainBones
import com.animstudio.rig.clearWeights
import com.animstudio.rig.createFaceController
import com.animstudio.rig.createMesh
import com.animstudio.rig.finishAction
import com.animstudio.rig.finishChain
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
import com.animstudio.rig.removeAction
import com.animstudio.rig.removeLastBoneOfChain
import com.animstudio.rig.removeMesh
import com.animstudio.rig.setChainFalloff
import com.animstudio.rig.setChainStrength
import com.animstudio.rig.setGroupVisible
import com.animstudio.rig.setSmart
import com.animstudio.rig.smartCount
import com.animstudio.rig.startAction
import com.animstudio.rig.subdivideActiveLayer
import com.animstudio.rig.toggleAction
import com.animstudio.rig.updateChainBones

internal enum class RigTab { OSSO, POSE, IK, LIMITES, CADEIA, PONTOS, SMART, MALHA, CAMADAS }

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

internal fun rigTabLabel(t: RigTab): String = when (t) {
    RigTab.OSSO -> "Osso"
    RigTab.POSE -> "Pose"
    RigTab.IK -> "IK e Alvo"
    RigTab.LIMITES -> "Limites"
    RigTab.CADEIA -> "Cadeia mole"
    RigTab.PONTOS -> "Pontos"
    RigTab.SMART -> "Smart"
    RigTab.MALHA -> "Malha"
    RigTab.CAMADAS -> "Camadas"
}

/** Conteúdo do painel lateral para o separador escolhido (as camadas usam o LayerDock). */
@Composable
internal fun RigPanel(state: DrawingState, tab: RigTab, onTool: (Tool) -> Unit) {
    var chainLen by remember { mutableIntStateOf(2) }
    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    val sel = state.bones.firstOrNull { it.id == state.selectedBone }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (tab) {
            RigTab.MALHA -> MeshTab(state)
            RigTab.SMART -> SmartTab(state, onTool)
            RigTab.CADEIA -> ChainTab(state, onTool)
            RigTab.PONTOS -> PointsTab(state, onTool)
            RigTab.CAMADAS -> LayerBinding(state)
            else -> if (sel == null) {
                Hint("Toca num osso para o selecionar. Com Criar osso, arrasta no palco para desenhar um.")
            } else {
                when (tab) {
                    RigTab.OSSO -> BoneTab(state) {
                        renameText = sel.name
                        renameOpen = true
                    }
                    RigTab.POSE -> BonePoseTab(state)
                    RigTab.IK -> IkTab(state, chainLen) { chainLen = it }
                    else -> LimitTab(state)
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

@Composable
private fun Hint(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 2.dp)
    )
}

// ---------- Osso ----------

@Composable
private fun BoneTab(state: DrawingState, onRename: () -> Unit) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone } ?: return
    Section("Hierarquia") {
        Tiles(
            TileItem("Filho", Ico.PLUS) {
                if (state.addChildBone(sel.id) < 0) state.rigNotice = "Não foi possível criar o filho."
            },
            TileItem("Pai novo", Ico.UP) { state.addParentBone(sel.id) },
            TileItem("Mudar pai", Ico.CHAIN) {
                state.rigNotice = ""
                state.rigPending = PendingAction.REPARENT
            },
            TileItem("Sem pai", Ico.MOVE, enabled = sel.parentId != NO_BONE) {
                state.reparentBone(sel.id, NO_BONE)
            }
        )
    }
    Section("Osso") {
        Tiles(
            TileItem("Renomear", Ico.PENCIL) { onRename() },
            TileItem("Duplicar", Ico.COPY) { state.duplicateBone(sel.id) },
            TileItem("Cor", Ico.PALETTE) {
                state.updateBone(sel.id) { it.copy(color = (it.color + 1) % 8) }
            },
            TileItem("Grupo: " + (if (sel.group.isEmpty()) "-" else sel.group), Ico.LAYERS) {
                val gl = listOf("", "Cabeça", "Tronco", "Braço", "Perna", "Rosto", "Extra")
                val gi = gl.indexOf(sel.group)
                state.updateBone(sel.id) { it.copy(group = gl[(gi + 1) % gl.size]) }
            }
        )
        Tiles(TileItem("Eliminar", Ico.TRASH) { state.deleteBone(sel.id) }, columns = 1)
    }
    Section("Opções") {
        Toggle("Ângulo independente", sel.independent) {
            state.updateBone(sel.id) { it.copy(independent = !it.independent) }
        }
        Toggle("Controlo", sel.control) { state.updateBone(sel.id) { it.copy(control = !it.control) } }
        Toggle("Shy", sel.shy) { state.updateBone(sel.id) { it.copy(shy = !it.shy) } }
        Toggle("Mostrar bones shy", state.showShy) { state.showShy = !state.showShy }
    }
}

// ---------- Pose ----------

@Composable
private fun BonePoseTab(state: DrawingState) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone } ?: return
    val id = sel.id
    fun setAngle(v: Float) = state.updateBone(id, true) { it.copy(poseAngle = v.coerceIn(-180f, 180f)) }
    fun stepAngle(v: Float) {
        setAngle(v)
        state.endCoalesce()
    }

    Section("Ângulo") {
        AngleDial(sel.poseAngle, { setAngle(it) }) { state.endCoalesce() }
        Tiles(
            TileItem("-15°") { stepAngle(sel.poseAngle - 15f) },
            TileItem("-1°") { stepAngle(sel.poseAngle - 1f) },
            TileItem("+1°") { stepAngle(sel.poseAngle + 1f) },
            TileItem("+15°") { stepAngle(sel.poseAngle + 15f) },
            columns = 4
        )
        Tiles(
            TileItem("-90°") { stepAngle(-90f) },
            TileItem("0°") { stepAngle(0f) },
            TileItem("90°") { stepAngle(90f) },
            TileItem("180°") { stepAngle(180f) },
            columns = 4
        )
    }
    Section("Posição  X " + sel.poseX.toInt() + "   Y " + sel.poseY.toInt()) {
        PositionPad(
            sel.poseX, sel.poseY,
            { x, y -> state.updateBone(id, true) { it.copy(poseX = x, poseY = y) } }
        ) { state.endCoalesce() }
        Tiles(
            TileItem("Centrar posição", Ico.FIT) {
                state.updateBone(id) { it.copy(poseX = 0f, poseY = 0f) }
            },
            columns = 1
        )
    }
    Section("Escala") {
        Labeled(
            "Escala", "%.2f".format(sel.poseScale), sel.poseScale, 0.2f..3f,
            onFinished = { state.endCoalesce() }
        ) { v -> state.updateBone(id, true) { it.copy(poseScale = v) } }
        Tiles(
            TileItem("0.5x") { state.updateBone(id) { it.copy(poseScale = 0.5f) } },
            TileItem("1x") { state.updateBone(id) { it.copy(poseScale = 1f) } },
            TileItem("1.5x") { state.updateBone(id) { it.copy(poseScale = 1.5f) } },
            TileItem("2x") { state.updateBone(id) { it.copy(poseScale = 2f) } },
            columns = 4
        )
    }
    Section("Repor") {
        Tiles(
            TileItem("Este osso", Ico.BONE) {
                state.updateBone(id) { it.copy(poseX = 0f, poseY = 0f, poseAngle = 0f, poseScale = 1f) }
            },
            TileItem("Pose toda", Ico.POSE) { state.resetPose() }
        )
    }
}

// ---------- IK, pin e alvo ----------

@Composable
private fun IkTab(state: DrawingState, chainLen: Int, onLen: (Int) -> Unit) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone } ?: return
    val chain = state.ikChains.firstOrNull { it.tipId == sel.id }
    Section("IK e Pin") {
        Stepper("Ossos na cadeia", chainLen, chainLen > 2, chainLen < 6, onLen)
        Tiles(
            TileItem("IK + alvo", Ico.CHAIN, enabled = chain == null) {
                state.rigNotice = state.addIk(sel.id, chainLen) ?: ""
            },
            TileItem("Pin", Ico.LOCK, enabled = chain == null) {
                state.rigNotice = state.addPin(sel.id, chainLen) ?: ""
            }
        )
        if (chain != null) {
            Labeled(
                "IK / FK", (chain.blend * 100).toInt().toString() + "%", chain.blend, 0f..1f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateChain(chain.id, true) { it.copy(blend = v) } }
            Toggle("Ativo", chain.enabled) { state.updateChain(chain.id) { it.copy(enabled = !it.enabled) } }
            Tiles(
                TileItem(if (chain.pinned) "Remover pin" else "Remover IK", Ico.TRASH) {
                    state.removeChain(chain.id)
                },
                TileItem("Selecionar alvo", Ico.POINTS, enabled = !chain.pinned) {
                    state.selectedBone = chain.targetBoneId
                }
            )
        }
    }
    Section("Olhar para") {
        Tiles(
            TileItem("Escolher alvo", Ico.EYE) {
                state.rigNotice = ""
                state.rigPending = PendingAction.AIM
            },
            TileItem("Parar", Ico.TRASH, enabled = sel.aimTargetId != NO_BONE) {
                state.updateBone(sel.id) { it.copy(aimTargetId = NO_BONE) }
            }
        )
    }
}

// ---------- Limites ----------

@Composable
private fun LimitTab(state: DrawingState) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone } ?: return
    val id = sel.id
    Section("Rotação") {
        Toggle("Limitar rotação", sel.limitRot) { state.updateBone(id) { it.copy(limitRot = !it.limitRot) } }
        if (sel.limitRot) {
            Labeled(
                "Mínimo", sel.minRot.toInt().toString() + "°", sel.minRot, -180f..0f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(id, true) { it.copy(minRot = v) } }
            Labeled(
                "Máximo", sel.maxRot.toInt().toString() + "°", sel.maxRot, 0f..180f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(id, true) { it.copy(maxRot = v) } }
        }
    }
    Section("Escala") {
        Toggle("Limitar escala", sel.limitScale) {
            state.updateBone(id) { it.copy(limitScale = !it.limitScale) }
        }
        if (sel.limitScale) {
            Labeled(
                "Mínima", "%.2f".format(sel.minScale), sel.minScale, 0.1f..1f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(id, true) { it.copy(minScale = v) } }
            Labeled(
                "Máxima", "%.2f".format(sel.maxScale), sel.maxScale, 1f..4f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(id, true) { it.copy(maxScale = v) } }
        }
    }
    Section("Posição") {
        Toggle("Limitar posição", sel.limitPos) { state.updateBone(id) { it.copy(limitPos = !it.limitPos) } }
        if (sel.limitPos) {
            Labeled(
                "Distância", sel.maxPos.toInt().toString(), sel.maxPos, 0f..500f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(id, true) { it.copy(maxPos = v) } }
        }
    }
    Section("Seguir outro osso") {
        Tiles(
            TileItem("Escolher osso", Ico.CHAIN) {
                state.rigNotice = ""
                state.rigPending = PendingAction.DRIVER
            },
            TileItem("Largar", Ico.TRASH, enabled = sel.driverId != NO_BONE) {
                state.updateBone(id) { it.copy(driverId = NO_BONE) }
            }
        )
        if (sel.driverId != NO_BONE) {
            Labeled(
                "Fator", "%.2f".format(sel.driverFactor), sel.driverFactor, -2f..2f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(id, true) { it.copy(driverFactor = v) } }
        }
    }
}

// ---------- Ligação de camada ----------

@Composable
internal fun LayerBinding(state: DrawingState) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone }
    val layer = state.active
    val boundName = if (layer != null) {
        state.bones.firstOrNull { it.id == layer.boundBoneId }?.name
    } else {
        null
    }
    Section("Ligação ao osso") {
        Hint((layer?.name ?: "-") + (if (boundName != null) " → ligada a " + boundName else " (sem osso)"))
        Tiles(
            TileItem("Ligar ao osso", Ico.CHAIN, enabled = sel != null) {
                if (sel != null) state.rigNotice = state.bindActiveLayer(sel.id) ?: ""
            },
            TileItem("Desligar", Ico.TRASH, enabled = layer != null && layer.boundBoneId != NO_BONE) {
                state.unbindActiveLayer()
            }
        )
    }
}

// ---------- Cadeia mole ----------

@Composable
private fun ChainTab(state: DrawingState, onTool: (Tool) -> Unit) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone }
    val cid = sel?.chainId ?: 0
    val chain = if (cid != 0) state.chainBones(cid) else emptyList()
    val first = chain.firstOrNull()
    val pts = state.chainPoints

    Section("Nova cadeia") {
        Stepper("Ossos", state.chainCount, state.chainCount > 2 && pts.isEmpty(), state.chainCount < 8 && pts.isEmpty()) {
            state.chainCount = it
        }
        Tiles(
            TileItem("Criar cadeia", Ico.PLUS) {
                onTool(Tool.BONE_CHAIN)
                state.rigNotice = "Toca " + (state.chainCount + 1) +
                    " pontos no palco: início, articulações e fim."
            },
            columns = 1
        )
        if (pts.isNotEmpty()) {
            Hint("Pontos: " + pts.size + " de " + (state.chainCount + 1))
            Tiles(
                TileItem("Concluir", enabled = pts.size >= 3) { state.rigNotice = state.finishChain() ?: "" },
                TileItem("Cancelar") { state.chainPoints = emptyList() }
            )
        }
    }

    if (first == null) {
        Hint(
            "Seleciona um osso de uma cadeia, ou cria uma. A camada ativa liga-se sozinha ao criar. " +
                "Começa a cadeia na ponta de um osso para a prender a ele."
        )
        return
    }

    Section("Cadeia " + cid + ": " + chain.size + " ossos") {
        Tiles(
            TileItem("Mais um osso", Ico.PLUS, enabled = chain.size < 8) {
                state.rigNotice = state.addBoneToChain(cid)
                    ?: "Osso acrescentado. Toca em Ligar para recalcular os pesos."
            },
            TileItem("Tirar último", Ico.TRASH, enabled = chain.size > 2) {
                state.rigNotice = state.removeLastBoneOfChain(cid)
                    ?: "Osso removido. Toca em Ligar para recalcular os pesos."
            }
        )
        Labeled(
            "Falloff", (first.falloff * 100).toInt().toString() + "%", first.falloff, 0f..1f,
            onFinished = { state.endCoalesce() }
        ) { v -> state.setChainFalloff(cid, v) }
        Labeled(
            "Força", "%.2f".format(first.strength), first.strength, 0.2f..3f,
            onFinished = { state.endCoalesce() }
        ) { v -> state.setChainStrength(cid, v) }
    }
    Section("Deformação") {
        Toggle("Bendy", first.bendyOn) {
            val on = !first.bendyOn
            state.updateChainBones(cid, false) { it.copy(bendyOn = on) }
        }
        Labeled(
            "Bendy", (first.bendy * 100).toInt().toString() + "%", first.bendy, 0f..1f,
            onFinished = { state.endCoalesce() }
        ) { v -> state.updateChainBones(cid, true) { it.copy(bendy = v) } }
        Toggle("Squash", first.squashOn) {
            val on = !first.squashOn
            state.updateChainBones(cid, false) { it.copy(squashOn = on) }
        }
        Labeled(
            "Squash", (first.squash * 100).toInt().toString() + "%", first.squash, 0f..1f,
            onFinished = { state.endCoalesce() }
        ) { v -> state.updateChainBones(cid, true) { it.copy(squash = v) } }
    }
    Section("Ligar: " + (state.active?.name ?: "-")) {
        Tiles(
            TileItem("Camada ativa", Ico.CHAIN) {
                state.rigNotice = state.bindChain(cid, state.activeId) ?: "Camada ligada à cadeia."
            },
            TileItem("Todas", Ico.LAYERS) { state.rigNotice = state.bindChainAll(cid) },
            TileItem("Subdividir", Ico.POINTS) {
                state.rigNotice = state.subdivideActiveLayer()
                    ?: "Pontos subdivididos. Toca em Ligar para recalcular os pesos."
            }
        )
        Toggle("Ver pesos", state.showWeights) { state.showWeights = !state.showWeights }
    }
    Hint(
        "Roda ou arrasta um osso em Pose. Falloff alto = corpo mais mole. " +
            "Num retângulo, subdivide duas vezes antes de ligar. " +
            "Vermelho 100%, amarelo 50%, azul 0% do osso selecionado."
    )
}

// ---------- Pontos ----------

@Composable
private fun PointsTab(state: DrawingState, onTool: (Tool) -> Unit) {
    var groupFilter by remember { mutableStateOf("") }
    val layer = state.active
    val isVector = layer != null && layer.type == LayerType.VECTOR
    val sel = state.ptSelection
    val list = state.bones.filter { !it.control && (groupFilter.isEmpty() || it.group == groupFilter) }
    val groups = state.bones.map { it.group }.filter { it.isNotEmpty() }.distinct()
    val chosen = state.bones.firstOrNull { it.id == state.selectedBone }

    if (!isVector) {
        Hint("Ativa uma camada vetorial (em baixo) para ligar os seus pontos aos ossos.")
        return
    }

    Section("Selecionados: " + sel.size) {
        Tiles(TileItem("Ferramenta Pontos", Ico.POINTS) { onTool(Tool.PT_EDIT) }, columns = 1)
        Toggle("Seleção múltipla", state.ptMulti) { state.ptMulti = !state.ptMulti }
        Tiles(
            TileItem("Toda a forma", enabled = sel.isNotEmpty()) { state.ptSelectShape() },
            TileItem("Toda a camada") { state.ptSelectLayer() },
            TileItem("Limpar seleção", enabled = sel.isNotEmpty()) { state.ptSelection = emptyList() }
        )
        Hint("Toca num ponto, ou arrasta no vazio para selecionar vários.")
    }
    Section("Editar pontos") {
        Tiles(
            TileItem("+ Ponto", enabled = sel.size == 1) { state.rigNotice = state.ptAddAfter() ?: "" },
            TileItem("- Ponto", enabled = sel.isNotEmpty()) { state.rigNotice = state.ptDelete() ?: "" },
            TileItem("Suavizar", enabled = sel.isNotEmpty()) { state.ptSmooth() },
            TileItem("Canto", enabled = sel.isNotEmpty()) { state.ptCorner() }
        )
    }
    if (groups.isNotEmpty()) {
        Section("Grupo de ossos") {
            TileList(
                listOf(TileItem("Todos", selected = groupFilter.isEmpty()) { groupFilter = "" }) +
                    groups.map { g -> TileItem(g, selected = groupFilter == g) { groupFilter = g } }
            )
            if (groupFilter.isNotEmpty()) {
                Tiles(
                    TileItem("Ocultar grupo") { state.setGroupVisible(groupFilter, false) },
                    TileItem("Mostrar grupo") { state.setGroupVisible(groupFilter, true) }
                )
            }
        }
    }
    Section("Osso: " + (chosen?.name ?: "nenhum")) {
        TileList(
            list.map { b -> TileItem(b.name, selected = b.id == state.selectedBone) { state.selectedBone = b.id } }
        )
        Tiles(
            TileItem("Ligar 100%", Ico.CHAIN, enabled = sel.isNotEmpty() && chosen != null) {
                state.rigNotice = state.ptLink(state.selectedBone) ?: ""
            },
            TileItem("Desligar", Ico.TRASH, enabled = sel.isNotEmpty()) {
                state.rigNotice = state.ptUnlink() ?: ""
            },
            TileItem("Flexi (suave)") { state.rigNotice = state.ptAuto(true) ?: "" },
            TileItem("Rígido (próximo)") { state.rigNotice = state.ptAuto(false) ?: "" }
        )
        Hint("Flexi e Rígido aplicam-se aos pontos selecionados, ou a todos se não houver seleção.")
    }
    if (sel.isNotEmpty()) {
        Section("Pesos nos pontos") {
            list.forEach { b ->
                val avg = state.ptAvgWeight(b.id)
                Labeled(
                    b.name, (avg * 100).toInt().toString() + "%", avg, 0f..1f,
                    onFinished = { state.endCoalesce() }
                ) { v -> state.ptSetWeight(b.id, v, true) }
            }
        }
    }
    Section("Região de influência") {
        Labeled("Raio", state.regionRadius.toInt().toString(), state.regionRadius, 10f..400f) {
            state.regionRadius = it
        }
        Labeled("Queda", "%.1f".format(state.regionFalloff), state.regionFalloff, 0.5f..4f) {
            state.regionFalloff = it
        }
        if (chosen != null) {
            Labeled(
                "Força", "%.2f".format(chosen.strength), chosen.strength, 0.2f..3f,
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateBone(chosen.id, true) { it.copy(strength = v) } }
        }
        Toggle("Ver região", state.regionPreview) { state.regionPreview = !state.regionPreview }
        Tiles(
            TileItem("Aplicar região", enabled = chosen != null) {
                state.rigNotice = state.ptRegion(state.selectedBone) ?: ""
            },
            columns = 1
        )
    }
    Hint("Pontos: cinzento sem osso; azul 0%, amarelo 50%, vermelho 100% do osso escolhido.")
}

// ---------- Malha ----------

@Composable
private fun MeshTab(state: DrawingState) {
    var cols by remember { mutableIntStateOf(8) }
    var rows by remember { mutableIntStateOf(8) }
    val layer = state.active
    val mesh = layer?.mesh
    val isImage = layer != null && (layer.type == LayerType.IMAGE || layer.type == LayerType.REFERENCE)
    val count = MeshOps.vertexCount(cols, rows)

    if (!isImage) {
        Hint("A malha só se aplica a camadas de imagem. Importa uma imagem e escolhe-a nas camadas em baixo.")
        return
    }

    Section("Grelha: $count de ${MeshOps.MAX_VERTICES} vértices") {
        Stepper("Colunas", cols, cols > 1, cols < 30) { cols = it }
        Stepper("Linhas", rows, rows > 1, rows < 30) { rows = it }
        Tiles(
            TileItem(
                if (mesh == null) "Criar malha" else "Recriar malha",
                Ico.GRID,
                enabled = count <= MeshOps.MAX_VERTICES
            ) { state.rigNotice = state.createMesh(cols, rows) ?: "" },
            columns = 1
        )
    }
    if (mesh == null) return

    Section("Osso a ver ou pintar") {
        TileList(
            state.bones.filter { !it.control }.map { b ->
                TileItem(b.name, selected = b.id == state.selectedBone) { state.selectedBone = b.id }
            }
        )
    }
    Section("Pesos") {
        Tiles(
            TileItem("Auto suaves") { state.rigNotice = state.autoWeights(true) ?: "" },
            TileItem("Auto rígidos") { state.rigNotice = state.autoWeights(false) ?: "" },
            TileItem("Limpar pesos") { state.clearWeights() },
            TileItem("Remover malha", Ico.TRASH) { state.removeMesh() }
        )
    }
    Section("Pincel") {
        Tiles(
            TileItem("Pintar", selected = state.paintMode == 0) { state.paintMode = 0 },
            TileItem("Apagar", selected = state.paintMode == 1) { state.paintMode = 1 },
            TileItem("Suavizar", selected = state.paintMode == 2) { state.paintMode = 2 },
            columns = 3
        )
        Labeled("Raio", state.brushRadius.toInt().toString(), state.brushRadius, 10f..150f) {
            state.brushRadius = it
        }
        Labeled("Força", "%.2f".format(state.brushStrength), state.brushStrength, 0.05f..1f) {
            state.brushStrength = it
        }
    }
    Hint("Vértices: arrasta pontos da malha. Pesos: pinta o osso escolhido. Vermelho 100%, amarelo 50%, azul 0%.")
}

// ---------- Smart Bones ----------

private fun chLabel(c: SmartChannel): String = when (c) {
    SmartChannel.ROTATION -> "Rotação"
    SmartChannel.POS_X -> "Posição X"
    SmartChannel.POS_Y -> "Posição Y"
    SmartChannel.SCALE -> "Escala"
}

private fun chRange(c: SmartChannel): ClosedFloatingPointRange<Float> = when (c) {
    SmartChannel.ROTATION -> -180f..180f
    SmartChannel.POS_X -> -400f..400f
    SmartChannel.POS_Y -> -400f..400f
    SmartChannel.SCALE -> 0.2f..3f
}

private fun chDefaults(c: SmartChannel): Pair<Float, Float> = when (c) {
    SmartChannel.ROTATION -> Pair(0f, 30f)
    SmartChannel.POS_X -> Pair(0f, 100f)
    SmartChannel.POS_Y -> Pair(0f, 100f)
    SmartChannel.SCALE -> Pair(1f, 1.5f)
}

@Composable
private fun SmartTab(state: DrawingState, onTool: (Tool) -> Unit) {
    var channel by remember { mutableStateOf(SmartChannel.ROTATION) }
    var from by remember { mutableFloatStateOf(0f) }
    var to by remember { mutableFloatStateOf(30f) }
    val rec = state.recording
    val sel = state.bones.firstOrNull { it.id == state.selectedBone }

    if (rec != null) {
        Section("A gravar: " + rec.name) {
            Hint(
                chLabel(rec.channel) + " de " + "%.1f".format(rec.from) + " a " + "%.1f".format(rec.to) + ". " +
                    "O Smart Bone está no valor final. Ajusta ossos com Pose, camadas e vértices."
            )
            Tiles(
                TileItem("Guardar ação", Ico.SAVE, selected = true) { state.rigNotice = state.finishAction() ?: "" },
                TileItem("Cancelar", Ico.TRASH) {
                    state.cancelAction()
                    state.rigNotice = ""
                }
            )
        }
        return
    }

    Section("Controladores faciais (" + state.smartCount() + " de 30)") {
        TileList(
            listOf("Sorriso", "Triste", "Zangado", "Piscar", "Sobrancelha").map { kind ->
                TileItem(kind, Ico.PLUS) {
                    state.rigNotice = state.createFaceController(kind) ?: ""
                    channel = SmartChannel.POS_X
                    from = 0f
                    to = 100f
                }
            }
        )
    }
    if (sel == null) {
        Hint("Seleciona um osso, ou cria um controlador facial.")
        return
    }
    Section("Osso: " + sel.name) {
        Toggle("Smart Bone", sel.smart) { state.rigNotice = state.setSmart(sel.id, !sel.smart) ?: "" }
    }
    if (!sel.smart) return

    Section("Nova ação") {
        TileList(
            SmartChannel.entries.map { c ->
                TileItem(chLabel(c), selected = channel == c) {
                    channel = c
                    val d = chDefaults(c)
                    from = d.first
                    to = d.second
                }
            }
        )
        Labeled("Início", "%.1f".format(from), from, chRange(channel)) { from = it }
        Labeled("Fim", "%.1f".format(to), to, chRange(channel)) { to = it }
        Tiles(
            TileItem("Gravar ação", Ico.PLUS) {
                val err = state.startAction(sel.id, channel, from, to)
                state.rigNotice = err ?: ""
                if (err == null) onTool(Tool.BONE_POSE)
            },
            columns = 1
        )
    }
    sel.actions.forEach { a ->
        Section(a.name + (if (a.enabled) "" else " (desativada)")) {
            Hint(
                chLabel(a.channel) + " " + "%.1f".format(a.from) + " a " + "%.1f".format(a.to) +
                    " · " + a.bones.size + " ossos, " + a.layers.size + " camadas, " +
                    a.meshes.size + " malhas, " + a.points.size + " formas"
            )
            Toggle("Ativa", a.enabled) { state.toggleAction(sel.id, a.id) }
            Tiles(
                TileItem("Regravar") {
                    val err = state.startAction(sel.id, a.channel, a.from, a.to, a.id)
                    state.rigNotice = err ?: ""
                    if (err == null) onTool(Tool.BONE_POSE)
                },
                TileItem("Eliminar", Ico.TRASH) { state.removeAction(sel.id, a.id) }
            )
        }
    }
    Hint("Para testar, mexe no canal do osso: separador Pose, ou arrasta a cabeça do osso.")
}
