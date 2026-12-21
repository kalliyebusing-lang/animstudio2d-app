package com.animstudio.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class Tool { PENCIL, ERASER, LINE, RECT, ELLIPSE, POLYGON, STAR, PEN, EDIT, MOVE, PICK, BUCKET, BONE_CREATE, BONE_EDIT, BONE_POSE, MESH_MOVE, MESH_PAINT, PT_EDIT, BONE_CHAIN }

enum class FillMode { NONE, SOLID, GRADIENT }

enum class NodePart { ANCHOR, IN, OUT }

data class DragTarget(val element: Int, val node: Int, val part: NodePart)

data class BezierNode(
    val anchor: Offset,
    val inHandle: Offset,
    val outHandle: Offset,
    val infl: PointInfl? = null
) {
    fun movedTo(p: Offset): BezierNode {
        val d = p - anchor
        return copy(anchor = p, inHandle = inHandle + d, outHandle = outHandle + d)
    }
}

data class ShapeStyle(
    val strokeColor: Color = Color.Black,
    val strokeWidth: Float = 6f,
    val fillMode: FillMode = FillMode.NONE,
    val fillColor: Color = Color(0xFF1E88E5),
    val fillColor2: Color = Color(0xFFFDD835),
    val opacity: Float = 1f,
    val brush: Int = 0
)

sealed interface Element

data class StrokeData(
    val points: List<Offset>,
    val color: Color,
    val width: Float,
    val erase: Boolean,
    val brush: Int = 0
) : Element

data class ShapeData(
    val nodes: List<BezierNode>,
    val closed: Boolean,
    val style: ShapeStyle,
    val uid: Int = 0
) : Element

object Shapes {
    private const val K = 0.5522848f

    fun corner(p: Offset) = BezierNode(p, p, p)

    fun line(a: Offset, b: Offset): List<BezierNode> = listOf(corner(a), corner(b))

    fun rect(a: Offset, b: Offset): List<BezierNode> {
        val l = min(a.x, b.x)
        val r = max(a.x, b.x)
        val t = min(a.y, b.y)
        val bt = max(a.y, b.y)
        return listOf(
            corner(Offset(l, t)),
            corner(Offset(r, t)),
            corner(Offset(r, bt)),
            corner(Offset(l, bt))
        )
    }

    fun ellipse(a: Offset, b: Offset): List<BezierNode> {
        val cx = (a.x + b.x) / 2f
        val cy = (a.y + b.y) / 2f
        val rx = kotlin.math.abs(b.x - a.x) / 2f
        val ry = kotlin.math.abs(b.y - a.y) / 2f
        return listOf(
            BezierNode(Offset(cx, cy - ry), Offset(cx - K * rx, cy - ry), Offset(cx + K * rx, cy - ry)),
            BezierNode(Offset(cx + rx, cy), Offset(cx + rx, cy - K * ry), Offset(cx + rx, cy + K * ry)),
            BezierNode(Offset(cx, cy + ry), Offset(cx + K * rx, cy + ry), Offset(cx - K * rx, cy + ry)),
            BezierNode(Offset(cx - rx, cy), Offset(cx - rx, cy + K * ry), Offset(cx - rx, cy - K * ry))
        )
    }

    fun polygon(center: Offset, edge: Offset, sides: Int): List<BezierNode> {
        val v = edge - center
        val radius = v.getDistance()
        val start = atan2(v.y.toDouble(), v.x.toDouble())
        return List(sides) { i ->
            val ang = start + 2.0 * PI * i / sides
            corner(center + Offset((cos(ang) * radius).toFloat(), (sin(ang) * radius).toFloat()))
        }
    }

    fun star(center: Offset, edge: Offset, points: Int): List<BezierNode> {
        val v = edge - center
        val outer = v.getDistance()
        val inner = outer * 0.5f
        val start = atan2(v.y.toDouble(), v.x.toDouble())
        return List(points * 2) { i ->
            val r = if (i % 2 == 0) outer else inner
            val ang = start + PI * i / points
            corner(center + Offset((cos(ang) * r).toFloat(), (sin(ang) * r).toFloat()))
        }
    }
}

/** Influências de ossos num ponto vetorial: até 4 ossos, pesos em Float. O que falta para 1 fica rígido. */
class PointInfl(val ids: IntArray, val ws: FloatArray)
