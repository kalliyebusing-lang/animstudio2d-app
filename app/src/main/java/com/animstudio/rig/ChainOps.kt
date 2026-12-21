package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.BezierNode
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Element
import com.animstudio.engine.LayerType
import com.animstudio.engine.PointInfl
import com.animstudio.engine.ShapeData
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

const val MAX_CHAIN_BONES = 8
const val MAX_CHAIN_POINTS = 500
const val MAX_CHAIN_VERTS = 800

private fun angleOf(v: Offset): Float =
    Math.toDegrees(atan2(v.y.toDouble(), v.x.toDouble())).toFloat()

object ChainOps {
    /** Expoente dos pesos: Falloff 0% = 8 (transição dura), 100% = 1 (muito suave). */
    fun power(falloff: Float): Float = 8f - 7f * falloff.coerceIn(0f, 1f)

    /** Pesos 1/(distância+0,001)^p pelos 4 ossos mais fortes, normalizados (soma 1). */
    fun weights4(
        px: Float,
        py: Float,
        ids: List<Int>,
        seg: List<FloatArray>,
        str: List<Float>,
        pow: Float
    ): Pair<IntArray, FloatArray> {
        val n = ids.size
        val w = FloatArray(n)
        val p = Offset(px, py)
        for (i in 0 until n) {
            val d = Skeleton.distToSegment(p, Offset(seg[i][0], seg[i][1]), Offset(seg[i][2], seg[i][3])) / str[i]
            w[i] = 1f / (d + 0.001f).pow(pow)
        }
        val order = (0 until n).sortedByDescending { w[it] }
        val take = min(4, n)
        val oi = IntArray(4) { -1 }
        val ow = FloatArray(4)
        var sum = 0f
        for (k in 0 until take) {
            oi[k] = ids[order[k]]
            ow[k] = w[order[k]]
            sum += ow[k]
        }
        if (sum > 0f) {
            for (k in 0 until take) ow[k] /= sum
        }
        return Pair(oi, ow)
    }

    /** Colunas e linhas da malha automática: no máximo 800 vértices. */
    fun gridDims(aspect: Float): Pair<Int, Int> {
        val a = aspect.coerceIn(0.1f, 10f)
        var rv = floor(sqrt(800f / a)).toInt().coerceAtLeast(2)
        var cv = (800 / rv).coerceAtLeast(2)
        cv = min(cv, 31)
        rv = min(rv, 31)
        while (cv * rv > MAX_CHAIN_VERTS) {
            if (cv > rv) cv-- else rv--
        }
        return Pair(cv - 1, rv - 1)
    }
}

/** Ossos da cadeia, da raiz para a ponta. */
fun DrawingState.chainBones(chainId: Int): List<Bone> {
    if (chainId == 0) return emptyList()
    val members = bones.filter { it.chainId == chainId }
    if (members.isEmpty()) return emptyList()
    return Skeleton.ordered(members)
}

// ---------------- Criar a cadeia ----------------

fun DrawingState.chainTap(p: Offset, k: Float) {
    rigDrag = RigDrag(RigDragKind.CHAIN_TAP, NO_BONE, p, NO_BONE)
    var pt = p
    if (chainPoints.isEmpty()) {
        chainParent = NO_BONE
        val hit = hitBone(p, 28f / k, false)
        if (hit != null && hit.part == BonePart.TAIL) {
            val w = boneWorlds(false)[hit.id]
            if (w != null) {
                pt = Offset(w.tx, w.ty)
                chainParent = hit.id
            }
        }
    }
    val last = chainPoints.lastOrNull()
    if (last != null && (pt - last).getDistance() < 10f / k) {
        rigNotice = "Toca mais longe do ponto anterior."
        return
    }
    chainPoints = chainPoints + pt
    rigNotice = ""
    if (chainPoints.size >= chainCount + 1) {
        rigNotice = finishChain() ?: ""
    }
}

fun DrawingState.chainTapCancel() {
    val d = rigDrag
    if (d != null && d.kind == RigDragKind.CHAIN_TAP && chainPoints.isNotEmpty()) {
        chainPoints = chainPoints.dropLast(1)
    }
}

