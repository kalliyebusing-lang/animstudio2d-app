package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.rig.AnimEval
import com.animstudio.rig.Animation
import com.animstudio.rig.AppMode
import com.animstudio.rig.Cell
import com.animstudio.rig.Channel
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Ease
import com.animstudio.rig.Key
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.createBone
import com.animstudio.rig.poseRotateBone
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimTest {
    private fun near(a: Float, b: Float, eps: Float = 0.5f) = abs(a - b) <= eps

    @Test
    fun interpolacao() {
        val keys = listOf(Key(0, 0f), Key(10, 100f))
        assertTrue(near(AnimEval.value(keys, 5), 50f))
        assertTrue(near(AnimEval.value(listOf(Key(0, 0f, Ease.STEP), Key(10, 100f)), 9), 0f))
        for (e in Ease.entries) {
            if (e != Ease.STEP) assertTrue(near(AnimEval.ease(e, 1f), 1f, 0.01f))
        }
    }

    @Test
    fun chavesMoverECopiar() {
        val ref = ChannelRef(1, Channel.X)
        val a = AnimEval.set(Animation(), ref, 10, 50f, 0f)
        assertEquals(2, a.tracks[0].keys.size)
        val cells = setOf(Cell(true, 1, 10))
        val moved = AnimEval.move(a, cells, 2, 100)
        assertEquals(12, moved.tracks[0].keys[1].frame)
        val pasted = AnimEval.paste(a, AnimEval.copyKeys(a, cells), 20, 100)
        assertEquals(3, pasted.tracks[0].keys.size)
        assertEquals(1, AnimEval.remove(a, cells).tracks[0].keys.size)
    }

    @Test
    fun poseNoModoAnimarCriaChaves() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        s.mode = AppMode.ANIMATE
        s.posedView = true
        s.frame = 12
        s.beginEdit()
        s.poseRotateBone(a, Offset(0f, 100f))
        assertTrue(near(s.bones[0].poseAngle, 0f))
        assertTrue(near(s.posedBones()[0].poseAngle, 90f))
        s.frame = 6
        assertTrue(near(s.posedBones()[0].poseAngle, 45f))
        assertTrue(near(s.boneWorlds(true)[a]!!.angle, 45f))

        val d = ProjectCodec.decode(ProjectCodec.encode("A", s.snapshotDocument()))
        assertEquals(1, d.doc.animation.tracks.size)
        assertEquals(2, d.doc.animation.tracks[0].keys.size)

        s.undo()
        assertTrue(s.animation.tracks.isEmpty())
    }
}
