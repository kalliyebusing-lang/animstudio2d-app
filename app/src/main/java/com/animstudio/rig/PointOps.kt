package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.animstudio.engine.BezierNode
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Element
import com.animstudio.engine.Layer
import com.animstudio.engine.LayerType
import com.animstudio.engine.PointInfl
import com.animstudio.engine.ShapeData
import com.animstudio.engine.ShapeStyle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Referência a um ponto: forma (uid) e índice do ponto. */
data class PtRef(val uid: Int, val node: Int)

class PtHit(val uid: Int, val node: Int, val part: Int)

object PointOps {
    fun hasWeights(l: Layer): Boolean {
        for (e in l.elements) {
            if (e is ShapeData) {
                for (n in e.nodes) {
                    if (n.infl != null) return true
                }
            }
        }
        return false
    }

    fun weightOf(n: BezierNode, boneId: Int): Float {
        val inf = n.infl ?: return 0f
        for (k in 0 until 4) {
            if (inf.ids[k] == boneId) return inf.ws[k]
        }
        return 0f
    }

    /** Define o peso do osso no ponto e normaliza os restantes (soma 1). */
    fun setWeight(n: BezierNode, boneId: Int, w: Float): BezierNode {
        val src = n.infl
        val ids = src?.ids?.copyOf() ?: IntArray(4) { -1 }
        val ws = src?.ws?.copyOf() ?: FloatArray(4)
        MeshOps.setWeight(ids, ws, 0, boneId, w)
        var any = false
        for (v in ids) {
            if (v >= 0) any = true
        }
        return n.copy(infl = if (any) PointInfl(ids, ws) else null)
    }

    /** Ponto novo entre dois: média das influências. */
    fun blend(a: PointInfl?, b: PointInfl?): PointInfl? {
        if (a == null && b == null) return null
        val acc = HashMap<Int, Float>()
        if (a != null) {
            for (k in 0 until 4) {
                if (a.ids[k] >= 0 && a.ws[k] > 0f) acc[a.ids[k]] = (acc[a.ids[k]] ?: 0f) + a.ws[k] * 0.5f
            }
        }
        if (b != null) {
            for (k in 0 until 4) {
                if (b.ids[k] >= 0 && b.ws[k] > 0f) acc[b.ids[k]] = (acc[b.ids[k]] ?: 0f) + b.ws[k] * 0.5f
            }
        }
        val top = acc.entries.sortedByDescending { it.value }.take(4)
        if (top.isEmpty()) return null
        val ids = IntArray(4) { -1 }
        val ws = FloatArray(4)
        for (i in top.indices) {
            ids[i] = top[i].key
            ws[i] = top[i].value
        }
        return PointInfl(ids, ws)
    }

    fun removeBone(elements: List<Element>, boneId: Int): List<Element> {
        var changed = false
        val out = ArrayList<Element>(elements.size)
        for (e in elements) {
            if (e is ShapeData && e.nodes.any { it.infl != null }) {
                changed = true
                val nodes = e.nodes.map { n ->
                    val inf = n.infl
                    if (inf == null) {
                        n
                    } else {
                        val ids = inf.ids.copyOf()
                        val ws = inf.ws.copyOf()
                        for (k in 0 until 4) {
                            if (ids[k] == boneId) {
                                ids[k] = -1
                                ws[k] = 0f
                            }
                        }
                        var any = false
                        for (v in ids) {
                            if (v >= 0) any = true
                        }
                        n.copy(infl = if (any) PointInfl(ids, ws) else null)
                    }
                }
                out.add(e.copy(nodes = nodes))
            } else {
                out.add(e)
            }
        }
        return if (changed) out else elements
    }
}

// ---------------- Identificadores e seleção ----------------

/** Dá um identificador estável a todas as formas que ainda não o têm. */
fun DrawingState.ensureUids() {
    var next = newUid()
    var changed = false
    for (li in layers.indices) {
        val l = layers[li]
        if (l.elements.none { it is ShapeData && it.uid == 0 }) continue
        val els = ArrayList<Element>(l.elements.size)
        for (e in l.elements) {
            if (e is ShapeData && e.uid == 0) {
                els.add(e.copy(uid = next))
                next++
                changed = true
            } else {
                els.add(e)
            }
        }
        layers[li] = l.copy(elements = els)
    }
    if (changed) revision += 1
}

