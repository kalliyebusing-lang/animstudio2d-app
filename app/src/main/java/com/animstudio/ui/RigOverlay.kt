package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Layer
import com.animstudio.engine.ShapeData
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.rig.AppMode
import com.animstudio.rig.Bone
import com.animstudio.rig.BoneWorld
import com.animstudio.rig.MeshData
import com.animstudio.rig.MeshOps
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.PointOps
import com.animstudio.rig.deformedElements
import com.animstudio.rig.layerToWorld
import com.animstudio.rig.meshVertices
import kotlin.math.abs
import kotlin.math.min

private val boneColors = listOf(
    Color(0xFF26A69A), Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047),
    Color(0xFFFB8C00), Color(0xFF8E24AA), Color(0xFF6D4C41), Color(0xFFEC407A)
)

@Composable
internal fun RigOverlay(state: DrawingState, view: ViewTransform, tool: Tool) {
    Canvas(Modifier.fillMaxSize()) {
        if (state.mode != AppMode.DRAW && !state.playing) {
            val unit = 1f / (view.scale * view.fit(state.paperSize))

            val layer = state.active
            val mesh = layer?.mesh
            if (layer != null && mesh != null && (tool == Tool.MESH_MOVE || tool == Tool.MESH_PAINT)) {
                drawMeshOverlay(state, layer, mesh, tool, unit)
            }
            if (layer != null && tool == Tool.PT_EDIT) {
                drawPointOverlay(state, layer, unit)
            }
            if (state.showWeights && layer != null) {
                drawWeightsView(state, layer, unit)
            }
            if (state.regionPreview && state.selectedBone != NO_BONE) {
                drawRegion(state, unit)
            }

            val worlds = state.boneWorlds(state.posedView)
            for (b in state.bones) {
                if (!b.visible || (b.shy && !state.showShy)) continue
                val w = worlds[b.id] ?: continue
                drawBone(b, w, unit, b.id == state.selectedBone)
            }
            for (c in state.ikChains) {
                if (c.pinned && c.enabled) {
                    val pin = Offset(c.pinX, c.pinY)
                    drawCircle(Color(0xFFD32F2F), radius = 7f * unit, center = pin, style = Stroke(width = 2f * unit))
                    drawCircle(Color(0xFFD32F2F), radius = 2.5f * unit, center = pin)
                }
            }
            val cp = state.chainPoints
            for (ci in cp.indices) {
                drawCircle(Color(0xFF1E88E5), radius = 6f * unit, center = cp[ci])
                if (ci > 0) drawLine(Color(0xFF1E88E5), cp[ci - 1], cp[ci], strokeWidth = 2f * unit)
            }
            val prev = state.rigPreview
            if (prev != null) {
                drawLine(Color(0xFFFF9800), prev.first, prev.second, strokeWidth = 3f * unit)
                drawCircle(Color(0xFFFF9800), radius = 4f * unit, center = prev.first)
            }
        }
    }
}

private fun heat(w: Float): Color {
    val blue = Color(0xFF1E88E5)
    val yellow = Color(0xFFFDD835)
    val red = Color(0xFFE53935)
    val x = w.coerceIn(0f, 1f)
    return if (x <= 0.5f) lerp(blue, yellow, x / 0.5f) else lerp(yellow, red, (x - 0.5f) / 0.5f)
}

private fun DrawScope.drawRegion(state: DrawingState, unit: Float) {
    val id = state.selectedBone
    val b = state.bones.firstOrNull { it.id == id } ?: return
    val w = state.boneWorlds(false)[id] ?: return
    val r = state.regionRadius * maxOf(b.strength, 0.05f)
    val head = Offset(w.x, w.y)
    val tail = Offset(w.tx, w.ty)
    val fill = Color(0x332196F3)
    val edge = Color(0xFF2196F3)
    for (c in listOf(head, tail)) {
        drawCircle(fill, radius = r, center = c)
        drawCircle(edge, radius = r, center = c, style = Stroke(width = 1.5f * unit))
    }
    drawLine(edge, head, tail, strokeWidth = 1f * unit)
}

private fun DrawScope.drawPointOverlay(state: DrawingState, l: Layer, unit: Float) {
    val sel = state.ptSelection
    val bone = state.selectedBone
    val blue = Color(0xFF1E88E5)
    val orange = Color(0xFFFF9800)
    for (e in l.elements) {
        if (e !is ShapeData) continue
        for (i in e.nodes.indices) {
            val n = e.nodes[i]
            val w = state.layerToWorld(l, n.anchor)
            val picked = sel.any { it.uid == e.uid && it.node == i }
            val wt = if (bone != NO_BONE) PointOps.weightOf(n, bone) else 0f
            val fill = if (n.infl == null) Color(0xFF9E9E9E) else heat(wt)
            drawCircle(fill, radius = 5f * unit, center = w)
            drawCircle(
                if (picked) orange else Color.White,
                radius = 5f * unit,
                center = w,
                style = Stroke(width = (if (picked) 3f else 1.5f) * unit)
            )
        }
    }
    if (sel.size == 1) {
        val ref = sel[0]
        val s = l.elements.firstOrNull { it is ShapeData && it.uid == ref.uid } as? ShapeData
        val n = s?.nodes?.getOrNull(ref.node)
        if (n != null) {
            val a = state.layerToWorld(l, n.anchor)
            if (n.inHandle != n.anchor) {
                val h = state.layerToWorld(l, n.inHandle)
                drawLine(blue, a, h, strokeWidth = unit)
                drawCircle(blue, radius = 4f * unit, center = h)
            }
            if (n.outHandle != n.anchor) {
                val h = state.layerToWorld(l, n.outHandle)
                drawLine(blue, a, h, strokeWidth = unit)
                drawCircle(blue, radius = 4f * unit, center = h)
            }
        }
    }
    val m = state.ptMarquee
    if (m != null) {
        val tl = Offset(min(m.first.x, m.second.x), min(m.first.y, m.second.y))
        val sz = Size(abs(m.second.x - m.first.x), abs(m.second.y - m.first.y))
        drawRect(Color(0x331E88E5), topLeft = tl, size = sz)
        drawRect(blue, topLeft = tl, size = sz, style = Stroke(width = 1.5f * unit))
    }
}

