package com.animstudio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animstudio.engine.DrawingState
import com.animstudio.rig.gotoFrame
import com.animstudio.rig.maxFrame
import kotlin.math.abs
import kotlinx.coroutines.delay

/** Fila de até 12 quadros com miniatura; tocar salta para o quadro. */
@Composable
internal fun FrameStrip(state: DrawingState) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val thumbs = remember { mutableStateMapOf<Int, ImageBitmap>() }
    val last = state.maxFrame.coerceAtLeast(0)
    val count = minOf(12, last + 1)
    val frames = List(count) { if (count == 1) 0 else it * last / (count - 1) }.distinct()
    val current = frames.minByOrNull { abs(it - state.frame) }

    LaunchedEffect(state.revision, state.playing, last) {
        if (!state.playing) {
            delay(500)
            frames.forEach { f ->
                thumbs[f] = frameMiniature(state, measurer, density, f)
                delay(60)
            }
        }
    }

    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        frames.forEach { f ->
            Column(
                Modifier
                    .width(64.dp)
                    .border(if (f == current) 2.dp else 1.dp, if (f == current) c.primary else c.outline)
                    .clickable {
                        state.playing = false
                        state.gotoFrame(f)
                    }
                    .padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val img = thumbs[f]
                if (img != null) Image(img, contentDescription = null, modifier = Modifier.width(60.dp))
                Text(f.toString(), fontSize = 10.sp)
            }
        }
    }
}