private fun allRefs(l: Layer): List<PtRef> {
    val out = ArrayList<PtRef>()
    for (e in l.elements) {
        if (e is ShapeData && e.uid != 0) {
            for (i in e.nodes.indices) out.add(PtRef(e.uid, i))
        }
    }
    return out
}

private fun mapSelected(
    elements: List<Element>,
    sel: List<PtRef>,
    f: (ShapeData, Int, BezierNode) -> BezierNode
): List<Element> {
    if (sel.isEmpty()) return elements
    val out = ArrayList<Element>(elements.size)
    for (e in elements) {
        if (e is ShapeData && e.uid != 0 && sel.any { it.uid == e.uid }) {
            val idx = HashSet<Int>()
            for (r in sel) {
                if (r.uid == e.uid) idx.add(r.node)
            }
            val nodes = e.nodes.mapIndexed { i, n -> if (i in idx) f(e, i, n) else n }
            out.add(e.copy(nodes = nodes))
        } else {
            out.add(e)
        }
    }
    return out
}

fun DrawingState.ptClear() {
    ptSelection = emptyList()
}

fun DrawingState.ptSelectLayer() {
    ensureUids()
    val l = active ?: return
    ptSelection = allRefs(l)
}

fun DrawingState.ptSelectShape() {
    val l = active ?: return
    val uids = HashSet<Int>()
    for (r in ptSelection) uids.add(r.uid)
    if (uids.isEmpty()) return
    val out = ArrayList<PtRef>()
    for (e in l.elements) {
        if (e is ShapeData && e.uid in uids) {
            for (i in e.nodes.indices) out.add(PtRef(e.uid, i))
        }
    }
    ptSelection = out
}

/** Peso médio do osso nos pontos selecionados. */
fun DrawingState.ptAvgWeight(boneId: Int): Float {
    val l = active ?: return 0f
    var sum = 0f
    var cnt = 0
    for (r in ptSelection) {
        val s = l.elements.firstOrNull { it is ShapeData && it.uid == r.uid } as? ShapeData ?: continue
        val n = s.nodes.getOrNull(r.node) ?: continue
        sum += PointOps.weightOf(n, boneId)
        cnt++
    }
    return if (cnt > 0) sum / cnt else 0f
}

// ---------------- Pesos ----------------

fun DrawingState.ptSetWeight(boneId: Int, w: Float, coalesce: Boolean) {
    val sel = ptSelection
    if (sel.isEmpty()) return
    val f = { l: Layer ->
        l.copy(elements = mapSelected(l.elements, sel) { _, _, n -> PointOps.setWeight(n, boneId, w) })
    }
    if (coalesce) updateActiveCoalesced(f) else updateActive(f)
}

fun DrawingState.ptLink(boneId: Int): String? {
    if (ptSelection.isEmpty()) return "Seleciona pontos primeiro."
    if (boneId == NO_BONE) return "Escolhe um osso."
    ptSetWeight(boneId, 1f, false)
    return null
}

fun DrawingState.ptUnlink(): String? {
    val sel = ptSelection
    if (sel.isEmpty()) return "Seleciona pontos primeiro."
    updateActive { l -> l.copy(elements = mapSelected(l.elements, sel) { _, _, n -> n.copy(infl = null) }) }
    return null
}

private fun autoInfl(
    p: Offset,
    ids: List<Int>,
    seg: List<FloatArray>,
    str: List<Float>,
    smooth: Boolean
): PointInfl {
    val n = ids.size
    val dist = FloatArray(n) { i ->
        Skeleton.distToSegment(p, Offset(seg[i][0], seg[i][1]), Offset(seg[i][2], seg[i][3])) / str[i]
    }
    val order = (0 until n).sortedBy { dist[it] }
    val take = if (smooth) min(4, n) else 1
    val outIds = IntArray(4) { -1 }
    val outW = FloatArray(4)
    var sum = 0f
    for (k in 0 until take) {
        val d = dist[order[k]] + 1f
        val w = if (smooth) 1f / (d * d * d) else 1f
        outIds[k] = ids[order[k]]
        outW[k] = w
        sum += w
    }
    for (k in 0 until take) outW[k] /= sum
    return PointInfl(outIds, outW)
}