private fun DrawScope.drawMeshOverlay(state: DrawingState, l: Layer, m: MeshData, tool: Tool, unit: Float) {
    val local = state.meshVertices(l, m)
    val n = m.vertexCount
    val pts = Array(n) { i -> state.layerToWorld(l, Offset(local[2 * i], local[2 * i + 1])) }
    val w1 = m.cols + 1
    val line = Color(0xAA00BCD4)
    for (r in 0..m.rows) {
        for (c in 0..m.cols) {
            val i = r * w1 + c
            if (c < m.cols) drawLine(line, pts[i], pts[i + 1], strokeWidth = 1f * unit)
            if (r < m.rows) drawLine(line, pts[i], pts[i + w1], strokeWidth = 1f * unit)
        }
    }
    if (tool == Tool.MESH_PAINT) {
        val bone = state.selectedBone
        val spacing = if (n > 1) (pts[1] - pts[0]).getDistance() else 10f
        val rad = (spacing * 0.35f).coerceIn(2.5f * unit, 10f * unit)
        for (i in 0 until n) {
            val w = if (bone != NO_BONE) MeshOps.weightOf(m, i, bone) else 0f
            drawCircle(heat(w), radius = rad, center = pts[i])
        }
    } else {
        for (i in 0 until n) {
            drawCircle(Color.White, radius = 4f * unit, center = pts[i])
            drawCircle(Color(0xFF1E88E5), radius = 4f * unit, center = pts[i], style = Stroke(width = 1.5f * unit))
        }
    }
}

private fun DrawScope.drawBone(b: Bone, w: BoneWorld, unit: Float, selected: Boolean) {
    val head = Offset(w.x, w.y)
    val tail = Offset(w.tx, w.ty)
    val v = tail - head
    val len = v.getDistance()
    if (len < 0.001f) return
    val dir = v / len
    val n = Offset(-dir.y, dir.x)
    val half = minOf(len * 0.18f, 9f * unit)
    val mid = head + dir * (len * 0.2f)
    val path = Path()
    path.moveTo(head.x, head.y)
    path.lineTo(mid.x + n.x * half, mid.y + n.y * half)
    path.lineTo(tail.x, tail.y)
    path.lineTo(mid.x - n.x * half, mid.y - n.y * half)
    path.close()
    val base = when {
        selected -> if (b.chainId != 0) Color(0xFF1E88E5) else Color(0xFFFF9800)
        b.control -> Color(0xFF9E9E9E)
        b.locked -> Color(0xFF607D8B)
        b.chainId != 0 -> Color.White
        else -> boneColors[b.color.coerceIn(0, boneColors.size - 1)]
    }
    drawPath(path, base.copy(alpha = 0.55f))
    drawPath(path, base, style = Stroke(width = 1.5f * unit))
    drawCircle(Color.White, radius = 3.5f * unit, center = head)
    drawCircle(base, radius = 3.5f * unit, center = head, style = Stroke(width = 1.2f * unit))
    if (selected) {
        drawCircle(base, radius = 5f * unit, center = tail, style = Stroke(width = 2f * unit))
    }
}

private fun DrawScope.drawWeightsView(state: DrawingState, l: Layer, unit: Float) {
    val bone = state.selectedBone
    if (bone == NO_BONE) return
    val def = state.deformedElements(l)
    for (ei in l.elements.indices) {
        val oe = l.elements[ei] as? ShapeData ?: continue
        val de = def.getOrNull(ei) as? ShapeData ?: continue
        for (ni in oe.nodes.indices) {
            val a = de.nodes.getOrNull(ni) ?: continue
            val w = state.layerToWorld(l, a.anchor)
            drawCircle(heat(PointOps.weightOf(oe.nodes[ni], bone)), radius = 4f * unit, center = w)
        }
    }
    val m = l.mesh ?: return
    val local = state.meshVertices(l, m)
    for (i in 0 until m.vertexCount) {
        val w = state.layerToWorld(l, Offset(local[2 * i], local[2 * i + 1]))
        drawCircle(heat(MeshOps.weightOf(m, i, bone)), radius = 3f * unit, center = w)
    }
}
