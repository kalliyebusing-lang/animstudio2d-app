package com.animstudio.engine

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

enum class Tool { PENCIL, ERASER }

data class StrokeData(
    val points: List<Offset>,
    val color: Color,
    val width: Float,
    val erase: Boolean
)

class DrawingState {
    val strokes = mutableStateListOf<StrokeData>()
    val redoStack = mutableStateListOf<StrokeData>()
    val live = mutableStateListOf<Offset>()

    fun add(stroke: StrokeData) {
        strokes.add(stroke)
        redoStack.clear()
    }

    fun undo() {
        if (strokes.isNotEmpty()) {
            redoStack.add(strokes.removeAt(strokes.lastIndex))
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            strokes.add(redoStack.removeAt(redoStack.lastIndex))
        }
    }

    fun clear() {
        strokes.clear()
        redoStack.clear()
        live.clear()
    }
}