/** Flexi (suave) ou rígido: pesos automáticos pelos ossos mais próximos, com Bone Strength. */
fun DrawingState.ptAuto(smooth: Boolean): String? {
    ensureUids()
    val l = active ?: return "Não há camada ativa."
    if (l.type != LayerType.VECTOR) return "Ativa uma camada vetorial."
    val rest = boneWorlds(false)
    val ids = ArrayList<Int>()
    val seg = ArrayList<FloatArray>()
    val str = ArrayList<Float>()
    for (b in bones) {
        if (b.control) continue
        val w = rest[b.id] ?: continue
        ids.add(b.id)
        seg.add(floatArrayOf(w.x, w.y, w.tx, w.ty))
        str.add(max(b.strength, 0.05f))
    }
    if (ids.isEmpty()) return "Cria primeiro ossos."
    val target = if (ptSelection.isNotEmpty()) ptSelection else allRefs(l)
    if (target.isEmpty()) return "Não há pontos nesta camada."
    updateActive { lay ->
        lay.copy(
            elements = mapSelected(lay.elements, target) { _, _, n ->
                val wp = layerToWorld(lay, n.anchor)
                n.copy(infl = autoInfl(wp, ids, seg, str, smooth))
            }
        )
    }
    return null
}

/** Region Binding: pontos perto do osso (raio e queda definidos) ganham peso. */
fun DrawingState.ptRegion(boneId: Int): String? {
    ensureUids()
    val l = active ?: return "Não há camada ativa."
    if (l.type != LayerType.VECTOR) return "Ativa uma camada vetorial."
    val b = bones.firstOrNull { it.id == boneId } ?: return "Escolhe um osso."
    if (b.control) return "Ossos de controlo não definem regiões."
    val rw = boneWorlds(false)[boneId] ?: return "Osso inválido."
    val head = Offset(rw.x, rw.y)
    val tail = Offset(rw.tx, rw.ty)
    val radius = regionRadius
    val power = regionFalloff
    val strength = max(b.strength, 0.05f)
    val target = if (ptSelection.isNotEmpty()) ptSelection else allRefs(l)
    if (target.isEmpty()) return "Não há pontos nesta camada."
    updateActive { lay ->
        lay.copy(
            elements = mapSelected(lay.elements, target) { _, _, n ->
                val wp = layerToWorld(lay, n.anchor)
                val d = Skeleton.distToSegment(wp, head, tail) / strength
                if (d >= radius) {
                    n
                } else {
                    val t = (1f - d / radius).coerceIn(0f, 1f)
                    PointOps.setWeight(n, boneId, t.pow(power))
                }
            }
        )
    }
    return null
}

fun DrawingState.setGroupVisible(group: String, visible: Boolean) {
    beginEdit()
    for (i in bones.indices) {
        if (bones[i].group == group) bones[i] = bones[i].copy(visible = visible)
    }
    revision += 1
}

// ---------------- Edição de pontos no modo Rig ----------------

private fun mid(a: Offset, b: Offset): Offset = (a + b) / 2f

fun DrawingState.ptDelete(): String? {
    val sel = ptSelection
    if (sel.isEmpty()) return "Seleciona pontos primeiro."
    var skipped = false
    updateActive { lay ->
        val els = ArrayList<Element>(lay.elements.size)
        for (e in lay.elements) {
            if (e is ShapeData && sel.any { it.uid == e.uid }) {
                val idx = HashSet<Int>()
                for (r in sel) {
                    if (r.uid == e.uid) idx.add(r.node)
                }
                val remaining = e.nodes.size - idx.size
                val minN = if (e.closed) 3 else 2
                if (remaining < minN) {
                    skipped = true
                    els.add(e)
                } else {
                    els.add(e.copy(nodes = e.nodes.filterIndexed { i, _ -> i !in idx }))
                }
            } else {
                els.add(e)
            }
        }
        lay.copy(elements = els)
    }
    ptSelection = emptyList()
    return if (skipped) "Algumas formas ficariam com pontos a menos e foram ignoradas." else null
}

