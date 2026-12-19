package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Layer
import com.animstudio.engine.LayerType
import com.animstudio.engine.Tool
import kotlin.math.min

private fun fwd(l: Layer, p: Offset, c: Offset): Offset {
    val s = Offset((p.x - c.x) * l.scale, (p.y - c.y) * l.scale)
    val r = Skeleton.rot(s, l.rotation)
    return Offset(c.x + r.x + l.tx, c.y + r.y + l.ty)
}

/** Ponto do espaço da camada para o palco (inverso de toLocal). */
fun DrawingState.layerToWorld(l: Layer, p: Offset): Offset {
    val c = Offset(paperSize.width / 2f, paperSize.height / 2f)
    var q = fwd(l, p, c)
    val parent = parentOf(l)
    if (parent != null) q = fwd(parent, q, c)
    return q
}

fun DrawingState.meshRestWorld(l: Layer, m: MeshData): FloatArray {
    val n = m.vertexCount
    val out = FloatArray(n * 2)
    for (i in 0 until n) {
        val w = layerToWorld(l, Offset(m.rest[2 * i], m.rest[2 * i + 1]))
        out[2 * i] = w.x
        out[2 * i + 1] = w.y
    }
    return out
}

/** Vértices no espaço da camada. Com a vista em pose aplica o Linear Blend Skinning. */
fun DrawingState.meshVertices(l: Layer, m: MeshData): FloatArray {
    val n = m.vertexCount
    val out = m.rest.copyOf()
    if (!posedView || bones.isEmpty()) return out
    val rest = boneWorlds(false)
    val posed = boneWorlds(true)
    val deltas = HashMap<Int, Skeleton.Delta?>()
    for (i in 0 until n) {
        val base = i * MeshOps.INFL
        var any = false
        for (k in 0 until MeshOps.INFL) {
            if (m.boneIds[base + k] >= 0 && m.weights[base + k] > 0f) any = true
        }
        if (!any) continue
        val world = layerToWorld(l, Offset(m.rest[2 * i], m.rest[2 * i + 1]))
        var sx = 0f
        var sy = 0f
        var sw = 0f
        for (k in 0 until MeshOps.INFL) {
            val id = m.boneIds[base + k]
            val w = m.weights[base + k]
            if (id < 0 || w <= 0f) continue
            val d = deltas.getOrPut(id) {
                val r = rest[id]
                val p = posed[id]
                if (r != null && p != null) Skeleton.delta(r, p) else null
            } ?: continue
            val q = Skeleton.rot(world, d.angle) * d.scale + Offset(d.tx, d.ty)
            sx += w * q.x
            sy += w * q.y
            sw += w
        }
        if (sw < 1f) {
            sx += (1f - sw) * world.x
            sy += (1f - sw) * world.y
        }
        val local = toLocal(l, Offset(sx, sy))
        out[2 * i] = local.x
        out[2 * i + 1] = local.y
    }
    return out
}

private fun DrawingState.setMesh(layerId: Int, mesh: MeshData?) {
    val i = layers.indexOfFirst { it.id == layerId }
    if (i >= 0) {
        layers[i] = layers[i].copy(mesh = mesh)
        revision += 1
    }
}

/** Cria a malha sobre a imagem da camada ativa. Devolve null se correu bem, ou a mensagem de erro. */
fun DrawingState.createMesh(cols: Int, rows: Int): String? {
    val l = active ?: return "Não há camada ativa."
    if (l.type != LayerType.IMAGE && l.type != LayerType.REFERENCE) {
        return "A malha só se aplica a camadas de imagem."
    }
    val img = images[l.imageId] ?: return "Imagem não encontrada."
    if (cols < 1 || rows < 1) return "Colunas e linhas têm de ser pelo menos 1."
    if (MeshOps.vertexCount(cols, rows) > MeshOps.MAX_VERTICES) {
        return "Máximo de 1000 vértices. Reduz as colunas ou as linhas."
    }
    val w = settings.width.toFloat()
    val h = settings.height.toFloat()
    val f = min(w / img.width, h / img.height)
    val rw = img.width * f
    val rh = img.height * f
    val mesh = MeshOps.grid(cols, rows, (w - rw) / 2f, (h - rh) / 2f, rw, rh)
    updateActive { it.copy(mesh = mesh) }
    return null
}

fun DrawingState.removeMesh() {
    val l = active ?: return
    if (l.mesh != null) updateActive { it.copy(mesh = null) }
}

fun DrawingState.clearWeights() {
    val l = active ?: return
    val m = l.mesh ?: return
    updateActive { it.copy(mesh = MeshOps.clearWeights(m)) }
}

fun DrawingState.autoWeights(smooth: Boolean): String? {
    val l = active ?: return "Não há camada ativa."
    val m = l.mesh ?: return "A camada não tem malha."
    val rest = boneWorlds(false)
    val segs = ArrayList<WeightSeg>()
    for (b in bones) {
        if (b.control) continue
        val w = rest[b.id] ?: continue
        segs.add(WeightSeg(b.id, w.x, w.y, w.tx, w.ty))
    }
    if (segs.isEmpty()) return "Cria primeiro ossos (ferramenta Criar osso)."
    val nm = MeshOps.autoWeights(m, meshRestWorld(l, m), segs, smooth)
    updateActive { it.copy(mesh = nm) }
    return null
}

fun DrawingState.paintAt(p: Offset) {
    val l = active ?: return
    val m = l.mesh ?: return
    val bone = selectedBone
    if (bone == NO_BONE) return
    val radius = brushRadius / rigK
    val strength = brushStrength * 0.25f
    val amount = if (paintMode == 1) -strength else strength
    val nm = MeshOps.paint(m, meshRestWorld(l, m), p.x, p.y, radius, bone, amount, paintMode == 2)
    setMesh(l.id, nm)
}

fun DrawingState.meshMoveVertex(v: Int, worldP: Offset) {
    val l = active ?: return
    val m = l.mesh ?: return
    if (v < 0 || v >= m.vertexCount) return
    val local = toLocal(l, worldP)
    val rest = m.rest.copyOf()
    rest[2 * v] = local.x
    rest[2 * v + 1] = local.y
    setMesh(l.id, MeshData(m.cols, m.rows, rest, m.boneIds, m.weights))
}

fun DrawingState.meshDown(tool: Tool, p: Offset, k: Float) {
    val l = active ?: return
    val m = l.mesh
    if (m == null) {
        rigNotice = "Esta camada não tem malha. Cria-a no separador Malha."
        return
    }
    if (tool == Tool.MESH_PAINT) {
        if (selectedBone == NO_BONE) {
            rigNotice = "Escolhe um osso no separador Malha para pintar os seus pesos."
            return
        }
        rigNotice = ""
        beginEdit()
        rigDrag = RigDrag(RigDragKind.MESH_PAINT, NO_BONE, p, NO_BONE)
        paintAt(p)
    } else {
        val rw = meshRestWorld(l, m)
        var best = -1
        var bestD = 40f / k
        for (v in 0 until m.vertexCount) {
            val d = (Offset(rw[2 * v], rw[2 * v + 1]) - p).getDistance()
            if (d < bestD) {
                bestD = d
                best = v
            }
        }
        if (best >= 0) {
            beginEdit()
            rigDrag = RigDrag(RigDragKind.MESH_MOVE, best, p, NO_BONE)
        }
    }
}
