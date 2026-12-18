package com.animstudio

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.rig.Bone
import com.animstudio.rig.Fabrik
import com.animstudio.rig.IkChain
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.Skeleton
import com.animstudio.rig.addChildBone
import com.animstudio.rig.addIk
import com.animstudio.rig.addPin
import com.animstudio.rig.bindActiveLayer
import com.animstudio.rig.createBone
import com.animstudio.rig.deleteBone
import com.animstudio.rig.reparentBone
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RigTest {
    private fun near(a: Float, b: Float, eps: Float = 0.6f) = abs(a - b) <= eps

    @Test
    fun fabrikAlcancaOAlvo() {
        val joints = arrayOf(Offset(0f, 0f), Offset(100f, 0f), Offset(200f, 0f))
        val out = Fabrik.solve(joints, floatArrayOf(100f, 100f), Offset(100f, 100f))
        assertTrue((out[2] - Offset(100f, 100f)).getDistance() < 0.6f)
        assertTrue(near((out[1] - out[0]).getDistance(), 100f))
        assertTrue(near((out[2] - out[1]).getDistance(), 100f))
    }

    @Test
    fun fkEmCascata() {
        val a = Bone(1, "A", NO_BONE, 0f, 0f, 0f, 100f, poseAngle = 90f)
        val b = Bone(2, "B", 1, 100f, 0f, 0f, 50f)
        val w = Skeleton.solve(listOf(a, b), emptyList(), true)
        val wb = w[2]!!
        assertTrue(near(wb.x, 0f))
        assertTrue(near(wb.y, 100f))
        assertTrue(near(wb.ty, 150f))
        // em repouso o pai não afeta o filho
        val r = Skeleton.solve(listOf(a, b), emptyList(), false)
        assertTrue(near(r[2]!!.x, 100f))
    }

    @Test
    fun limiteDeRotacao() {
        val a = Bone(1, "A", NO_BONE, 0f, 0f, 0f, 100f, poseAngle = 120f, limitRot = true, minRot = -45f, maxRot = 45f)
        val w = Skeleton.solve(listOf(a), emptyList(), true)
        assertTrue(near(w[1]!!.angle, 45f))
    }

    @Test
    fun ikBlendEPin() {
        val a = Bone(1, "A", NO_BONE, 0f, 0f, 0f, 100f)
        val b = Bone(2, "B", 1, 100f, 0f, 0f, 100f)
        val t = Bone(3, "T", NO_BONE, 100f, 100f, 0f, 10f, control = true)
        val chain = IkChain(1, 2, 2, targetBoneId = 3)
        val full = Skeleton.solve(listOf(a, b, t), listOf(chain), true)
        assertTrue((Offset(full[2]!!.tx, full[2]!!.ty) - Offset(100f, 100f)).getDistance() < 1f)
        val fk = Skeleton.solve(listOf(a, b, t), listOf(chain.copy(blend = 0f)), true)
        assertTrue(near(fk[2]!!.tx, 200f))

        // pin: o corpo mexe e a ponta fica no ponto
        val moved = a.copy(poseX = 20f)
        val pin = IkChain(2, 2, 2, pinned = true, pinX = 100f, pinY = 100f)
        val p = Skeleton.solve(listOf(moved, b), listOf(pin), true)
        assertTrue((Offset(p[2]!!.tx, p[2]!!.ty) - Offset(100f, 100f)).getDistance() < 1f)
    }

    @Test
    fun alvoOlhar() {
        val a = Bone(1, "A", NO_BONE, 0f, 0f, 0f, 100f, aimTargetId = 2)
        val t = Bone(2, "T", NO_BONE, 0f, 200f, 0f, 10f, control = true)
        val w = Skeleton.solve(listOf(a, t), emptyList(), true)
        assertTrue(near(w[1]!!.angle, 90f))
    }

    @Test
    fun criarFilhoMoverPaiEEliminar() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        val b = s.addChildBone(a)
        assertTrue(b > 0)
        assertTrue(near(s.boneWorlds(false)[b]!!.x, 100f))
        s.updateBone(a) { it.copy(poseAngle = 90f) }
        assertTrue(near(s.boneWorlds(true)[b]!!.y, 100f))
        // mudar pai mantém a posição de repouso
        assertTrue(s.reparentBone(b, NO_BONE))
        assertEquals(NO_BONE, s.bones.first { it.id == b }.parentId)
        assertTrue(near(s.boneWorlds(false)[b]!!.x, 100f))
        s.deleteBone(a)
        assertEquals(1, s.bones.size)
        s.undo()
        assertEquals(2, s.bones.size)
    }

    @Test
    fun ikPinELigacaoDeCamada() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        val b = s.addChildBone(a)
        s.updateBone(b) { it.copy(length = 100f) }
        assertNull(s.addIk(b, 2))
        assertEquals(3, s.bones.size)
        assertEquals(1, s.ikChains.size)
        val target = s.ikChains[0].targetBoneId
        s.updateBone(target) { it.copy(poseX = -100f, poseY = 100f) }
        val tip = s.boneWorlds(true)[b]!!
        assertTrue((Offset(tip.tx, tip.ty) - Offset(100f, 100f)).getDistance() < 1.5f)

        // não se cria outro IK/pin no mesmo osso
        assertTrue(s.addPin(b, 2) != null)

        // camada ligada ao osso segue a pose e desliga-se ao eliminar o osso
        assertNull(s.bindActiveLayer(a))
        assertEquals(a, s.layers[0].boundBoneId)
        s.posedView = true
        s.updateBone(a) { it.copy(poseAngle = 90f) }
        val d = s.boneDelta(s.layers[0])
        assertTrue(d != null && near(d.angle, 90f))
        s.deleteBone(a)
        assertEquals(NO_BONE, s.layers[0].boundBoneId)
    }

    @Test
    fun rigIdaEVolta() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        s.addChildBone(a)
        s.updateBone(a) { it.copy(limitRot = true, minRot = -30f, maxRot = 60f, poseAngle = 20f) }
        s.bindActiveLayer(a)
        val d = ProjectCodec.decode(ProjectCodec.encode("R", s.snapshotDocument()))
        assertEquals(2, d.doc.bones.size)
        val ba = d.doc.bones.first { it.id == a }
        assertTrue(ba.limitRot)
        assertTrue(near(ba.maxRot, 60f))
        assertTrue(near(ba.poseAngle, 20f))
        assertEquals(a, d.doc.layers[0].boundBoneId)
        val t = DrawingState()
        t.loadDocument(d.doc, emptyMap(), emptyMap(), d.name, true)
        assertEquals(2, t.bones.size)
        assertEquals(Color.Black, t.layers[0].textColor)
    }
}
