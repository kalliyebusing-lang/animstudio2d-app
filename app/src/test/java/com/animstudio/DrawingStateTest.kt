package com.animstudio

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.animstudio.engine.DrawingState
import com.animstudio.engine.StrokeData
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawingStateTest {
    private fun stroke() = StrokeData(listOf(Offset(0f, 0f), Offset(1f, 1f)), Color.Black, 4f, false)

    @Test
    fun undoERedo() {
        val s = DrawingState()
        s.add(stroke())
        s.add(stroke())
        assertEquals(2, s.strokes.size)
        s.undo()
        assertEquals(1, s.strokes.size)
        assertEquals(1, s.redoStack.size)
        s.redo()
        assertEquals(2, s.strokes.size)
        assertEquals(0, s.redoStack.size)
    }

    @Test
    fun novoTracoLimpaRefazer() {
        val s = DrawingState()
        s.add(stroke())
        s.undo()
        s.add(stroke())
        assertEquals(0, s.redoStack.size)
    }
}
