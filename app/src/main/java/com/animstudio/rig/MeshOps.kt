package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Malha em grelha (cols x rows células). Os vértices estão em ordem de linha:
 * índice = linha * (cols + 1) + coluna. rest = posições de repouso (espaço da camada).
 * Cada vértice tem até INFL influências de ossos. Imutável: cada edição cria uma cópia.
 */
class MeshData(
    val cols: Int,
    val rows: Int,
    val rest: FloatArray,
    val boneIds: IntArray,
    val weights: FloatArray
) {
    val vertexCount: Int get() = (cols + 1) * (rows + 1)
}

class WeightSeg(val id: Int, val ax: Float, val ay: Float, val bx: Float, val by: Float)

object MeshOps {
    const val MAX_VERTICES = 1000
    const val INFL = 4

    fun vertexCount(cols: Int, rows: Int): Int = (cols + 1) * (rows + 1)

    fun grid(cols: Int, rows: Int, left: Float, top: Float, w: Float, h: Float): MeshData {
        val n = vertexCount(cols, rows)
        val rest = FloatArray(n * 2)
        for (r in 0..rows) {
            for (c in 0..cols) {
                val i = r * (cols + 1) + c
                rest[2 * i] = left + w * c / cols
                rest[2 * i + 1] = top + h * r / rows
            }
        }
        return MeshData(cols, rows, rest, IntArray(n * INFL) { -1 }, FloatArray(n * INFL))
    }

    fun weightOf(m: MeshData, v: Int, boneId: Int): Float {
        val base = v * INFL
        for (k in 0 until INFL) {
            if (m.boneIds[base + k] == boneId) return m.weights[base + k]
        }
        return 0f
    }

    /**
     * Define o peso do osso no vértice v e normaliza os outros para que a soma seja 1.
     * Opera sobre cópias dos arrays. Com mais de INFL ossos, substitui o de menor peso.
     */
    fun setWeight(ids: IntArray, ws: FloatArray, v: Int, boneId: Int, newW: Float) {
        val base = v * INFL
        val w = newW.coerceIn(0f, 1f)
        var slot = -1
        for (k in 0 until INFL) {
            if (ids[base + k] == boneId) {
                slot = k
                break
            }
        }
        if (slot < 0) {
            var minK = 0
            var minW = Float.MAX_VALUE
            for (k in 0 until INFL) {
                if (ids[base + k] < 0 || ws[base + k] <= 0f) {
                    slot = k
                    break
                }
                if (ws[base + k] < minW) {
                    minW = ws[base + k]
                    minK = k
                }
            }
            if (slot < 0) {
                if (minW >= w) return
                slot = minK
            }
            ids[base + slot] = boneId
            ws[base + slot] = 0f
        }
        var othersSum = 0f
        for (k in 0 until INFL) {
            if (k != slot && ids[base + k] >= 0) othersSum += ws[base + k]
        }
        ws[base + slot] = w
        if (othersSum > 0f) {
            val f = (1f - w) / othersSum
            for (k in 0 until INFL) {
                if (k != slot && ids[base + k] >= 0) ws[base + k] *= f
            }
        }
        for (k in 0 until INFL) {
            if (ws[base + k] <= 0.0001f) {
                ids[base + k] = -1
                ws[base + k] = 0f
            }
        }
    }

    /** Pinta (amount > 0), apaga (amount < 0) ou suaviza o peso do osso à volta de (cx, cy). */
    fun paint(
        m: MeshData,
        restWorld: FloatArray,
        cx: Float,
        cy: Float,
        radius: Float,
        boneId: Int,
        amount: Float,
        smooth: Boolean
    ): MeshData {
        val n = m.vertexCount
        val ids = m.boneIds.copyOf()
        val ws = m.weights.copyOf()
        val w1 = m.cols + 1
        for (v in 0 until n) {
            val dx = restWorld[2 * v] - cx
            val dy = restWorld[2 * v + 1] - cy
            val d = sqrt(dx * dx + dy * dy)
            if (d > radius) continue
            val f = 1f - d / radius
            val fall = f * f * (3f - 2f * f)
            val cur = weightOf(m, v, boneId)
            val target = if (smooth) {
                val r = v / w1
                val c = v % w1
                var sum = 0f
                var cnt = 0
                if (c > 0) {
                    sum += weightOf(m, v - 1, boneId)
                    cnt++
                }
                if (c < m.cols) {
                    sum += weightOf(m, v + 1, boneId)
                    cnt++
                }
                if (r > 0) {
                    sum += weightOf(m, v - w1, boneId)
                    cnt++
                }
                if (r < m.rows) {
                    sum += weightOf(m, v + w1, boneId)
                    cnt++
                }
                val avg = if (cnt > 0) sum / cnt else cur
                cur + (avg - cur) * (amount.coerceIn(0f, 1f) * fall)
            } else {
                cur + amount * fall
            }
            if (target != cur) setWeight(ids, ws, v, boneId, target)
        }
        return MeshData(m.cols, m.rows, m.rest, ids, ws)
    }

    private fun distSeg(px: Float, py: Float, s: WeightSeg): Float =
        Skeleton.distToSegment(Offset(px, py), Offset(s.ax, s.ay), Offset(s.bx, s.by))

    /** Pesos automáticos: suaves (até 4 ossos, inverso da distância) ou rígidos (osso mais próximo). */
    fun autoWeights(m: MeshData, restWorld: FloatArray, segs: List<WeightSeg>, smooth: Boolean): MeshData {
        val n = m.vertexCount
        val ids = IntArray(n * INFL) { -1 }
        val ws = FloatArray(n * INFL)
        if (segs.isEmpty()) return MeshData(m.cols, m.rows, m.rest, ids, ws)
        val dist = FloatArray(segs.size)
        for (v in 0 until n) {
            val px = restWorld[2 * v]
            val py = restWorld[2 * v + 1]
            for (s in segs.indices) dist[s] = distSeg(px, py, segs[s])
            val order = segs.indices.sortedBy { dist[it] }
            val take = if (smooth) min(INFL, order.size) else 1
            var sum = 0f
            for (k in 0 until take) {
                val d = dist[order[k]] + 1f
                val w = if (smooth) 1f / (d * d * d) else 1f
                ids[v * INFL + k] = segs[order[k]].id
                ws[v * INFL + k] = w
                sum += w
            }
            for (k in 0 until take) ws[v * INFL + k] /= sum
        }
        return MeshData(m.cols, m.rows, m.rest, ids, ws)
    }

    fun clearWeights(m: MeshData): MeshData =
        MeshData(m.cols, m.rows, m.rest, IntArray(m.boneIds.size) { -1 }, FloatArray(m.weights.size))

    fun removeBone(m: MeshData, boneId: Int): MeshData {
        val ids = m.boneIds.copyOf()
        val ws = m.weights.copyOf()
        for (i in ids.indices) {
            if (ids[i] == boneId) {
                ids[i] = -1
                ws[i] = 0f
            }
        }
        return MeshData(m.cols, m.rows, m.rest, ids, ws)
    }
}
