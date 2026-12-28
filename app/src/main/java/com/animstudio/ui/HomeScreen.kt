package com.animstudio.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun previewFile(project: File): File = File(project.path + ".png")

@Composable
internal fun HomeScreen(
    files: List<File>,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onImport: () -> Unit,
    onOpenFile: (File) -> Unit,
    onContinue: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("AnimStudio", fontSize = 28.sp, color = c.onBackground)
        Text("Desenhe. Anime. Crie.", fontSize = 13.sp, color = c.primary)
        HomeButton(Ico.PLUS, "Novo projeto", true, onNew)
        HomeButton(Ico.FOLDER, "Abrir projeto", false, onOpen)
        HomeButton(Ico.IMAGE, "Importar projeto", false, onImport)
        HomeButton(Ico.PENCIL, "Ir para o estúdio", false, onContinue)
        if (files.isNotEmpty()) Text("Projetos recentes", fontSize = 14.sp, color = c.onBackground)
        files.take(6).forEach { f ->
            val preview = remember(f.path, f.lastModified()) {
                val p = previewFile(f)
                if (p.exists()) BitmapFactory.decodeFile(p.path)?.asImageBitmap() else null
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surface)
                    .clickable { onOpenFile(f) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(72.dp).height(48.dp), contentAlignment = Alignment.Center) {
                    if (preview != null) Image(preview, contentDescription = null) else Glyph(Ico.FOLDER, c.primary)
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text(f.name.removeSuffix(".anim"), fontSize = 14.sp, maxLines = 1, color = c.onSurface)
                    Text(
                        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(f.lastModified())),
                        fontSize = 11.sp,
                        color = c.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeButton(icon: Ico, text: String, main: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ink = if (main) c.onPrimary else c.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (main) c.primary else c.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Glyph(icon, ink)
        Text(text, fontSize = 15.sp, color = ink, modifier = Modifier.padding(start = 14.dp))
    }
}
