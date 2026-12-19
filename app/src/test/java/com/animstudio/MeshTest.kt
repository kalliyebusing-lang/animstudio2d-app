package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.rig.MeshData
import com.animstudio.rig.MeshOps
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.WeightSeg
import com.animstudio.rig.createBone
import com.animstudio.rig.meshVertices
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshTest {
    private fun near(a: Float, b: Float, eps: Float = 0.6f) = abs(a - b) <= eps

    @Test
    fun grelhaELimite() {
        val m = MeshOps.grid(8, 8, 0f, 0f, 100f, 100f)
        assertEquals(81, m.vertexCount)
        assertTrue(near(m.rest[2 * 80], 100f))
        assertTrue(MeshOps.vertexCount(30, 30) <= MeshOps.MAX_VERTICES)
        assertTrue(MeshOps.vertexCount(31, 31) > MeshOps.MAX_VERTICES)
    }

    @Test
    fun pesosSaoNormalizados() {
        val ids = IntArray(4) { -1 }
        val ws = FloatArray(4)
        MeshOps.setWeight(ids, ws, 0, 1, 0.6f)
        MeshOps.setWeight(ids, ws, 0, 2, 0.3f)
        assertTrue(near(ws.sum(), 1f, 0.01f))
        var w1 = 0f
        for (k in 0 until 4) if (ids[k] == 1) w1 = ws[k]
        assertTrue(near(w1, 0.7f, 0.01f))
        // peso total a outro osso limpa os restantes
        MeshOps.setWeight(ids, ws, 0, 3, 1f)
        assertEquals(1, ids.count { it >= 0 })
        // máximo de 4 ossos por vértice: o mais fraco é substituído
        val ids2 = IntArray(4) { -1 }
        val ws2 = FloatArray(4)
        for (b in 1..4) MeshOps.setWeight(ids2, ws2, 0, b, 0.25f)
        MeshOps.setWeight(ids2, ws2, 0, 5, 0.9f)
        assertTrue(ids2.contains(5))
        assertTrue(near(ws2.sum(), 1f, 0.01f))
    }

    @Test
    fun pintarAumentaOPesoSemAlterarOOriginal() {
        val m = MeshOps.grid(2, 2, 0f, 0f, 100f, 100f)
        val n = MeshOps.paint(m, m.rest, 0f, 0f, 30f, 7, 0.5f, false)
        assertTrue(MeshOps.weightOf(n, 0, 7) > 0.4f)
        assertEquals(0f, MeshOps.weightOf(n, 8, 7), 0.0001f)
        assertEquals(0f, MeshOps.weightOf(m, 0, 7), 0.0001f)
    }

    @Test
    fun autoPesos() {
        val m = MeshOps.grid(2, 1, 0f, 0f, 200f, 10f)
        val segs = listOf(WeightSeg(1, 0f, 0f, 50f, 0f), WeightSeg(2, 150f, 0f, 200f, 0f))
        val r = MeshOps.autoWeights(m, m.rest, segs, false)
        assertEquals(1f, MeshOps.weightOf(r, 0, 1), 0.001f)
        assertEquals(1f, MeshOps.weightOf(r, 2, 2), 0.001f)
        val s = MeshOps.autoWeights(m, m.rest, segs, true)
        assertTrue(near(MeshOps.weightOf(s, 1, 1), 0.5f, 0.02f))
        assertTrue(near(MeshOps.weightOf(s, 1, 2), 0.5f, 0.02f))
    }

    @Test
    fun deformacaoPorOsso() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        val base = MeshOps.grid(1, 1, 0f, 0f, 100f, 100f)
        val ids = base.boneIds.copyOf()
        val ws = base.weights.copyOf()
        for (v in 0 until 4) MeshOps.setWeight(ids, ws, v, a, 1f)
        val mesh = MeshData(1, 1, base.rest, ids, ws)
        s.layers[0] = s.layers[0].copy(mesh = mesh)
        s.updateBone(a) { it.copy(poseAngle = 90f) }
        s.posedView = true
        val v = s.meshVertices(s.layers[0], mesh)
        // vértice 0 = (0,0) fica; vértice 1 = (100,0) roda para (0,100)
        assertTrue(near(v[0], 0f))
        assertTrue(near(v[1], 0f))
        assertTrue(near(v[2], 0f))
        assertTrue(near(v[3], 100f))
        // em repouso nada muda
        s.posedView = false
        val r = s.meshVertices(s.layers[0], mesh)
        assertTrue(near(r[2], 100f))
    }

    @Test
    fun removerOssoELimparPesos() {
        val m = MeshOps.grid(1, 1, 0f, 0f, 10f, 10f)
        val ids = m.boneIds.copyOf()
        val ws = m.weights.copyOf()
        MeshOps.setWeight(ids, ws, 0, 4, 1f)
        val withW = MeshData(1, 1, m.rest, ids, ws)
        val cleaned = MeshOps.removeBone(withW, 4)
        assertEquals(0f, MeshOps.weightOf(cleaned, 0, 4), 0.0001f)
    }

    @Test
    fun malhaIdaEVolta() {
        val s = DrawingState()
        val base = MeshOps.grid(2, 2, 0f, 0f, 90f, 90f)
        val ids = base.boneIds.copyOf()
        val ws = base.weights.copyOf()
        MeshOps.setWeight(ids, ws, 0, 1, 0.75f)
        s.layers[0] = s.layers[0].copy(mesh = MeshData(2, 2, base.rest, ids, ws))
        val d = ProjectCodec.decode(ProjectCodec.encode("M", s.snapshotDocument()))
        val m = d.doc.layers[0].mesh
        assertNotNull(m)
        assertEquals(2, m!!.cols)
        assertTrue(near(MeshOps.weightOf(m, 0, 1), 0.75f, 0.01f))
        assertTrue(near(m.rest[2 * 8], 90f))
    }
}
