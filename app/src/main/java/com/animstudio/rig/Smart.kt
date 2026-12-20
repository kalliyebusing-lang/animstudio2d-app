package com.animstudio.rig

import com.animstudio.engine.Layer
import kotlin.math.abs

enum class SmartChannel { ROTATION, POS_X, POS_Y, SCALE }

data class BoneDelta(
    val boneId: Int,
    val dAngle: Float,
    val dScale: Float,
    val dX: Float,
    val dY: Float
)

/** visible: -1 sem alteração, 0 oculta, 1 visível (aplica-se a partir de 50% do percurso). */
data class LayerDelta(
    val layerId: Int,
    val dOpacity: Float,
    val dTx: Float,
    val dTy: Float,
    val dScale: Float,
    val dRotation: Float,
    val visible: Int
)

/** Deslocamento de cada vértice da malha (2 valores por vértice). */
class MeshDelta(val layerId: Int, val offsets: FloatArray)

data class SmartAction(
    val id: Int,
    val name: String,
    val channel: SmartChannel,
    val from: Float,
    val to: Float,
    val bones: List<BoneDelta> = emptyList(),
    val layers: List<LayerDelta> = emptyList(),
    val meshes: List<MeshDelta> = emptyList(),
    val points: List<PointDelta> = emptyList(),
    val styles: List<StyleDelta> = emptyList(),
    val enabled: Boolean = true
)

/** Sessão de gravação de uma ação: guarda o estado de antes para comparar no fim. */
class Recording(
    val boneId: Int,
    val actionId: Int,
    val name: String,
    val channel: SmartChannel,
    val from: Float,
    val to: Float,
    val bonesBefore: List<Bone>,
    val layersBefore: List<Layer>,
    val histMark: Int
)

object Smart {
    const val MAX_SMART_BONES = 30

    fun channelValue(b: Bone, ch: SmartChannel): Float = when (ch) {
        SmartChannel.ROTATION -> b.poseAngle
        SmartChannel.POS_X -> b.poseX
        SmartChannel.POS_Y -> b.poseY
        SmartChannel.SCALE -> b.poseScale
    }

    fun setChannel(b: Bone, ch: SmartChannel, v: Float): Bone = when (ch) {
        SmartChannel.ROTATION -> b.copy(poseAngle = v)
        SmartChannel.POS_X -> b.copy(poseX = v)
        SmartChannel.POS_Y -> b.copy(poseY = v)
        SmartChannel.SCALE -> b.copy(poseScale = v)
    }

    /** Progresso 0..1 da ação para o valor atual do canal. */
    fun progress(a: SmartAction, value: Float): Float {
        val span = a.to - a.from
        if (abs(span) < 1e-4f) return 0f
        return ((value - a.from) / span).coerceIn(0f, 1f)
    }

    /** Ações ativas dos Smart Bones com o respetivo progresso (só as que já começaram). */
    fun active(bones: List<Bone>): List<Pair<SmartAction, Float>> {
        val out = ArrayList<Pair<SmartAction, Float>>()
        for (b in bones) {
            if (!b.smart) continue
            for (a in b.actions) {
                if (!a.enabled) continue
                val t = progress(a, channelValue(b, a.channel))
                if (t > 0f) out.add(Pair(a, t))
            }
        }
        return out
    }
}

/** Deslocamento dos pontos de uma forma vetorial (6 valores por ponto: âncora, alça de entrada, alça de saída). */
class PointDelta(val layerId: Int, val uid: Int, val offsets: FloatArray)

/** Alteração de estilo de uma forma: espessura, opacidade e cores finais (0 = sem alteração). */
data class StyleDelta(
    val layerId: Int,
    val uid: Int,
    val dWidth: Float,
    val dOpacity: Float,
    val strokeTo: Int,
    val fillTo: Int
)