/** Acrescenta um ponto a seguir ao ponto selecionado, sem deformar a curva. */
fun DrawingState.ptAddAfter(): String? {
    val sel = ptSelection
    if (sel.size != 1) return "Seleciona um só ponto."
    val ref = sel[0]
    var newRef: PtRef? = null
    updateActive { lay ->
        val els = ArrayList<Element>(lay.elements.size)
        for (e in lay.elements) {
            if (e is ShapeData && e.uid == ref.uid) {
                val n = e.nodes.size
                val i = ref.node
                val hasNext = e.closed || i < n - 1
                if (i < 0 || i >= n || !hasNext) {
                    els.add(e)
                } else {
                    val j = (i + 1) % n
                    val a = e.nodes[i]
                    val b = e.nodes[j]
                    val q0 = mid(a.anchor, a.outHandle)
                    val q1 = mid(a.outHandle, b.inHandle)
                    val q2 = mid(b.inHandle, b.anchor)
                    val r0 = mid(q0, q1)
                    val r1 = mid(q1, q2)
                    val m = mid(r0, r1)
                    val list = e.nodes.toMutableList()
                    list[i] = a.copy(outHandle = q0)
                    list[j] = b.copy(inHandle = q2)
                    list.add(i + 1, BezierNode(m, r0, r1, PointOps.blend(a.infl, b.infl)))
                    newRef = PtRef(e.uid, i + 1)
                    els.add(e.copy(nodes = list))
                }
            } else {
                els.add(e)
            }
        }
        lay.copy(elements = els)
    }
    val nr = newRef ?: return "Não há segmento a seguir a este ponto."
    ptSelection = listOf(nr)
    return null
}

private fun DrawingState.ptMap(f: (ShapeData, Int, BezierNode) -> BezierNode) {
    val sel = ptSelection
    if (sel.isEmpty()) return
    updateActive { lay -> lay.copy(elements = mapSelected(lay.elements, sel, f)) }
}

fun DrawingState.ptCorner() {
    ptMap { _, _, n -> n.copy(inHandle = n.anchor, outHandle = n.anchor) }
}

fun DrawingState.ptSmooth() {
    ptMap { e, i, n ->
        val cnt = e.nodes.size
        val hasPrev = e.closed || i > 0
        val hasNext = e.closed || i < cnt - 1
        val prev = if (hasPrev) e.nodes[(i - 1 + cnt) % cnt].anchor else n.anchor
        val next = if (hasNext) e.nodes[(i + 1) % cnt].anchor else n.anchor
        val t = (next - prev) / 6f
        when {
            hasPrev && hasNext -> n.copy(inHandle = n.anchor - t, outHandle = n.anchor + t)
            hasNext -> n.copy(inHandle = n.anchor, outHandle = n.anchor + (next - n.anchor) / 3f)
            hasPrev -> n.copy(inHandle = n.anchor + (prev - n.anchor) / 3f, outHandle = n.anchor)
            else -> n
        }
    }
}

fun DrawingState.ptHit(l: Layer, p: Offset, r: Float): PtHit? {
    if (ptSelection.size == 1) {
        val ref = ptSelection[0]
        val s = l.elements.firstOrNull { it is ShapeData && it.uid == ref.uid } as? ShapeData
        val n = s?.nodes?.getOrNull(ref.node)
        if (s != null && n != null) {
            if (n.inHandle != n.anchor && (p - n.inHandle).getDistance() <= r) return PtHit(ref.uid, ref.node, 1)
            if (n.outHandle != n.anchor && (p - n.outHandle).getDistance() <= r) return PtHit(ref.uid, ref.node, 2)
        }
    }
    for (ei in l.elements.indices.reversed()) {
        val s = l.elements[ei] as? ShapeData ?: continue
        for (ni in s.nodes.indices) {
            if ((p - s.nodes[ni].anchor).getDistance() <= r) return PtHit(s.uid, ni, 0)
        }
    }
    return null
}

