package com.animstudio.rig

import androidx.compose.ui.geometry.Offset

/** FABRIK: cinemática inversa por passagens para a frente e para trás. A raiz fica fixa. */
object Fabrik {

    private fun unit(v: Offset): Offset {
        val d = v.getDistance()
        return if (d < 1e-6f) Offset(1f, 0f) else v / d
    }

    /**
     * joints: n+1 articulações (raiz ... ponta); lengths: n comprimentos.
     * Devolve as novas posições. Se o alvo for inalcançável, estica a cadeia na sua direção.
     */
    fun solve(
        joints: Array<Offset>,
        lengths: FloatArray,
        target: Offset,
        iterations: Int = 16,
        tolerance: Float = 0.05f
    ): Array<Offset> {
        val n = joints.size
        if (n < 2 || lengths.size < n - 1) return joints
        val p = joints.copyOf()
        val root = p[0]
        var total = 0f
        for (i in 0 until n - 1) total += lengths[i]
        val dist = (target - root).getDistance()
        if (dist >= total) {
            val dir = unit(target - root)
            for (i in 1 until n) p[i] = p[i - 1] + dir * lengths[i - 1]
            return p
        }
        for (iter in 0 until iterations) {
            p[n - 1] = target
            for (i in n - 2 downTo 0) {
                val dir = unit(p[i] - p[i + 1])
                p[i] = p[i + 1] + dir * lengths[i]
            }
            p[0] = root
            for (i in 1 until n) {
                val dir = unit(p[i] - p[i - 1])
                p[i] = p[i - 1] + dir * lengths[i - 1]
            }
            if ((p[n - 1] - target).getDistance() <= tolerance) break
        }
        return p
    }
}
