package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.animstudio.engine.DrawingState
import com.animstudio.engine.StrokeData
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform

@Composable
fun DrawingCanvas(
    state: DrawingState,
    view: ViewTransform,
    tool: Tool,
    color: Color,
    width: Float,
    modifier: Modifier = Modifier
) {
    val toolNow by rememberUpdatedState(tool)
    val colorNow by rememberUpdatedState(color)
    val widthNow by rememberUpdatedState(width)

    Box(
        modifier = modifier
            .background(Color(0xFF8A8A8A))
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    var multi = false
                    state.live.clear()
                    state.live.add(view.toCanvas(down.position, center))

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            if (!multi) {
                                multi = true
                                state.live.clear()
                            }
                            val zoom = event.calculateZoom()
                            val rot = event.calculateRotation()
                            val oldC = event.calculateCentroid(useCurrent = false)
                            val newC = event.calculateCentroid()
                            if (oldC.isSpecified && newC.isSpecified) {
                                view.applyGesture(oldC, newC, zoom, rot, center)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!multi) {
                            val change = event.changes.firstOrNull { it.pressed }
                            if (change != null) {
                                state.live.add(view.toCanvas(change.position, center))
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (!multi && state.live.isNotEmpty()) {
                        state.add(
                            StrokeData(
                                points = state.live.toList(),
                                color = colorNow,
                                width = widthNow,
                                erase = toolNow == Tool.ERASER
                            )
                        )
                    }
                    state.live.clear()
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = view.scale
                    scaleY = view.scale
                    rotationZ = view.rotation
                    translationX = view.translation.x
                    translationY = view.translation.y
                }
                .background(Color.White)
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                state.strokes.forEach { drawStrokeData(it) }
                if (state.live.isNotEmpty()) {
                    drawStrokeData(
                        StrokeData(state.live.toList(), color, width, tool == Tool.ERASER)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawStrokeData(s: StrokeData) {
    drawPath(
        path = buildPath(s.points),
        color = if (s.erase) Color.Black else s.color,
        style = Stroke(width = s.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        blendMode = if (s.erase) BlendMode.Clear else BlendMode.SrcOver
    )
}

private fun buildPath(pts: List<Offset>): Path {
    val path = Path()
    if (pts.isEmpty()) return path
    path.moveTo(pts[0].x, pts[0].y)
    if (pts.size == 1) {
        path.lineTo(pts[0].x + 0.01f, pts[0].y)
        return path
    }
    for (i in 1 until pts.size) {
        val prev = pts[i - 1]
        val cur = pts[i]
        path.quadraticBezierTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
    }
    path.lineTo(pts.last().x, pts.last().y)
    return path
}
