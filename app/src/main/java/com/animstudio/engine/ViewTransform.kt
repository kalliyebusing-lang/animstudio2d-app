package com.animstudio.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.cos
import kotlin.math.sin

/**
 * Transformação da vista: ecrã = centro + translação + rodar(escala * (u - centro)),
 * onde u é o ponto da vista base (palco já ajustado ao ecrã).
 */
class ViewTransform {
    var scale by mutableFloatStateOf(1f)
    var rotation by mutableFloatStateOf(0f)
    var translation by mutableStateOf(Offset.Zero)
    var viewport by mutableStateOf(Size(1f, 1f))

    fun reset() {
        scale = 1f
        rotation = 0f
        translation = Offset.Zero
    }

    /** Fator que ajusta o palco inteiro ao ecrã. */
    fun fit(stage: Size): Float {
        if (stage.width <= 0f || stage.height <= 0f) return 1f
        val f = minOf(viewport.width / stage.width, viewport.height / stage.height) * 0.96f
        return if (f > 0f && f.isFinite()) f else 1f
    }

    /** Ponto do ecrã para coordenadas do palco. */
    fun toStage(screen: Offset, stage: Size): Offset {
        val vc = Offset(viewport.width / 2f, viewport.height / 2f)
        val u = toCanvas(screen, vc)
        return Offset(stage.width / 2f, stage.height / 2f) + (u - vc) / fit(stage)
    }

    fun toCanvas(screen: Offset, center: Offset): Offset {
        val v = screen - center - translation
        return center + rotate(v, -rotation) / scale
    }

    fun applyGesture(oldCentroid: Offset, newCentroid: Offset, zoom: Float, rotationDeg: Float, center: Offset) {
        val q = toCanvas(oldCentroid, center)
        scale = (scale * zoom).coerceIn(0.2f, 8f)
        rotation += rotationDeg
        translation = newCentroid - center - rotate(q - center, rotation) * scale
    }

    private fun rotate(v: Offset, deg: Float): Offset {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Offset(v.x * c - v.y * s, v.x * s + v.y * c)
    }
}
