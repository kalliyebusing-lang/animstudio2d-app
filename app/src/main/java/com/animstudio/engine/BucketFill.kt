package com.animstudio.engine

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/** Preenchimento por região: enche a área da mesma cor e converte o contorno num polígono. */
object BucketFill {

    fun regionPolygon(
        px: IntArray,
        w: Int,
        h: Int,
        sx: Int,
        sy: Int,
        tol: Int = 40,
        grow: Int = 2
    ): List<Offset>? {
        if (sx !in 0 until w || sy !in 0 until h) return null
        var mask = regionMask(px, w, h, sx, sy, tol)
        mask = dilate(mask, w, h, grow)
        val raw = traceContour(mask, w, h)
        if (raw.size < 3) return null
        var eps = 1.2f
        var poly = simplify(raw, eps)
        while (poly.size > 600 && eps < 12f) {
            eps *= 2f
            poly = simplify(raw, eps)
        }
        return if (poly.size >= 3) poly else null
    }

    private fun similar(a: Int, b: Int, tol: Int): Boolean {
        val da = abs((a ushr 24) - (b ushr 24))
        val dr = abs(((a shr 16) and 255) - ((b shr 16) and 255))
        val dg = abs(((a shr 8) and 255) - ((b shr 8) and 255))
        val db = abs((a and 255) - (b and 255))
        return da <= tol && dr <= tol && dg <= tol && db <= tol
    }

    /** Enchimento por linhas (4 vizinhos) a partir de (sx, sy). */
    fun regionMask(px: IntArray, w: Int, h: Int, sx: Int, sy: Int, tol: Int): BooleanArray {
        val mask = BooleanArray(w * h)
        val seed = px[sy * w + sx]
        var stack = IntArray(2048)
        var sp = 0

        fun ok(i: Int): Boolean = !mask[i] && similar(px[i], seed, tol)

        fun push(x: Int, y: Int) {
            if (sp + 2 > stack.size) stack = stack.copyOf(stack.size * 2)
            stack[sp++] = x
            stack[sp++] = y
        }

        push(sx, sy)
        while (sp > 0) {
            val y = stack[--sp]
            val x = stack[--sp]
            val row = y * w
            if (!ok(row + x)) continue
            var xl = x
            while (xl > 0 && ok(row + xl - 1)) xl--
            var xr = x
            while (xr < w - 1 && ok(row + xr + 1)) xr++
            for (i in xl..xr) mask[row + i] = true
            for (dy in -1..1 step 2) {
                val ny = y + dy
                if (ny < 0 || ny >= h) continue
                val nrow = ny * w
                var i = xl
                while (i <= xr) {
                    if (ok(nrow + i)) {
                        push(i, ny)
                        while (i <= xr && ok(nrow + i)) i++
                    } else {
                        i++
                    }
                }
            }
        }
        return mask
    }

    /** Alarga a região (4 vizinhos) para a fazer passar por baixo do contorno dos traços. */
    fun dilate(mask: BooleanArray, w: Int, h: Int, times: Int): BooleanArray {
        var cur = mask
        repeat(times) {
            val next = cur.copyOf()
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    if (!cur[row + x]) continue
                    if (x > 0) next[row + x - 1] = true
                    if (x < w - 1) next[row + x + 1] = true
                    if (y > 0) next[row - w + x] = true
                    if (y < h - 1) next[row + w + x] = true
                }
            }
            cur = next
        }
        return cur
    }

    /** Segue o contorno exterior da região (vértices nos cantos dos pixéis). */
    fun traceContour(mask: BooleanArray, w: Int, h: Int): List<Offset> {
        var start = -1
        for (i in mask.indices) {
            if (mask[i]) {
                start = i
                break
            }
        }
        if (start < 0) return emptyList()
        val x0 = start % w
        val y0 = start / w

        fun px(x: Int, y: Int): Boolean = x in 0 until w && y in 0 until h && mask[y * w + x]

        val dx = intArrayOf(1, 0, -1, 0)
        val dy = intArrayOf(0, 1, 0, -1)
        val pts = ArrayList<Offset>()
        var vx = x0
        var vy = y0
        var d = 3
        var guard = 0
        val limit = 4 * w * h + 16
        do {
            val al: Boolean
            val ar: Boolean
            when (d) {
                0 -> {
                    al = px(vx, vy - 1)
                    ar = px(vx, vy)
                }
                1 -> {
                    al = px(vx, vy)
                    ar = px(vx - 1, vy)
                }
                2 -> {
                    al = px(vx - 1, vy)
                    ar = px(vx - 1, vy - 1)
                }
                else -> {
                    al = px(vx - 1, vy - 1)
                    ar = px(vx, vy - 1)
                }
            }
            val nd = if (!ar) (d + 1) % 4 else if (al) (d + 3) % 4 else d
            if (nd != d) pts.add(Offset(vx.toFloat(), vy.toFloat()))
            d = nd
            vx += dx[d]
            vy += dy[d]
            guard++
        } while (!(vx == x0 && vy == y0 && d == 3) && guard < limit)
        return pts
    }

    /** Simplifica um polígono fechado (Douglas-Peucker). */
    fun simplify(pts: List<Offset>, eps: Float): List<Offset> {
        val n = pts.size
        if (n < 4) return pts
        var m = 1
        var best = -1f
        for (i in 1 until n) {
            val dist = (pts[i] - pts[0]).getDistance()
            if (dist > best) {
                best = dist
                m = i
            }
        }
        val a = rdp(pts.subList(0, m + 1), eps)
        val b = rdp(pts.subList(m, n) + pts[0], eps)
        return a.dropLast(1) + b.dropLast(1)
    }

    private fun rdp(p: List<Offset>, eps: Float): List<Offset> {
        val n = p.size
        if (n < 3) return p
        val keep = BooleanArray(n)
        keep[0] = true
        keep[n - 1] = true
        val stack = ArrayList<IntArray>()
        stack.add(intArrayOf(0, n - 1))
        while (stack.isNotEmpty()) {
            val seg = stack.removeAt(stack.size - 1)
            val s = seg[0]
            val e = seg[1]
            var maxD = -1f
            var idx = -1
            for (i in s + 1 until e) {
                val dist = distToSegment(p[i], p[s], p[e])
                if (dist > maxD) {
                    maxD = dist
                    idx = i
                }
            }
            if (idx >= 0 && maxD > eps) {
                keep[idx] = true
                stack.add(intArrayOf(s, idx))
                stack.add(intArrayOf(idx, e))
            }
        }
        val res = ArrayList<Offset>()
        for (i in 0 until n) {
            if (keep[i]) res.add(p[i])
        }
        return res
    }

    private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val len2 = abx * abx + aby * aby
        if (len2 == 0f) return (p - a).getDistance()
        var t = ((p.x - a.x) * abx + (p.y - a.y) * aby) / len2
        t = t.coerceIn(0f, 1f)
        val proj = Offset(a.x + t * abx, a.y + t * aby)
        return (p - proj).getDistance()
    }
}
