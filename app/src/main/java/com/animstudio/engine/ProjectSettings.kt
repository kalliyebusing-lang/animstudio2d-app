package com.animstudio.engine

import androidx.compose.ui.graphics.Color

data class ProjectSettings(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 24,
    val durationFrames: Int = 120,
    val background: Color = Color.White
)
