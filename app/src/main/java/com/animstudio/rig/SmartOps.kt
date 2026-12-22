package com.animstudio.rig

import androidx.compose.ui.graphics.toArgb
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Layer
import com.animstudio.engine.ShapeData
import kotlin.math.abs

fun DrawingState.smartCount(): Int = bones.count { it.smart }

fun DrawingState.setSmart(id: Int, on: Boolean): String? {
    val b = bones.firstOrNull { it.id == id } ?: return "Seleciona um osso."
    if (on && !b.smart && smartCount() >= Smart.MAX_SMART_BONES) {
        return "Máximo de 30 Smart Bones por personagem."
    }
    updateBone(id) { it.copy(smart = on) }
    return null
}

/** Cria um Smart Bone de controlo (Sorriso, Triste...), pronto para gravar a ação. */
fun DrawingState.createFaceController(kind: String): String? {
    val n = smartCount()
    if (n >= Smart.MAX_SMART_BONES) return "Máximo de 30 Smart Bones por personagem."
    val id = newBoneId()
    beginEdit()
    bones.add(
        Bone(
            id = id,
            name = "Controlo " + kind,
            restX = 70f,
            restY = 100f + 60f * (n % 10),
            length = 40f,
            control = true,
            smart = true
        )
    )
    revision += 1
    selectedBone = id
    return null
}

/** Começa a gravar: o Smart Bone vai para o valor final e tudo o que mexeres fica na ação. */
fun DrawingState.startAction(
    boneId: Int,
    channel: SmartChannel,
    from: Float,
    to: Float,
    replaceId: Int = -1
): String? {
    if (recording != null) return "Já estás a gravar uma ação."
    val b = bones.firstOrNull { it.id == boneId } ?: return "Seleciona um Smart Bone."
    if (!b.smart) return "Este osso não é um Smart Bone."
    if (abs(to - from) < 0.01f) return "O valor final tem de ser diferente do inicial."
    val id = if (replaceId >= 0) replaceId else (b.actions.maxOfOrNull { it.id } ?: 0) + 1
    val name = if (replaceId >= 0) {
        b.actions.firstOrNull { it.id == replaceId }?.name ?: ("Ação " + id)
    } else {
        "Ação " + id
    }
    ensureUids()
    val mark = historySize()
    beginEdit()
    recording = Recording(boneId, id, name, channel, from, to, bones.toList(), layers.toList(), mark)
    val i = bones.indexOfFirst { it.id == boneId }
    if (i >= 0) bones[i] = Smart.setChannel(bones[i], channel, to)
    posedView = true
    revision += 1
    return null
}

private fun DrawingState.restoreBefore(rec: Recording) {
    bones.clear()
    bones.addAll(rec.bonesBefore)
    layers.clear()
    layers.addAll(rec.layersBefore)
}

fun DrawingState.cancelAction() {
    val rec = recording ?: return
    restoreBefore(rec)
    trimHistory(rec.histMark)
    recording = null
    revision += 1
}

