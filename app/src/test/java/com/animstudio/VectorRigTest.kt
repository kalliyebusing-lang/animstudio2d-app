package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.engine.ShapeData
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Shapes
import com.animstudio.rig.Bone
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.PointOps
import com.animstudio.rig.PointDelta
import com.animstudio.rig.Skeleton
import com.animstudio.rig.SmartAction
import com.animstudio.rig.SmartChannel
import com.animstudio.rig.StyleDelta
import com.animstudio.rig.createBone
import com.animstudio.rig.createFaceController
import com.animstudio.rig.deformedElements
import com.animstudio.rig.finishAction
import com.animstudio.rig.ptAddAfter
import com.animstudio.rig.ptAuto
import com.animstudio.rig.ptDelete
import com.animstudio.rig.ptRegion
import com.animstudio.rig.ptSelectLayer
import com.animstudio.rig.startAction
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorRigTest {
    private fun near(a: Float, b: Float, eps: Float = 0.6f) = abs(a - b) <= eps

    private fun arm(): Triple<DrawingState, Int, Int> {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        val b = s.createBone(Offset(100f, 0f), Offset(200f, 0f), a)
        return Triple(s, a, b)
    }

    @Test
    fun bracoVetorialDobraNoMeio() {
        val (s, a, b) = arm()
        val nodes = (0 until 10).map { i ->
            PointOps.setWeight(Shapes.corner(Offset(20f * i, 0f)), if (i < 5) a else b, 1f)
        }
        s.addElement(ShapeData(nodes, false, ShapeStyle()))
        s.updateBone(b) { it.copy(poseAngle = 90f) }
        s.posedView = true
        val shape = s.deformedElements(s.layers[0])[0] as ShapeData
        assertTrue(near(shape.nodes[2].anchor.x, 40f))
        assertTrue(near(shape.nodes[2].anchor.y, 0f))
        assertTrue(near(shape.nodes[5].anchor.x, 100f))
        assertTrue(near(shape.nodes[5].anchor.y, 0f))
        assertTrue(near(shape.nodes[9].anchor.x, 100f))
        assertTrue(near(shape.nodes[9].anchor.y, 80f))
        // em repouso nada muda
        s.posedView = false
        val rest = s.deformedElements(s.layers[0])[0] as ShapeData
        assertTrue(near(rest.nodes[9].anchor.x, 180f))
    }

    @Test
    fun cotoveloFlexi50e50() {
        val (s, a, b) = arm()
        var elbow = Shapes.corner(Offset(150f, 0f))
        elbow = PointOps.setWeight(elbow, a, 0.5f)
        elbow = PointOps.setWeight(elbow, b, 0.5f)
        val sum = PointOps.weightOf(elbow, a) + PointOps.weightOf(elbow, b)
        assertTrue(near(sum, 1f, 0.01f))
        val other = PointOps.setWeight(Shapes.corner(Offset(0f, 0f)), a, 1f)
        s.addElement(ShapeData(listOf(other, elbow), false, ShapeStyle()))
        s.updateBone(b) { it.copy(poseAngle = 90f) }
        s.posedView = true
        val shape = s.deformedElements(s.layers[0])[0] as ShapeData
        // 0.5 * (150,0) + 0.5 * (100,50)
        assertTrue(near(shape.nodes[1].anchor.x, 125f))
        assertTrue(near(shape.nodes[1].anchor.y, 25f))
    }

    @Test
    fun regiaoEPesosAutomaticos() {
        val (s, a, _) = arm()
        val nodes = listOf(
            Shapes.corner(Offset(0f, 0f)),
            Shapes.corner(Offset(0f, 60f)),
            Shapes.corner(Offset(300f, 300f))
        )
        s.addElement(ShapeData(nodes, false, ShapeStyle()))
        s.regionRadius = 100f
        s.regionFalloff = 1f
        s.ptSelectLayer()
        assertEquals(3, s.ptSelection.size)
        assertNull(s.ptRegion(a))
        val sh = s.layers[0].elements[0] as ShapeData
        assertTrue(near(PointOps.weightOf(sh.nodes[0], a), 1f, 0.01f))
        assertTrue(near(PointOps.weightOf(sh.nodes[1], a), 0.4f, 0.02f))
        assertTrue(sh.nodes[2].infl == null)

        assertNull(s.ptAuto(true))
        val sh2 = s.layers[0].elements[0] as ShapeData
        for (n in sh2.nodes) {
            val inf = n.infl
            assertNotNull(inf)
            assertTrue(near(inf!!.ws.sum(), 1f, 0.01f))
        }
    }

    @Test
    fun editarPontosNoModoRig() {
        val s = DrawingState()
        val nodes = listOf(
            Shapes.corner(Offset(0f, 0f)),
            Shapes.corner(Offset(100f, 0f)),
            Shapes.corner(Offset(200f, 0f))
        )
        s.addElement(ShapeData(nodes, false, ShapeStyle()))
        s.ptSelectLayer()
        val uid = (s.layers[0].elements[0] as ShapeData).uid
        assertTrue(uid != 0)
        s.ptSelection = listOf(com.animstudio.rig.PtRef(uid, 0))
        assertNull(s.ptAddAfter())
        assertEquals(4, (s.layers[0].elements[0] as ShapeData).nodes.size)
        assertEquals(1, s.ptSelection[0].node)
        assertNull(s.ptDelete())
        assertEquals(3, (s.layers[0].elements[0] as ShapeData).nodes.size)
    }

    @Test
    fun smartBoneMoveOsPontosDaBoca() {
        val s = DrawingState()
        assertNull(s.createFaceController("Sorriso"))
        val ctrl = s.selectedBone
        val mouth = listOf(
            Shapes.corner(Offset(0f, 0f)),
            Shapes.corner(Offset(50f, 10f)),
            Shapes.corner(Offset(100f, 0f))
        )
        s.addElement(ShapeData(mouth, false, ShapeStyle(strokeWidth = 4f)))
        assertNull(s.startAction(ctrl, SmartChannel.POS_X, 0f, 100f))
        // sobe os cantos da boca durante a gravação e engrossa o contorno
        s.updateActive { l ->
            l.copy(
                elements = l.elements.map { e ->
                    if (e is ShapeData) {
                        e.copy(
                            nodes = e.nodes.mapIndexed { i, n ->
                                if (i == 1) {
                                    n.copy(
                                        anchor = n.anchor + Offset(0f, -20f),
                                        inHandle = n.inHandle + Offset(0f, -20f),
                                        outHandle = n.outHandle + Offset(0f, -20f)
                                    )
                                } else {
                                    n
                                }
                            },
                            style = e.style.copy(strokeWidth = 8f)
                        )
                    } else {
                        e
                    }
                }
            )
        }
        assertNull(s.finishAction())
        val act = s.bones.first { it.id == ctrl }.actions[0]
        assertEquals(1, act.points.size)
        assertEquals(1, act.styles.size)
        // base restaurada
        assertTrue(near((s.layers[0].elements[0] as ShapeData).nodes[1].anchor.y, 10f))
        // o controlador a meio faz metade
        s.updateBone(ctrl) { it.copy(poseX = 50f) }
        s.posedView = true
        val shape = s.deformedElements(s.layers[0])[0] as ShapeData
        assertTrue(near(shape.nodes[1].anchor.y, 0f))
        assertTrue(near(shape.style.strokeWidth, 6f, 0.05f))
    }

    @Test
    fun anguloIndependente() {
        val p = Bone(1, "P", NO_BONE, 0f, 0f, 0f, 100f, poseAngle = 90f)
        val c1 = Bone(2, "C", 1, 100f, 0f, 0f, 50f)
        val c2 = c1.copy(independent = true)
        val w1 = Skeleton.solve(listOf(p, c1), emptyList(), true)
        val w2 = Skeleton.solve(listOf(p, c2), emptyList(), true)
        assertTrue(near(w1[2]!!.angle, 90f))
        assertTrue(near(w2[2]!!.angle, 0f))
        assertTrue(near(w2[2]!!.y, 100f))
    }

    @Test
    fun vetorIdaEVolta() {
        val (s, a, b) = arm()
        val n0 = PointOps.setWeight(Shapes.corner(Offset(10f, 20f)), a, 0.7f)
        val n1 = PointOps.setWeight(n0, b, 0.3f)
        s.addElement(ShapeData(listOf(n1, Shapes.corner(Offset(50f, 50f))), false, ShapeStyle()))
        s.updateBone(a) {
            it.copy(
                shy = true, color = 3, group = "Braço", strength = 1.5f, independent = true, smart = true,
                actions = listOf(
                    SmartAction(
                        1, "x", SmartChannel.POS_X, 0f, 100f,
                        points = listOf(PointDelta(s.layers[0].id, 1, floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f))),
                        styles = listOf(StyleDelta(s.layers[0].id, 1, 2f, -0.5f, 123, 0))
                    )
                )
            )
        }
        val d = ProjectCodec.decode(ProjectCodec.encode("V", s.snapshotDocument()))
        val sh = d.doc.layers[0].elements[0] as ShapeData
        assertTrue(sh.uid != 0)
        assertTrue(near(PointOps.weightOf(sh.nodes[0], a), 0.7f, 0.01f))
        assertTrue(near(PointOps.weightOf(sh.nodes[0], b), 0.3f, 0.01f))
        assertTrue(sh.nodes[1].infl == null)
        val ba = d.doc.bones.first { it.id == a }
        assertTrue(ba.shy)
        assertEquals(3, ba.color)
        assertEquals("Braço", ba.group)
        assertTrue(near(ba.strength, 1.5f, 0.01f))
        assertTrue(ba.independent)
        assertEquals(1, ba.actions[0].points.size)
        assertEquals(6, ba.actions[0].points[0].offsets.size)
        assertEquals(123, ba.actions[0].styles[0].strokeTo)
    }
}
