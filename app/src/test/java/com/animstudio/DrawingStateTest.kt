package com.animstudio

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.animstudio.engine.BezierNode
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Shapes
import com.animstudio.engine.StrokeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingStateTest {
    private fun stroke() = StrokeData(listOf(Offset(0f, 0f), Offset(1f, 1f)), Color.Black, 4f, false)

    @Test
    fun undoERedo() {
        val s = DrawingState()
        s.add(stroke())
        s.add(stroke())
        assertEquals(2, s.elements.size)
        s.undo()
        assertEquals(1, s.elements.size)
        assertTrue(s.canRedo)
        s.redo()
        assertEquals(2, s.elements.size)
        assertFalse(s.canRedo)
    }

    @Test
    fun novoElementoLimpaRefazer() {
        val s = DrawingState()
        s.add(stroke())
        s.undo()
        s.add(stroke())
        assertFalse(s.canRedo)
    }

    @Test
    fun formasTemOsNosCertos() {
        assertEquals(4, Shapes.ellipse(Offset(0f, 0f), Offset(10f, 20f)).size)
        assertEquals(4, Shapes.rect(Offset(0f, 0f), Offset(10f, 20f)).size)
        assertEquals(2, Shapes.line(Offset(0f, 0f), Offset(10f, 20f)).size)
        assertEquals(6, Shapes.polygon(Offset(0f, 0f), Offset(10f, 0f), 6).size)
        assertEquals(8, Shapes.star(Offset(0f, 0f), Offset(10f, 0f), 4).size)
    }

    @Test
    fun moverAncoraMoveAsAlcas() {
        val n = BezierNode(Offset(1f, 1f), Offset(0f, 1f), Offset(2f, 1f))
        val m = n.movedTo(Offset(5f, 5f))
        assertEquals(Offset(4f, 5f), m.inHandle)
        assertEquals(Offset(6f, 5f), m.outHandle)
    }
}
