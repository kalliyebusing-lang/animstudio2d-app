package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.rig.Bone
import com.animstudio.rig.BoneDelta
import com.animstudio.rig.MeshDelta
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.Skeleton
import com.animstudio.rig.SmartAction
import com.animstudio.rig.SmartChannel
import com.animstudio.rig.cancelAction
import com.animstudio.rig.createBone
import com.animstudio.rig.effectiveLayers
import com.animstudio.rig.finishAction
import com.animstudio.rig.setSmart
import com.animstudio.rig.startAction
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTest {
    private fun near(a: Float, b: Float, eps: Float = 0.6f) = abs(a - b) <= eps

    @Test
    fun acaoAplicaSeEmProporcao() {
        val act = SmartAction(
            1, "x", SmartChannel.ROTATION, 0f, 30f,
            bones = listOf(BoneDelta(2, 60f, 0f, 0f, 0f))
        )
        fun solve(angle: Float, smart: Boolean): Float {
            val a = Bone(1, "A", NO_BONE, 0f, 0f, 0f, 50f, poseAngle = angle, smart = true, actions = listOf(act))
            val b = Bone(2, "B", NO_BONE, 200f, 0f, 0f, 50f)
            return Skeleton.solve(listOf(a, b), emptyList(), true, smart)[2]!!.angle
        }
        assertTrue(near(solve(15f, true), 30f))
        assertTrue(near(solve(60f, true), 60f))
        assertTrue(near(solve(-10f, true), 0f))
        assertTrue(near(solve(15f, false), 0f))
    }

    @Test
    fun gravarEAplicarAcao() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(50f, 0f), NO_BONE)
        val b = s.createBone(Offset(200f, 0f), Offset(250f, 0f), NO_BONE)
        assertNull(s.setSmart(a, true))
        assertNull(s.startAction(a, SmartChannel.ROTATION, 0f, 30f))
        // durante a gravação o Smart Bone está no valor final
        assertTrue(near(s.bones.first { it.id == a }.poseAngle, 30f, 0.01f))
        s.updateBone(b) { it.copy(poseAngle = 45f) }
        s.updateActive { it.copy(opacity = 0.2f) }
        assertNull(s.finishAction())

        val sb = s.bones.first { it.id == a }
        assertEquals(1, sb.actions.size)
        assertTrue(near(sb.actions[0].bones[0].dAngle, 45f, 0.01f))
        // o estado base volta ao que era
        assertTrue(near(s.bones.first { it.id == b }.poseAngle, 0f, 0.01f))
        assertTrue(near(s.layers[0].opacity, 1f, 0.001f))
        assertTrue(near(s.bones.first { it.id == a }.poseAngle, 0f, 0.01f))

        // a meio do percurso, metade do efeito
        s.updateBone(a) { it.copy(poseAngle = 15f) }
        s.posedView = true
        assertTrue(near(s.boneWorlds(true)[b]!!.angle, 22.5f))
        assertTrue(near(s.effectiveLayers()[0].opacity, 0.6f, 0.02f))

        // um só desfazer retira a ação (e o movimento do osso)
        s.undo()
        s.undo()
        assertEquals(0, s.bones.first { it.id == a }.actions.size)
    }

    @Test
    fun cancelarRepoeTudo() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(50f, 0f), NO_BONE)
        val b = s.createBone(Offset(200f, 0f), Offset(250f, 0f), NO_BONE)
        s.setSmart(a, true)
        s.startAction(a, SmartChannel.POS_X, 0f, 100f)
        s.updateBone(b) { it.copy(poseAngle = 80f) }
        s.cancelAction()
        assertNull(s.recording)
        assertTrue(near(s.bones.first { it.id == b }.poseAngle, 0f, 0.01f))
        assertTrue(near(s.bones.first { it.id == a }.poseX, 0f, 0.01f))
    }

    @Test
    fun limiteDe30SmartBones() {
        val s = DrawingState()
        val ids = ArrayList<Int>()
        for (i in 0 until 31) ids.add(s.createBone(Offset(i * 10f, 0f), Offset(i * 10f + 8f, 0f), NO_BONE))
        for (i in 0 until 30) assertNull(s.setSmart(ids[i], true))
        assertNotNull(s.setSmart(ids[30], true))
    }

    @Test
    fun acoesIdaEVolta() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(50f, 0f), NO_BONE)
        val act = SmartAction(
            3, "Sorriso", SmartChannel.POS_X, 0f, 100f,
            bones = listOf(BoneDelta(9, 10f, 0.1f, 1f, 2f)),
            meshes = listOf(MeshDelta(1, floatArrayOf(1f, 2f, 3f, 4f)))
        )
        s.updateBone(a) { it.copy(smart = true, actions = listOf(act)) }
        val d = ProjectCodec.decode(ProjectCodec.encode("S", s.snapshotDocument()))
        val b = d.doc.bones.first { it.id == a }
        assertTrue(b.smart)
        assertEquals(1, b.actions.size)
        assertEquals("Sorriso", b.actions[0].name)
        assertEquals(SmartChannel.POS_X, b.actions[0].channel)
        assertTrue(near(b.actions[0].bones[0].dX, 1f, 0.01f))
        assertEquals(4, b.actions[0].meshes[0].offsets.size)
    }
}
