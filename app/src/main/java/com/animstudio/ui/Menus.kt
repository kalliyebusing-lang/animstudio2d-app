package com.animstudio.ui

import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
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

/** Cartão flutuante: cabeçalho, linha separadora e conteúdo. */
@Composable
internal fun SideMenu(
    title: String,
    modifier: Modifier,
    onClose: () -> Unit,
    header: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .border(1.dp, c.outline, shape)
            .pointerInput(Unit) { detectTapGestures { } },
        shape = shape,
        color = c.surface,
        shadowElevation = 10.dp
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().height(44.dp).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (header != null) {
                    header()
                } else {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                Text(
                    "×",
                    fontSize = 22.sp,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 8.dp)
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.outline))
            CompositionLocalProvider(LocalAsList provides true) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    content = content
                )
            }
        }
    }
}

/** Separador do cabeçalho, sublinhado quando está escolhido. */
@Composable
internal fun HeaderTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text,
            fontSize = 14.sp,
            color = if (selected) c.onSurface else c.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 9.dp)
        )
        Box(
            Modifier.fillMaxWidth(0.85f).height(3.dp)
                .background(if (selected) c.primary else Color.Transparent)
        )
    }
}

/** Paleta de quadrados, seis por linha, com botão de juntar cor. */
@Composable
internal fun PaletteGrid(colors: List<Color>, current: Color, onAdd: () -> Unit, onPick: (Color) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Paleta", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("+", fontSize = 22.sp, modifier = Modifier.clickable(onClick = onAdd).padding(horizontal = 8.dp))
        }
        colors.chunked(6).forEach { line ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                line.forEach { color ->
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(color)
                            .border(
                                if (color == current) 2.dp else 1.dp,
                                if (color == current) Color.White else c.outline,
                                RoundedCornerShape(5.dp)
                            )
                            .clickable { onPick(color) }
                    )
                }
                repeat(6 - line.size) { Box(Modifier.weight(1f)) }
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
