package com.animstudio.io

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.animstudio.engine.DocData
import com.animstudio.engine.ProjectCodec
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LoadedProject(
    val name: String,
    val doc: DocData,
    val images: Map<Int, ImageBitmap>,
    val bytes: Map<Int, ByteArray>
)

object ProjectStore {
    private const val EXT = ".anim"

    fun dir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val d = File(base, "projects")
        d.mkdirs()
        return d
    }

    fun safeName(name: String): String {
        val s = name.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "_").take(40).trim()
        return if (s.isBlank()) "Projeto" else s
    }

    fun fileFor(context: Context, name: String): File = File(dir(context), safeName(name) + EXT)

    fun autosaveFile(context: Context): File = File(dir(context), "_autosave" + EXT)

    fun list(context: Context): List<File> {
        val all = dir(context).listFiles() ?: return emptyList()
        return all
            .filter { it.name.endsWith(EXT) && !it.name.startsWith("_") }
            .sortedByDescending { it.lastModified() }
    }

    fun writeTo(out: OutputStream, name: String, doc: DocData, imageBytes: Map<Int, ByteArray>) {
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.setLevel(1)
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(ProjectCodec.encode(name, doc).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            val used = doc.layers.map { it.imageId }.filter { it >= 0 }.toSet()
            for (id in used) {
                val b = imageBytes[id] ?: continue
                zip.putNextEntry(ZipEntry("images/$id.img"))
                zip.write(b)
                zip.closeEntry()
            }
        }
    }

    fun write(file: File, name: String, doc: DocData, imageBytes: Map<Int, ByteArray>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { writeTo(it, name, doc, imageBytes) }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    fun readFrom(input: InputStream): LoadedProject {
        var json: String? = null
        val bytes = HashMap<Int, ByteArray>()
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val entryName = e.name
                if (entryName == "project.json") {
                    json = String(zip.readBytes(), Charsets.UTF_8)
                } else if (entryName.startsWith("images/") && entryName.endsWith(".img")) {
                    val id = entryName.removePrefix("images/").removeSuffix(".img").toIntOrNull()
                    if (id != null) bytes[id] = zip.readBytes()
                }
                e = zip.nextEntry
            }
        }
        val text = json ?: throw IllegalStateException("project.json em falta")
        val decoded = ProjectCodec.decode(text)
        val images = HashMap<Int, ImageBitmap>()
        for ((id, b) in bytes) {
            val bmp = BitmapFactory.decodeByteArray(b, 0, b.size)
            if (bmp != null) images[id] = bmp.asImageBitmap()
        }
        return LoadedProject(decoded.name, decoded.doc, images, bytes)
    }

    fun read(file: File): LoadedProject = FileInputStream(file).use { readFrom(it) }
}
