package com.animstudio.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject

class DocData(
    val layers: List<Layer>,
    val activeId: Int,
    val nextId: Int,
    val nextImageId: Int,
    val settings: ProjectSettings = ProjectSettings()
)

object ProjectCodec {
    const val FORMAT = "animstudio"
    const val VERSION = 2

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
        val doc = DocData(
            layers = layers,
            activeId = root.optInt("activeId", -1),
            nextId = root.optInt("nextId", 1),
            nextImageId = root.optInt("nextImageId", 1),
            settings = settings
        )
        return Decoded(root.optString("name", "Projeto"), doc)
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
            textColor = Color(o.optInt("textColor", Color.Black.toArgb()))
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
                ShapeData(nodes, o.optBoolean("closed", false), jsonToStyle(o.getJSONObject("style")))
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
