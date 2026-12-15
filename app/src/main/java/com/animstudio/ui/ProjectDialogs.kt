package com.animstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.ProjectSettings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun OpenProjectDialog(
    files: List<File>,
    onOpen: (File) -> Unit,
    onDelete: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        title = { Text("Abrir projeto") },
        text = {
            if (files.isEmpty()) {
                Text("Ainda não há projetos guardados.")
            } else {
                Column(
                    Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    files.forEach { f ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clickable { onOpen(f) }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(f.name.removeSuffix(".anim"))
                                Text(fmt.format(Date(f.lastModified())), fontSize = 12.sp)
                            }
                            TextButton(onClick = { onDelete(f) }) { Text("Eliminar") }
                        }
                    }
                }
            }
        }
    )
}

@Composable
internal fun StageDialog(
    current: ProjectSettings,
    onChange: (ProjectSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(
        Triple("720p horizontal", 1280, 720),
        Triple("720p vertical", 720, 1280),
        Triple("Quadrado", 720, 720),
        Triple("480p horizontal", 854, 480),
        Triple("480p vertical", 480, 854)
    )
    val colors = listOf(
        Color.White, Color.Black, Color(0xFFF2F2F2), Color(0xFFFFF3C4),
        Color(0xFFCDE8FF), Color(0xFFD9F2D0), Color(0xFFFFD9D9)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        title = { Text("Palco do projeto") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Tamanho atual: ${current.width} x ${current.height}", fontSize = 12.sp)
                presets.forEach { (label, w, h) ->
                    ToolButton(
                        "$label ($w x $h)",
                        selected = current.width == w && current.height == h
                    ) { onChange(current.copy(width = w, height = h)) }
                }
                Text("Cor de fundo", fontSize = 12.sp)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    colors.forEach { c ->
                        val chosen = c == current.background
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    BorderStroke(
                                        if (chosen) 3.dp else 1.dp,
                                        if (chosen) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline
                                    ),
                                    CircleShape
                                )
                                .clickable { onChange(current.copy(background = c)) }
                        )
                    }
                }
                Text(
                    "Resolução máxima de 1280 px, para manter a app fluida neste telemóvel.",
                    fontSize = 12.sp
                )
            }
        }
    )
}
