package com.animstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Dentro de um submenu lateral, as filas de botões passam a listas. */
internal val LocalAsList = compositionLocalOf { false }

/** Cartão de submenu que abre ao lado, com ícone, título e botão de ocultar. */
@Composable
internal fun SideMenu(
    title: String,
    icon: Ico,
    modifier: Modifier,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .border(1.dp, c.outline, shape)
            .pointerInput(Unit) { detectTapGestures { } },
        shape = shape,
        color = c.surface,
        shadowElevation = 8.dp
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.surfaceVariant)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Glyph(icon, c.onSurface)
                Text(title, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
                Text(
                    "×",
                    fontSize = 24.sp,
                    modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 2.dp)
                )
            }
            CompositionLocalProvider(LocalAsList provides true) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    content = content
                )
            }
        }
    }
}

/** Linha de submenu: ícone, texto e destaque quando está escolhida. */
@Composable
internal fun MenuRow(icon: Ico, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ink = if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.35f)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Glyph(icon, ink)
        Text(text, fontSize = 13.sp, color = ink, modifier = Modifier.padding(start = 12.dp))
    }
}