/** Compara o estado atual com o de antes da gravação e guarda as diferenças como ação. */
fun DrawingState.finishAction(): String? {
    val rec = recording ?: return "Não estás a gravar nenhuma ação."
    val nowBones = bones.toList()
    val nowLayers = layers.toList()

    val bDeltas = ArrayList<BoneDelta>()
    for (nb in nowBones) {
        if (nb.id == rec.boneId) continue
        val ob = rec.bonesBefore.firstOrNull { it.id == nb.id } ?: continue
        val dA = nb.poseAngle - ob.poseAngle
        val dS = nb.poseScale - ob.poseScale
        val dX = nb.poseX - ob.poseX
        val dY = nb.poseY - ob.poseY
        if (abs(dA) > 0.01f || abs(dS) > 0.001f || abs(dX) > 0.01f || abs(dY) > 0.01f) {
            bDeltas.add(BoneDelta(nb.id, dA, dS, dX, dY))
        }
    }

    val lDeltas = ArrayList<LayerDelta>()
    val mDeltas = ArrayList<MeshDelta>()
    val pDeltas = ArrayList<PointDelta>()
    val sDeltas = ArrayList<StyleDelta>()
    for (nl in nowLayers) {
        val ol = rec.layersBefore.firstOrNull { it.id == nl.id } ?: continue
        val dO = nl.opacity - ol.opacity
        val dTx = nl.tx - ol.tx
        val dTy = nl.ty - ol.ty
        val dSc = nl.scale - ol.scale
        val dRt = nl.rotation - ol.rotation
        val vis = if (nl.visible != ol.visible) (if (nl.visible) 1 else 0) else -1
        if (abs(dO) > 0.001f || abs(dTx) > 0.01f || abs(dTy) > 0.01f ||
            abs(dSc) > 0.001f || abs(dRt) > 0.01f || vis >= 0
        ) {
            lDeltas.add(LayerDelta(nl.id, dO, dTx, dTy, dSc, dRt, vis))
        }
        val nm = nl.mesh
        val om = ol.mesh
        if (nm != null && om != null && nm.rest.size == om.rest.size) {
            val off = FloatArray(nm.rest.size)
            var diff = false
            for (i in off.indices) {
                off[i] = nm.rest[i] - om.rest[i]
                if (abs(off[i]) > 0.01f) diff = true
            }
            if (diff) mDeltas.add(MeshDelta(nl.id, off))
        }
        // pontos e estilo das formas vetoriais
        for (ne in nl.elements) {
            if (ne !is ShapeData || ne.uid == 0) continue
            val oe = ol.elements.firstOrNull { it is ShapeData && it.uid == ne.uid } as? ShapeData ?: continue
            if (oe.nodes.size == ne.nodes.size) {
                val off = FloatArray(ne.nodes.size * 6)
                var diff = false
                for (i in ne.nodes.indices) {
                    val a = ne.nodes[i]
                    val b = oe.nodes[i]
                    off[6 * i] = a.anchor.x - b.anchor.x
                    off[6 * i + 1] = a.anchor.y - b.anchor.y
                    off[6 * i + 2] = a.inHandle.x - b.inHandle.x
                    off[6 * i + 3] = a.inHandle.y - b.inHandle.y
                    off[6 * i + 4] = a.outHandle.x - b.outHandle.x
                    off[6 * i + 5] = a.outHandle.y - b.outHandle.y
                    for (k in 0 until 6) {
                        if (abs(off[6 * i + k]) > 0.01f) diff = true
                    }
                }
                if (diff) pDeltas.add(PointDelta(nl.id, ne.uid, off))
            }
            val dW = ne.style.strokeWidth - oe.style.strokeWidth
            val dOp = ne.style.opacity - oe.style.opacity
            val sTo = if (ne.style.strokeColor != oe.style.strokeColor) ne.style.strokeColor.toArgb() else 0
            val fTo = if (ne.style.fillColor != oe.style.fillColor) ne.style.fillColor.toArgb() else 0
            if (abs(dW) > 0.01f || abs(dOp) > 0.001f || sTo != 0 || fTo != 0) {
                sDeltas.add(StyleDelta(nl.id, ne.uid, dW, dOp, sTo, fTo))
            }
        }
    }

    if (bDeltas.isEmpty() && lDeltas.isEmpty() && mDeltas.isEmpty() && pDeltas.isEmpty() && sDeltas.isEmpty()) {
        cancelAction()
        return "Nada foi alterado: a ação não foi guardada."
    }

    restoreBefore(rec)
    trimHistory(rec.histMark)
    recording = null
    beginEdit()
    val action = SmartAction(
        rec.actionId, rec.name, rec.channel, rec.from, rec.to, bDeltas, lDeltas, mDeltas,
        points = pDeltas, styles = sDeltas
    )
    val i = bones.indexOfFirst { it.id == rec.boneId }
    if (i >= 0) {
        val b = bones[i]
        bones[i] = b.copy(actions = b.actions.filter { it.id != rec.actionId } + action)
    }
    selectedBone = rec.boneId
    revision += 1
    return null
}

fun DrawingState.removeAction(boneId: Int, actionId: Int) {
    updateBone(boneId) { b -> b.copy(actions = b.actions.filter { it.id != actionId }) }
}

fun DrawingState.toggleAction(boneId: Int, actionId: Int) {
    updateBone(boneId) { b ->
        b.copy(actions = b.actions.map { if (it.id == actionId) it.copy(enabled = !it.enabled) else it })
    }
}

/** Camadas com o efeito dos Smart Bones (visibilidade, opacidade e transformação). */
fun DrawingState.effectiveLayers(): List<Layer> {
    if (!posedView || recording != null) return layers
    val acts = Smart.active(posedBones())
    if (acts.isEmpty()) return animatedLayers()
    val out = ArrayList<Layer>(layers.size)
    for (l in animatedLayers()) {
        var op = l.opacity
        var tx = l.tx
        var ty = l.ty
        var sc = l.scale
        var rt = l.rotation
        var vis = l.visible
        var changed = false
        for (p in acts) {
            val t = p.second
            for (d in p.first.layers) {
                if (d.layerId != l.id) continue
                changed = true
                op += t * d.dOpacity
                tx += t * d.dTx
                ty += t * d.dTy
                sc += t * d.dScale
                rt += t * d.dRotation
                if (d.visible >= 0 && t >= 0.5f) vis = d.visible == 1
            }
        }
        if (changed) {
            out.add(
                l.copy(
                    visible = vis,
                    opacity = op.coerceIn(0f, 1f),
                    tx = tx,
                    ty = ty,
                    scale = if (sc < 0.05f) 0.05f else sc,
                    rotation = rt
                )
            )
        } else {
            out.add(l)
        }
    }
    return out
}

/** Malha com os deslocamentos de vértices das ações ativas. */
fun DrawingState.morphedMesh(l: Layer, m: MeshData): MeshData {
    if (!posedView || recording != null) return m
    val acts = Smart.active(posedBones())
    if (acts.isEmpty()) return m
    val rest = m.rest.copyOf()
    var changed = false
    for (p in acts) {
        for (md in p.first.meshes) {
            if (md.layerId != l.id || md.offsets.size != rest.size) continue
            for (i in rest.indices) rest[i] += p.second * md.offsets[i]
            changed = true
        }
    }
    return if (changed) MeshData(m.cols, m.rows, rest, m.boneIds, m.weights) else m
}
