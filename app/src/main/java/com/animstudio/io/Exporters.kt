package com.animstudio.io

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.ceil
import kotlin.math.sqrt

interface FrameSink {
    fun add(frame: Bitmap)
    fun finish()
    fun abort() {}
}

class PngSink(private val file: File) : FrameSink {
    override fun add(frame: Bitmap) {
        FileOutputStream(file).use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    override fun finish() {}
}

class ZipSink(file: File) : FrameSink {
    private val zip = ZipOutputStream(BufferedOutputStream(FileOutputStream(file)))
    private var n = 0

    override fun add(frame: Bitmap) {
        zip.putNextEntry(ZipEntry("frame_" + n.toString().padStart(4, '0') + ".png"))
        frame.compress(Bitmap.CompressFormat.PNG, 100, zip)
        zip.closeEntry()
        n++
    }

    override fun finish() = zip.close()

    override fun abort() {
        runCatching { zip.close() }
    }
}

class SheetSink(private val file: File, total: Int, w: Int, h: Int) : FrameSink {
    private val cols = ceil(sqrt(total.toDouble())).toInt()
    private val rows = (total + cols - 1) / cols
    private val scale = minOf(1f, 4096f / (cols * w), 4096f / (rows * h))
    private val cw = maxOf(1, (w * scale).toInt())
    private val ch = maxOf(1, (h * scale).toInt())
    private val sheet = Bitmap.createBitmap(cols * cw, rows * ch, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(sheet)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var n = 0

    override fun add(frame: Bitmap) {
        val x = (n % cols) * cw
        val y = (n / cols) * ch
        canvas.drawBitmap(frame, null, Rect(x, y, x + cw, y + ch), paint)
        n++
    }

    override fun finish() {
        FileOutputStream(file).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

class GifSink(private val file: File, private val delayCs: Int) : FrameSink {
    private var writer: GifWriter? = null

    override fun add(frame: Bitmap) {
        val w = writer ?: GifWriter(
            BufferedOutputStream(FileOutputStream(file)), frame.width, frame.height
        ).also { writer = it }
        val pixels = IntArray(frame.width * frame.height)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        w.addFrame(pixels, delayCs)
    }

    override fun finish() {
        writer?.finish()
    }

    override fun abort() {
        runCatching { writer?.finish() }
    }
}

/** MP4 (H.264) pelo codificador do Android. Sem som. */
class Mp4Sink(
    file: File,
    private val w: Int,
    private val h: Int,
    private val fps: Int,
    bitrate: Int
) : FrameSink {
    private val codec = MediaCodec.createEncoderByType("video/avc")
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var count = 0
    private var started = false
    private var released = false

    init {
        val format = MediaFormat.createVideoFormat("video/avc", w, h)
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    private fun input(): Int {
        var tries = 0
        var index = codec.dequeueInputBuffer(10000L)
        while (index < 0) {
            drain(false)
            tries++
            check(tries < 500) { "O codificador de vídeo não responde" }
            index = codec.dequeueInputBuffer(10000L)
        }
        return index
    }

    private fun fill(image: Image, pixels: IntArray) {
        val yp = image.planes[0]
        val up = image.planes[1]
        val vp = image.planes[2]
        for (j in 0 until h) {
            for (i in 0 until w) {
                val c = pixels[j * w + i]
                val r = (c shr 16) and 255
                val g = (c shr 8) and 255
                val b = c and 255
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yp.buffer.put(j * yp.rowStride + i * yp.pixelStride, y.toByte())
                if (j % 2 == 0 && i % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    up.buffer.put(j / 2 * up.rowStride + i / 2 * up.pixelStride, u.toByte())
                    vp.buffer.put(j / 2 * vp.rowStride + i / 2 * vp.pixelStride, v.toByte())
                }
            }
        }
    }

    override fun add(frame: Bitmap) {
        val pixels = IntArray(w * h)
        frame.getPixels(pixels, 0, w, 0, 0, w, h)
        val index = input()
        val image = checkNotNull(codec.getInputImage(index)) { "Formato de vídeo não suportado" }
        fill(image, pixels)
        codec.queueInputBuffer(index, 0, w * h * 3 / 2, count * 1000000L / fps, 0)
        count++
        drain(false)
    }

    private fun drain(end: Boolean) {
        var idle = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 10000L)
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end) return
                idle++
                check(idle < 500) { "O vídeo não foi concluído" }
            } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                started = true
            } else if (index >= 0) {
                val buffer = codec.getOutputBuffer(index)
                if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                if (info.size > 0 && started && buffer != null) {
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    muxer.writeSampleData(track, buffer, info)
                }
                codec.releaseOutputBuffer(index, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
            }
        }
    }

    private fun release() {
        if (released) return
        released = true
        runCatching { codec.stop() }
        runCatching { codec.release() }
        if (started) runCatching { muxer.stop() }
        runCatching { muxer.release() }
    }

    override fun finish() {
        val index = input()
        codec.queueInputBuffer(index, 0, 0, count * 1000000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        release()
    }

    override fun abort() = release()
}
