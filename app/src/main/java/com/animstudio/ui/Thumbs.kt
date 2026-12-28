package com.animstudio.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.animstudio.engine.DrawingState
import kotlin.math.roundToInt

/** Desenha o palco reduzido numa imagem pequena. */
internal fun miniature(
    state: DrawingState,
    density: Density,
    width: Int,
    block: DrawScope.() -> Unit
): ImageBitmap {
    val paper = state.paperSize
    val f = width / paper.width
    val image = ImageBitmap(width, (paper.height * f).roundToInt().coerceAtLeast(1))
    val canvas = androidx.compose.ui.graphics.Canvas(image)
    canvas.save()
    canvas.scale(f, f)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, paper, block)
    canvas.restore()
    return image
}

/** Miniatura de um quadro da animação. */
internal fun frameMiniature(
    state: DrawingState,
    measurer: TextMeasurer,
    density: Density,
    frame: Int
): ImageBitmap {
    state.ghostFrame = frame
    state.exporting = true
    try {
        return miniature(state, density, 120) {
            drawRect(state.settings.background)
            drawAllLayers(state, measurer)
        }
    } finally {
        state.ghostFrame = null
        state.exporting = false
    }
}

/** Guarda a imagem do palco ao lado do projeto, para o ecrã inicial. */
internal fun stagePreview(state: DrawingState, measurer: TextMeasurer, density: Density): Bitmap =
    miniature(state, density, 240) {
        drawRect(state.settings.background)
        drawAllLayers(state, measurer)
    }.asAndroidBitmap()
