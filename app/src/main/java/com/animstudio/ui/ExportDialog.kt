package com.animstudio.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.io.FrameSink
import com.animstudio.io.GifSink
import com.animstudio.io.Mp4Sink
import com.animstudio.io.PngSink
import com.animstudio.io.SheetSink
import com.animstudio.io.ZipSink
import com.animstudio.io.frameList
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private enum class ExportFormat(val label: String, val ext: String) {
    PNG("PNG", "png"), SEQUENCE("Sequência PNG", "zip"), SHEET("Spritesheet", "png"),
    GIF("GIF", "gif"), MP4("MP4", "mp4")
}

private fun renderFrame(
    state: DrawingState,
    measurer: TextMeasurer,
    density: Density,
    frame: Int,
    transparent: Boolean
): Bitmap {
    val image = ImageBitmap(state.settings.width, state.settings.height)
    val canvas = androidx.compose.ui.graphics.Canvas(image)
    state.ghostFrame = frame
    state.exporting = true
    try {
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, state.paperSize) {
            if (!transparent) drawRect(state.settings.background)
            drawAllLayers(state, measurer)
        }
    } finally {
        state.ghostFrame = null
        state.exporting = false
    }
    return image.asAndroidBitmap()
}

@Composable
internal fun ExportDialog(state: DrawingState, imageOnly: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val main = remember { Handler(Looper.getMainLooper()) }
    val worker = remember { Executors.newSingleThreadExecutor() }
    val cancel = remember { AtomicBoolean(false) }
    var format by remember { mutableStateOf(if (imageOnly) ExportFormat.PNG else ExportFormat.MP4) }
    var percent by remember { mutableStateOf(100) }
    var outFps by remember { mutableStateOf(state.settings.fps) }
    var cycle by remember { mutableStateOf(false) }
    var transparent by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(1) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(1) }
    var message by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            cancel.set(true)
            worker.shutdown()
        }
    }

    fun start(uri: Uri) {
        val last = maxOf(0, state.settings.durationFrames - 1)
        val anim = state.animation
        val first = if (cycle) anim.loopStart.coerceIn(0, last) else 0
        val end = if (cycle && anim.loopEnd >= 0) anim.loopEnd.coerceIn(first, last) else last
        val fmt = format
        val fps = if (fmt == ExportFormat.GIF) minOf(outFps, 25) else outFps
        val frames = if (fmt == ExportFormat.PNG) {
            listOf(state.frame)
        } else {
            frameList(first, end, state.settings.fps, fps)
        }
        var w = maxOf(1, state.settings.width * percent / 100)
        var h = maxOf(1, state.settings.height * percent / 100)
        if (fmt == ExportFormat.MP4) {
            w = maxOf(16, w / 16 * 16)
            h = maxOf(16, h / 16 * 16)
        }
        val alpha = transparent &&
            (fmt == ExportFormat.PNG || fmt == ExportFormat.SEQUENCE || fmt == ExportFormat.SHEET)
        val temp = File(context.cacheDir, "export." + fmt.ext)
        val sink: FrameSink = try {
            when (fmt) {
                ExportFormat.PNG -> PngSink(temp)
                ExportFormat.SEQUENCE -> ZipSink(temp)
                ExportFormat.SHEET -> SheetSink(temp, frames.size, w, h)
                ExportFormat.GIF -> GifSink(temp, maxOf(2, (100 + fps / 2) / fps))
                ExportFormat.MP4 -> Mp4Sink(temp, w, h, fps, w * h * fps / 10 * (quality + 1))
            }
        } catch (e: Throwable) {
            message = "Este formato ou tamanho não é suportado: " + (e.message ?: "")
            return
        }
        cancel.set(false)
        running = true
        progress = 0
        total = frames.size
        message = ""

        fun failed(e: Throwable) {
            sink.abort()
            temp.delete()
            main.post {
                running = false
                message = "Erro na exportação: " + (e.message ?: e.javaClass.simpleName)
            }
        }

        fun step(i: Int) {
            if (cancel.get()) {
                worker.execute {
                    sink.abort()
                    temp.delete()
                    main.post {
                        running = false
                        message = "Exportação cancelada."
                    }
                }
                return
            }
            if (i >= frames.size) {
                worker.execute {
                    try {
                        sink.finish()
                        val stream = checkNotNull(context.contentResolver.openOutputStream(uri))
                        stream.use { o -> temp.inputStream().use { it.copyTo(o) } }
                        temp.delete()
                        main.post {
                            running = false
                            message = "Exportação concluída."
                        }
                    } catch (e: Throwable) {
                        failed(e)
                    }
                }
                return
            }
            try {
                val full = renderFrame(state, measurer, density, frames[i], alpha)
                val bitmap = if (full.width != w || full.height != h) {
                    Bitmap.createScaledBitmap(full, w, h, true)
                } else {
                    full
                }
                worker.execute {
                    try {
                        sink.add(bitmap)
                        main.post {
                            progress = i + 1
                            step(i + 1)
                        }
                    } catch (e: Throwable) {
                        failed(e)
                    }
                }
            } catch (e: Throwable) {
                worker.execute { failed(e) }
            }
        }
        step(0)
    }

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) start(uri) }

    AlertDialog(
        onDismissRequest = { if (!running) onClose() },
        confirmButton = {
            TextButton(
                enabled = !running,
                onClick = { saver.launch(ProjectNames.clean(state.projectName) + "." + format.ext) }
            ) { Text("Exportar") }
        },
        dismissButton = {
            TextButton(onClick = { if (running) cancel.set(true) else onClose() }) {
                Text(if (running) "Cancelar" else "Fechar")
            }
        },
        title = { Text("Exportar") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                if (running) {
                    Text("Quadro " + progress + " de " + total)
                    LinearProgressIndicator(progress = { progress.toFloat() / total })
                } else {
                    ScrollRow {
                        ExportFormat.entries.filter { !imageOnly || it == ExportFormat.PNG }.forEach { f ->
                            ToolButton(f.label, selected = format == f) { format = f }
                        }
                    }
                    Text("Resolução", fontSize = 12.sp)
                    ScrollRow {
                        listOf(100, 75, 50, 25).forEach { p ->
                            ToolButton(p.toString() + "%", selected = percent == p) { percent = p }
                        }
                    }
                    if (format != ExportFormat.PNG) {
                        Text("FPS", fontSize = 12.sp)
                        ScrollRow {
                            listOf(12, 15, 24, 30, 60).forEach { f ->
                                ToolButton(f.toString(), selected = outFps == f) { outFps = f }
                            }
                        }
                        ToolButton(if (cycle) "Só o ciclo" else "Animação toda") { cycle = !cycle }
                    }
                    if (format == ExportFormat.PNG || format == ExportFormat.SEQUENCE || format == ExportFormat.SHEET) {
                        ToolButton(if (transparent) "Fundo: transparente" else "Fundo: do palco") {
                            transparent = !transparent
                        }
                    }
                    if (format == ExportFormat.MP4) {
                        ToolButton("Qualidade: " + listOf("baixa", "média", "alta")[quality]) {
                            quality = (quality + 1) % 3
                        }
                    }
                }
                if (message.isNotEmpty()) Text(message, fontSize = 12.sp)
            }
        }
    )
}
