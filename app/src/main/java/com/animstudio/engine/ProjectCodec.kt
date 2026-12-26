package com.animstudio.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.animstudio.rig.Bone
import com.animstudio.rig.IkChain
import com.animstudio.rig.MeshData
import com.animstudio.rig.Animation
import com.animstudio.rig.BoneDelta
import com.animstudio.rig.Channel
import com.animstudio.rig.ChannelRef
import com.animstudio.rig.Ease
import com.animstudio.rig.Key
import com.animstudio.rig.Pose
import com.animstudio.rig.PoseJson
import com.animstudio.rig.Track
import com.animstudio.rig.LayerDelta
import com.animstudio.rig.MeshDelta
import com.animstudio.rig.MeshOps
import com.animstudio.rig.SmartAction
import com.animstudio.rig.PointDelta
import com.animstudio.rig.SmartChannel
import com.animstudio.rig.StyleDelta
import org.json.JSONArray
import org.json.JSONObject

class DocData(
    val layers: List<Layer>,
    val activeId: Int,
    val nextId: Int,
    val nextImageId: Int,
    val settings: ProjectSettings = ProjectSettings(),
    val bones: List<Bone> = emptyList(),
    val ikChains: List<IkChain> = emptyList(),
    val animation: Animation = Animation(),
    val poses: List<Pose> = emptyList()
)

object ProjectCodec {
    const val FORMAT = "animstudio"
    const val VERSION = 9

    class Decoded(val name: String, val doc: DocData)

