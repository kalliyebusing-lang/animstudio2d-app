package com.animstudio.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.animstudio.rig.AnimEval
import com.animstudio.rig.Animation
import com.animstudio.rig.AppMode
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Pose
import com.animstudio.rig.Bone
import com.animstudio.rig.BoneWorld
import com.animstudio.rig.IkChain
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.PendingAction
import com.animstudio.rig.PointOps
import com.animstudio.rig.PtRef
import com.animstudio.rig.Recording
import com.animstudio.rig.RigCache
import com.animstudio.rig.RigDrag
import com.animstudio.rig.Skeleton
import kotlin.math.cos
import kotlin.math.sin

private class Snap(
    val layers: List<Layer>,
    val activeId: Int,
    val bones: List<Bone>,
    val chains: List<IkChain>,
    val anim: Animation
)

class DrawingState {
    val layers = mutableStateListOf<Layer>()
    val live = mutableStateListOf<Offset>()
    val penNodes = mutableStateListOf<BezierNode>()
    val images = HashMap<Int, ImageBitmap>()
    val imageBytes = HashMap<Int, ByteArray>()

    var activeId by mutableIntStateOf(-1)
    private var selectedState by mutableIntStateOf(-1)
    var selected: Int
        get() = selectedState
        set(value) {
            if (value != selectedState) selectedNode = -1
            selectedState = value
        }
    var selectedNode by mutableIntStateOf(-1)
    var settings by mutableStateOf(ProjectSettings())
        private set

    val paperSize: Size
        get() = Size(settings.width.toFloat(), settings.height.toFloat())

    var projectName by mutableStateOf("Sem título")
    var revision by mutableIntStateOf(0)
    var savedRevision by mutableIntStateOf(0)

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private val past = ArrayList<Snap>()
    private val future = ArrayList<Snap>()
    private var nextId = 1
    private var nextImageId = 1
    private var coalescing = false

    init {
        val id = nextId++
        layers.add(Layer(id = id, name = "Camada $id", type = LayerType.VECTOR))
        activeId = id
    }

    // ---------- Rig (ossos) ----------

    val bones = mutableStateListOf<Bone>()
    val ikChains = mutableStateListOf<IkChain>()
    var selectedBone by mutableIntStateOf(NO_BONE)
    var mode by mutableStateOf(AppMode.DRAW)
    var posedView by mutableStateOf(false)
    var rigPreview by mutableStateOf<Pair<Offset, Offset>?>(null)
    var rigPending by mutableStateOf(PendingAction.NONE)
    var rigNotice by mutableStateOf("")
    var rigK: Float = 1f
    var brushRadius by mutableFloatStateOf(40f)
    var brushStrength by mutableFloatStateOf(0.35f)
    var paintMode by mutableIntStateOf(0)
    var rigDrag: RigDrag? = null
    val rigCache = RigCache()

    fun updateBone(id: Int, coalesce: Boolean = false, f: (Bone) -> Bone) {
        if (coalesce) {
            if (!coalescing) {
                snapshot()
                coalescing = true
            }
        } else {
            snapshot()
        }
        val i = bones.indexOfFirst { it.id == id }
        if (i >= 0) {
            bones[i] = f(bones[i])
            revision += 1
        }
    }

    fun updateChain(id: Int, coalesce: Boolean = false, f: (IkChain) -> IkChain) {
        if (coalesce) {
            if (!coalescing) {
                snapshot()
                coalescing = true
            }
        } else {
            snapshot()
        }
        val i = ikChains.indexOfFirst { it.id == id }
        if (i >= 0) {
            ikChains[i] = f(ikChains[i])
            revision += 1
        }
    }

    /** Mundo de cada osso: em repouso (posed = false) ou com pose, IK e alvos (posed = true). */
    fun boneWorlds(posed: Boolean): Map<Int, BoneWorld> {
        val rev = revision * 1000003 + (if (mode == AppMode.ANIMATE) evalFrame + 1 else 0)
        bones.size
        if (rigCache.rev != rev) {
            rigCache.rest = Skeleton.solve(bones.toList(), emptyList(), false)
            rigCache.posed = Skeleton.solve(posedBones().toList(), ikChains.toList(), true, recording == null)
            rigCache.rev = rev
        }
        return if (posed) rigCache.posed else rigCache.rest
    }

