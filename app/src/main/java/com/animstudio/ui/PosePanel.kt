package com.animstudio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.POSE_CATEGORIES
import com.animstudio.rig.Pose
import com.animstudio.rig.PoseJson
import com.animstudio.rig.applyPose
import com.animstudio.rig.capturePose
import com.animstudio.rig.deletePose
import com.animstudio.rig.duplicatePose
import com.animstudio.rig.editPose
import com.animstudio.rig.importPoses
import org.json.JSONObject

@Composable
private fun PoseThumb(values: List<Float>) {
    val ink = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(56.dp)) {
        if (values.size < 4) return@Canvas
        val xs = values.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = values.filterIndexed { i, _ -> i % 2 == 1 }
        val minX = xs.min()
        val minY = ys.min()
        val w = xs.max() - minX
        val h = ys.max() - minY
        val s = size.width * 0.85f / maxOf(w, h, 1f)
        val off = Offset((size.width - w * s) / 2f, (size.height - h * s) / 2f)
        var i = 0
        while (i + 3 < values.size) {
            val a = off + Offset((values[i] - minX) * s, (values[i + 1] - minY) * s)
            val b = off + Offset((values[i + 2] - minX) * s, (values[i + 3] - minY) * s)
            drawLine(ink, a, b, strokeWidth = 4f)
            drawCircle(ink, radius = 4f, center = a)
            i += 4
        }
    }
}

@Composable
internal fun PosePanel(state: DrawingState) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf("Todas") }
    var notice by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pose?>(null) }
    var deleting by remember { mutableStateOf<Pose?>(null) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Custom") }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            notice = try {
                val root = JSONObject()
                root.put("format", "animstudio-poses")
                root.put("poses", PoseJson.toJson(state.poses))
                val stream = context.contentResolver.openOutputStream(uri)
                if (stream == null) {
                    "Não foi possível escrever o ficheiro."
                } else {
                    stream.use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }
                    "Biblioteca exportada."
                }
            } catch (e: Exception) {
                "Erro ao exportar as poses."
            }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            notice = try {
                val text = context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                val root = JSONObject(text ?: "")
                if (root.optString("format") != "animstudio-poses") {
                    "Este ficheiro não é uma biblioteca de poses."
                } else {
                    "" + state.importPoses(PoseJson.fromJson(root.optJSONArray("poses"))) + " poses importadas."
                }
            } catch (e: Exception) {
                "Não foi possível importar o ficheiro."
            }
        }
    }

    val shown = state.poses.filter { filter == "Todas" || it.category == filter }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState())
    ) {
        ScrollRow {
            ToolButton("Guardar pose atual") {
                name = ""
                category = if (filter == "Todas") "Custom" else filter
                creating = true
            }
            ToolButton("Exportar", enabled = state.poses.isNotEmpty()) { export.launch("poses.json") }
            ToolButton("Importar") { import.launch(arrayOf("*/*")) }
        }
        ScrollRow {
            (listOf("Todas") + POSE_CATEGORIES).forEach { c ->
                ToolButton(c, selected = filter == c) { filter = c }
            }
        }
        if (notice.isNotEmpty()) {
            Text(notice, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
        if (shown.isEmpty()) {
            Text("Sem poses nesta categoria.", fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        }
        shown.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PoseThumb(p.thumb)
                Column(Modifier.weight(1f)) {
                    Text(p.name + " · " + p.category, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    ScrollRow {
                        ToolButton("Aplicar") { notice = state.applyPose(p) }
                        ToolButton("Editar") {
                            name = p.name
                            category = p.category
                            editing = p
                        }
                        ToolButton("Duplicar") { state.duplicatePose(p.id) }
                        ToolButton("Eliminar") { deleting = p }
                    }
                }
            }
        }
    }

    val current = editing
    if (creating || current != null) {
        AlertDialog(
            onDismissRequest = {
                creating = false
                editing = null
            },
            confirmButton = {
                TextButton(onClick = {
                    if (current != null) {
                        state.editPose(current.id, name, category)
                    } else {
                        notice = state.capturePose(name, category) ?: "Pose guardada."
                    }
                    creating = false
                    editing = null
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    creating = false
                    editing = null
                }) { Text("Cancelar") }
            },
            title = { Text(if (current != null) "Editar pose" else "Guardar pose") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
                    ToolButton("Categoria: " + category) {
                        category = POSE_CATEGORIES[(POSE_CATEGORIES.indexOf(category) + 1) % POSE_CATEGORIES.size]
                    }
                }
            }
        )
    }

    val gone = deleting
    if (gone != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            confirmButton = {
                TextButton(onClick = {
                    state.deletePose(gone.id)
                    deleting = null
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
            title = { Text("Eliminar pose") },
            text = { Text("Eliminar " + gone.name + "? Não é possível desfazer.") }
        )
    }
}