/** k = píxeis do ecrã por unidade do palco. */
fun DrawingState.ptDown(p: Offset, k: Float) {
    val l0 = active ?: return
    if (l0.type != LayerType.VECTOR || l0.locked) {
        rigNotice = "Ativa uma camada vetorial livre (lista de Camadas) para editar pontos."
        return
    }
    ensureUids()
    val l = active ?: return
    val local = toActiveLocal(p)
    val r = 28f / (k * activeChainScale())
    val hit = ptHit(l, local, r)
    if (hit != null) {
        if (hit.part == 0) {
            val ref = PtRef(hit.uid, hit.node)
            if (ptMulti) {
                ptSelection = if (ptSelection.contains(ref)) ptSelection - ref else ptSelection + ref
            } else if (!ptSelection.contains(ref)) {
                ptSelection = listOf(ref)
            }
            beginEdit()
            rigDrag = RigDrag(RigDragKind.PT_MOVE, NO_BONE, local, NO_BONE)
        } else {
            beginEdit()
            val kind = if (hit.part == 1) RigDragKind.PT_HANDLE_IN else RigDragKind.PT_HANDLE_OUT
            rigDrag = RigDrag(kind, hit.node, local, hit.uid)
        }
    } else {
        if (!ptMulti) ptSelection = emptyList()
        rigDrag = RigDrag(RigDragKind.PT_MARQUEE, NO_BONE, p, NO_BONE)
        ptMarquee = p to p
    }
    rigNotice = ""
}

fun DrawingState.ptMove(p: Offset) {
    val d = rigDrag ?: return
    val local = toActiveLocal(p)
    val delta = local - d.start
    rigDrag = RigDrag(RigDragKind.PT_MOVE, NO_BONE, local, NO_BONE)
    if (delta == Offset.Zero) return
    val sel = ptSelection
    if (sel.isEmpty()) return
    val l = active ?: return
    val i = layers.indexOfFirst { it.id == l.id }
    if (i < 0) return
    layers[i] = l.copy(
        elements = mapSelected(l.elements, sel) { _, _, n ->
            n.copy(anchor = n.anchor + delta, inHandle = n.inHandle + delta, outHandle = n.outHandle + delta)
        }
    )
    revision += 1
}

fun DrawingState.ptHandleMove(d: RigDrag, p: Offset, isIn: Boolean) {
    val l = active ?: return
    val i = layers.indexOfFirst { it.id == l.id }
    if (i < 0) return
    val local = toActiveLocal(p)
    val snap = 8f / (rigK * activeChainScale())
    val els = ArrayList<Element>(l.elements.size)
    for (e in l.elements) {
        if (e is ShapeData && e.uid == d.parentId && d.boneId >= 0 && d.boneId < e.nodes.size) {
            val n = e.nodes[d.boneId]
            val upd = if ((local - n.anchor).getDistance() <= snap) {
                n.copy(inHandle = n.anchor, outHandle = n.anchor)
            } else if (isIn) {
                n.copy(inHandle = local, outHandle = n.anchor * 2f - local)
            } else {
                n.copy(outHandle = local, inHandle = n.anchor * 2f - local)
            }
            val list = e.nodes.toMutableList()
            list[d.boneId] = upd
            els.add(e.copy(nodes = list))
        } else {
            els.add(e)
        }
    }
    layers[i] = l.copy(elements = els)
    revision += 1
}

fun DrawingState.ptMarqueeEnd() {
    val m = ptMarquee ?: return
    ptMarquee = null
    val l = active ?: return
    val x0 = min(m.first.x, m.second.x)
    val x1 = max(m.first.x, m.second.x)
    val y0 = min(m.first.y, m.second.y)
    val y1 = max(m.first.y, m.second.y)
    if (x1 - x0 < 4f && y1 - y0 < 4f) return
    val picked = ArrayList<PtRef>()
    for (e in l.elements) {
        if (e is ShapeData && e.uid != 0) {
            for (i in e.nodes.indices) {
                val w = layerToWorld(l, e.nodes[i].anchor)
                if (w.x in x0..x1 && w.y in y0..y1) picked.add(PtRef(e.uid, i))
            }
        }
    }
    ptSelection = if (ptMulti) (ptSelection + picked).distinct() else picked
}

// ---------------- Deformação (Point Binding + Smart Bones) ----------------

private fun applyStyleDelta(s: ShapeStyle, d: StyleDelta, t: Float): ShapeStyle {
    val stroke = if (d.strokeTo != 0) lerp(s.strokeColor, Color(d.strokeTo), t) else s.strokeColor
    val fill = if (d.fillTo != 0) lerp(s.fillColor, Color(d.fillTo), t) else s.fillColor
    return s.copy(
        strokeWidth = max(0f, s.strokeWidth + t * d.dWidth),
        opacity = (s.opacity + t * d.dOpacity).coerceIn(0f, 1f),
        strokeColor = stroke,
        fillColor = fill
    )
}

