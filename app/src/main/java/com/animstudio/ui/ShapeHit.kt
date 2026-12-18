package com.animstudio.ui

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.ShapeData
import kotlin.math.ceil
import kotlin.math.floor

/** Devolve o índice da forma mais acima sob o ponto p (em coordenadas da camada), ou -1. */
internal fun pickShape(state: DrawingState, p: Offset, tol: Float): Int {
    val els = state.elements
    for (i in els.indices.reversed()) {
        val s = els[i] as? ShapeData ?: continue
        if (ShapeHit.hit(s, p, tol)) return i
    }
    return -1
}

internal object ShapeHit {
    fun hit(s: ShapeData, p: Offset, tol: Float): Boolean {
        if (s.nodes.size < 2) return false
        val path = buildPath(s)
        if (s.closed && s.style.fillMode != FillMode.NONE && inPath(path, p)) return true
        val paint = Paint()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(s.style.strokeWidth, 0f) + tol * 2f
        val outline = Path()
        paint.getFillPath(path, outline)
        return inPath(outline, p)
    }

    internal fun buildPath(s: ShapeData): Path {
        val path = Path()
        val n = s.nodes
        path.moveTo(n[0].anchor.x, n[0].anchor.y)
        for (i in 1 until n.size) {
            val a = n[i - 1]
            val b = n[i]
            path.cubicTo(
                a.outHandle.x, a.outHandle.y,
                b.inHandle.x, b.inHandle.y,
                b.anchor.x, b.anchor.y
            )
        }
        if (s.closed) {
            val a = n.last()
            val b = n[0]
            path.cubicTo(
                a.outHandle.x, a.outHandle.y,
                b.inHandle.x, b.inHandle.y,
                b.anchor.x, b.anchor.y
            )
            path.close()
        }
        return path
    }

    internal fun inPath(path: Path, p: Offset): Boolean {
        val b = RectF()
        path.computeBounds(b, true)
        if (p.x < b.left || p.x > b.right || p.y < b.top || p.y > b.bottom) return false
        val clip = Region(
            floor(b.left).toInt() - 1,
            floor(b.top).toInt() - 1,
            ceil(b.right).toInt() + 1,
            ceil(b.bottom).toInt() + 1
        )
        val region = Region()
        region.setPath(path, clip)
        return region.contains(p.x.toInt(), p.y.toInt())
    }
}

/** Índice da forma fechada mais acima que contém o ponto p (coordenadas da camada), ou -1. */
internal fun pickClosedShape(state: DrawingState, p: Offset): Int {
    val els = state.elements
    for (i in els.indices.reversed()) {
        val s = els[i] as? ShapeData ?: continue
        if (s.closed && s.nodes.size >= 3 && ShapeHit.inPath(ShapeHit.buildPath(s), p)) return i
    }
    return -1
}
