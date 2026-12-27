package com.animstudio.io

import java.io.OutputStream

/** Quadros de origem a usar para exportar o intervalo com outro FPS. */
fun frameList(first: Int, last: Int, srcFps: Int, outFps: Int): List<Int> {
    val n = maxOf(1, ((last - first + 1) * outFps + srcFps / 2) / srcFps)
    return (0 until n).map { minOf(last, first + it * srcFps / outFps) }
}

/** GIF89a animado com paleta fixa (6x7x6 cores) e compressão LZW. */
class GifWriter(private val out: OutputStream, private val width: Int, private val height: Int) {
    private var bits = 0
    private var count = 0
    private val block = ByteArray(255)
    private var used = 0

    init {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        word(width)
        word(height)
        out.write(0xF7)
        out.write(0)
        out.write(0)
        for (i in 0 until 256) {
            val v = if (i < 252) i else 0
            out.write((v / 42) * 255 / 5)
            out.write((v / 6 % 7) * 255 / 6)
            out.write((v % 6) * 255 / 5)
        }
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun word(v: Int) {
        out.write(v and 255)
        out.write((v shr 8) and 255)
    }

    private fun index(c: Int): Int {
        val r = (((c shr 16) and 255) * 5 + 127) / 255
        val g = (((c shr 8) and 255) * 6 + 127) / 255
        val b = ((c and 255) * 5 + 127) / 255
        return r * 42 + g * 6 + b
    }

    private fun flushBlock() {
        if (used > 0) {
            out.write(used)
            out.write(block, 0, used)
            used = 0
        }
    }

    private fun put(b: Int) {
        block[used] = b.toByte()
        used++
        if (used == 255) flushBlock()
    }

    private fun emit(code: Int, size: Int) {
        bits = bits or (code shl count)
        count += size
        while (count >= 8) {
            put(bits and 255)
            bits = bits ushr 8
            count -= 8
        }
    }

    fun addFrame(pixels: IntArray, delayCs: Int) {
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 4))
        word(delayCs)
        out.write(0)
        out.write(0)
        out.write(0x2C)
        word(0)
        word(0)
        word(width)
        word(height)
        out.write(0)
        out.write(8)
        var size = 9
        var next = 258
        val dict = HashMap<Int, Int>(8192)
        emit(256, size)
        var prefix = index(pixels[0])
        for (i in 1 until pixels.size) {
            val k = index(pixels[i])
            val key = (prefix shl 8) or k
            val found = dict[key]
            if (found != null) {
                prefix = found
            } else {
                emit(prefix, size)
                if (next < 4096) {
                    dict[key] = next
                    if (next == (1 shl size) && size < 12) size++
                    next++
                } else {
                    emit(256, size)
                    dict.clear()
                    next = 258
                    size = 9
                }
                prefix = k
            }
        }
        emit(prefix, size)
        if (next == (1 shl size) && size < 12) size++
        emit(257, size)
        if (count > 0) put(bits and 255)
        bits = 0
        count = 0
        flushBlock()
        out.write(0)
    }

    fun finish() {
        out.write(0x3B)
        out.close()
    }
}
