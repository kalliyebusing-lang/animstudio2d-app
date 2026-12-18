package com.animstudio.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.animstudio.engine.BucketFill
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.ShapeData
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Shapes
import kotlin.concurrent.thread

/** Desenha o palco (fundo e camadas visíveis) e devolve os pixéis. Partilhado com o conta-gotas. */
internal fun renderStagePixels(state: DrawingState, measurer: TextMeasurer, density: Density): IntArray {
    val w = state.settings.width
    val h = state.settings.height
    val bmp = ImageBitmap(w, h)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, state.paperSize) {
        drawRect(state.settings.background)
        drawAllLayers(state, measurer)
    }
    val buf = IntArray(w * h)
    bmp.readPixels(buf, 0, 0, w, h)
    return buf
}

internal fun bucketFill(
    state: DrawingState,
    measurer: TextMeasurer,
    density: Density,
    stagePoint: Offset,
    localPoint: Offset,
    style: ShapeStyle,
    onNotice: (String) -> Unit
) {
    val mode = if (style.fillMode == FillMode.NONE) FillMode.SOLID else style.fillMode

    // 1) Forma fechada sob o toque: muda o preenchimento dela.
    val idx = pickClosedShape(state, localPoint)
    if (idx >= 0) {
        state.setShapeFill(idx, mode, style.fillColor, style.fillColor2)
        return
    }

    // 2) Região delimitada por traços: enche a partir da imagem do palco.
    val w = state.settings.width
    val h = state.settings.height
    val sx = stagePoint.x.toInt()
    val sy = stagePoint.y.toInt()
    if (sx !in 0 until w || sy !in 0 until h) return

    val layerId = state.activeId
    val pixels = renderStagePixels(state, measurer, density)
    val fillStyle = ShapeStyle(
        strokeColor = style.strokeColor,
        strokeWidth = 0f,
        fillMode = mode,
        fillColor = style.fillColor,
        fillColor2 = style.fillColor2,
        opacity = style.opacity
    )
    onNotice("A preencher...")
    thread {
        val poly = BucketFill.regionPolygon(pixels, w, h, sx, sy)
        Handler(Looper.getMainLooper()).post {
            if (poly == null) {
                onNotice("Não foi possível preencher esta área.")
            } else if (state.activeId != layerId || !state.canDraw) {
                onNotice("A camada ativa mudou. Tenta de novo.")
            } else {
                val nodes = poly.map { Shapes.corner(state.toActiveLocal(it)) }
                state.addElementAtBottom(ShapeData(nodes, true, fillStyle))
                onNotice("")
            }
        }
    }
}
