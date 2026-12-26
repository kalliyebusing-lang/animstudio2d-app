package com.animstudio

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.ProjectCodec
import com.animstudio.rig.Animation
import com.animstudio.rig.AppMode
import com.animstudio.rig.Channel
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Key
import com.animstudio.rig.NO_BONE
import com.animstudio.rig.Track
import com.animstudio.rig.applyPose
import com.animstudio.rig.capturePose
import com.animstudio.rig.createBone
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseTest {
    private fun near(a: Float, b: Float) = abs(a - b) <= 0.5f

    @Test
    fun aplicarCriaChaveSemApagarAsOutras() {
        val s = DrawingState()
        val a = s.createBone(Offset(0f, 0f), Offset(100f, 0f), NO_BONE)
        s.updateBone(a) { it.copy(poseAngle = 45f) }
        assertNull(s.capturePose("Acenar", "Custom"))
        s.updateBone(a) { it.copy(poseAngle = 0f) }

        s.mode = AppMode.ANIMATE
        s.posedView = true
        val ref = ChannelRef(a, Channel.ANGLE)
        s.animation = Animation(listOf(Track(ref, listOf(Key(0, 0f), Key(40, 10f)))))
        s.revision += 1
        s.frame = 20
        s.applyPose(s.poses[0])
        assertEquals(3, s.animation.tracks.first { it.ref == ref }.keys.size)
        assertTrue(near(s.posedBones()[0].poseAngle, 45f))

        val d = ProjectCodec.decode(ProjectCodec.encode("P", s.snapshotDocument()))
        assertEquals("Acenar", d.doc.poses[0].name)
        assertEquals(4, d.doc.poses[0].thumb.size)
    }
}
