package com.animstudio

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.animstudio.engine.BezierNode
import com.animstudio.engine.BucketFill
import com.animstudio.engine.DrawingState
import com.animstudio.engine.FillMode
import com.animstudio.engine.LayerType
import com.animstudio.engine.NO_PARENT
import com.animstudio.engine.ProjectCodec
import com.animstudio.engine.ProjectSettings
import com.animstudio.engine.ShapeData
import com.animstudio.engine.ShapeStyle
import com.animstudio.engine.Shapes
import com.animstudio.engine.StrokeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingStateTest {
    private fun stroke() = StrokeData(listOf(Offset(0f, 0f), Offset(1f, 1f)), Color.Black, 4f, false)

    @Test
    fun undoERedo() {
        val s = DrawingState()
        s.addElement(stroke())
        s.addElement(stroke())
        assertEquals(2, s.elements.size)
        s.undo()
        assertEquals(1, s.elements.size)
        assertTrue(s.canRedo)
        s.redo()
        assertEquals(2, s.elements.size)
        assertFalse(s.canRedo)
    }

    @Test
    fun novoElementoLimpaRefazer() {
        val s = DrawingState()
        s.addElement(stroke())
        s.undo()
        s.addElement(stroke())
        assertFalse(s.canRedo)
    }

    @Test
    fun formasTemOsNosCertos() {
        assertEquals(4, Shapes.ellipse(Offset(0f, 0f), Offset(10f, 20f)).size)
        assertEquals(4, Shapes.rect(Offset(0f, 0f), Offset(10f, 20f)).size)
        assertEquals(2, Shapes.line(Offset(0f, 0f), Offset(10f, 20f)).size)
        assertEquals(6, Shapes.polygon(Offset(0f, 0f), Offset(10f, 0f), 6).size)
        assertEquals(8, Shapes.star(Offset(0f, 0f), Offset(10f, 0f), 4).size)
    }

    @Test
    fun moverAncoraMoveAsAlcas() {
        val n = BezierNode(Offset(1f, 1f), Offset(0f, 1f), Offset(2f, 1f))
        val m = n.movedTo(Offset(5f, 5f))
        assertEquals(Offset(4f, 5f), m.inHandle)
        assertEquals(Offset(6f, 5f), m.outHandle)
    }

    @Test
    fun camadasAgruparEDesfazer() {
        val s = DrawingState()
        assertEquals(1, s.layers.size)
        assertTrue(s.addLayer(LayerType.VECTOR))
        assertEquals(2, s.layers.size)
        assertTrue(s.groupActive())
        assertEquals(3, s.layers.size)
        assertTrue(s.layers.any { it.parentId != NO_PARENT })
        s.undo()
        assertEquals(2, s.layers.size)
        assertTrue(s.layers.all { it.parentId == NO_PARENT })
    }

    @Test
    fun apagarTudoDeixaUmaCamada() {
        val s = DrawingState()
        s.addLayer(LayerType.VECTOR)
        repeat(5) { s.deleteActive() }
        assertEquals(1, s.layers.size)
    }

    @Test
    fun duplicarEMover() {
        val s = DrawingState()
        assertTrue(s.duplicateActive())
        assertEquals(2, s.layers.size)
        val ativo = s.activeId
        s.moveActive(false)
        assertEquals(ativo, s.layers[0].id)
    }

    @Test
    fun transformacaoInversa() {
        val s = DrawingState()
        assertEquals(Offset(3f, 4f), s.toActiveLocal(Offset(3f, 4f)))
        s.updateSettings(ProjectSettings(width = 10, height = 10))
        s.updateActive { it.copy(scale = 2f) }
        assertEquals(Offset(7.5f, 7.5f), s.toActiveLocal(Offset(10f, 10f)))
    }

    @Test
    fun projetoIdaEVolta() {
        val s = DrawingState()
        s.addElement(StrokeData(listOf(Offset(1f, 2f), Offset(3f, 4f)), Color.Red, 5f, false))
        s.addElement(ShapeData(Shapes.rect(Offset(0f, 0f), Offset(10f, 20f)), true, ShapeStyle()))
        s.addLayer(LayerType.TEXT, name = "Olá", text = "Olá")

        val json = ProjectCodec.encode("Teste", s.snapshotDocument())
        val d = ProjectCodec.decode(json)

        assertEquals("Teste", d.name)
        assertEquals(2, d.doc.layers.size)
        val tracos = d.doc.layers[0].elements
        assertEquals(2, tracos.size)
        assertEquals(Offset(3f, 4f), (tracos[0] as StrokeData).points[1])
        val forma = tracos[1] as ShapeData
        assertEquals(4, forma.nodes.size)
        assertTrue(forma.closed)
        assertEquals("Olá", d.doc.layers[1].text)

        val t = DrawingState()
        t.loadDocument(d.doc, emptyMap(), emptyMap(), d.name, true)
        assertEquals(2, t.layers.size)
        assertEquals("Teste", t.projectName)
        assertFalse(t.dirty)
        t.addElement(stroke())
        assertTrue(t.dirty)
    }

    @Test
    fun palcoIdaEVolta() {
        val s = DrawingState()
        s.updateSettings(ProjectSettings(width = 800, height = 600, background = Color.Black))
        val d = ProjectCodec.decode(ProjectCodec.encode("P", s.snapshotDocument()))
        assertEquals(800, d.doc.settings.width)
        assertEquals(600, d.doc.settings.height)
        assertEquals(Color.Black, d.doc.settings.background)
        val u = DrawingState()
        u.loadDocument(d.doc, emptyMap(), emptyMap(), d.name, true)
        assertEquals(800, u.settings.width)
    }

    @Test
    fun projetoAntigoVersao1AbreComPalcoVertical() {
        val json = """{"format":"animstudio","version":1,"name":"Velho","layers":[]}"""
        val d = ProjectCodec.decode(json)
        assertEquals("Velho", d.name)
        assertEquals(720, d.doc.settings.width)
        assertEquals(1280, d.doc.settings.height)
    }

    @Test
    fun editarPontosDeUmaForma() {
        val s = DrawingState()
        s.addElement(ShapeData(Shapes.rect(Offset(0f, 0f), Offset(10f, 10f)), true, ShapeStyle()))
        s.selected = 0
        s.selectedNode = 0
        s.addNodeAfterSelected()
        assertEquals(5, (s.elements[0] as ShapeData).nodes.size)
        assertEquals(1, s.selectedNode)
        s.removeSelectedNode()
        assertEquals(4, (s.elements[0] as ShapeData).nodes.size)
        s.selectedNode = 0
        s.smoothSelectedNode()
        val n0 = (s.elements[0] as ShapeData).nodes[0]
        assertTrue(n0.inHandle != n0.anchor)
        s.cornerSelectedNode()
        val n1 = (s.elements[0] as ShapeData).nodes[0]
        assertEquals(n1.anchor, n1.inHandle)
        s.toggleClosedSelected()
        assertFalse((s.elements[0] as ShapeData).closed)
    }

    @Test
    fun pincelIdaEVolta() {
        val s = DrawingState()
        s.addElement(StrokeData(listOf(Offset(0f, 0f), Offset(1f, 1f)), Color.Black, 4f, false, 2))
        val d = ProjectCodec.decode(ProjectCodec.encode("P", s.snapshotDocument()))
        assertEquals(2, (d.doc.layers[0].elements[0] as StrokeData).brush)
    }

    @Test
    fun baldeEncontraRegiaoEContorno() {
        val w = 8
        val h = 8
        val px = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        for (y in 0 until h) px[y * w + 4] = 0xFF000000.toInt()
        val mask = BucketFill.regionMask(px, w, h, 1, 1, 30)
        assertEquals(32, mask.count { it })

        val sq = BooleanArray(w * h)
        for (y in 1..6) for (x in 1..6) sq[y * w + x] = true
        val poly = BucketFill.simplify(BucketFill.traceContour(sq, w, h), 0.5f)
        assertEquals(4, poly.size)
        assertTrue(poly.contains(Offset(1f, 1f)))
        assertTrue(poly.contains(Offset(7f, 7f)))
    }

    @Test
    fun baldeDevolvePoligonoParaAreaFechada() {
        val w = 12
        val h = 12
        val px = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        for (i in 3..8) {
            px[3 * w + i] = 0xFF000000.toInt()
            px[8 * w + i] = 0xFF000000.toInt()
            px[i * w + 3] = 0xFF000000.toInt()
            px[i * w + 8] = 0xFF000000.toInt()
        }
        val poly = BucketFill.regionPolygon(px, w, h, 5, 5)
        assertTrue(poly != null && poly.size >= 4)
    }

    @Test
    fun baldePintaFormaFechadaEInsereNoFundo() {
        val s = DrawingState()
        s.addElement(StrokeData(listOf(Offset(0f, 0f), Offset(1f, 1f)), Color.Black, 2f, false))
        s.addElementAtBottom(ShapeData(Shapes.rect(Offset(0f, 0f), Offset(5f, 5f)), true, ShapeStyle()))
        assertTrue(s.elements[0] is ShapeData)
        s.setShapeFill(0, FillMode.SOLID, Color.Red, Color.Blue)
        assertEquals(Color.Red, (s.elements[0] as ShapeData).style.fillColor)
    }
}