    /** Transformação que o osso aplica a uma camada ligada (só quando a vista mostra a pose). */
    fun boneDelta(l: Layer): Skeleton.Delta? {
        if (!posedView || l.boundBoneId == NO_BONE || l.mesh != null || PointOps.hasWeights(l)) return null
        val rest = boneWorlds(false)[l.boundBoneId] ?: return null
        val posed = boneWorlds(true)[l.boundBoneId] ?: return null
        return Skeleton.delta(rest, posed)
    }

    var recording by mutableStateOf<Recording?>(null)

    fun historySize(): Int = past.size

    /** Apaga do histórico tudo o que passou do tamanho n (usado ao terminar uma gravação). */
    fun trimHistory(n: Int) {
        while (past.size > n) past.removeAt(past.lastIndex)
        future.clear()
        coalescing = false
        refresh()
    }

    // ---------- Pontos vetoriais ----------

    var ptSelection by mutableStateOf<List<PtRef>>(emptyList())
    var ptMarquee by mutableStateOf<Pair<Offset, Offset>?>(null)
    var ptMulti by mutableStateOf(false)
    var showShy by mutableStateOf(false)
    var regionRadius by mutableFloatStateOf(80f)
    var regionFalloff by mutableFloatStateOf(2f)
    var regionPreview by mutableStateOf(false)
    var chainPoints by mutableStateOf<List<Offset>>(emptyList())
    var chainParent: Int = -1
    var chainCount by mutableIntStateOf(3)
    var showWeights by mutableStateOf(false)

    fun newUid(): Int {
        var m = 0
        for (l in layers) {
            for (e in l.elements) {
                if (e is ShapeData && e.uid > m) m = e.uid
            }
        }
        return m + 1
    }

    fun withUid(e: Element): Element = if (e is ShapeData && e.uid == 0) e.copy(uid = newUid()) else e

    // ---------- Animação ----------

    var animation by mutableStateOf(Animation())
    var frame by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var autoKey by mutableStateOf(true)
    var onionSkin by mutableStateOf(false)
    var poses by mutableStateOf<List<Pose>>(emptyList())
    var onionStep by mutableIntStateOf(1)
    var ghostFrame: Int? = null
    var exporting: Boolean = false
    val evalFrame: Int
        get() = ghostFrame ?: frame
    var overrides by mutableStateOf<Map<ChannelRef, Float>>(emptyMap())
    private var posedKey = -1L
    private var posedList: List<Bone> = emptyList()

    /** Ossos com os valores do quadro atual (só no modo ANIMAR). */
    fun posedBones(): List<Bone> {
        if (mode != AppMode.ANIMATE) return bones
        val key = revision.toLong() * 1000003L + evalFrame
        bones.size
        if (key != posedKey) {
            val over = if (ghostFrame == null) overrides else emptyMap()
            posedList = AnimEval.applyBones(bones, animation, evalFrame, over)
            posedKey = key
        }
        return posedList
    }

    fun editAnimation(coalesce: Boolean, f: (Animation) -> Animation) {
        if (coalesce) {
            if (!coalescing) {
                snapshot()
                coalescing = true
            }
        } else {
            snapshot()
        }
        animation = f(animation)
        revision += 1
    }

    // ---------- Acesso ----------

    val dirty: Boolean
        get() = revision != savedRevision

    val active: Layer?
        get() = layers.firstOrNull { it.id == activeId }

    val elements: List<Element>
        get() = active?.elements ?: emptyList()

    fun parentOf(l: Layer): Layer? {
        if (l.parentId == NO_PARENT) return null
        return layers.firstOrNull { it.id == l.parentId }
    }

    val canDraw: Boolean
        get() {
            val l = active ?: return false
            val p = parentOf(l)
            return l.type == LayerType.VECTOR && l.visible && !l.locked &&
                (p == null || (p.visible && !p.locked))
        }

    val canMove: Boolean
        get() {
            val l = active ?: return false
            val p = parentOf(l)
            return l.visible && !l.locked && (p == null || !p.locked)
        }

