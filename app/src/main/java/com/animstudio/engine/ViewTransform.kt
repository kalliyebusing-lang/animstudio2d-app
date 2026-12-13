package com.animstudio.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin

/**
 * Transformação da vista: ecrã = centro + rodar(escala * (q - centro)) + translação,
 * onde q é um ponto no espaço da tela de desenho.
 */
class ViewTransform {
    var scale by mutableFloatStateOf(1f)
    var rotation by mutableFloatStateOf(0f)
    var translation by mutableStateOf(Offset.Zero)

    fun reset() {
        scale = 1f
        rotation = 0f
        translation = Offset.Zero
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
