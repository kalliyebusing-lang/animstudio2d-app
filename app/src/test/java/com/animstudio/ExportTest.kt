package com.animstudio

import com.animstudio.io.GifWriter
import com.animstudio.io.frameList
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportTest {
    @Test
    fun quadrosComOutroFps() {
        assertEquals(12, frameList(0, 23, 24, 12).size)
        assertEquals(48, frameList(0, 23, 24, 48).size)
        assertEquals(23, frameList(0, 23, 24, 24).last())
    }

    @Test
    fun gifTemCabecalhoEFim() {
        val out = ByteArrayOutputStream()
        val gif = GifWriter(out, 40, 30)
        gif.addFrame(IntArray(1200) { it * 997 }, 4)
        gif.finish()
        val bytes = out.toByteArray()
        assertEquals("GIF89a", String(bytes, 0, 6, Charsets.US_ASCII))
        assertEquals(0x3B, bytes.last().toInt())
        assertTrue(bytes.size > 800)
    }
}