    fun displayList(): List<Pair<Layer, Int>> {
        val out = ArrayList<Pair<Layer, Int>>()
        for (top in layers.filter { it.parentId == NO_PARENT }.asReversed()) {
            out.add(top to 0)
            if (top.type == LayerType.GROUP) {
                for (child in layers.filter { it.parentId == top.id }.asReversed()) {
                    out.add(child to 1)
                }
            }
        }
        return out
    }

    // ---------- Projeto ----------

    fun updateSettings(s: ProjectSettings) {
        settings = s
        revision += 1
    }

    fun snapshotDocument(): DocData = DocData(layers.toList(), activeId, nextId, nextImageId, settings, bones.toList(), ikChains.toList(), animation, poses)

    fun imageBytesCopy(): Map<Int, ByteArray> = HashMap(imageBytes)

    fun loadDocument(
        doc: DocData,
        imgs: Map<Int, ImageBitmap>,
        bytes: Map<Int, ByteArray>,
        name: String,
        clean: Boolean
    ) {
        val list = if (doc.layers.isEmpty()) {
            listOf(Layer(id = doc.nextId.coerceAtLeast(1), name = "Camada 1", type = LayerType.VECTOR))
        } else {
            doc.layers
        }
        layers.clear()
        layers.addAll(list)
        val maxId = list.maxOf { it.id }
        nextId = maxOf(doc.nextId, maxId + 1)
        activeId = if (list.any { it.id == doc.activeId }) doc.activeId else list[0].id
        settings = doc.settings
        bones.clear()
        bones.addAll(doc.bones)
        ikChains.clear()
        ikChains.addAll(doc.ikChains)
        selectedBone = NO_BONE
        ptSelection = emptyList()
        chainPoints = emptyList()
        rigPreview = null
        rigDrag = null
        rigPending = PendingAction.NONE
        recording = null
        animation = doc.animation
        poses = doc.poses
        frame = 0
        playing = false
        overrides = emptyMap()

        images.clear()
        images.putAll(imgs)
        imageBytes.clear()
        imageBytes.putAll(bytes)
        val maxImg = if (imgs.isEmpty()) 0 else imgs.keys.max()
        nextImageId = maxOf(doc.nextImageId, maxImg + 1)

        past.clear()
        future.clear()
        selected = -1
        penNodes.clear()
        live.clear()
        coalescing = false
        projectName = name
        revision += 1
        savedRevision = if (clean) revision else -1
        refresh()
    }

    fun newDocument() {
        loadDocument(DocData(emptyList(), -1, 1, 1), emptyMap(), emptyMap(), "Sem título", true)
    }

    // ---------- Histórico ----------

    private fun refresh() {
        canUndo = past.isNotEmpty()
        canRedo = future.isNotEmpty()
    }

    private fun snapshot() {
        past.add(Snap(layers.toList(), activeId, bones.toList(), ikChains.toList(), animation))
        if (past.size > 100) past.removeAt(0)
        future.clear()
        revision += 1
        refresh()
    }

    private fun restore(s: Snap) {
        layers.clear()
        layers.addAll(s.layers)
        activeId = s.activeId
        bones.clear()
        bones.addAll(s.bones)
        ikChains.clear()
        ikChains.addAll(s.chains)
        animation = s.anim
        overrides = emptyMap()
        selectedBone = NO_BONE
        ptSelection = emptyList()
        chainPoints = emptyList()
        selected = -1
        penNodes.clear()
        live.clear()
        coalescing = false
        revision += 1
    }

    fun beginEdit() = snapshot()

    fun endCoalesce() {
        coalescing = false
    }

    fun undo() {
        if (past.isEmpty()) return
        future.add(Snap(layers.toList(), activeId, bones.toList(), ikChains.toList(), animation))
        restore(past.removeAt(past.lastIndex))
        refresh()
    }

    fun redo() {
        if (future.isEmpty()) return
        past.add(Snap(layers.toList(), activeId, bones.toList(), ikChains.toList(), animation))
        restore(future.removeAt(future.lastIndex))
        refresh()
    }