/** Cria os ossos entre os pontos tocados e liga a camada ativa. Devolve uma mensagem para o ecrã. */
fun DrawingState.finishChain(): String? {
    val pts = chainPoints
    if (pts.size < 3) return "Toca pelo menos 3 pontos para criar 2 ossos."
    val n = pts.size - 1
    if (n > MAX_CHAIN_BONES) return "Máximo de 8 ossos por cadeia."
    val rest = boneWorlds(false)
    val parentId = chainParent
    val pw = if (parentId != NO_BONE) rest[parentId] else null
    val cid = (bones.maxOfOrNull { it.chainId } ?: 0) + 1
    var nextId = newBoneId()
    beginEdit()
    var prevId = parentId
    var prevAngle = 0f
    var prevLen = 0f
    var lastId = NO_BONE
    for (i in 0 until n) {
        val head = pts[i]
        val tail = pts[i + 1]
        val v = tail - head
        val len = max(v.getDistance(), 5f)
        val ang = angleOf(v)
        val name = "Cadeia " + cid + "." + (i + 1)
        val bone = if (i == 0) {
            if (pw != null) {
                val local = Skeleton.rot(head - Offset(pw.x, pw.y), -pw.angle)
                Bone(
                    id = nextId, name = name, parentId = parentId,
                    restX = local.x, restY = local.y,
                    restAngle = Skeleton.normAngle(ang - pw.angle), length = len, chainId = cid
                )
            } else {
                Bone(
                    id = nextId, name = name, parentId = NO_BONE,
                    restX = head.x, restY = head.y, restAngle = ang, length = len, chainId = cid
                )
            }
        } else {
            Bone(
                id = nextId, name = name, parentId = prevId,
                restX = prevLen, restY = 0f,
                restAngle = Skeleton.normAngle(ang - prevAngle), length = len, chainId = cid
            )
        }
        bones.add(bone)
        prevId = nextId
        prevAngle = ang
        prevLen = len
        lastId = nextId
        nextId++
    }
    chainPoints = emptyList()
    chainParent = NO_BONE
    revision += 1
    selectedBone = lastId

    ensureUids()
    val act = active
    if (act == null || (act.type != LayerType.VECTOR && act.type != LayerType.IMAGE && act.type != LayerType.REFERENCE)) {
        return "Cadeia criada com " + n + " ossos. Ativa uma camada e toca em Ligar."
    }
    val err = bindLayer(chainBones(cid), act.id)
    return if (err == null) {
        "Cadeia criada com " + n + " ossos e ligada à camada " + act.name + "."
    } else {
        "Cadeia criada com " + n + " ossos. " + err
    }
}

fun DrawingState.cancelChain() {
    chainPoints = emptyList()
    chainParent = NO_BONE
}

fun DrawingState.addBoneToChain(chainId: Int): String? {
    val chain = chainBones(chainId)
    if (chain.isEmpty()) return "Seleciona um osso da cadeia."
    if (chain.size >= MAX_CHAIN_BONES) return "Máximo de 8 ossos por cadeia."
    val last = chain.last()
    val id = newBoneId()
    beginEdit()
    bones.add(
        Bone(
            id = id, name = "Cadeia " + chainId + "." + (chain.size + 1), parentId = last.id,
            restX = last.length, restY = 0f, restAngle = 0f, length = max(last.length, 20f),
            chainId = chainId, falloff = last.falloff, bendy = last.bendy, bendyOn = last.bendyOn,
            squash = last.squash, squashOn = last.squashOn, strength = last.strength
        )
    )
    revision += 1
    selectedBone = id
    return null
}

fun DrawingState.removeLastBoneOfChain(chainId: Int): String? {
    val chain = chainBones(chainId)
    if (chain.size <= 2) return "Uma cadeia precisa de pelo menos 2 ossos."
    deleteBone(chain.last().id)
    return null
}

/** Altera todos os ossos da cadeia de uma só vez (um único passo no histórico). */
fun DrawingState.updateChainBones(chainId: Int, coalesce: Boolean, f: (Bone) -> Bone) {
    val first = chainBones(chainId).firstOrNull() ?: return
    if (coalesce) updateBone(first.id, true) { it } else beginEdit()
    for (i in bones.indices) {
        if (bones[i].chainId == chainId) bones[i] = f(bones[i])
    }
    revision += 1
}