private fun DrawingState.skinPoint(
    l: Layer,
    p: Offset,
    inf: PointInfl,
    rest: Map<Int, BoneWorld>,
    posed: Map<Int, BoneWorld>,
    deltas: HashMap<Int, Skeleton.Delta?>
): Offset {
    val world = layerToWorld(l, p)
    var sx = 0f
    var sy = 0f
    var sw = 0f
    for (k in 0 until 4) {
        val id = inf.ids[k]
        val w = inf.ws[k]
        if (id < 0 || w <= 0f) continue
        val d = deltas.getOrPut(id) {
            val r = rest[id]
            val q = posed[id]
            if (r != null && q != null) Skeleton.delta(r, q) else null
        } ?: continue
        val moved = Skeleton.rot(world, d.angle) * d.scale + Offset(d.tx, d.ty)
        sx += w * moved.x
        sy += w * moved.y
        sw += w
    }
    if (sw < 1f) {
        sx += (1f - sw) * world.x
        sy += (1f - sw) * world.y
    }
    return toLocal(l, Offset(sx, sy))
}

private fun DrawingState.skinNode(
    l: Layer,
    n: BezierNode,
    rest: Map<Int, BoneWorld>,
    posed: Map<Int, BoneWorld>,
    deltas: HashMap<Int, Skeleton.Delta?>
): BezierNode {
    val inf = n.infl ?: return n
    val a = skinPoint(l, n.anchor, inf, rest, posed, deltas)
    val i = if (n.inHandle == n.anchor) a else skinPoint(l, n.inHandle, inf, rest, posed, deltas)
    val o = if (n.outHandle == n.anchor) a else skinPoint(l, n.outHandle, inf, rest, posed, deltas)
    return n.copy(anchor = a, inHandle = i, outHandle = o)
}

/**
 * Elementos da camada com a deformação dos ossos (pesos por ponto, Linear Blend Skinning)
 * e das ações dos Smart Bones (deslocamento de pontos e estilo). Em repouso devolve os originais.
 */
fun DrawingState.deformedElements(l: Layer): List<Element> {
    if (!posedView) return l.elements
    val acts = if (recording == null) Smart.active(bones) else emptyList<Pair<SmartAction, Float>>()
    var morph = false
    for (p in acts) {
        val a = p.first
        if (a.points.any { it.layerId == l.id } || a.styles.any { it.layerId == l.id }) morph = true
    }
    val weighted = PointOps.hasWeights(l)
    if (!weighted && !morph) return l.elements

    val rest = boneWorlds(false)
    val posed = boneWorlds(true)
    val deltas = HashMap<Int, Skeleton.Delta?>()
    val out = ArrayList<Element>(l.elements.size)
    for (e in l.elements) {
        if (e !is ShapeData) {
            out.add(e)
            continue
        }
        var nodes = e.nodes
        var style = e.style
        if (morph && e.uid != 0) {
            var acc: FloatArray? = null
            for (p in acts) {
                val t = p.second
                for (pd in p.first.points) {
                    if (pd.layerId != l.id || pd.uid != e.uid || pd.offsets.size != e.nodes.size * 6) continue
                    var a2 = acc
                    if (a2 == null) {
                        a2 = FloatArray(e.nodes.size * 6)
                        acc = a2
                    }
                    for (i in a2.indices) a2[i] += t * pd.offsets[i]
                }
                for (sd in p.first.styles) {
                    if (sd.layerId != l.id || sd.uid != e.uid) continue
                    style = applyStyleDelta(style, sd, t)
                }
            }
            val o = acc
            if (o != null) {
                nodes = e.nodes.mapIndexed { i, n ->
                    n.copy(
                        anchor = Offset(n.anchor.x + o[6 * i], n.anchor.y + o[6 * i + 1]),
                        inHandle = Offset(n.inHandle.x + o[6 * i + 2], n.inHandle.y + o[6 * i + 3]),
                        outHandle = Offset(n.outHandle.x + o[6 * i + 4], n.outHandle.y + o[6 * i + 5])
                    )
                }
            }
        }
        if (weighted) {
            var any = false
            for (n in nodes) {
                if (n.infl != null) any = true
            }
            if (any) nodes = nodes.map { skinNode(l, it, rest, posed, deltas) }
        }
        out.add(e.copy(nodes = nodes, style = style))
    }
    return out
}
