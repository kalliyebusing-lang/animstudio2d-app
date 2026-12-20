package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object Skeleton {

    class Delta(val tx: Float, val ty: Float, val angle: Float, val scale: Float)

    fun normAngle(a: Float): Float {
        var r = a % 360f
        if (r > 180f) r -= 360f
        if (r <= -180f) r += 360f
        return r
    }

    fun rot(v: Offset, deg: Float): Offset {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Offset(v.x * c - v.y * s, v.x * s + v.y * c)
    }

    fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val len2 = abx * abx + aby * aby
        if (len2 == 0f) return (p - a).getDistance()
        var t = ((p.x - a.x) * abx + (p.y - a.y) * aby) / len2
        t = t.coerceIn(0f, 1f)
        return (p - Offset(a.x + t * abx, a.y + t * aby)).getDistance()
    }

    /** Pais antes dos filhos. Ossos com pai em falta, ou em ciclo, tratam-se como raízes. */
    fun ordered(bones: List<Bone>): List<Bone> {
        val ids = HashSet<Int>()
        for (b in bones) ids.add(b.id)
        val byParent = HashMap<Int, MutableList<Bone>>()
        val roots = ArrayList<Bone>()
        for (b in bones) {
            if (b.parentId == NO_BONE || b.parentId !in ids || b.parentId == b.id) {
                roots.add(b)
            } else {
                byParent.getOrPut(b.parentId) { ArrayList() }.add(b)
            }
        }
        val out = ArrayList<Bone>()
        val seen = HashSet<Int>()
        val stack = ArrayList<Bone>()
        for (r in roots.asReversed()) stack.add(r)
        while (stack.isNotEmpty()) {
            val b = stack.removeAt(stack.size - 1)
            if (!seen.add(b.id)) continue
            out.add(b)
            val kids = byParent[b.id] ?: continue
            for (k in kids.asReversed()) stack.add(k)
        }
        for (b in bones) {
            if (seen.add(b.id)) out.add(b)
        }
        return out
    }

    private fun clampRot(b: Bone, a: Float): Float =
        if (b.limitRot) a.coerceIn(min(b.minRot, b.maxRot), max(b.minRot, b.maxRot)) else a

    private fun clampScale(b: Bone, s: Float): Float {
        val v = if (b.limitScale) s.coerceIn(min(b.minScale, b.maxScale), max(b.minScale, b.maxScale)) else s
        return max(v, 0.05f)
    }

    /**
     * Calcula o mundo de todos os ossos. Com posed = false devolve o repouso;
     * com posed = true aplica FK, limites, comandados, IK/pin e ossos que olham.
     */
    fun solve(
        bones: List<Bone>,
        chains: List<IkChain>,
        posed: Boolean,
        smart: Boolean = true
    ): Map<Int, BoneWorld> {
        val ord = ordered(bones)
        val n = ord.size
        if (n == 0) return emptyMap()
        val idx = HashMap<Int, Int>()
        for (i in 0 until n) idx[ord[i].id] = i

        val ang = FloatArray(n)
        val sc = FloatArray(n) { 1f }
        val px = FloatArray(n)
        val py = FloatArray(n)

        if (posed) {
            for (i in 0 until n) {
                val b = ord[i]
                var a = b.poseAngle
                if (b.driverId != NO_BONE) {
                    val d = idx[b.driverId]
                    if (d != null && d != i) a += b.driverFactor * ord[d].poseAngle
                }
                ang[i] = clampRot(b, a)
                sc[i] = clampScale(b, b.poseScale)
                var x = b.poseX
                var y = b.poseY
                if (b.limitPos) {
                    val len = sqrt(x * x + y * y)
                    if (len > b.maxPos && len > 0f) {
                        x *= b.maxPos / len
                        y *= b.maxPos / len
                    }
                }
                px[i] = x
                py[i] = y
            }
        }

        if (posed && smart) {
            for (s in Smart.active(bones)) {
                val action = s.first
                val t = s.second
                for (d in action.bones) {
                    val ti = idx[d.boneId] ?: continue
                    ang[ti] = clampRot(ord[ti], ang[ti] + t * d.dAngle)
                    sc[ti] = clampScale(ord[ti], sc[ti] + t * d.dScale)
                    px[ti] += t * d.dX
                    py[ti] += t * d.dY
                }
            }
        }

        val restWa = FloatArray(n)
        for (i in 0 until n) {
            val p0 = idx[ord[i].parentId]
            restWa[i] = (if (p0 != null && p0 < i) restWa[p0] else 0f) + ord[i].restAngle
        }

        val wx = FloatArray(n)
        val wy = FloatArray(n)
        val wa = FloatArray(n)
        val ws = FloatArray(n)
        val tx = FloatArray(n)
        val ty = FloatArray(n)

        fun compute() {
            for (i in 0 until n) {
                val b = ord[i]
                val pi = idx[b.parentId]
                val lx = b.restX + px[i]
                val ly = b.restY + py[i]
                if (pi != null && pi < i) {
                    val r = rot(Offset(lx, ly), wa[pi])
                    wx[i] = wx[pi] + ws[pi] * r.x
                    wy[i] = wy[pi] + ws[pi] * r.y
                    wa[i] = (if (b.independent) restWa[pi] else wa[pi]) + b.restAngle + ang[i]
                    ws[i] = ws[pi] * sc[i]
                } else {
                    wx[i] = lx
                    wy[i] = ly
                    wa[i] = b.restAngle + ang[i]
                    ws[i] = sc[i]
                }
                val t = rot(Offset(b.length * ws[i], 0f), wa[i])
                tx[i] = wx[i] + t.x
                ty[i] = wy[i] + t.y
            }
        }
        compute()

        if (posed) {
            // IK e pin
            for (ch in chains) {
                if (!ch.enabled) continue
                val tipI = idx[ch.tipId] ?: continue
                val chain = ArrayList<Int>()
                var cur = tipI
                while (chain.size < ch.length) {
                    chain.add(cur)
                    val p = idx[ord[cur].parentId]
                    if (p == null || p >= cur) break
                    cur = p
                }
                chain.reverse()
                val m = chain.size
                if (m < 1) continue
                val target: Offset = if (ch.pinned) {
                    Offset(ch.pinX, ch.pinY)
                } else {
                    val ti = idx[ch.targetBoneId] ?: continue
                    Offset(wx[ti], wy[ti])
                }
                val joints = Array(m + 1) { j ->
                    if (j < m) Offset(wx[chain[j]], wy[chain[j]])
                    else Offset(tx[chain[m - 1]], ty[chain[m - 1]])
                }
                val lengths = FloatArray(m) { j -> ord[chain[j]].length * ws[chain[j]] }
                val solved = Fabrik.solve(joints, lengths, target)

                val firstParent = idx[ord[chain[0]].parentId]
                var parentAngle = if (firstParent != null && firstParent < chain[0]) wa[firstParent] else 0f
                val blend = ch.blend.coerceIn(0f, 1f)
                for (j in 0 until m) {
                    val bi = chain[j]
                    val v = solved[j + 1] - solved[j]
                    val worldAngle = Math.toDegrees(atan2(v.y.toDouble(), v.x.toDouble())).toFloat()
                    val ikLocal = normAngle(worldAngle - parentAngle - ord[bi].restAngle)
                    val fk = ang[bi]
                    val blended = fk + blend * normAngle(ikLocal - fk)
                    ang[bi] = clampRot(ord[bi], blended)
                    parentAngle += ord[bi].restAngle + ang[bi]
                }
                compute()
            }

            // Ossos que olham para outro osso
            for (i in 0 until n) {
                val b = ord[i]
                if (b.aimTargetId == NO_BONE) continue
                val ti = idx[b.aimTargetId] ?: continue
                if (ti == i) continue
                val dx = wx[ti] - wx[i]
                val dy = wy[ti] - wy[i]
                if (dx == 0f && dy == 0f) continue
                val pIdx = idx[b.parentId]
                val pAngle = if (pIdx != null && pIdx < i) wa[pIdx] else 0f
                val worldAngle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                ang[i] = clampRot(b, normAngle(worldAngle - pAngle - b.restAngle))
                compute()
            }
        }

        val out = HashMap<Int, BoneWorld>(n * 2)
        for (i in 0 until n) {
            out[ord[i].id] = BoneWorld(wx[i], wy[i], wa[i], ws[i], tx[i], ty[i])
        }
        return out
    }

    /** Transformação (semelhança) que leva o repouso do osso para a pose atual. */
    fun delta(rest: BoneWorld, posed: BoneWorld): Delta {
        val s = if (rest.scale != 0f) posed.scale / rest.scale else 1f
        val a = posed.angle - rest.angle
        val rr = rot(Offset(rest.x, rest.y), a)
        return Delta(posed.x - s * rr.x, posed.y - s * rr.y, a, s)
    }

    /** Ossos da cadeia, da raiz para a ponta (no máximo length ossos). */
    fun chainOf(bones: List<Bone>, tipId: Int, length: Int): List<Bone> {
        val byId = HashMap<Int, Bone>()
        for (b in bones) byId[b.id] = b
        val out = ArrayList<Bone>()
        var cur = byId[tipId]
        while (cur != null && out.size < length) {
            out.add(cur)
            cur = if (cur.parentId == NO_BONE) null else byId[cur.parentId]
        }
        out.reverse()
        return out
    }

    /** Cada osso (exceto o primeiro) tem de começar na ponta do pai. */
    fun isConnected(chain: List<Bone>, rest: Map<Int, BoneWorld>): Boolean {
        for (j in 1 until chain.size) {
            val parent = rest[chain[j - 1].id] ?: return false
            val child = rest[chain[j].id] ?: return false
            val d = (Offset(child.x, child.y) - Offset(parent.tx, parent.ty)).getDistance()
            if (d > 2f) return false
        }
        return true
    }
}
