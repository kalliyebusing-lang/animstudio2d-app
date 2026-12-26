package com.animstudio.rig

import com.animstudio.engine.DrawingState
import org.json.JSONArray
import org.json.JSONObject

data class PoseBone(
    val boneId: Int,
    val name: String,
    val angle: Float,
    val x: Float,
    val y: Float,
    val scale: Float
)

/** thumb: segmentos do esqueleto (x, y, pontaX, pontaY) para a miniatura. */
data class Pose(
    val id: Int,
    val name: String,
    val category: String,
    val bones: List<PoseBone>,
    val thumb: List<Float>
)

val POSE_CATEGORIES = listOf(
    "Idle", "Walk", "Run", "Jump", "Fall", "Attack", "Victory", "Hurt", "Death", "Custom"
)

object PoseJson {
    fun toJson(list: List<Pose>): JSONArray {
        val arr = JSONArray()
        for (p in list) {
            val o = JSONObject()
            o.put("id", p.id)
            o.put("name", p.name)
            o.put("category", p.category)
            val ba = JSONArray()
            for (b in p.bones) {
                val j = JSONObject()
                j.put("id", b.boneId)
                j.put("name", b.name)
                j.put("a", b.angle.toDouble())
                j.put("x", b.x.toDouble())
                j.put("y", b.y.toDouble())
                j.put("s", b.scale.toDouble())
                ba.put(j)
            }
            o.put("bones", ba)
            val ta = JSONArray()
            for (v in p.thumb) ta.put(v.toDouble())
            o.put("thumb", ta)
            arr.put(o)
        }
        return arr
    }

    fun fromJson(arr: JSONArray?): List<Pose> {
        if (arr == null) return emptyList()
        val out = ArrayList<Pose>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val bones = ArrayList<PoseBone>()
            val ba = o.optJSONArray("bones") ?: JSONArray()
            for (k in 0 until ba.length()) {
                val j = ba.getJSONObject(k)
                bones.add(
                    PoseBone(
                        j.optInt("id", -1),
                        j.optString("name", ""),
                        j.optDouble("a", 0.0).toFloat(),
                        j.optDouble("x", 0.0).toFloat(),
                        j.optDouble("y", 0.0).toFloat(),
                        j.optDouble("s", 1.0).toFloat()
                    )
                )
            }
            val ta = o.optJSONArray("thumb") ?: JSONArray()
            val thumb = ArrayList<Float>()
            for (k in 0 until ta.length()) thumb.add(ta.getDouble(k).toFloat())
            out.add(
                Pose(o.optInt("id", i + 1), o.optString("name", "Pose"), o.optString("category", "Custom"), bones, thumb)
            )
        }
        return out
    }
}

private fun DrawingState.newPoseId(): Int = (poses.maxOfOrNull { it.id } ?: 0) + 1

fun DrawingState.capturePose(name: String, category: String): String? {
    val source = posedBones()
    if (source.isEmpty()) return "Cria primeiro ossos."
    val worlds = boneWorlds(true)
    val entries = source.map { PoseBone(it.id, it.name, it.poseAngle, it.poseX, it.poseY, it.poseScale) }
    val thumb = ArrayList<Float>()
    for (b in source) {
        if (b.control || !b.visible) continue
        val w = worlds[b.id] ?: continue
        thumb.add(w.x)
        thumb.add(w.y)
        thumb.add(w.tx)
        thumb.add(w.ty)
    }
    val id = newPoseId()
    val label = if (name.isBlank()) "Pose " + id else name.take(30)
    poses = poses + Pose(id, label, category, entries, thumb)
    revision += 1
    return null
}

/** Aplica a pose aos ossos com o mesmo nome. No modo ANIMAR cria chaves no quadro atual. */
fun DrawingState.applyPose(p: Pose): String {
    val matches = ArrayList<Pair<Int, PoseBone>>()
    val used = HashSet<Int>()
    for (pb in p.bones) {
        var i = bones.indexOfFirst { it.id == pb.boneId && it.name == pb.name }
        if (i < 0) i = bones.indexOfFirst { it.name == pb.name && it.id !in used }
        if (i >= 0 && !bones[i].locked && used.add(bones[i].id)) matches.add(Pair(i, pb))
    }
    if (matches.isEmpty()) return "Nenhum osso deste projeto corresponde à pose."
    if (mode == AppMode.ANIMATE) {
        val at = frame
        val list = matches.map { Pair(bones[it.first], it.second) }
        editAnimation(false) { start ->
            var a = start
            for ((b, pb) in list) {
                val values = listOf(
                    Pair(Channel.ANGLE, pb.angle), Pair(Channel.X, pb.x),
                    Pair(Channel.Y, pb.y), Pair(Channel.SCALE, pb.scale)
                )
                for ((c, v) in values) {
                    a = AnimEval.set(a, ChannelRef(b.id, c), at, v, AnimEval.read(b, c))
                }
            }
            a
        }
        overrides = emptyMap()
    } else {
        beginEdit()
        for ((i, pb) in matches) {
            bones[i] = bones[i].copy(poseAngle = pb.angle, poseX = pb.x, poseY = pb.y, poseScale = pb.scale)
        }
        posedView = true
        revision += 1
    }
    return "Pose " + p.name + " aplicada a " + matches.size + " ossos."
}

fun DrawingState.editPose(id: Int, name: String, category: String) {
    poses = poses.map {
        if (it.id == id) it.copy(name = if (name.isBlank()) it.name else name.take(30), category = category) else it
    }
    revision += 1
}

fun DrawingState.duplicatePose(id: Int) {
    val p = poses.firstOrNull { it.id == id } ?: return
    poses = poses + p.copy(id = newPoseId(), name = p.name + " cópia")
    revision += 1
}

fun DrawingState.deletePose(id: Int) {
    poses = poses.filter { it.id != id }
    revision += 1
}

fun DrawingState.importPoses(list: List<Pose>): Int {
    for (p in list) poses = poses + p.copy(id = newPoseId())
    if (list.isNotEmpty()) revision += 1
    return list.size
}
