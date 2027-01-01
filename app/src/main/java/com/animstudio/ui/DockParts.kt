package com.animstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Cartão com título, usado em todos os separadores do painel lateral. */
@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainer).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (title.isNotEmpty()) Text(title, fontSize = 11.sp, color = colors.onSurfaceVariant)
        content()
    }
}

internal data class TileItem(
    val label: String,
    val icon: Ico? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/** Botões todos do mesmo tamanho, em colunas. */
@Composable
internal fun Tiles(vararg items: TileItem, columns: Int = 2) {
    TileList(items.toList(), columns)
}

@Composable
internal fun TileList(items: List<TileItem>, columns: Int = 2) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(columns).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                line.forEach { Tile(it, Modifier.weight(1f)) }
                repeat(columns - line.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun Tile(item: TileItem, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = if (item.selected) colors.onPrimary else colors.onSurface
    Row(
        modifier.height(34.dp).alpha(if (item.enabled) 1f else 0.35f).clip(RoundedCornerShape(6.dp))
            .background(if (item.selected) colors.primary else colors.surfaceContainerHigh)
            .clickable(enabled = item.enabled, onClick = item.onClick).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (item.icon != null) {
            Glyph(item.icon, ink, 15.dp)
            Box(Modifier.size(4.dp))
        }
        Text(item.label, fontSize = 11.sp, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Linha "nome ...... Sim/Não". */
@Composable
internal fun Toggle(label: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = colors.onSurface, modifier = Modifier.weight(1f))
        Text(
            if (on) "Sim" else "Não",
            fontSize = 11.sp,
            color = if (on) colors.onPrimary else colors.onSurfaceVariant,
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                .background(if (on) colors.primary else colors.surface)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun Stepper(label: String, value: Int, canLess: Boolean, canMore: Boolean, onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("$label: $value", fontSize = 12.sp, color = colors.onSurface, modifier = Modifier.weight(1f))
        Chip("-", enabled = canLess) { onChange(value - 1) }
        Chip("+", enabled = canMore) { onChange(value + 1) }
    }
}

/** Toque e arrasto numa zona; o arrasto não faz deslizar o painel. */
private fun Modifier.touchPoint(
    onPoint: () -> (Offset, Float, Float) -> Unit,
    onEnd: () -> () -> Unit
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onPoint()(down.position, size.width.toFloat(), size.height.toFloat())
        do {
            val event = awaitPointerEvent()
            event.changes.forEach {
                if (it.pressed) {
                    onPoint()(it.position, size.width.toFloat(), size.height.toFloat())
                    it.consume()
                }
            }
        } while (event.changes.any { it.pressed })
        onEnd()()
    }
}

/** Mostrador circular: 0 graus em cima, positivo no sentido dos ponteiros do relógio. */
@Composable
internal fun AngleDial(angle: Float, onChange: (Float) -> Unit, onEnd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.size(132.dp).touchPoint(
                    onPoint = {
                        { p, w, h ->
                            var a = Math.toDegrees(atan2((p.y - h / 2f).toDouble(), (p.x - w / 2f).toDouble()))
                                .toFloat() + 90f
                            if (a > 180f) a -= 360f
                            change(a.coerceIn(-180f, 180f))
                        }
                    },
                    onEnd = { end }
                )
            ) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = min(size.width, size.height) / 2f - 10.dp.toPx()
                fun at(deg: Float, radius: Float): Offset {
                    val rad = Math.toRadians((deg - 90f).toDouble())
                    return Offset(c.x + radius * cos(rad).toFloat(), c.y + radius * sin(rad).toFloat())
                }
                drawCircle(colors.surface, radius = r + 6.dp.toPx(), center = c)
                drawCircle(colors.outlineVariant, radius = r, center = c, style = Stroke(6.dp.toPx()))
                for (i in 0 until 24) {
                    val deg = i * 15f
                    val long = i % 6 == 0
                    drawLine(
                        colors.onSurfaceVariant.copy(alpha = if (long) 0.9f else 0.4f),
                        at(deg, r - (if (long) 13.dp.toPx() else 10.dp.toPx())),
                        at(deg, r - 6.dp.toPx()),
                        strokeWidth = (if (long) 2.dp else 1.dp).toPx()
                    )
                }
                drawArc(
                    colors.primary,
                    startAngle = -90f,
                    sweepAngle = angle,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
                )
                val knob = at(angle, r)
                drawLine(colors.primary.copy(alpha = 0.5f), c, knob, strokeWidth = 2.dp.toPx())
                drawCircle(colors.onPrimary, radius = 9.dp.toPx(), center = knob)
                drawCircle(colors.primary, radius = 6.dp.toPx(), center = knob)
            }
            Text(
                angle.toInt().toString() + "°",
                fontSize = 20.sp,
                color = colors.onSurface,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.surface)
                    .padding(horizontal = 6.dp)
            )
        }
    }
}

/** Quadrado para arrastar a posição X/Y. */
@Composable
internal fun PositionPad(
    x: Float,
    y: Float,
    range: Float = 400f,
    onChange: (Float, Float) -> Unit,
    onEnd: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    Canvas(
        Modifier.fillMaxWidth().height(110.dp).touchPoint(
            onPoint = {
                { p, w, h ->
                    change(
                        ((p.x / w) * 2f * range - range).coerceIn(-range, range),
                        ((p.y / h) * 2f * range - range).coerceIn(-range, range)
                    )
                }
            },
            onEnd = { end }
        )
    ) {
        drawRoundRect(colors.surface, cornerRadius = CornerRadius(8.dp.toPx()))
        for (i in 1..7) {
            val strong = i == 4
            val ink = colors.outlineVariant.copy(alpha = if (strong) 1f else 0.45f)
            drawLine(ink, Offset(size.width * i / 8f, 0f), Offset(size.width * i / 8f, size.height))
            drawLine(ink, Offset(0f, size.height * i / 8f), Offset(size.width, size.height * i / 8f))
        }
        val knob = Offset(
            ((x + range) / (2f * range)).coerceIn(0f, 1f) * size.width,
            ((y + range) / (2f * range)).coerceIn(0f, 1f) * size.height
        )
        drawLine(colors.primary, Offset(size.width / 2f, size.height / 2f), knob, strokeWidth = 2.dp.toPx())
        drawCircle(colors.onPrimary, radius = 9.dp.toPx(), center = knob)
        drawCircle(colors.primary, radius = 6.dp.toPx(), center = knob)
    }
}