    private fun replaceLayer(id: Int, f: (Layer) -> Layer) {
        val i = layers.indexOfFirst { it.id == id }
        if (i >= 0) {
            layers[i] = f(layers[i])
            revision += 1
        }
    }

    fun updateActive(f: (Layer) -> Layer) {
        snapshot()
        replaceLayer(activeId, f)
    }

    fun updateActiveCoalesced(f: (Layer) -> Layer) {
        if (!coalescing) {
            snapshot()
            coalescing = true
        }
        replaceLayer(activeId, f)
    }

    // ---------- Elementos da camada ativa ----------

    fun addElement(e: Element) {
        snapshot()
        val ne = withUid(e)
        replaceLayer(activeId) { it.copy(elements = it.elements + ne) }
    }

    fun clearActiveLayer() {
        val l = active
        if (l != null && l.elements.isNotEmpty()) {
            snapshot()
            replaceLayer(l.id) { it.copy(elements = emptyList()) }
        }
        selected = -1
        live.clear()
        penNodes.clear()
    }

    // ---------- Caneta Bézier ----------

    fun penAdd(p: Offset) {
        penNodes.add(BezierNode(p, p, p))
    }

    fun penRemoveLast() {
        if (penNodes.isNotEmpty()) penNodes.removeAt(penNodes.lastIndex)
    }

    fun penDrag(p: Offset, snap: Float) {
        val i = penNodes.lastIndex
        if (i < 0) return
        val n = penNodes[i]
        if ((p - n.anchor).getDistance() > snap) {
            penNodes[i] = n.copy(outHandle = p, inHandle = n.anchor * 2f - p)
        }
    }

    fun commitPen(closed: Boolean, style: ShapeStyle) {
        val minNodes = if (closed) 3 else 2
        if (penNodes.size >= minNodes && canDraw) {
            addElement(ShapeData(penNodes.toList(), closed, style))
            selected = elements.lastIndex
        }
        penNodes.clear()
    }

    fun cancelPen() {
        penNodes.clear()
    }

    // ---------- Edição de pontos ----------

    fun hitTest(p: Offset, radius: Float): DragTarget? {
        val els = elements
        val sel = els.getOrNull(selected)
        if (sel is ShapeData) {
            for (i in sel.nodes.indices) {
                val n = sel.nodes[i]
                if (n.inHandle != n.anchor && (p - n.inHandle).getDistance() <= radius) {
                    return DragTarget(selected, i, NodePart.IN)
                }
                if (n.outHandle != n.anchor && (p - n.outHandle).getDistance() <= radius) {
                    return DragTarget(selected, i, NodePart.OUT)
                }
            }
            for (i in sel.nodes.indices) {
                if ((p - sel.nodes[i].anchor).getDistance() <= radius) {
                    return DragTarget(selected, i, NodePart.ANCHOR)
                }
            }
        }
        for (e in els.indices.reversed()) {
            val s = els[e] as? ShapeData ?: continue
            for (i in s.nodes.indices) {
                if ((p - s.nodes[i].anchor).getDistance() <= radius) {
                    return DragTarget(e, i, NodePart.ANCHOR)
                }
            }
        }
        return null
    }

    fun moveTarget(t: DragTarget, p: Offset, snap: Float) {
        val l = active ?: return
        val s = l.elements.getOrNull(t.element) as? ShapeData ?: return
        val n = s.nodes[t.node]
        val updated = when (t.part) {
            NodePart.ANCHOR -> n.movedTo(p)
            NodePart.OUT ->
                if ((p - n.anchor).getDistance() <= snap) n.copy(inHandle = n.anchor, outHandle = n.anchor)
                else n.copy(outHandle = p, inHandle = n.anchor * 2f - p)
            NodePart.IN ->
                if ((p - n.anchor).getDistance() <= snap) n.copy(inHandle = n.anchor, outHandle = n.anchor)
                else n.copy(inHandle = p, outHandle = n.anchor * 2f - p)
        }
        val nodes = s.nodes.toMutableList()
        nodes[t.node] = updated
        val list = l.elements.toMutableList()
        list[t.element] = s.copy(nodes = nodes)
        replaceLayer(l.id) { it.copy(elements = list) }
    }

