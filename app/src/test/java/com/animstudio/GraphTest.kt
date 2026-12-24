package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.rig.AnimEval
import com.animstudio.rig.Animation
import com.animstudio.rig.AppMode
import com.animstudio.rig.Channel
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Ease
import com.animstudio.rig.Key
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.Track
import com.animstudio.rig.createBone
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphTest {
    private fun near(a: Float, b: Float, eps: Float = 0.6f) = abs(a - b) <= eps

    @Test
    fun curvaBezier() {
        val linear = listOf(Key(0, 0f, Ease.BEZIER, 0.25f, 0.25f, 0.75f, 0.75f), Key(10, 100f))
        assertTrue(near(AnimEval.value(linear, 5), 50f))
        val slow = listOf(Key(0, 0f, Ease.BEZIER, 0.42f, 0f, 1f, 1f), Key(10, 100f))
        assertTrue(AnimEval.value(slow, 5) < 40f)
    }

    @Test
    fun alcasSaoGuardadas() {
        val s = DrawingState()
        val keys = listOf(Key(0, 0f, Ease.BEZIER, 0.1f, 0.2f, 0.3f, 0.4f), Key(5, 1f))
        s.animation = Animation(listOf(Track(ChannelRef(1, Channel.X), keys)))
        val d = ProjectCodec.decode(ProjectCodec.encode("G", s.snapshotDocument()))
        val k = d.doc.animation.tracks[0].keys[0]
        assertTrue(near(k.x1, 0.1f, 0.01f))
        assertTrue(near(k.y2, 0.4f, 0.01f))
    }

    @Test
    fun quadroFantasmaNaoMudaOAtual() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        s.mode = AppMode.ANIMATE
        val keys = listOf(Key(0, 0f), Key(10, 100f))
        s.animation = Animation(listOf(Track(ChannelRef(a, Channel.ANGLE), keys)))
        s.revision += 1
        s.frame = 5
        assertTrue(near(s.posedBones()[0].poseAngle, 50f))
        s.ghostFrame = 10
        assertTrue(near(s.posedBones()[0].poseAngle, 100f))
        s.ghostFrame = null
        assertTrue(near(s.posedBones()[0].poseAngle, 50f))
    }
}
