package com.animstudio.rig

import com.animstudio.engine.Layer
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

enum class Channel(val isBone: Boolean) {
    ANGLE(true), X(true), Y(true), SCALE(true), BENDY(true),
    TX(false), TY(false), LSCALE(false), ROTATION(false), OPACITY(false), VISIBLE(false)
}

enum class Ease(val label: String) {
    LINEAR("Linear"), EASE_IN("Ease in"), EASE_OUT("Ease out"), EASE_IN_OUT("Ease in-out"),
    STEP("Step"), BOUNCE("Bounce"), ELASTIC("Elastic"), BEZIER("Bezier")
}

data class ChannelRef(val id: Int, val channel: Channel)

/** Célula do dope sheet: um osso ou camada num quadro. */
data class Cell(val isBone: Boolean, val id: Int, val frame: Int)

data class Key(
    val frame: Int,
    val value: Float,
    val ease: Ease = Ease.LINEAR,
    val x1: Float = 0.42f,
    val y1: Float = 0f,
    val x2: Float = 0.58f,
    val y2: Float = 1f
)

data class Track(val ref: ChannelRef, val keys: List<Key>)

data class Animation(
    val tracks: List<Track> = emptyList(),
    val loop: Boolean = true,
    val loopStart: Int = 0,
    val loopEnd: Int = -1
) {
    fun without(isBone: Boolean, id: Int): Animation =
        copy(tracks = tracks.filterNot { it.ref.channel.isBone == isBone && it.ref.id == id })
}

object AnimEval {
    private fun bounce(t: Float): Float {
        val n = 7.5625f
        val d = 2.75f
        return when {
            t < 1f / d -> n * t * t
            t < 2f / d -> {
                val x = t - 1.5f / d
                n * x * x + 0.75f
            }
            t < 2.5f / d -> {
                val x = t - 2.25f / d
                n * x * x + 0.9375f
            }
            else -> {
                val x = t - 2.625f / d
                n * x * x + 0.984375f
            }
        }
    }

    fun ease(e: Ease, t: Float): Float = when (e) {
        Ease.LINEAR -> t
        Ease.EASE_IN -> t * t
        Ease.EASE_OUT -> 1f - (1f - t) * (1f - t)
        Ease.EASE_IN_OUT -> if (t < 0.5f) 2f * t * t else 1f - 2f * (1f - t) * (1f - t)
        Ease.STEP -> 0f
        Ease.BEZIER -> t
        Ease.BOUNCE -> bounce(t)
        Ease.ELASTIC ->
            if (t <= 0f) 0f
            else if (t >= 1f) 1f
            else (2.0.pow(-10.0 * t) * sin((t * 10.0 - 0.75) * (2.0 * PI / 3.0))).toFloat() + 1f
    }

    private fun cubic(a: Float, b: Float, u: Float): Float {
        val o = 1f - u
        return 3f * o * o * u * a + 3f * o * u * u * b + u * u * u
    }

    /** Curva Bezier entre (0,0) e (1,1), como nas curvas de tempo. */
    fun bezier(k: Key, t: Float): Float {
        var lo = 0f
        var hi = 1f
        for (i in 0 until 24) {
            val m = (lo + hi) / 2f
            if (cubic(k.x1, k.x2, m) < t) lo = m else hi = m
        }
        return cubic(k.y1, k.y2, (lo + hi) / 2f)
    }

    fun value(keys: List<Key>, frame: Int): Float {
        if (keys.isEmpty()) return 0f
        if (frame <= keys.first().frame) return keys.first().value
        if (frame >= keys.last().frame) return keys.last().value
        var i = 0
        while (i < keys.size - 2 && keys[i + 1].frame <= frame) i++
        val a = keys[i]
        val b = keys[i + 1]
        val t = (frame - a.frame).toFloat() / (b.frame - a.frame)
        val s = if (a.ease == Ease.BEZIER) bezier(a, t) else ease(a.ease, t)
        return a.value + (b.value - a.value) * s
    }

    /** Cria ou atualiza uma chave. Na primeira chave de um canal guarda também o valor base no quadro 0. */
    fun set(a: Animation, ref: ChannelRef, frame: Int, value: Float, base: Float): Animation {
        val old = a.tracks.firstOrNull { it.ref == ref }?.keys ?: emptyList()
        val def = if (ref.channel == Channel.VISIBLE) Ease.STEP else Ease.LINEAR
        var v = value
        if (ref.channel == Channel.ANGLE) {
            val prev = if (old.isEmpty()) base else value(old, frame)
            v = prev + Skeleton.normAngle(value - prev)
        }
        val keys = old.filter { it.frame != frame }.toMutableList()
        if (old.isEmpty() && frame > 0) keys.add(Key(0, base, def))
        val prevKey = old.firstOrNull { it.frame == frame }
        keys.add(prevKey?.copy(value = v) ?: Key(frame, v, def))
        keys.sortBy { it.frame }
        return a.copy(tracks = a.tracks.filter { it.ref != ref } + Track(ref, keys))
    }