    fun applyStyleToSelected(style: ShapeStyle) {
        val l = active ?: return
        val s = l.elements.getOrNull(selected) as? ShapeData ?: return
        snapshot()
        val list = l.elements.toMutableList()
        list[selected] = s.copy(style = style)
        replaceLayer(l.id) { it.copy(elements = list) }
    }

    fun deleteSelected() {
        val l = active ?: return
        if (selected in l.elements.indices) {
            snapshot()
            val list = l.elements.toMutableList()
            list.removeAt(selected)
            replaceLayer(l.id) { it.copy(elements = list) }
            selected = -1
        }
    }

    fun addElementAtBottom(e: Element) {
        snapshot()
        val ne = withUid(e)
        replaceLayer(activeId) { it.copy(elements = listOf(ne) + it.elements) }
        selected = -1
    }

    fun setShapeFill(index: Int, mode: FillMode, c1: Color, c2: Color) {
        val l = active ?: return
        val s = l.elements.getOrNull(index) as? ShapeData ?: return
        snapshot()
        val list = l.elements.toMutableList()
        list[index] = s.copy(style = s.style.copy(fillMode = mode, fillColor = c1, fillColor2 = c2))
        replaceLayer(l.id) { it.copy(elements = list) }
    }

    // ---------- Edição de pontos avançada ----------

    private fun mid(a: Offset, b: Offset): Offset = (a + b) / 2f

    fun moveSelectedShapeBy(delta: Offset) {
        val l = active ?: return
        val s = l.elements.getOrNull(selected) as? ShapeData ?: return
        val nodes = s.nodes.map {
            it.copy(anchor = it.anchor + delta, inHandle = it.inHandle + delta, outHandle = it.outHandle + delta)
        }
        val list = l.elements.toMutableList()
        list[selected] = s.copy(nodes = nodes)
        replaceLayer(l.id) { it.copy(elements = list) }
    }

    private fun editSelectedShape(f: (ShapeData) -> ShapeData): Boolean {
        val l = active ?: return false
        val s = l.elements.getOrNull(selected) as? ShapeData ?: return false
        val n = f(s)
        if (n == s) return false
        snapshot()
        val list = l.elements.toMutableList()
        list[selected] = n
        replaceLayer(l.id) { it.copy(elements = list) }
        return true
    }

    fun addNodeAfterSelected() {
        val i = selectedNode
        var newIndex = -1
        val ok = editSelectedShape { s ->
            val n = s.nodes.size
            if (i < 0 || i >= n) return@editSelectedShape s
            val hasNext = s.closed || i < n - 1
            if (!hasNext) return@editSelectedShape s
            val j = (i + 1) % n
            val a = s.nodes[i]
            val b = s.nodes[j]
            val q0 = mid(a.anchor, a.outHandle)
            val q1 = mid(a.outHandle, b.inHandle)
            val q2 = mid(b.inHandle, b.anchor)
            val r0 = mid(q0, q1)
            val r1 = mid(q1, q2)
            val m = mid(r0, r1)
            val list = s.nodes.toMutableList()
            list[i] = a.copy(outHandle = q0)
            list[j] = b.copy(inHandle = q2)
            list.add(i + 1, BezierNode(m, r0, r1, PointOps.blend(a.infl, b.infl)))
            newIndex = i + 1
            s.copy(nodes = list)
        }
        if (ok) selectedNode = newIndex
    }

    fun removeSelectedNode() {
        val i = selectedNode
        val ok = editSelectedShape { s ->
            val minNodes = if (s.closed) 3 else 2
            if (i < 0 || i >= s.nodes.size || s.nodes.size <= minNodes) return@editSelectedShape s
            val list = s.nodes.toMutableList()
            list.removeAt(i)
            s.copy(nodes = list)
        }
        if (ok) selectedNode = -1
    }