    fun encode(name: String, doc: DocData): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("name", name)
        root.put("activeId", doc.activeId)
        root.put("nextId", doc.nextId)
        root.put("nextImageId", doc.nextImageId)
        val st = JSONObject()
        st.put("width", doc.settings.width)
        st.put("height", doc.settings.height)
        st.put("fps", doc.settings.fps)
        st.put("durationFrames", doc.settings.durationFrames)
        st.put("background", doc.settings.background.toArgb())
        root.put("settings", st)
        root.put("rig", rigToJson(doc.bones, doc.ikChains))
        root.put("anim", animToJson(doc.animation))
        root.put("poses", PoseJson.toJson(doc.poses))
        val arr = JSONArray()
        for (l in doc.layers) arr.put(layerToJson(l))
        root.put("layers", arr)
        return root.toString()
    }

    fun decode(json: String): Decoded {
        val root = JSONObject(json)
        require(root.optString("format") == FORMAT) { "Ficheiro que não é um projeto AnimStudio" }
        val version = root.optInt("version", 0)
        require(version in 1..VERSION) { "Versão de projeto não suportada" }
        val layers = ArrayList<Layer>()
        val arr = root.optJSONArray("layers") ?: JSONArray()
        for (i in 0 until arr.length()) {
            layers.add(jsonToLayer(arr.getJSONObject(i)))
        }
        val so = root.optJSONObject("settings")
        val settings = if (so != null) {
            ProjectSettings(
                width = so.optInt("width", 1280).coerceIn(64, 1920),
                height = so.optInt("height", 720).coerceIn(64, 1920),
                fps = so.optInt("fps", 24).coerceIn(1, 120),
                durationFrames = so.optInt("durationFrames", 120).coerceIn(1, 100000),
                background = Color(so.optInt("background", Color.White.toArgb()))
            )
        } else {
            ProjectSettings(width = 720, height = 1280)
        }
        val rig = jsonToRig(root.optJSONObject("rig"))
        val doc = DocData(
            layers = layers,
            activeId = root.optInt("activeId", -1),
            nextId = root.optInt("nextId", 1),
            nextImageId = root.optInt("nextImageId", 1),
            settings = settings,
            bones = rig.first,
            ikChains = rig.second,
            animation = jsonToAnim(root.optJSONObject("anim")),
            poses = PoseJson.fromJson(root.optJSONArray("poses"))
        )
        return Decoded(root.optString("name", "Projeto"), doc)
    }

    // ---------- Smart Bones ----------

    private fun actionsToJson(list: List<SmartAction>): JSONArray {
        val arr = JSONArray()
        for (a in list) {
            val o = JSONObject()
            o.put("id", a.id)
            o.put("name", a.name)
            o.put("channel", a.channel.name)
            o.put("from", a.from.toDouble())
            o.put("to", a.to.toDouble())
            o.put("enabled", a.enabled)
            val ba = JSONArray()
            for (d in a.bones) {
                val j = JSONObject()
                j.put("id", d.boneId)
                j.put("a", d.dAngle.toDouble())
                j.put("s", d.dScale.toDouble())
                j.put("x", d.dX.toDouble())
                j.put("y", d.dY.toDouble())
                ba.put(j)
            }
            o.put("bones", ba)
            val la = JSONArray()
            for (d in a.layers) {
                val j = JSONObject()
                j.put("id", d.layerId)
                j.put("o", d.dOpacity.toDouble())
                j.put("x", d.dTx.toDouble())
                j.put("y", d.dTy.toDouble())
                j.put("s", d.dScale.toDouble())
                j.put("r", d.dRotation.toDouble())
                j.put("v", d.visible)
                la.put(j)
            }
            o.put("layers", la)
            val ma = JSONArray()
            for (d in a.meshes) {
                val j = JSONObject()
                j.put("id", d.layerId)
                val off = JSONArray()
                for (v in d.offsets) off.put(v.toDouble())
                j.put("off", off)
                ma.put(j)
            }
            o.put("meshes", ma)
            val pa = JSONArray()
            for (d in a.points) {
                val j = JSONObject()
                j.put("l", d.layerId)
                j.put("u", d.uid)
                val off = JSONArray()
                for (v in d.offsets) off.put(v.toDouble())
                j.put("off", off)
                pa.put(j)
            }
            o.put("points", pa)
            val sa = JSONArray()
            for (d in a.styles) {
                val j = JSONObject()
                j.put("l", d.layerId)
                j.put("u", d.uid)
                j.put("w", d.dWidth.toDouble())
                j.put("o", d.dOpacity.toDouble())
                j.put("sc", d.strokeTo)
                j.put("fc", d.fillTo)
                sa.put(j)
            }
            o.put("styles", sa)
            arr.put(o)
        }
        return arr
    }

    private fun jsonToActions(arr: JSONArray?): List<SmartAction> {
        if (arr == null) return emptyList()
        val out = ArrayList<SmartAction>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val bones = ArrayList<BoneDelta>()
            val ba = o.optJSONArray("bones") ?: JSONArray()
            for (k in 0 until ba.length()) {
                val j = ba.getJSONObject(k)
                bones.add(
                    BoneDelta(
                        j.getInt("id"),
                        j.optDouble("a", 0.0).toFloat(),
                        j.optDouble("s", 0.0).toFloat(),
                        j.optDouble("x", 0.0).toFloat(),
                        j.optDouble("y", 0.0).toFloat()
                    )
                )
            }
            val layers = ArrayList<LayerDelta>()
            val la = o.optJSONArray("layers") ?: JSONArray()
            for (k in 0 until la.length()) {
                val j = la.getJSONObject(k)
                layers.add(
                    LayerDelta(
                        j.getInt("id"),
                        j.optDouble("o", 0.0).toFloat(),
                        j.optDouble("x", 0.0).toFloat(),
                        j.optDouble("y", 0.0).toFloat(),
                        j.optDouble("s", 0.0).toFloat(),
                        j.optDouble("r", 0.0).toFloat(),
                        j.optInt("v", -1)
                    )
                )
            }
            val meshes = ArrayList<MeshDelta>()
            val ma = o.optJSONArray("meshes") ?: JSONArray()
            for (k in 0 until ma.length()) {
                val j = ma.getJSONObject(k)
                val oa = j.optJSONArray("off") ?: JSONArray()
                meshes.add(MeshDelta(j.getInt("id"), FloatArray(oa.length()) { oa.getDouble(it).toFloat() }))
            }
            val points = ArrayList<PointDelta>()
            val pa = o.optJSONArray("points") ?: JSONArray()
            for (k in 0 until pa.length()) {
                val j = pa.getJSONObject(k)
                val oa = j.optJSONArray("off") ?: JSONArray()
                points.add(
                    PointDelta(j.getInt("l"), j.getInt("u"), FloatArray(oa.length()) { oa.getDouble(it).toFloat() })
                )
            }
            val styles = ArrayList<StyleDelta>()
            val sa = o.optJSONArray("styles") ?: JSONArray()
            for (k in 0 until sa.length()) {
                val j = sa.getJSONObject(k)
                styles.add(
                    StyleDelta(
                        j.getInt("l"),
                        j.getInt("u"),
                        j.optDouble("w", 0.0).toFloat(),
                        j.optDouble("o", 0.0).toFloat(),
                        j.optInt("sc", 0),
                        j.optInt("fc", 0)
                    )
                )
            }
            val channel = runCatching { SmartChannel.valueOf(o.optString("channel", "ROTATION")) }
                .getOrDefault(SmartChannel.ROTATION)
            out.add(
                SmartAction(
                    id = o.getInt("id"),
                    name = o.optString("name", "Ação"),
                    channel = channel,
                    from = o.optDouble("from", 0.0).toFloat(),
                    to = o.optDouble("to", 30.0).toFloat(),
                    bones = bones,
                    layers = layers,
                    meshes = meshes,
                    points = points,
                    styles = styles,
                    enabled = o.optBoolean("enabled", true)
                )
            )
        }
        return out
    }

    // ---------- Malha ----------

    private fun meshToJson(m: MeshData): JSONObject {
        val o = JSONObject()
        o.put("cols", m.cols)
        o.put("rows", m.rows)
        val r = JSONArray()
        for (v in m.rest) r.put(v.toDouble())
        o.put("rest", r)
        val b = JSONArray()
        for (v in m.boneIds) b.put(v)
        o.put("boneIds", b)
        val w = JSONArray()
        for (v in m.weights) w.put(v.toDouble())
        o.put("weights", w)
        return o
    }

    private fun jsonToMesh(o: JSONObject?): MeshData? {
        if (o == null) return null
        val cols = o.optInt("cols", 0)
        val rows = o.optInt("rows", 0)
        if (cols < 1 || rows < 1) return null
        val n = MeshOps.vertexCount(cols, rows)
        if (n > MeshOps.MAX_VERTICES) return null
        val ra = o.optJSONArray("rest") ?: return null
        val ba = o.optJSONArray("boneIds") ?: return null
        val wa = o.optJSONArray("weights") ?: return null
        if (ra.length() != n * 2 || ba.length() != n * MeshOps.INFL || wa.length() != n * MeshOps.INFL) return null
        val rest = FloatArray(n * 2) { ra.getDouble(it).toFloat() }
        val ids = IntArray(n * MeshOps.INFL) { ba.getInt(it) }
        val ws = FloatArray(n * MeshOps.INFL) { wa.getDouble(it).toFloat() }
        return MeshData(cols, rows, rest, ids, ws)
    }

    // ---------- Animação ----------

    private fun animToJson(a: Animation): JSONObject {
        val o = JSONObject()
        o.put("loop", a.loop)
        o.put("loopStart", a.loopStart)
        o.put("loopEnd", a.loopEnd)
        val ta = JSONArray()
        for (t in a.tracks) {
            val j = JSONObject()
            j.put("id", t.ref.id)
            j.put("c", t.ref.channel.name)
            val ka = JSONArray()
            for (k in t.keys) {
                val kj = JSONObject()
                kj.put("f", k.frame)
                kj.put("v", k.value.toDouble())
                kj.put("e", k.ease.name)
                kj.put("x1", k.x1.toDouble())
                kj.put("y1", k.y1.toDouble())
                kj.put("x2", k.x2.toDouble())
                kj.put("y2", k.y2.toDouble())
                ka.put(kj)
            }
            j.put("keys", ka)
            ta.put(j)
        }
        o.put("tracks", ta)
        return o
    }

    private fun jsonToAnim(o: JSONObject?): Animation {
        if (o == null) return Animation()
        val tracks = ArrayList<Track>()
        val ta = o.optJSONArray("tracks") ?: JSONArray()
        for (i in 0 until ta.length()) {
            val j = ta.getJSONObject(i)
            val channel = runCatching { Channel.valueOf(j.getString("c")) }.getOrNull() ?: continue
            val keys = ArrayList<Key>()
            val ka = j.optJSONArray("keys") ?: JSONArray()
            for (n in 0 until ka.length()) {
                val kj = ka.getJSONObject(n)
                val ease = runCatching { Ease.valueOf(kj.optString("e", "LINEAR")) }.getOrDefault(Ease.LINEAR)
                keys.add(
                    Key(
                        kj.getInt("f"), kj.getDouble("v").toFloat(), ease,
                        kj.optDouble("x1", 0.42).toFloat(), kj.optDouble("y1", 0.0).toFloat(),
                        kj.optDouble("x2", 0.58).toFloat(), kj.optDouble("y2", 1.0).toFloat()
                    )
                )
            }
            tracks.add(Track(ChannelRef(j.getInt("id"), channel), keys))
        }
        return Animation(tracks, o.optBoolean("loop", true), o.optInt("loopStart", 0), o.optInt("loopEnd", -1))
    }

    // ---------- Rig ----------

    private fun rigToJson(bones: List<Bone>, chains: List<IkChain>): JSONObject {
        val o = JSONObject()
        val ba = JSONArray()
        for (b in bones) {
            val j = JSONObject()
            j.put("id", b.id)
            j.put("name", b.name)
            j.put("parentId", b.parentId)
            j.put("restX", b.restX.toDouble())
            j.put("restY", b.restY.toDouble())
            j.put("restAngle", b.restAngle.toDouble())
            j.put("length", b.length.toDouble())
            j.put("poseX", b.poseX.toDouble())
            j.put("poseY", b.poseY.toDouble())
            j.put("poseAngle", b.poseAngle.toDouble())
            j.put("poseScale", b.poseScale.toDouble())
            j.put("visible", b.visible)
            j.put("locked", b.locked)
            j.put("control", b.control)
            j.put("limitRot", b.limitRot)
            j.put("minRot", b.minRot.toDouble())
            j.put("maxRot", b.maxRot.toDouble())
            j.put("limitScale", b.limitScale)
            j.put("minScale", b.minScale.toDouble())
            j.put("maxScale", b.maxScale.toDouble())
            j.put("limitPos", b.limitPos)
            j.put("maxPos", b.maxPos.toDouble())
            j.put("aimTargetId", b.aimTargetId)
            j.put("driverId", b.driverId)
            j.put("driverFactor", b.driverFactor.toDouble())
            j.put("smart", b.smart)
            j.put("shy", b.shy)
            j.put("boneColor", b.color)
            j.put("group", b.group)
            j.put("strength", b.strength.toDouble())
            j.put("independent", b.independent)
            j.put("chainId", b.chainId)
            j.put("falloff", b.falloff.toDouble())
            j.put("bendy", b.bendy.toDouble())
            j.put("bendyOn", b.bendyOn)
            j.put("squash", b.squash.toDouble())
            j.put("squashOn", b.squashOn)
            j.put("actions", actionsToJson(b.actions))
            ba.put(j)
        }
        o.put("bones", ba)
        val ca = JSONArray()
        for (c in chains) {
            val j = JSONObject()
            j.put("id", c.id)
            j.put("tipId", c.tipId)
            j.put("length", c.length)
            j.put("targetBoneId", c.targetBoneId)
            j.put("pinned", c.pinned)
            j.put("pinX", c.pinX.toDouble())
            j.put("pinY", c.pinY.toDouble())
            j.put("blend", c.blend.toDouble())
            j.put("enabled", c.enabled)
            ca.put(j)
        }
        o.put("chains", ca)
        return o
    }

    private fun jsonToRig(o: JSONObject?): Pair<List<Bone>, List<IkChain>> {
        if (o == null) return Pair(emptyList(), emptyList())
        val bones = ArrayList<Bone>()
        val ba = o.optJSONArray("bones") ?: JSONArray()
        for (i in 0 until ba.length()) {
            val j = ba.getJSONObject(i)
            bones.add(
                Bone(
                    id = j.getInt("id"),
                    name = j.optString("name", "Osso"),
                    parentId = j.optInt("parentId", -1),
                    restX = j.optDouble("restX", 0.0).toFloat(),
                    restY = j.optDouble("restY", 0.0).toFloat(),
                    restAngle = j.optDouble("restAngle", 0.0).toFloat(),
                    length = j.optDouble("length", 100.0).toFloat(),
                    poseX = j.optDouble("poseX", 0.0).toFloat(),
                    poseY = j.optDouble("poseY", 0.0).toFloat(),
                    poseAngle = j.optDouble("poseAngle", 0.0).toFloat(),
                    poseScale = j.optDouble("poseScale", 1.0).toFloat(),
                    visible = j.optBoolean("visible", true),
                    locked = j.optBoolean("locked", false),
                    control = j.optBoolean("control", false),
                    limitRot = j.optBoolean("limitRot", false),
                    minRot = j.optDouble("minRot", -90.0).toFloat(),
                    maxRot = j.optDouble("maxRot", 90.0).toFloat(),
                    limitScale = j.optBoolean("limitScale", false),
                    minScale = j.optDouble("minScale", 0.5).toFloat(),
                    maxScale = j.optDouble("maxScale", 2.0).toFloat(),
                    limitPos = j.optBoolean("limitPos", false),
                    maxPos = j.optDouble("maxPos", 100.0).toFloat(),
                    aimTargetId = j.optInt("aimTargetId", -1),
                    driverId = j.optInt("driverId", -1),
                    driverFactor = j.optDouble("driverFactor", 1.0).toFloat(),
                    smart = j.optBoolean("smart", false),
                    shy = j.optBoolean("shy", false),
                    color = j.optInt("boneColor", 0),
                    group = j.optString("group", ""),
                    strength = j.optDouble("strength", 1.0).toFloat(),
                    independent = j.optBoolean("independent", false),
                    chainId = j.optInt("chainId", 0),
                    falloff = j.optDouble("falloff", 0.5).toFloat(),
                    bendy = j.optDouble("bendy", 0.0).toFloat(),
                    bendyOn = j.optBoolean("bendyOn", false),
                    squash = j.optDouble("squash", 0.0).toFloat(),
                    squashOn = j.optBoolean("squashOn", false),
                    actions = jsonToActions(j.optJSONArray("actions"))
                )
            )
        }
        val chains = ArrayList<IkChain>()
        val ca = o.optJSONArray("chains") ?: JSONArray()
        for (i in 0 until ca.length()) {
            val j = ca.getJSONObject(i)
            chains.add(
                IkChain(
                    id = j.getInt("id"),
                    tipId = j.getInt("tipId"),
                    length = j.optInt("length", 2),
                    targetBoneId = j.optInt("targetBoneId", -1),
                    pinned = j.optBoolean("pinned", false),
                    pinX = j.optDouble("pinX", 0.0).toFloat(),
                    pinY = j.optDouble("pinY", 0.0).toFloat(),
                    blend = j.optDouble("blend", 1.0).toFloat(),
                    enabled = j.optBoolean("enabled", true)
                )
            )
        }
        return Pair(bones, chains)
    }

    // ---------- Camadas ----------

    private fun layerToJson(l: Layer): JSONObject {
        val o = JSONObject()
        o.put("id", l.id)
        o.put("name", l.name)
        o.put("type", l.type.name)
        o.put("visible", l.visible)
        o.put("locked", l.locked)
        o.put("opacity", l.opacity.toDouble())
        o.put("parentId", l.parentId)
        o.put("tx", l.tx.toDouble())
        o.put("ty", l.ty.toDouble())
        o.put("scale", l.scale.toDouble())
        o.put("rotation", l.rotation.toDouble())
        o.put("imageId", l.imageId)
        o.put("text", l.text)
        o.put("textColor", l.textColor.toArgb())
        o.put("boundBoneId", l.boundBoneId)
        val mh = l.mesh
        if (mh != null) o.put("mesh", meshToJson(mh))
        val els = JSONArray()
        for (e in l.elements) els.put(elementToJson(e))
        o.put("elements", els)
        return o
    }

    private fun jsonToLayer(o: JSONObject): Layer {
        val els = ArrayList<Element>()
        val arr = o.optJSONArray("elements") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val e = jsonToElement(arr.getJSONObject(i))
            if (e != null) els.add(e)
        }
        return Layer(
            id = o.getInt("id"),
            name = o.optString("name", "Camada"),
            type = LayerType.valueOf(o.getString("type")),
            visible = o.optBoolean("visible", true),
            locked = o.optBoolean("locked", false),
            opacity = o.optDouble("opacity", 1.0).toFloat(),
            parentId = o.optInt("parentId", NO_PARENT),
            tx = o.optDouble("tx", 0.0).toFloat(),
            ty = o.optDouble("ty", 0.0).toFloat(),
            scale = o.optDouble("scale", 1.0).toFloat(),
            rotation = o.optDouble("rotation", 0.0).toFloat(),
            elements = els,
            imageId = o.optInt("imageId", -1),
            text = o.optString("text", ""),
            textColor = Color(o.optInt("textColor", Color.Black.toArgb())),
            boundBoneId = o.optInt("boundBoneId", -1),
            mesh = jsonToMesh(o.optJSONObject("mesh"))
        )
    }

    // ---------- Elementos ----------

    private fun elementToJson(e: Element): JSONObject {
        val o = JSONObject()
        when (e) {
            is StrokeData -> {
                o.put("t", "stroke")
                o.put("color", e.color.toArgb())
                o.put("width", e.width.toDouble())
                o.put("erase", e.erase)
                o.put("brush", e.brush)
                val pts = JSONArray()
                for (p in e.points) {
                    pts.put(p.x.toDouble())
                    pts.put(p.y.toDouble())
                }
                o.put("pts", pts)
            }
            is ShapeData -> {
                o.put("t", "shape")
                o.put("closed", e.closed)
                o.put("style", styleToJson(e.style))
                val nodes = JSONArray()
                for (n in e.nodes) {
                    nodes.put(n.anchor.x.toDouble())
                    nodes.put(n.anchor.y.toDouble())
                    nodes.put(n.inHandle.x.toDouble())
                    nodes.put(n.inHandle.y.toDouble())
                    nodes.put(n.outHandle.x.toDouble())
                    nodes.put(n.outHandle.y.toDouble())
                }
                o.put("nodes", nodes)
                o.put("uid", e.uid)
                var anyInfl = false
                val ia = JSONArray()
                for (n in e.nodes) {
                    val inf = n.infl
                    if (inf != null) anyInfl = true
                    for (k in 0 until 4) {
                        ia.put(if (inf != null) inf.ids[k] else -1)
                        ia.put(if (inf != null) inf.ws[k].toDouble() else 0.0)
                    }
                }
                if (anyInfl) o.put("infl", ia)
            }
        }
        return o
    }

    private fun jsonToElement(o: JSONObject): Element? {
        return when (o.optString("t")) {
            "stroke" -> {
                val a = o.getJSONArray("pts")
                val pts = ArrayList<Offset>()
                var i = 0
                while (i + 1 < a.length()) {
                    pts.add(Offset(a.getDouble(i).toFloat(), a.getDouble(i + 1).toFloat()))
                    i += 2
                }
                StrokeData(
                    points = pts,
                    color = Color(o.getInt("color")),
                    width = o.getDouble("width").toFloat(),
                    erase = o.optBoolean("erase", false),
                    brush = o.optInt("brush", 0)
                )
            }
            "shape" -> {
                val a = o.getJSONArray("nodes")
                val nodes = ArrayList<BezierNode>()
                var i = 0
                while (i + 5 < a.length()) {
                    nodes.add(
                        BezierNode(
                            Offset(a.getDouble(i).toFloat(), a.getDouble(i + 1).toFloat()),
                            Offset(a.getDouble(i + 2).toFloat(), a.getDouble(i + 3).toFloat()),
                            Offset(a.getDouble(i + 4).toFloat(), a.getDouble(i + 5).toFloat())
                        )
                    )
                    i += 6
                }
                val ia = o.optJSONArray("infl")
                val finalNodes = if (ia != null && ia.length() == nodes.size * 8) {
                    nodes.mapIndexed { idx, nd ->
                        val ids = IntArray(4) { k -> ia.getInt(idx * 8 + k * 2) }
                        val ws = FloatArray(4) { k -> ia.getDouble(idx * 8 + k * 2 + 1).toFloat() }
                        if (ids.any { it >= 0 }) nd.copy(infl = PointInfl(ids, ws)) else nd
                    }
                } else {
                    nodes
                }
                ShapeData(
                    finalNodes,
                    o.optBoolean("closed", false),
                    jsonToStyle(o.getJSONObject("style")),
                    o.optInt("uid", 0)
                )
            }
            else -> null
        }
    }

    private fun styleToJson(s: ShapeStyle): JSONObject {
        val o = JSONObject()
        o.put("strokeColor", s.strokeColor.toArgb())
        o.put("strokeWidth", s.strokeWidth.toDouble())
        o.put("fillMode", s.fillMode.name)
        o.put("fillColor", s.fillColor.toArgb())
        o.put("fillColor2", s.fillColor2.toArgb())
        o.put("opacity", s.opacity.toDouble())
        return o
    }

    private fun jsonToStyle(o: JSONObject): ShapeStyle {
        return ShapeStyle(
            strokeColor = Color(o.getInt("strokeColor")),
            strokeWidth = o.getDouble("strokeWidth").toFloat(),
            fillMode = FillMode.valueOf(o.getString("fillMode")),
            fillColor = Color(o.getInt("fillColor")),
            fillColor2 = Color(o.getInt("fillColor2")),
            opacity = o.getDouble("opacity").toFloat()
        )
    }
}
