package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Transformação de um osso sobre um ponto. Rígida (semelhança) por defeito. Com Bendy ou Squash,
 * o ponto segue uma curva Bézier entre as articulações do osso, com tangentes contínuas com os ossos vizinhos.
 */
class BoneMap(
    private val rigid: Skeleton.Delta,
    private val curved: Boolean,
    private val restHead: Offset,
    private val restDir: Offset,
    private val restLen: Float,
    private val head: Offset,
    private val tail: Offset,
    private val tauS: Float,
    private val tauE: Float,
    private val lenScale: Float,
    private val lat: Float
) {
    fun map(p: Offset): Offset {
        if (!curved) return Skeleton.rot(p, rigid.angle) * rigid.scale + Offset(rigid.tx, rigid.ty)
        val relx = p.x - restHead.x
        val rely = p.y - restHead.y
        val u = (relx * restDir.x + rely * restDir.y) / restLen
        val v = -relx * restDir.y + rely * restDir.x
        val tc = u.coerceIn(0f, 1f)
        val cx = tail.x - head.x
        val cy = tail.y - head.y
        val cl = sqrt(cx * cx + cy * cy)
        val k = cl / 3f
        val c1x = head.x + cos(tauS) * k
        val c1y = head.y + sin(tauS) * k
        val c2x = tail.x - cos(tauE) * k
        val c2y = tail.y - sin(tauE) * k
        val o = 1f - tc
        val bx = o * o * o * head.x + 3f * o * o * tc * c1x + 3f * o * tc * tc * c2x + tc * tc * tc * tail.x
        val by = o * o * o * head.y + 3f * o * o * tc * c1y + 3f * o * tc * tc * c2y + tc * tc * tc * tail.y
        val dx = 3f * o * o * (c1x - head.x) + 6f * o * tc * (c2x - c1x) + 3f * tc * tc * (tail.x - c2x)
        val dy = 3f * o * o * (c1y - head.y) + 6f * o * tc * (c2y - c1y) + 3f * tc * tc * (tail.y - c2y)
        val dl = sqrt(dx * dx + dy * dy)
        val tx: Float
        val ty: Float
        if (dl < 1e-5f) {
            tx = cx / cl
            ty = cy / cl
        } else {
            tx = dx / dl
            ty = dy / dl
        }
        var x = bx
        var y = by
        if (u != tc) {
            val ext = (u - tc) * restLen * lenScale
            x += tx * ext
            y += ty * ext
        }
        x += -ty * v * lat
        y += tx * v * lat
        return Offset(x, y)
    }
}

object BendyOps {
    private fun rad(deg: Float): Float = Math.toRadians(deg.toDouble()).toFloat()

    fun boneMap(
        state: DrawingState,
        id: Int,
        rest: Map<Int, BoneWorld>,
        posed: Map<Int, BoneWorld>
    ): BoneMap? {
        val r = rest[id] ?: return null
        val q = posed[id] ?: return null
        val rigid = Skeleton.delta(r, q)
        val dir0 = Offset(r.tx - r.x, r.ty - r.y)
        val restLen = dir0.getDistance()
        val flat = BoneMap(rigid, false, Offset.Zero, Offset.Zero, 1f, Offset.Zero, Offset.Zero, 0f, 0f, 1f, 1f)
        val b = state.posedBones().firstOrNull { it.id == id }
        if (b == null || b.chainId == 0 || restLen < 1e-4f) return flat
        val beta = if (b.bendyOn) b.bendy.coerceIn(0f, 1f) else 0f
        if (beta <= 0.0001f && !b.squashOn) return flat
        val head = Offset(q.x, q.y)
        val tail = Offset(q.tx, q.ty)
        if ((tail - head).getDistance() < 1e-4f) return flat

        var devS = 0f
        var devE = 0f
        if (beta > 0f) {
            val parent = state.posedBones().firstOrNull { it.id == b.parentId && it.chainId == b.chainId }
            val child = state.posedBones().firstOrNull { it.parentId == b.id && it.chainId == b.chainId }
            if (parent != null) {
                val pr = rest[parent.id]
                val pq = posed[parent.id]
                if (pr != null && pq != null) {
                    val devPose = Skeleton.normAngle(pq.angle - q.angle) / 2f
                    val devRest = Skeleton.normAngle(pr.angle - r.angle) / 2f
                    devS = beta * (devPose - devRest)
                }
            }
            if (child != null) {
                val cr = rest[child.id]
                val cq = posed[child.id]
                if (cr != null && cq != null) {
                    val devPose = Skeleton.normAngle(cq.angle - q.angle) / 2f
                    val devRest = Skeleton.normAngle(cr.angle - r.angle) / 2f
                    devE = beta * (devPose - devRest)
                }
            }
        }
        val sc = max(b.poseScale, 0.05f)
        val lat = if (b.squashOn) (q.scale / sc) * sc.pow(-b.squash.coerceIn(0f, 1f)) else q.scale
        return BoneMap(
            rigid, true, Offset(r.x, r.y), dir0 / restLen, restLen, head, tail,
            rad(q.angle + devS), rad(q.angle + devE), q.scale, lat
        )
    }
}