fun DrawingState.setChainFalloff(chainId: Int, v: Float) {
    updateChainBones(chainId, true) { it.copy(falloff = v) }
    rebindChainLayers(chainId)
}

fun DrawingState.setChainStrength(chainId: Int, v: Float) {
    updateChainBones(chainId, true) { it.copy(strength = v) }
    rebindChainLayers(chainId)
}

// ---------------- Ligar camadas à cadeia ----------------

private fun DrawingState.bindLayer(chain: List<Bone>, layerId: Int): String? {
    val li = layers.indexOfFirst { it.id == layerId }
    if (li < 0) return "Camada inválida."
    val rest = boneWorlds(false)
    val ids = ArrayList<Int>()
    val seg = ArrayList<FloatArray>()
    val str = ArrayList<Float>()
    for (b in chain) {
        if (b.control) continue
        val w = rest[b.id] ?: continue
        ids.add(b.id)
        seg.add(floatArrayOf(w.x, w.y, w.tx, w.ty))
        str.add(max(b.strength, 0.05f))
    }
    if (ids.isEmpty()) return "A cadeia não tem ossos."
    val pw = ChainOps.power(chain[0].falloff)
    val l = layers[li]
    when (l.type) {
        LayerType.VECTOR -> {
            var count = 0
            for (e in l.elements) {
                if (e is ShapeData) count += e.nodes.size
            }
            if (count == 0) return "A camada não tem pontos vetoriais."
            if (count > MAX_CHAIN_POINTS) {
                return "Esta camada tem " + count + " pontos; o máximo para o Rig Mole é " + MAX_CHAIN_POINTS + "."
            }
            val els = ArrayList<Element>(l.elements.size)
            for (e in l.elements) {
                if (e is ShapeData) {
                    val nodes = e.nodes.map { n ->
                        val wp = layerToWorld(l, n.anchor)
                        val r = ChainOps.weights4(wp.x, wp.y, ids, seg, str, pw)
                        n.copy(infl = PointInfl(r.first, r.second))
                    }
                    els.add(e.copy(nodes = nodes))
                } else {
                    els.add(e)
                }
            }
            layers[li] = l.copy(elements = els)
            revision += 1
            return null
        }
        LayerType.IMAGE, LayerType.REFERENCE -> {
            val img = images[l.imageId] ?: return "Imagem não encontrada."
            val existing = l.mesh
            val mesh = if (existing != null) {
                if (existing.vertexCount > MAX_CHAIN_VERTS) {
                    return "A malha tem " + existing.vertexCount + " vértices; o máximo para o Rig Mole é " + MAX_CHAIN_VERTS + "."
                }
                existing
            } else {
                val w = settings.width.toFloat()
                val h = settings.height.toFloat()
                val f = min(w / img.width, h / img.height)
                val rw = img.width * f
                val rh = img.height * f
                val dims = ChainOps.gridDims(rw / rh)
                MeshOps.grid(dims.first, dims.second, (w - rw) / 2f, (h - rh) / 2f, rw, rh)
            }
            val rw0 = meshRestWorld(l, mesh)
            val n = mesh.vertexCount
            val ids4 = IntArray(n * 4) { -1 }
            val ws4 = FloatArray(n * 4)
            for (v in 0 until n) {
                val r = ChainOps.weights4(rw0[2 * v], rw0[2 * v + 1], ids, seg, str, pw)
                for (k in 0 until 4) {
                    ids4[v * 4 + k] = r.first[k]
                    ws4[v * 4 + k] = r.second[k]
                }
            }
            layers[li] = l.copy(mesh = MeshData(mesh.cols, mesh.rows, mesh.rest, ids4, ws4))
            revision += 1
            return null
        }
        else -> return "Só camadas vetoriais ou de imagem."
    }
}

/** Liga a camada indicada à cadeia. Devolve null se correu bem, ou a mensagem de erro. */
fun DrawingState.bindChain(chainId: Int, layerId: Int): String? {
    val chain = chainBones(chainId)
    if (chain.isEmpty()) return "Seleciona um osso da cadeia."
    ensureUids()
    beginEdit()
    return bindLayer(chain, layerId)
}

