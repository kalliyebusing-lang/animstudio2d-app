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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Tool
import com.animstudio.rig.SmartChannel
import com.animstudio.rig.cancelAction
import com.animstudio.rig.createFaceController
import com.animstudio.rig.finishAction
import com.animstudio.rig.removeAction
import com.animstudio.rig.setSmart
import com.animstudio.rig.smartCount
import com.animstudio.rig.startAction
import com.animstudio.rig.toggleAction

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
internal fun SmartTab(state: DrawingState, onTool: (Tool) -> Unit) {
    var channel by remember { mutableStateOf(SmartChannel.ROTATION) }
    var from by remember { mutableFloatStateOf(0f) }
    var to by remember { mutableFloatStateOf(30f) }
    val rec = state.recording
    val sel = state.bones.firstOrNull { it.id == state.selectedBone }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (rec != null) {
            Text(
                "A gravar: " + rec.name + " (" + chLabel(rec.channel) + " de " +
                    "%.1f".format(rec.from) + " a " + "%.1f".format(rec.to) + "). " +
                    "O Smart Bone está no valor final. Ajusta ossos com Pose, camadas e vértices.",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            ScrollRow {
                ToolButton("Guardar ação") { state.rigNotice = state.finishAction() ?: "" }
                ToolButton("Cancelar") {
                    state.cancelAction()
                    state.rigNotice = ""
                }
            }
        } else {
            Text(
                "Smart Bones: " + state.smartCount() + " de 30. Controladores faciais:",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            ScrollRow {
                listOf("Sorriso", "Triste", "Zangado", "Piscar", "Sobrancelha").forEach { kind ->
                    ToolButton(kind) {
                        state.rigNotice = state.createFaceController(kind) ?: ""
                        channel = SmartChannel.POS_X
                        from = 0f
                        to = 100f
                    }
                }
            }
            if (sel == null) {
                Text(
                    "Seleciona um osso, ou cria um controlador facial.",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            } else {
                ScrollRow {
                    ToolButton(if (sel.smart) "Smart Bone: sim" else "Smart Bone: não") {
                        state.rigNotice = state.setSmart(sel.id, !sel.smart) ?: ""
                    }
                }
                if (sel.smart) {
                    ScrollRow {
                        SmartChannel.entries.forEach { c ->
                            ToolButton(chLabel(c), selected = channel == c) {
                                channel = c
                                val d = chDefaults(c)
                                from = d.first
                                to = d.second
                            }
                        }
                    }
                    SliderRow("Início", from, chRange(channel), "%.1f".format(from)) { from = it }
                    SliderRow("Fim", to, chRange(channel), "%.1f".format(to)) { to = it }
                    ScrollRow {
                        ToolButton("Nova ação (gravar)") {
                            val err = state.startAction(sel.id, channel, from, to)
                            state.rigNotice = err ?: ""
                            if (err == null) onTool(Tool.BONE_POSE)
                        }
                    }
                    sel.actions.forEach { a ->
                        Text(
                            a.name + " · " + chLabel(a.channel) + " " + "%.1f".format(a.from) +
                                " a " + "%.1f".format(a.to) +
                                (if (a.enabled) "" else " (desativada)") +
                                " · " + a.bones.size + " ossos, " + a.layers.size + " camadas, " +
                                a.meshes.size + " malhas, " + a.points.size + " formas",
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                        ScrollRow {
                            ToolButton("Regravar") {
                                val err = state.startAction(sel.id, a.channel, a.from, a.to, a.id)
                                state.rigNotice = err ?: ""
                                if (err == null) onTool(Tool.BONE_POSE)
                            }
                            ToolButton(if (a.enabled) "Desativar" else "Ativar") {
                                state.toggleAction(sel.id, a.id)
                            }
                            ToolButton("Eliminar") { state.removeAction(sel.id, a.id) }
                        }
                    }
                    Text(
                        "Para testar, mexe no canal do osso: separador Pose, ou arrasta a cabeça do osso.",
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
