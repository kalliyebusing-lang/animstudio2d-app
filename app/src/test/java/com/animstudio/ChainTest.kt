package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.engine.ShapeData
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Shapes
import com.animstudio.rig.BendyOps
import com.animstudio.rig.ChainOps
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.addBoneToChain
import com.animstudio.rig.bindChain
import com.animstudio.rig.chainBones
import com.animstudio.rig.deformedElements
import com.animstudio.rig.finishChain
import com.animstudio.rig.subdivideActiveLayer
import com.animstudio.rig.updateChainBones
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChainTest {
    private fun near(a: Float, b: Float, eps: Float = 0.6f) = abs(a - b) <= eps

    private fun mole(): DrawingState {
        val s = DrawingState()
        s.chainPoints = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(200f, 0f), Offset(300f, 0f))
        s.finishChain()
        return s
    }

    @Test
    fun cadeiaLigadaEmSequencia() {
        val s = mole()
        val chain = s.chainBones(1)
        assertEquals(3, chain.size)
        assertEquals(NO_BONE, chain[0].parentId)
        assertEquals(chain[0].id, chain[1].parentId)
        assertEquals(chain[1].id, chain[2].parentId)
        val w = s.boneWorlds(false)
        assertTrue(near(w[chain[1].id]!!.x, w[chain[0].id]!!.tx))
        assertTrue(near(w[chain[2].id]!!.x, w[chain[1].id]!!.tx))
    }

    @Test
    fun pesosPorDistanciaComFalloff() {
        val ids = listOf(1, 2, 3)
        val seg = listOf(
            floatArrayOf(0f, 0f, 100f, 0f),
            floatArrayOf(100f, 0f, 200f, 0f),
            floatArrayOf(200f, 0f, 300f, 0f)
        )
        val str = listOf(1f, 1f, 1f)
        val hard = ChainOps.weights4(50f, 5f, ids, seg, str, ChainOps.power(0f))
        assertEquals(1, hard.first[0])
        assertTrue(hard.second[0] > 0.99f)
        assertTrue(near(hard.second.sum(), 1f, 0.01f))
        val soft = ChainOps.weights4(150f, 40f, ids, seg, str, ChainOps.power(1f))
        assertTrue(near(soft.second.sum(), 1f, 0.01f))
        assertTrue(soft.second[0] < 0.9f)
    }

    @Test
    fun bendyCurvaSemPartirAArticulacao() {
        val s = mole()
        val chain = s.chainBones(1)
        s.updateChainBones(1, false) { it.copy(bendyOn = true, bendy = 1f) }
        s.updateBone(chain[1].id) { it.copy(poseAngle = 60f) }
        val rest = s.boneWorlds(false)
        val posed = s.boneWorlds(true)
        val m1 = BendyOps.boneMap(s, chain[0].id, rest, posed)!!
        val m2 = BendyOps.boneMap(s, chain[1].id, rest, posed)!!
        // a ponta do osso 1 coincide com o início do osso 2
        assertTrue((m1.map(Offset(100f, 0f)) - m2.map(Offset(100f, 0f))).getDistance() < 0.5f)
        // o osso 2 curva: o ponto médio sai da corda
        val pw = posed[chain[1].id]!!
        val chordMid = Offset((pw.x + pw.tx) / 2f, (pw.y + pw.ty) / 2f)
        assertTrue((m2.map(Offset(150f, 0f)) - chordMid).getDistance() > 1f)

        // com Bendy a 0 o osso fica reto
        s.updateChainBones(1, false) { it.copy(bendy = 0f) }
        val posed0 = s.boneWorlds(true)
        val m2b = BendyOps.boneMap(s, chain[1].id, s.boneWorlds(false), posed0)!!
        val pw0 = posed0[chain[1].id]!!
        val chordMid0 = Offset((pw0.x + pw0.tx) / 2f, (pw0.y + pw0.ty) / 2f)
        assertTrue((m2b.map(Offset(150f, 0f)) - chordMid0).getDistance() < 0.5f)
    }

    @Test
    fun emRepousoOBendyNaoMudaNada() {
        val s = mole()
        s.updateChainBones(1, false) { it.copy(bendyOn = true, bendy = 1f) }
        val rest = s.boneWorlds(false)
        val m = BendyOps.boneMap(s, s.chainBones(1)[1].id, rest, s.boneWorlds(false))!!
        val p = Offset(140f, 12f)
        assertTrue((m.map(p) - p).getDistance() < 0.5f)
    }

    @Test
    fun squashAfinaAoEsticar() {
        val s = mole()
        val chain = s.chainBones(1)
        s.updateChainBones(1, false) { it.copy(squashOn = true, squash = 1f) }
        s.updateBone(chain[1].id) { it.copy(poseScale = 2f) }
        val rest = s.boneWorlds(false)
        val m = BendyOps.boneMap(s, chain[1].id, rest, s.boneWorlds(true))!!
        val r = m.map(Offset(150f, 10f))
        assertTrue(near(r.x, 200f))
        assertTrue(near(r.y, 5f))
    }

    @Test
    fun cobraDeformaPeloBone3() {
        val s = mole()
        s.addElement(ShapeData(Shapes.rect(Offset(0f, -10f), Offset(300f, 10f)), true, ShapeStyle()))
        assertNull(s.subdivideActiveLayer())
        assertNull(s.subdivideActiveLayer())
        assertEquals(16, (s.layers[0].elements[0] as ShapeData).nodes.size)
        assertNull(s.bindChain(1, s.layers[0].id))
        val before = s.layers[0].elements[0] as ShapeData
        for (n in before.nodes) {
            val inf = n.infl
            assertNotNull(inf)
            assertTrue(near(inf!!.ws.sum(), 1f, 0.01f))
        }
        val bone3 = s.chainBones(1)[2]
        s.updateBone(bone3.id) { it.copy(poseAngle = -60f) }
        s.posedView = true
        val after = s.deformedElements(s.layers[0])[0] as ShapeData
        for (i in before.nodes.indices) {
            val d = (after.nodes[i].anchor - before.nodes[i].anchor).getDistance()
            if (before.nodes[i].anchor.x <= 5f) assertTrue(d < 3f)
            if (before.nodes[i].anchor.x >= 295f) assertTrue(d > 20f)
        }
    }

    @Test
    fun limitesDeOssosEPontos() {
        val s = mole()
        val nodes = (0 until 501).map { Shapes.corner(Offset(it.toFloat(), 0f)) }
        s.addElement(ShapeData(nodes, false, ShapeStyle()))
        assertNotNull(s.bindChain(1, s.layers[0].id))
        assertTrue((s.layers[0].elements[0] as ShapeData).nodes.all { it.infl == null })
        repeat(5) { assertNull(s.addBoneToChain(1)) }
        assertEquals(8, s.chainBones(1).size)
        assertNotNull(s.addBoneToChain(1))
    }

    @Test
    fun cadeiaIdaEVolta() {
        val s = mole()
        s.updateChainBones(1, false) {
            it.copy(bendyOn = true, bendy = 0.8f, squashOn = true, squash = 0.4f, falloff = 0.7f)
        }
        val d = ProjectCodec.decode(ProjectCodec.encode("C", s.snapshotDocument()))
        val b = d.doc.bones.filter { it.chainId == 1 }
        assertEquals(3, b.size)
        assertTrue(b[0].bendyOn)
        assertTrue(near(b[0].bendy, 0.8f, 0.01f))
        assertTrue(b[0].squashOn)
        assertTrue(near(b[0].squash, 0.4f, 0.01f))
        assertTrue(near(b[0].falloff, 0.7f, 0.01f))
    }
}