    fun read(b: Bone, c: Channel): Float = when (c) {
        Channel.ANGLE -> b.poseAngle
        Channel.X -> b.poseX
        Channel.Y -> b.poseY
        Channel.SCALE -> b.poseScale
        Channel.BENDY -> b.bendy
        else -> 0f
    }

    fun write(b: Bone, c: Channel, v: Float): Bone = when (c) {
        Channel.ANGLE -> b.copy(poseAngle = v)
        Channel.X -> b.copy(poseX = v)
        Channel.Y -> b.copy(poseY = v)
        Channel.SCALE -> b.copy(poseScale = v)
        Channel.BENDY -> b.copy(bendy = v)
        else -> b
    }

    fun read(l: Layer, c: Channel): Float = when (c) {
        Channel.TX -> l.tx
        Channel.TY -> l.ty
        Channel.LSCALE -> l.scale
        Channel.ROTATION -> l.rotation
        Channel.OPACITY -> l.opacity
        Channel.VISIBLE -> if (l.visible) 1f else 0f
        else -> 0f
    }

    fun write(l: Layer, c: Channel, v: Float): Layer = when (c) {
        Channel.TX -> l.copy(tx = v)
        Channel.TY -> l.copy(ty = v)
        Channel.LSCALE -> l.copy(scale = v.coerceAtLeast(0.05f))
        Channel.ROTATION -> l.copy(rotation = v)
        Channel.OPACITY -> l.copy(opacity = v.coerceIn(0f, 1f))
        Channel.VISIBLE -> l.copy(visible = v >= 0.5f)
        else -> l
    }

    fun applyBones(list: List<Bone>, a: Animation, frame: Int, over: Map<ChannelRef, Float>): List<Bone> {
        val out = ArrayList<Bone>(list.size)
        for (b in list) {
            var nb = b
            for (t in a.tracks) {
                if (t.ref.channel.isBone && t.ref.id == b.id && t.keys.isNotEmpty()) {
                    nb = write(nb, t.ref.channel, value(t.keys, frame))
                }
            }
            for ((ref, v) in over) {
                if (ref.channel.isBone && ref.id == b.id) nb = write(nb, ref.channel, v)
            }
            out.add(nb)
        }
        return out
    }

    fun applyLayer(l: Layer, a: Animation, frame: Int, over: Map<ChannelRef, Float>): Layer {
        var nl = l
        for (t in a.tracks) {
            if (!t.ref.channel.isBone && t.ref.id == l.id && t.keys.isNotEmpty()) {
                nl = write(nl, t.ref.channel, value(t.keys, frame))
            }
        }
        for ((ref, v) in over) {
            if (!ref.channel.isBone && ref.id == l.id) nl = write(nl, ref.channel, v)
        }
        return nl
    }

    private fun hit(t: Track, k: Key, cells: Set<Cell>): Boolean =
        cells.contains(Cell(t.ref.channel.isBone, t.ref.id, k.frame))

    private fun clean(tracks: List<Track>): List<Track> = tracks.filter { it.keys.isNotEmpty() }

    fun remove(a: Animation, cells: Set<Cell>): Animation =
        a.copy(tracks = clean(a.tracks.map { t -> t.copy(keys = t.keys.filterNot { hit(t, it, cells) }) }))

    /** Move as chaves das células; se alguma sair do intervalo, nada muda. */
    fun move(a: Animation, cells: Set<Cell>, delta: Int, maxFrame: Int): Animation {
        if (cells.any { it.frame + delta < 0 || it.frame + delta > maxFrame }) return a
        return a.copy(tracks = a.tracks.map { t ->
            val moved = t.keys.filter { hit(t, it, cells) }.map { it.copy(frame = it.frame + delta) }
            val frames = moved.map { it.frame }.toSet()
            val kept = t.keys.filter { !hit(t, it, cells) && it.frame !in frames }
            t.copy(keys = (kept + moved).sortedBy { it.frame })
        })
    }

    fun setEase(a: Animation, cells: Set<Cell>, e: Ease): Animation =
        a.copy(tracks = a.tracks.map { t ->
            t.copy(keys = t.keys.map { if (hit(t, it, cells)) it.copy(ease = e) else it })
        })

    /** Chaves das células, com os quadros relativos à primeira. */
    fun copyKeys(a: Animation, cells: Set<Cell>): List<Pair<ChannelRef, Key>> {
        val start = cells.minOfOrNull { it.frame } ?: return emptyList()
        val out = ArrayList<Pair<ChannelRef, Key>>()
        for (t in a.tracks) {
            for (k in t.keys) {
                if (hit(t, k, cells)) out.add(Pair(t.ref, k.copy(frame = k.frame - start)))
            }
        }
        return out
    }

    fun paste(a: Animation, clip: List<Pair<ChannelRef, Key>>, at: Int, maxFrame: Int): Animation {
        var tracks = a.tracks
        for ((ref, k) in clip) {
            val f = at + k.frame
            if (f > maxFrame) continue
            val old = tracks.firstOrNull { it.ref == ref }?.keys ?: emptyList()
            val keys = (old.filter { it.frame != f } + k.copy(frame = f)).sortedBy { it.frame }
            tracks = tracks.filter { it.ref != ref } + Track(ref, keys)
        }
        return a.copy(tracks = tracks)
    }
}
