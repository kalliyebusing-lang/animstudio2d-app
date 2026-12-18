package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ViewTransform
import com.animstudio.rig.AppMode
import com.animstudio.rig.Bone
import com.animstudio.rig.BoneWorld

@Composable
internal fun RigOverlay(state: DrawingState, view: ViewTransform) {
    Canvas(Modifier.fillMaxSize()) {
        if (state.mode == AppMode.RIG) {
            val worlds = state.boneWorlds(state.posedView)
            val unit = 1f / (view.scale * view.fit(state.paperSize))
            for (b in state.bones) {
                if (!b.visible) continue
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
            val prev = state.rigPreview
            if (prev != null) {
                drawLine(Color(0xFFFF9800), prev.first, prev.second, strokeWidth = 3f * unit)
                drawCircle(Color(0xFFFF9800), radius = 4f * unit, center = prev.first)
            }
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
        selected -> Color(0xFFFF9800)
        b.control -> Color(0xFF9E9E9E)
        b.locked -> Color(0xFF607D8B)
        else -> Color(0xFF26A69A)
    }
    drawPath(path, base.copy(alpha = 0.55f))
    drawPath(path, base, style = Stroke(width = 1.5f * unit))
    drawCircle(Color.White, radius = 3.5f * unit, center = head)
    drawCircle(base, radius = 3.5f * unit, center = head, style = Stroke(width = 1.2f * unit))
    if (selected) {
        drawCircle(base, radius = 5f * unit, center = tail, style = Stroke(width = 2f * unit))
    }
}
