package com.animstudio.rig

import com.animstudio.engine.DrawingState
import com.animstudio.engine.Layer
import kotlin.math.max

val DrawingState.maxFrame: Int
    get() = max(0, settings.durationFrames - 1)

fun DrawingState.gotoFrame(f: Int) {
    val n = f.coerceIn(0, maxFrame)
    if (n != frame) {
        overrides = emptyMap()
        frame = n
    }
}

fun DrawingState.animatedLayers(): List<Layer> {
    if (mode != AppMode.ANIMATE) return layers
    val a = animation
    val f = evalFrame
    val o = if (ghostFrame == null) overrides else emptyMap()
    return layers.map { AnimEval.applyLayer(it, a, f, o) }
}

/** Escrita de pose pelos gestos: no modo ANIMAR vai para as chaves (ou fica temporária). */
fun DrawingState.writePose(i: Int, nb: Bone, channels: List<Channel>) {
    if (mode != AppMode.ANIMATE) {
        bones[i] = nb
        revision += 1
        return
    }
    for (c in channels) {
        val ref = ChannelRef(nb.id, c)
        val v = AnimEval.read(nb, c)
        if (autoKey) {
            animation = AnimEval.set(animation, ref, frame, v, AnimEval.read(bones[i], c))
            overrides = overrides - ref
        } else {
            overrides = overrides + (ref to v)
        }
    }
    revision += 1
}

fun DrawingState.baseValue(ref: ChannelRef): Float {
    return if (ref.channel.isBone) {
        bones.firstOrNull { it.id == ref.id }?.let { AnimEval.read(it, ref.channel) } ?: 0f
    } else {
        layers.firstOrNull { it.id == ref.id }?.let { AnimEval.read(it, ref.channel) } ?: 0f
    }
}

fun DrawingState.currentValue(ref: ChannelRef): Float {
    return if (ref.channel.isBone) {
        posedBones().firstOrNull { it.id == ref.id }?.let { AnimEval.read(it, ref.channel) } ?: 0f
    } else {
        animatedLayers().firstOrNull { it.id == ref.id }?.let { AnimEval.read(it, ref.channel) } ?: 0f
    }
}

/** Alteração por slider ou botão. */
fun DrawingState.setValue(ref: ChannelRef, v: Float) {
    if (autoKey) {
        val base = baseValue(ref)
        editAnimation(true) { AnimEval.set(it, ref, frame, v, base) }
    } else {
        overrides = overrides + (ref to v)
        revision += 1
    }
}

/** Grava no quadro atual os valores visíveis de um osso ou de uma camada. */
fun DrawingState.keyNow(isBone: Boolean, id: Int) {
    val channels = Channel.entries.filter { it.isBone == isBone && it != Channel.BENDY } +
        (if (isBone && bones.any { it.id == id && it.chainId != 0 }) listOf(Channel.BENDY) else emptyList())
    val values = channels.map { c ->
        val ref = ChannelRef(id, c)
        Triple(ref, currentValue(ref), baseValue(ref))
    }
    editAnimation(false) { start ->
        var a = start
        for ((ref, v, b) in values) a = AnimEval.set(a, ref, frame, v, b)
        a
    }
    overrides = overrides.filterKeys { !(it.id == id && it.channel.isBone == isBone) }
}