/** Liga todas as camadas vetoriais e de imagem (figura mista). Devolve uma mensagem. */
fun DrawingState.bindChainAll(chainId: Int): String {
    val chain = chainBones(chainId)
    if (chain.isEmpty()) return "Seleciona um osso da cadeia."
    ensureUids()
    beginEdit()
    var ok = 0
    var firstErr: String? = null
    for (l in layers.toList()) {
        if (l.type != LayerType.VECTOR && l.type != LayerType.IMAGE && l.type != LayerType.REFERENCE) continue
        val err = bindLayer(chain, l.id)
        if (err == null) {
            ok++
        } else if (firstErr == null) {
            firstErr = err
        }
    }
    if (ok > 0) {
        return "Ligadas " + ok + " camadas à cadeia." + (if (firstErr != null) " Aviso: " + firstErr else "")
    }
    return firstErr ?: "Não há camadas para ligar."
}

/** Recalcula os pesos das camadas que já usam a cadeia (Falloff e Força em tempo real). */
fun DrawingState.rebindChainLayers(chainId: Int) {
    val chain = chainBones(chainId)
    if (chain.isEmpty()) return
    val ids = HashSet<Int>()
    for (b in chain) ids.add(b.id)
    for (l in layers.toList()) {
        var uses = false
        val m = l.mesh
        if (m != null) {
            for (v in m.boneIds) {
                if (v in ids) uses = true
            }
        }
        for (e in l.elements) {
            if (e is ShapeData) {
                for (n in e.nodes) {
                    val inf = n.infl
                    if (inf != null) {
                        for (v in inf.ids) {
                            if (v in ids) uses = true
                        }
                    }
                }
            }
        }
        if (uses) bindLayer(chain, l.id)
    }
    revision += 1
}

// ---------------- Subdividir pontos ----------------

private fun mid(a: Offset, b: Offset): Offset = (a + b) / 2f

private class Split(val q0: Offset, val r0: Offset, val m: Offset, val r1: Offset, val q2: Offset)

private fun subdivideNodes(e: ShapeData): List<BezierNode> {
    val nodes = e.nodes
    val n = nodes.size
    val segs = if (e.closed) n else n - 1
    val splits = arrayOfNulls<Split>(n)
    for (i in 0 until segs) {
        val a = nodes[i]
        val b = nodes[(i + 1) % n]
        val q0 = mid(a.anchor, a.outHandle)
        val q1 = mid(a.outHandle, b.inHandle)
        val q2 = mid(b.inHandle, b.anchor)
        val r0 = mid(q0, q1)
        val r1 = mid(q1, q2)
        splits[i] = Split(q0, r0, mid(r0, r1), r1, q2)
    }
    val out = ArrayList<BezierNode>()
    for (i in 0 until n) {
        val node = nodes[i]
        val prevSplit = if (i > 0) splits[i - 1] else if (e.closed) splits[n - 1] else null
        val mySplit = splits[i]
        var nn = node
        if (prevSplit != null) nn = nn.copy(inHandle = prevSplit.q2)
        if (mySplit != null) nn = nn.copy(outHandle = mySplit.q0)
        out.add(nn)
        if (mySplit != null) {
            out.add(BezierNode(mySplit.m, mySplit.r0, mySplit.r1, PointOps.blend(node.infl, nodes[(i + 1) % n].infl)))
        }
    }
    return out
}

/** Acrescenta um ponto a meio de cada segmento das formas da camada ativa, sem alterar o desenho. */
fun DrawingState.subdivideActiveLayer(): String? {
    ensureUids()
    val l = active ?: return "Não há camada ativa."
    if (l.type != LayerType.VECTOR) return "Ativa uma camada vetorial."
    var added = 0
    var total = 0
    for (e in l.elements) {
        if (e is ShapeData) {
            total += e.nodes.size
            added += if (e.closed) e.nodes.size else e.nodes.size - 1
        }
    }
    if (total == 0) return "A camada não tem pontos vetoriais."
    if (total + added > MAX_CHAIN_POINTS) return "A subdivisão passaria dos 500 pontos."
    updateActive { lay ->
        val els = ArrayList<Element>(lay.elements.size)
        for (e in lay.elements) {
            if (e is ShapeData && e.nodes.size >= 2) {
                els.add(e.copy(nodes = subdivideNodes(e)))
            } else {
                els.add(e)
            }
        }
        lay.copy(elements = els)
    }
    ptSelection = emptyList()
    return null
}
