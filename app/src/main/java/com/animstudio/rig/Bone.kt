package com.animstudio.rig

import androidx.compose.ui.geometry.Offset

const val NO_BONE = -1

enum class AppMode { DRAW, RIG, ANIMATE }

enum class BonePart { HEAD, TAIL, BODY }

enum class PendingAction { NONE, REPARENT, AIM, DRIVER }

enum class RigDragKind {
    CREATE, MOVE_HEAD, MOVE_TAIL, POSE_ROTATE, POSE_MOVE, MESH_MOVE, MESH_PAINT,
    PT_MOVE, PT_HANDLE_IN, PT_HANDLE_OUT, PT_MARQUEE, CHAIN_TAP
}

/**
 * Osso. Posição e ângulo de repouso são locais ao pai (para raízes, são do palco).
 * O osso estende-se ao longo do eixo x local; a pose é somada ao repouso.
 */
data class Bone(
    val id: Int,
    val name: String,
    val parentId: Int = NO_BONE,
    val restX: Float = 0f,
    val restY: Float = 0f,
    val restAngle: Float = 0f,
    val length: Float = 100f,
    val poseX: Float = 0f,
    val poseY: Float = 0f,
    val poseAngle: Float = 0f,
    val poseScale: Float = 1f,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val control: Boolean = false,
    val limitRot: Boolean = false,
    val minRot: Float = -90f,
    val maxRot: Float = 90f,
    val limitScale: Boolean = false,
    val minScale: Float = 0.5f,
    val maxScale: Float = 2f,
    val limitPos: Boolean = false,
    val maxPos: Float = 100f,
    val aimTargetId: Int = NO_BONE,
    val driverId: Int = NO_BONE,
    val driverFactor: Float = 1f,
    val smart: Boolean = false,
    val actions: List<SmartAction> = emptyList(),
    val shy: Boolean = false,
    val color: Int = 0,
    val group: String = "",
    val strength: Float = 1f,
    val independent: Boolean = false,
    val chainId: Int = 0,
    val falloff: Float = 0.5f,
    val bendy: Float = 0f,
    val bendyOn: Boolean = false,
    val squash: Float = 0f,
    val squashOn: Boolean = false
)

/** Cadeia IK/Pin: a ponta do osso tipId alcança o osso alvo, ou o ponto fixo (pin). */
data class IkChain(
    val id: Int,
    val tipId: Int,
    val length: Int,
    val targetBoneId: Int = NO_BONE,
    val pinned: Boolean = false,
    val pinX: Float = 0f,
    val pinY: Float = 0f,
    val blend: Float = 1f,
    val enabled: Boolean = true
)

/** Resultado do cálculo: cabeça (x, y), ângulo em graus, escala e ponta (tx, ty). */
data class BoneWorld(
    val x: Float,
    val y: Float,
    val angle: Float,
    val scale: Float,
    val tx: Float,
    val ty: Float
)

class BoneHit(val id: Int, val part: BonePart)

class RigDrag(
    val kind: RigDragKind,
    val boneId: Int,
    val start: Offset,
    val parentId: Int,
    val grab: Offset = Offset.Zero
)

class RigCache {
    var rev: Int = -1
    var rest: Map<Int, BoneWorld> = emptyMap()
    var posed: Map<Int, BoneWorld> = emptyMap()
}
