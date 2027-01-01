package com.animstudio.ui

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Verdadeiro dentro do painel lateral: os botões passam a linhas que quebram. */
internal val LocalDock = compositionLocalOf { false }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrollRow(content: @Composable RowScope.() -> Unit) {
    if (LocalDock.current) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) { content() }
        return
    }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
        if (scroll.canScrollBackward) {
            Text(
                "‹",
                fontSize = 26.sp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp)
            )
        }
        if (scroll.canScrollForward) {
            Text(
                "›",
                fontSize = 26.sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
internal fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onFinished: () -> Unit = {},
    onChange: (Float) -> Unit
) {
    if (LocalDock.current) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Row {
                Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(display, fontSize = 12.sp)
            }
            Slider(
                value = value,
                onValueChange = onChange,
                onValueChangeFinished = onFinished,
                valueRange = range,
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        )
        Text(display)
    }
}

@Composable
internal fun ToolButton(
    text: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    if (LocalDock.current) {
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier
                .alpha(if (enabled) 1f else 0.35f)
                .clip(RoundedCornerShape(5.dp))
                .background(if (selected) colors.primary else colors.surfaceContainerHigh)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text, fontSize = 12.sp, color = if (selected) colors.onPrimary else colors.onSurface)
        }
        return
    }
    val pad = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    if (selected) {
        Button(onClick = onClick, enabled = enabled, contentPadding = pad) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = pad) { Text(text) }
    }
}
