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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import com.animstudio.engine.BezierNode
import com.animstudio.engine.DragTarget
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.Layer
import com.animstudio.engine.LayerType
import com.animstudio.engine.NO_PARENT
import com.animstudio.engine.ShapeData
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Shapes
import com.animstudio.engine.StrokeData
import com.animstudio.engine.Tool
import com.animstudio.engine.ViewTransform
import com.animstudio.rig.rigCancel
import com.animstudio.rig.rigDown
import com.animstudio.rig.rigMove
import com.animstudio.rig.AppMode
import com.animstudio.rig.MeshData
import com.animstudio.rig.deformedElements
import com.animstudio.rig.effectiveLayers
import com.animstudio.rig.meshVertices
import com.animstudio.rig.morphedMesh
import com.animstudio.rig.rigUp

@Composable
fun DrawingCanvas(
    state: DrawingState,
    view: ViewTransform,
    tool: Tool,
    style: ShapeStyle,
    brushWidth: Float,
    sides: Int,
    onPick: (Color) -> Unit = {},
    onNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val toolNow by rememberUpdatedState(tool)
    val styleNow by rememberUpdatedState(style)
    val widthNow by rememberUpdatedState(brushWidth)
    val sidesNow by rememberUpdatedState(sides)
    val onPickNow by rememberUpdatedState(onPick)
    val onNoticeNow by rememberUpdatedState(onNotice)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .background(Color(0xFF0A0F2A))
            .clipToBounds()
            .onSizeChanged { view.viewport = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val toolAtStart = toolNow
                    val pw0 = view.toStage(down.position, state.paperSize)
                    val blocked = when (toolAtStart) {
                        Tool.MOVE -> !state.canMove
                        Tool.PICK, Tool.BONE_CREATE, Tool.BONE_EDIT, Tool.BONE_POSE, Tool.MESH_MOVE, Tool.MESH_PAINT, Tool.PT_EDIT, Tool.BONE_CHAIN -> false
                        else -> !state.canDraw
                    }
                    var multi = false
                    var target: DragTarget? = null
                    var penAdded = false
                    var prevW = pw0
                    var shapeDrag = false
                    var shapeMoved = false
                    var lastLocal = Offset.Zero
                    state.live.clear()

                    fun k(): Float = view.scale * view.fit(state.paperSize) * state.activeChainScale()

                    if (!blocked) {
                        val p0 = state.toActiveLocal(pw0)
                        when (toolAtStart) {
                            Tool.PICK -> {
                                onPickNow(sampleStageColor(state, measurer, density, pw0))
                            }
                            Tool.BONE_CREATE, Tool.BONE_EDIT, Tool.BONE_POSE, Tool.MESH_MOVE, Tool.MESH_PAINT, Tool.PT_EDIT, Tool.BONE_CHAIN -> {
                                state.rigDown(toolAtStart, pw0, view.scale * view.fit(state.paperSize))
                            }
                            Tool.BUCKET -> {
                            }
                            Tool.PENCIL, Tool.ERASER -> {
                                state.live.add(p0)
                            }
                            Tool.LINE, Tool.RECT, Tool.ELLIPSE, Tool.POLYGON, Tool.STAR -> {
                                state.live.add(p0)
                                state.live.add(p0)
                            }
                            Tool.PEN -> {
                                state.penAdd(p0)
                                penAdded = true
                            }
                            Tool.EDIT -> {
                                val hit = state.hitTest(p0, 36f / k())
                                target = hit
                                if (hit != null) {
                                    state.selected = hit.element
                                    state.selectedNode = hit.node
                                    state.beginEdit()
                                } else {
                                    val idx = pickShape(state, p0, 28f / k())
                                    if (idx >= 0) {
                                        state.selected = idx
                                        state.selectedNode = -1
                                        shapeDrag = true
                                        lastLocal = p0
                                        state.beginEdit()
                                    } else {
                                        state.selected = -1
                                    }
                                }
                            }
                            Tool.MOVE -> {
                                state.beginEdit()
                            }
                        }
                    }

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            if (!multi) {
                                multi = true
                                state.live.clear()
                                state.rigCancel()
                                if (penAdded) {
                                    state.penRemoveLast()
                                    penAdded = false
                                }
                            }
                            val zoom = event.calculateZoom()
                            val rot = event.calculateRotation()
                            val oldC = event.calculateCentroid(useCurrent = false)
                            val newC = event.calculateCentroid()
                            if (oldC.isSpecified && newC.isSpecified) {
                                view.applyGesture(oldC, newC, zoom, rot, center)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!multi && !blocked) {
                            val change = event.changes.firstOrNull { it.pressed }
                            if (change != null) {
                                val pw = view.toStage(change.position, state.paperSize)
                                val p = state.toActiveLocal(pw)
                                when (toolAtStart) {
                                    Tool.PENCIL, Tool.ERASER -> {
                                        state.live.add(p)
                                    }
                                    Tool.LINE, Tool.RECT, Tool.ELLIPSE, Tool.POLYGON, Tool.STAR -> {
                                        if (state.live.size == 2) {
                                            state.live[1] = p
                                        }
                                    }
                                    Tool.PEN -> {
                                        state.penDrag(p, 6f / k())
                                    }
                                    Tool.EDIT -> {
                                        val t = target
                                        if (t != null) {
                                            state.moveTarget(t, p, 8f / k())
                                        } else if (shapeDrag) {
                                            if (shapeMoved || (p - lastLocal).getDistance() >= 8f / k()) {
                                                shapeMoved = true
                                                state.moveSelectedShapeBy(p - lastLocal)
                                                lastLocal = p
                                            }
                                        }
                                    }
                                    Tool.MOVE -> {
                                        state.moveActiveBy(pw - prevW)
                                        prevW = pw
                                    }
                                    Tool.PICK -> {
                                        onPickNow(sampleStageColor(state, measurer, density, pw))
                                    }
                                    Tool.BONE_CREATE, Tool.BONE_EDIT, Tool.BONE_POSE, Tool.MESH_MOVE, Tool.MESH_PAINT, Tool.PT_EDIT, Tool.BONE_CHAIN -> {
                                        state.rigMove(pw)
                                    }
                                    Tool.BUCKET -> {
                                    }
                                }
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (!multi && !blocked) {
                        when (toolAtStart) {
                            Tool.PENCIL, Tool.ERASER -> {
                                if (state.live.isNotEmpty()) {
                                    state.addElement(
                                        StrokeData(
                                            points = state.live.toList(),
                                            color = styleNow.strokeColor.copy(alpha = styleNow.opacity),
                                            width = widthNow,
                                            erase = toolAtStart == Tool.ERASER,
                                            brush = styleNow.brush
                                        )
                                    )
                                }
                            }
                            Tool.LINE, Tool.RECT, Tool.ELLIPSE, Tool.POLYGON, Tool.STAR -> {
                                if (state.live.size == 2) {
                                    val nodes = shapeNodes(
                                        toolAtStart, state.live[0], state.live[1],
                                        sidesNow, 4f / k()
                                    )
                                    if (nodes != null) {
                                        state.addElement(
                                            ShapeData(
                                                nodes,
                                                toolAtStart != Tool.LINE,
                                                safeStyle(styleNow, widthNow)
                                            )
                                        )
                                    }
                                }
                            }
                            Tool.PEN, Tool.EDIT, Tool.MOVE, Tool.PICK -> {
                            }
                            Tool.BONE_CREATE, Tool.BONE_EDIT, Tool.BONE_POSE, Tool.MESH_MOVE, Tool.MESH_PAINT, Tool.PT_EDIT, Tool.BONE_CHAIN -> {
                                state.rigUp(view.scale * view.fit(state.paperSize))
                            }
                            Tool.BUCKET -> {
                                bucketFill(
                                    state, measurer, density, pw0,
                                    state.toActiveLocal(pw0), styleNow, onNoticeNow
                                )
                            }
                        }
                    }
                    state.live.clear()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val stage = state.paperSize
        val wDp = with(density) { stage.width.toDp() }
        val hDp = with(density) { stage.height.toDp() }

        Box(
            Modifier
                .requiredSize(wDp, hDp)
                .graphicsLayer {
                    val f = view.scale * view.fit(state.paperSize)
                    scaleX = f
                    scaleY = f
                    rotationZ = view.rotation
                    translationX = view.translation.x
                    translationY = view.translation.y
                    clip = true
                }
                .background(state.settings.background)
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                drawOnion(state, measurer)
                drawAllLayers(state, measurer)

                val act = state.active
                if (act != null && (state.live.isNotEmpty() || state.penNodes.size >= 2)) {
                    withChain(state, act) {
                        if (state.live.isNotEmpty()) {
                            when (tool) {
                                Tool.PENCIL, Tool.ERASER -> {
                                    val c = if (tool == Tool.ERASER) Color(0x66000000)
                                    else style.strokeColor.copy(alpha = style.opacity)
                                    drawStrokeData(StrokeData(state.live.toList(), c, brushWidth, false, style.brush))
                                }
                                Tool.LINE, Tool.RECT, Tool.ELLIPSE, Tool.POLYGON, Tool.STAR -> {
                                    if (state.live.size == 2) {
                                        val n = shapeNodes(tool, state.live[0], state.live[1], sides, 0.5f)
                                        if (n != null) {
                                            drawShape(ShapeData(n, tool != Tool.LINE, safeStyle(style, brushWidth)))
                                        }
                                    }
                                }
                                Tool.PEN, Tool.EDIT, Tool.MOVE, Tool.PICK, Tool.BUCKET,
                                Tool.BONE_CREATE, Tool.BONE_EDIT, Tool.BONE_POSE, Tool.MESH_MOVE, Tool.MESH_PAINT, Tool.PT_EDIT, Tool.BONE_CHAIN -> {
                                }
                            }
                        }
                        if (state.penNodes.size >= 2) {
                            drawShape(
                                ShapeData(
                                    state.penNodes.toList(),
                                    false,
                                    safeStyle(style.copy(fillMode = FillMode.NONE), brushWidth)
                                )
                            )
                        }
                    }
                }
            }

            RigOverlay(state, view, tool)

            Canvas(Modifier.fillMaxSize()) {
                val act = state.active
                if (act != null) {
                    val unit = 1f / (view.scale * view.fit(state.paperSize) * state.chainScale(act))
                    withChain(state, act) {
                        if (tool == Tool.EDIT) {
                            val sel = act.elements.getOrNull(state.selected)
                            if (sel is ShapeData) {
                                drawNodes(sel.nodes, unit, state.selectedNode)
                            }
                        }
                        if (state.penNodes.isNotEmpty()) {
                            drawNodes(state.penNodes.toList(), unit)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Camadas ----------

private fun DrawScope.withLayerTransform(l: Layer, block: DrawScope.() -> Unit) {
    val c = Offset(size.width / 2f, size.height / 2f)
    withTransform({
        translate(l.tx, l.ty)
        rotate(l.rotation, pivot = c)
        scale(l.scale, l.scale, pivot = c)
    }) {
        block()
    }
}

private fun DrawScope.withChain(state: DrawingState, layer: Layer, block: DrawScope.() -> Unit) {
    val parent = state.parentOf(layer)
    if (parent != null) {
        withLayerTransform(parent) {
            withLayerTransform(layer) {
                block()
            }
        }
    } else {
        withLayerTransform(layer) {
            block()
        }
    }
}

private fun DrawScope.isolated(opacity: Float, force: Boolean, block: DrawScope.() -> Unit) {
    if (opacity < 0.999f || force) {
        val paint = Paint()
        paint.alpha = opacity
        drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
        block()
        drawContext.canvas.restore()
    } else {
        block()
    }
}

private fun hasErase(l: Layer): Boolean = l.elements.any { it is StrokeData && it.erase }

internal fun DrawScope.drawAllLayers(state: DrawingState, measurer: TextMeasurer) {
    val eff = state.effectiveLayers()
    for (top in eff.filter { it.parentId == NO_PARENT }) {
        if (!top.visible) continue
        if (top.type == LayerType.GROUP) {
            val kids = eff.filter { it.parentId == top.id && it.visible }
            if (kids.isEmpty()) continue
            isolated(top.opacity, false) {
                withBoned(state, top) {
                    for (c in kids) {
                        isolated(c.opacity, hasErase(c)) {
                            withBoned(state, c) {
                                drawLayerContent(state, c, measurer)
                            }
                        }
                    }
                }
            }
        } else {
            isolated(top.opacity, hasErase(top)) {
                withBoned(state, top) {
                    drawLayerContent(state, top, measurer)
                }
            }
        }
    }
}

internal fun DrawScope.drawLayerContent(state: DrawingState, l: Layer, measurer: TextMeasurer) {
    when (l.type) {
        LayerType.VECTOR -> {
            state.deformedElements(l).forEach { e ->
                when (e) {
                    is StrokeData -> drawStrokeData(e)
                    is ShapeData -> drawShape(e)
                }
            }
        }
        LayerType.IMAGE, LayerType.REFERENCE -> {
            val img = if (state.exporting && l.type == LayerType.REFERENCE) null else state.images[l.imageId]
            if (img != null) {
                val mesh = l.mesh
                if (mesh != null) drawMeshImage(state, l, img, mesh) else drawFitImage(img)
            }
        }
        LayerType.TEXT -> {
            drawLayerText(l, measurer)
        }
        LayerType.GROUP -> {
        }
    }
}

private fun DrawScope.drawFitImage(img: ImageBitmap) {
    val f = minOf(size.width / img.width, size.height / img.height)
    val w = (img.width * f).toInt()
    val h = (img.height * f).toInt()
    drawImage(
        img,
        dstOffset = IntOffset(((size.width - w) / 2f).toInt(), ((size.height - h) / 2f).toInt()),
        dstSize = IntSize(w, h)
    )
}

private fun DrawScope.drawLayerText(l: Layer, measurer: TextMeasurer) {
    if (l.text.isEmpty()) return
    val result = measurer.measure(l.text, TextStyle(color = l.textColor, fontSize = 64f.toSp()))
    drawText(
        result,
        topLeft = Offset(
            (size.width - result.size.width) / 2f,
            (size.height - result.size.height) / 2f
        )
    )
}

// ---------- Formas ----------

private fun shapeNodes(tool: Tool, a: Offset, b: Offset, sides: Int, minDist: Float): List<BezierNode>? {
    if ((b - a).getDistance() < minDist) return null
    return when (tool) {
        Tool.LINE -> Shapes.line(a, b)
        Tool.RECT -> Shapes.rect(a, b)
        Tool.ELLIPSE -> Shapes.ellipse(a, b)
        Tool.POLYGON -> Shapes.polygon(a, b, sides)
        Tool.STAR -> Shapes.star(a, b, sides)
        else -> null
    }
}

private fun safeStyle(s: ShapeStyle, fallbackWidth: Float): ShapeStyle {
    return if (s.strokeWidth <= 0f && s.fillMode == FillMode.NONE) s.copy(strokeWidth = fallbackWidth) else s
}

private fun DrawScope.drawStrokeData(s: StrokeData) {
    drawPath(
        path = buildFreehandPath(s.points),
        color = if (s.erase) Color.Black else s.color,
        style = Stroke(
            width = s.width,
            cap = if (s.brush == 1 && !s.erase) StrokeCap.Square else StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (s.brush == 2 && !s.erase) {
                PathEffect.dashPathEffect(floatArrayOf(1f, s.width * 1.8f))
            } else {
                null
            }
        ),
        blendMode = if (s.erase) BlendMode.Clear else BlendMode.SrcOver
    )
}

private fun DrawScope.drawShape(s: ShapeData) {
    if (s.nodes.size < 2) return
    val path = buildShapePath(s.nodes, s.closed)
    val st = s.style
    if (s.closed) {
        when (st.fillMode) {
            FillMode.NONE -> {
            }
            FillMode.SOLID -> {
                drawPath(path, st.fillColor, alpha = st.opacity)
            }
            FillMode.GRADIENT -> {
                val xs = s.nodes.map { it.anchor.x }
                val ys = s.nodes.map { it.anchor.y }
                val brush = Brush.linearGradient(
                    colors = listOf(st.fillColor, st.fillColor2),
                    start = Offset(xs.min(), ys.min()),
                    end = Offset(xs.max(), ys.max())
                )
                drawPath(path, brush, alpha = st.opacity)
            }
        }
    }
    if (st.strokeWidth > 0f) {
        drawPath(
            path,
            st.strokeColor,
            alpha = st.opacity,
            style = Stroke(width = st.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawNodes(nodes: List<BezierNode>, unit: Float, highlight: Int = -1) {
    val blue = Color(0xFF1E88E5)
    nodes.forEach { n ->
        if (n.inHandle != n.anchor) {
            drawLine(blue, n.anchor, n.inHandle, strokeWidth = unit)
            drawCircle(blue, radius = 4f * unit, center = n.inHandle)
        }
        if (n.outHandle != n.anchor) {
            drawLine(blue, n.anchor, n.outHandle, strokeWidth = unit)
            drawCircle(blue, radius = 4f * unit, center = n.outHandle)
        }
    }
    nodes.forEachIndexed { idx, n ->
        val topLeft = n.anchor - Offset(5f * unit, 5f * unit)
        val box = Size(10f * unit, 10f * unit)
        drawRect(if (idx == highlight) blue else Color.White, topLeft = topLeft, size = box)
        drawRect(blue, topLeft = topLeft, size = box, style = Stroke(width = 2f * unit))
    }
}

private fun buildShapePath(nodes: List<BezierNode>, closed: Boolean): Path {
    val path = Path()
    path.moveTo(nodes[0].anchor.x, nodes[0].anchor.y)
    for (i in 1 until nodes.size) {
        val a = nodes[i - 1]
        val b = nodes[i]
        path.cubicTo(
            a.outHandle.x, a.outHandle.y,
            b.inHandle.x, b.inHandle.y,
            b.anchor.x, b.anchor.y
        )
    }
    if (closed) {
        val a = nodes.last()
        val b = nodes[0]
        path.cubicTo(
            a.outHandle.x, a.outHandle.y,
            b.inHandle.x, b.inHandle.y,
            b.anchor.x, b.anchor.y
        )
        path.close()
    }
    return path
}

private fun buildFreehandPath(pts: List<Offset>): Path {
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


// ---------- Conta-gotas ----------

private fun sampleStageColor(
    state: DrawingState,
    measurer: TextMeasurer,
    density: Density,
    p: Offset
): Color {
    val x = p.x.toInt().coerceIn(0, state.settings.width - 1)
    val y = p.y.toInt().coerceIn(0, state.settings.height - 1)
    val bmp = ImageBitmap(1, 1)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, state.paperSize) {
        drawRect(state.settings.background)
        translate(left = -x.toFloat(), top = -y.toFloat()) {
            drawAllLayers(state, measurer)
        }
    }
    val buf = IntArray(1)
    bmp.readPixels(buf, 0, 0, 1, 1)
    return Color(buf[0])
}

private fun DrawScope.withBoned(state: DrawingState, l: Layer, block: DrawScope.() -> Unit) {
    val d = state.boneDelta(l)
    if (d == null) {
        withLayerTransform(l, block)
    } else {
        withTransform({
            translate(d.tx, d.ty)
            rotate(d.angle, pivot = Offset.Zero)
            scale(d.scale, d.scale, pivot = Offset.Zero)
        }) {
            withLayerTransform(l, block)
        }
    }
}

private fun DrawScope.drawMeshImage(state: DrawingState, l: Layer, img: ImageBitmap, mesh: MeshData) {
    val verts = state.meshVertices(l, state.morphedMesh(l, mesh))
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint()
        paint.isFilterBitmap = true
        canvas.nativeCanvas.drawBitmapMesh(img.asAndroidBitmap(), mesh.cols, mesh.rows, verts, 0, null, 0, paint)
    }
}

private fun DrawScope.drawOnion(state: DrawingState, measurer: TextMeasurer) {
    if (state.mode != AppMode.ANIMATE || !state.onionSkin || state.playing) return
    val current = state.frame
    val last = state.settings.durationFrames - 1
    val ghosts = listOf(
        Pair(current - state.onionStep, Color(0x99E53935)),
        Pair(current + state.onionStep, Color(0x9943A047))
    )
    for ((f, tint) in ghosts) {
        if (f < 0 || f > last) continue
        val paint = Paint()
        paint.alpha = 0.5f
        paint.colorFilter = ColorFilter.tint(tint, BlendMode.SrcAtop)
        drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
        state.ghostFrame = f
        drawAllLayers(state, measurer)
        state.ghostFrame = null
        drawContext.canvas.restore()
    }
}
