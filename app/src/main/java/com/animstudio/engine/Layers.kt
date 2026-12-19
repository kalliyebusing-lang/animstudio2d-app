package com.animstudio.engine

import androidx.compose.ui.graphics.Color
import com.animstudio.rig.MeshData

const val NO_PARENT = -1
const val MAX_LAYERS = 20
const val MAX_IMAGES = 12

enum class LayerType { VECTOR, GROUP, IMAGE, TEXT, REFERENCE }

data class Layer(
    val id: Int,
    val name: String,
    val type: LayerType,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val parentId: Int = NO_PARENT,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val elements: List<Element> = emptyList(),
    val imageId: Int = -1,
    val text: String = "",
    val textColor: Color = Color.Black,
    val boundBoneId: Int = -1,
    val mesh: MeshData? = null
)