    fun smoothSelectedNode() {
        val i = selectedNode
        editSelectedShape { s ->
            val n = s.nodes.size
            if (i < 0 || i >= n) return@editSelectedShape s
            val cur = s.nodes[i]
            val hasPrev = s.closed || i > 0
            val hasNext = s.closed || i < n - 1
            val prev = if (hasPrev) s.nodes[(i - 1 + n) % n].anchor else cur.anchor
            val next = if (hasNext) s.nodes[(i + 1) % n].anchor else cur.anchor
            val t = (next - prev) / 6f
            val updated = when {
                hasPrev && hasNext -> cur.copy(inHandle = cur.anchor - t, outHandle = cur.anchor + t)
                hasNext -> cur.copy(inHandle = cur.anchor, outHandle = cur.anchor + (next - cur.anchor) / 3f)
                hasPrev -> cur.copy(inHandle = cur.anchor + (prev - cur.anchor) / 3f, outHandle = cur.anchor)
                else -> cur
            }
            val list = s.nodes.toMutableList()
            list[i] = updated
            s.copy(nodes = list)
        }
    }

    fun cornerSelectedNode() {
        val i = selectedNode
        editSelectedShape { s ->
            if (i < 0 || i >= s.nodes.size) return@editSelectedShape s
            val cur = s.nodes[i]
            val list = s.nodes.toMutableList()
            list[i] = cur.copy(inHandle = cur.anchor, outHandle = cur.anchor)
            s.copy(nodes = list)
        }
    }

    fun toggleClosedSelected() {
        editSelectedShape { s ->
            if (!s.closed && s.nodes.size < 3) s else s.copy(closed = !s.closed)
        }
    }

    // ---------- Transformações ----------

    private fun rotate(v: Offset, deg: Float): Offset {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Offset(v.x * c - v.y * s, v.x * s + v.y * c)
    }

    private fun invert(l: Layer, w: Offset, c: Offset): Offset {
        val v = w - c - Offset(l.tx, l.ty)
        return c + rotate(v, -l.rotation) / l.scale
    }

    fun toLocal(l: Layer, world: Offset): Offset {
        val c = Offset(paperSize.width / 2f, paperSize.height / 2f)
        var p = world
        val parent = parentOf(l)
        if (parent != null) p = invert(parent, p, c)
        return invert(l, p, c)
    }

    fun toActiveLocal(world: Offset): Offset {
        val l = active ?: return world
        return toLocal(l, world)
    }

    fun chainScale(l: Layer): Float = l.scale * (parentOf(l)?.scale ?: 1f)

    fun activeChainScale(): Float {
        val l = active ?: return 1f
        return chainScale(l)
    }

    fun moveActiveBy(delta: Offset) {
        val l = active ?: return
        val parent = parentOf(l)
        val d = if (parent != null) rotate(delta, -parent.rotation) / parent.scale else delta
        replaceLayer(l.id) { it.copy(tx = it.tx + d.x, ty = it.ty + d.y) }
    }

    // ---------- Operações de camadas ----------

    fun setActive(id: Int) {
        if (layers.any { it.id == id }) {
            activeId = id
            selected = -1
            penNodes.clear()
            live.clear()
        }
    }

    fun addLayer(
        type: LayerType,
        name: String? = null,
        imageId: Int = -1,
        text: String = "",
        textColor: Color = Color.Black,
        opacity: Float = 1f,
        locked: Boolean = false
    ): Boolean {
        if (layers.size >= MAX_LAYERS) return false
        snapshot()
        val id = nextId++
        val a = active
        val parentId =
            if (type != LayerType.GROUP && a != null && a.type != LayerType.GROUP) a.parentId
            else NO_PARENT
        val layer = Layer(
            id = id,
            name = name ?: if (type == LayerType.GROUP) "Grupo $id" else "Camada $id",
            type = type,
            opacity = opacity,
            locked = locked,
            parentId = parentId,
            imageId = imageId,
            text = text,
            textColor = textColor
        )
        val at = if (a != null) layers.indexOfFirst { it.id == a.id } + 1 else layers.size
        layers.add(at.coerceIn(0, layers.size), layer)
        activeId = id
        selected = -1
        penNodes.clear()
        return true
    }

    fun addTextLayer(text: String, color: Color): Boolean {
        if (text.isBlank()) return false
        return addLayer(LayerType.TEXT, name = text.take(20), text = text, textColor = color)
    }

