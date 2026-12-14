package com.animstudio.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

class DrawingState {
    val elements = mutableStateListOf<Element>()
    val live = mutableStateListOf<Offset>()
    val penNodes = mutableStateListOf<BezierNode>()

    var selected by mutableIntStateOf(-1)

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private val past = ArrayList<List<Element>>()
    private val future = ArrayList<List<Element>>()

    private fun refresh() {
        canUndo = past.isNotEmpty()
        canRedo = future.isNotEmpty()
    }

    private fun snapshot() {
        past.add(elements.toList())
        if (past.size > 100) past.removeAt(0)
        future.clear()
        refresh()
    }

    fun beginEdit() = snapshot()

    fun add(e: Element) {
        snapshot()
        elements.add(e)
    }

    fun undo() {
        if (past.isEmpty()) return
        future.add(elements.toList())
        val prev = past.removeAt(past.lastIndex)
        elements.clear()
        elements.addAll(prev)
        selected = -1
        refresh()
    }

    fun redo() {
        if (future.isEmpty()) return
        past.add(elements.toList())
        val next = future.removeAt(future.lastIndex)
        elements.clear()
        elements.addAll(next)
        selected = -1
        refresh()
    }

    fun clear() {
        if (elements.isNotEmpty()) snapshot()
        elements.clear()
        live.clear()
        penNodes.clear()
        selected = -1
        refresh()
    }

    // ---- Caneta Bézier ----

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
        if (penNodes.size >= minNodes) {
            add(ShapeData(penNodes.toList(), closed, style))
            selected = elements.lastIndex
        }
        penNodes.clear()
    }

    fun cancelPen() {
        penNodes.clear()
    }

    // ---- Edição de pontos ----

    fun hitTest(p: Offset, radius: Float): DragTarget? {
        val sel = elements.getOrNull(selected)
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
        for (e in elements.indices.reversed()) {
            val s = elements[e] as? ShapeData ?: continue
            for (i in s.nodes.indices) {
                if ((p - s.nodes[i].anchor).getDistance() <= radius) {
                    return DragTarget(e, i, NodePart.ANCHOR)
                }
            }
        }
        return null
    }

    fun moveTarget(t: DragTarget, p: Offset, snap: Float) {
        val s = elements.getOrNull(t.element) as? ShapeData ?: return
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
        elements[t.element] = s.copy(nodes = nodes)
    }

    fun applyStyleToSelected(style: ShapeStyle) {
        val s = elements.getOrNull(selected) as? ShapeData ?: return
        snapshot()
        elements[selected] = s.copy(style = style)
    }

    fun deleteSelected() {
        if (selected in elements.indices) {
            snapshot()
            elements.removeAt(selected)
            selected = -1
        }
    }
}
