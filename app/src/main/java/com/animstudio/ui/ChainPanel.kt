package com.animstudio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Tool
import com.animstudio.rig.addBoneToChain
import com.animstudio.rig.bindChain
import com.animstudio.rig.bindChainAll
import com.animstudio.rig.chainBones
import com.animstudio.rig.finishChain
import com.animstudio.rig.removeLastBoneOfChain
import com.animstudio.rig.setChainFalloff
import com.animstudio.rig.setChainStrength
import com.animstudio.rig.subdivideActiveLayer
import com.animstudio.rig.updateChainBones

@Composable
internal fun ChainTab(state: DrawingState, onTool: (Tool) -> Unit) {
    val sel = state.bones.firstOrNull { it.id == state.selectedBone }
    val cid = sel?.chainId ?: 0
    val chain = if (cid != 0) state.chainBones(cid) else emptyList()
    val first = chain.firstOrNull()
    val pts = state.chainPoints

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 270.dp)
            .verticalScroll(rememberScrollState())
    ) {
        ScrollRow {
            ToolButton("Criar cadeia") {
                onTool(Tool.BONE_CHAIN)
                state.rigNotice = "Toca " + (state.chainCount + 1) +
                    " pontos no palco: início, articulações e fim."
            }
            Text("Ossos: " + state.chainCount)
            ToolButton("-", enabled = state.chainCount > 2 && pts.isEmpty()) { state.chainCount -= 1 }
            ToolButton("+", enabled = state.chainCount < 8 && pts.isEmpty()) { state.chainCount += 1 }
        }
        if (pts.isNotEmpty()) {
            ScrollRow {
                Text("Pontos: " + pts.size + " de " + (state.chainCount + 1))
                ToolButton("Concluir", enabled = pts.size >= 3) { state.rigNotice = state.finishChain() ?: "" }
                ToolButton("Cancelar") { state.chainPoints = emptyList() }
            }
        }

        if (first == null) {
            Text(
                "Seleciona um osso de uma cadeia, ou cria uma. A camada ativa liga-se sozinha ao criar. " +
                    "Começa a cadeia na ponta de um osso para a prender a ele.",
                fontSize = 12.sp,
                modifier = Modifier.padding(12.dp)
            )
        } else {
            Text(
                "Cadeia " + cid + ": " + chain.size + " ossos. Camada ativa: " + (state.active?.name ?: "-"),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
            ScrollRow {
                ToolButton("+ Osso à cadeia", enabled = chain.size < 8) {
                    state.rigNotice = state.addBoneToChain(cid)
                        ?: "Osso acrescentado. Toca em Ligar para recalcular os pesos."
                }
                ToolButton("- Último osso", enabled = chain.size > 2) {
                    state.rigNotice = state.removeLastBoneOfChain(cid)
                        ?: "Osso removido. Toca em Ligar para recalcular os pesos."
                }
            }
            SliderRow(
                "Falloff", first.falloff, 0f..1f,
                (first.falloff * 100).toInt().toString() + "%",
                onFinished = { state.endCoalesce() }
            ) { v -> state.setChainFalloff(cid, v) }
            SliderRow(
                "Força", first.strength, 0.2f..3f,
                "%.2f".format(first.strength),
                onFinished = { state.endCoalesce() }
            ) { v -> state.setChainStrength(cid, v) }
            ScrollRow {
                ToolButton(if (first.bendyOn) "Bendy: ligado" else "Bendy: desligado") {
                    val on = !first.bendyOn
                    state.updateChainBones(cid, false) { it.copy(bendyOn = on) }
                }
                ToolButton(if (first.squashOn) "Squash: ligado" else "Squash: desligado") {
                    val on = !first.squashOn
                    state.updateChainBones(cid, false) { it.copy(squashOn = on) }
                }
            }
            SliderRow(
                "Bendy", first.bendy, 0f..1f,
                (first.bendy * 100).toInt().toString() + "%",
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateChainBones(cid, true) { it.copy(bendy = v) } }
            SliderRow(
                "Squash", first.squash, 0f..1f,
                (first.squash * 100).toInt().toString() + "%",
                onFinished = { state.endCoalesce() }
            ) { v -> state.updateChainBones(cid, true) { it.copy(squash = v) } }
            ScrollRow {
                ToolButton("Ligar camada ativa") {
                    state.rigNotice = state.bindChain(cid, state.activeId) ?: "Camada ligada à cadeia."
                }
                ToolButton("Ligar todas as camadas") { state.rigNotice = state.bindChainAll(cid) }
                ToolButton("Subdividir pontos") {
                    state.rigNotice = state.subdivideActiveLayer()
                        ?: "Pontos subdivididos. Toca em Ligar para recalcular os pesos."
                }
                ToolButton(if (state.showWeights) "Ver pesos: sim" else "Ver pesos: não") {
                    state.showWeights = !state.showWeights
                }
            }
            Text(
                "Roda ou arrasta um osso em Pose. Falloff alto = corpo mais mole. " +
                    "Num retângulo, subdivide duas vezes antes de ligar. " +
                    "Vermelho 100%, amarelo 50%, azul 0% do osso selecionado.",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}