    fun addImageLayer(bitmap: ImageBitmap, bytes: ByteArray, name: String, reference: Boolean): Boolean {
        if (images.size >= MAX_IMAGES || layers.size >= MAX_LAYERS) return false
        val imgId = nextImageId++
        images[imgId] = bitmap
        imageBytes[imgId] = bytes
        val ok = addLayer(
            if (reference) LayerType.REFERENCE else LayerType.IMAGE,
            name = name,
            imageId = imgId,
            opacity = if (reference) 0.4f else 1f,
            locked = reference
        )
        if (!ok) {
            images.remove(imgId)
            imageBytes.remove(imgId)
        }
        return ok
    }

    fun toggleVisible(id: Int) {
        snapshot()
        replaceLayer(id) { it.copy(visible = !it.visible) }
    }

    fun toggleLocked(id: Int) {
        snapshot()
        replaceLayer(id) { it.copy(locked = !it.locked) }
    }

    fun renameActive(name: String) {
        if (name.isBlank()) return
        updateActive { it.copy(name = name.take(30)) }
    }

    fun setActiveText(text: String) {
        val l = active ?: return
        if (l.type != LayerType.TEXT || text.isBlank()) return
        updateActive { it.copy(text = text, name = text.take(20)) }
    }

    fun duplicateActive(): Boolean {
        val l = active ?: return false
        val kids = if (l.type == LayerType.GROUP) layers.filter { it.parentId == l.id } else emptyList()
        if (layers.size + 1 + kids.size > MAX_LAYERS) return false
        snapshot()
        val newId = nextId++
        val at = layers.indexOfFirst { it.id == l.id } + 1
        layers.add(at, l.copy(id = newId, name = l.name + " cópia"))
        var insertAt = at + 1
        for (k in kids) {
            layers.add(insertAt, k.copy(id = nextId++, parentId = newId))
            insertAt++
        }
        activeId = newId
        selected = -1
        return true
    }

    fun deleteActive() {
        val l = active ?: return
        snapshot()
        val ids = HashSet<Int>()
        ids.add(l.id)
        if (l.type == LayerType.GROUP) {
            layers.filter { it.parentId == l.id }.forEach { ids.add(it.id) }
        }
        val idx = layers.indexOfFirst { it.id == l.id }
        layers.removeAll { it.id in ids }
        if (layers.isEmpty()) {
            val id = nextId++
            layers.add(Layer(id = id, name = "Camada $id", type = LayerType.VECTOR))
            activeId = id
        } else {
            activeId = layers[(idx - 1).coerceIn(0, layers.lastIndex)].id
        }
        selected = -1
        penNodes.clear()
    }

    fun moveActive(up: Boolean) {
        val l = active ?: return
        val sibs = layers.indices.filter { layers[it].parentId == l.parentId }
        val pos = sibs.indexOfFirst { layers[it].id == l.id }
        val target = if (up) pos + 1 else pos - 1
        if (pos < 0 || target !in sibs.indices) return
        snapshot()
        val a = sibs[pos]
        val b = sibs[target]
        val tmp = layers[a]
        layers[a] = layers[b]
        layers[b] = tmp
    }

    fun groupActive(): Boolean {
        val l = active ?: return false
        if (l.type == LayerType.GROUP || l.parentId != NO_PARENT || layers.size >= MAX_LAYERS) return false
        snapshot()
        val gid = nextId++
        val at = layers.indexOfFirst { it.id == l.id }
        layers.add(at + 1, Layer(id = gid, name = "Grupo $gid", type = LayerType.GROUP))
        replaceLayer(l.id) { it.copy(parentId = gid) }
        activeId = gid
        selected = -1
        return true
    }

    fun ungroupActive() {
        val l = active ?: return
        if (l.type == LayerType.GROUP) {
            snapshot()
            var firstChild = -1
            for (i in layers.indices) {
                if (layers[i].parentId == l.id) {
                    if (firstChild < 0) firstChild = layers[i].id
                    layers[i] = layers[i].copy(parentId = NO_PARENT)
                }
            }
            layers.removeAll { it.id == l.id }
            activeId = if (firstChild >= 0) firstChild else layers.last().id
        } else if (l.parentId != NO_PARENT) {
            snapshot()
            replaceLayer(l.id) { it.copy(parentId = NO_PARENT) }
        }
        selected = -1
    }
}
