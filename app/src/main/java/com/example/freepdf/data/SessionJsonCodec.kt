package com.example.freepdf.data

import com.example.freepdf.model.BackgroundConfig
import com.example.freepdf.model.FormFieldType
import com.example.freepdf.model.HeaderFooterConfig
import com.example.freepdf.model.LinkTarget
import com.example.freepdf.model.MarkupKind
import com.example.freepdf.model.NormalizedPoint
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfEmbeddedImageItem
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.PdfLinkItem
import com.example.freepdf.model.PdfTextBlockEdit
import com.example.freepdf.model.RedactionMark
import com.example.freepdf.model.WatermarkConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Pure JSON codec for serializing & restoring Phase 2–3 tab edits in DataStore.
 */
object SessionJsonCodec {

    fun rectToJson(r: NormalizedRect): JSONObject = JSONObject().apply {
        put("l", r.left.toDouble())
        put("t", r.top.toDouble())
        put("r", r.right.toDouble())
        put("b", r.bottom.toDouble())
    }

    fun jsonToRect(o: JSONObject): NormalizedRect = NormalizedRect(
        left = o.optDouble("l").toFloat(),
        top = o.optDouble("t").toFloat(),
        right = o.optDouble("r").toFloat(),
        bottom = o.optDouble("b").toFloat()
    )

    fun serializeAnnotations(list: List<PdfAnnotation>): JSONArray {
        val arr = JSONArray()
        for (ann in list) {
            val obj = JSONObject()
            obj.put("id", ann.id)
            obj.put("pageIndex", ann.pageIndex)
            when (ann) {
                is PdfAnnotation.TextMarkup -> {
                    obj.put("type", "markup")
                    obj.put("kind", ann.kind.name)
                    obj.put("color", ann.colorArgb)
                    obj.put("rects", JSONArray().apply {
                        ann.rects.forEach { put(rectToJson(it)) }
                    })
                }
                is PdfAnnotation.Ink -> {
                    obj.put("type", "ink")
                    obj.put("color", ann.colorArgb)
                    obj.put("width", ann.strokeWidthPt.toDouble())
                    obj.put("strokes", JSONArray().apply {
                        ann.strokes.forEach { stroke ->
                            put(JSONArray().apply {
                                stroke.forEach { pt ->
                                    put(JSONObject().put("x", pt.x.toDouble()).put("y", pt.y.toDouble()))
                                }
                            })
                        }
                    })
                    if (ann.strokePressures.isNotEmpty()) {
                        obj.put("pressures", JSONArray().apply {
                            ann.strokePressures.forEach { pList ->
                                put(JSONArray().apply {
                                    pList.forEach { p -> put(p.toDouble()) }
                                })
                            }
                        })
                    }
                }
                is PdfAnnotation.Shape -> {
                    obj.put("type", "shape")
                    obj.put("kind", ann.shapeKind.name)
                    obj.put("color", ann.colorArgb)
                    obj.put("width", ann.strokeWidthPt.toDouble())
                    obj.put("sx", ann.start.x.toDouble())
                    obj.put("sy", ann.start.y.toDouble())
                    obj.put("ex", ann.end.x.toDouble())
                    obj.put("ey", ann.end.y.toDouble())
                }
                is PdfAnnotation.TextBox -> {
                    obj.put("type", "textbox")
                    obj.put("bounds", rectToJson(ann.bounds))
                    obj.put("text", ann.text)
                    obj.put("color", ann.colorArgb)
                    obj.put("fontSize", ann.fontSizePt.toDouble())
                }
                is PdfAnnotation.StickyNote -> {
                    obj.put("type", "note")
                    obj.put("x", ann.position.x.toDouble())
                    obj.put("y", ann.position.y.toDouble())
                    obj.put("comment", ann.comment)
                    obj.put("color", ann.colorArgb)
                }
                is PdfAnnotation.Stamp -> {
                    obj.put("type", "stamp")
                    obj.put("bounds", rectToJson(ann.bounds))
                    obj.put("label", ann.label)
                    obj.put("color", ann.colorArgb)
                }
                is PdfAnnotation.ImageItem -> {
                    obj.put("type", "image")
                    obj.put("bounds", rectToJson(ann.bounds))
                    obj.put("imagePath", ann.imagePath)
                    obj.put("isSignature", ann.isSignature)
                }
            }
            arr.put(obj)
        }
        return arr
    }

    fun deserializeAnnotations(arr: JSONArray?): List<PdfAnnotation> {
        if (arr == null) return emptyList()
        val result = mutableListOf<PdfAnnotation>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", UUID.randomUUID().toString())
            val pageIdx = o.optInt("pageIndex", 0)
            when (o.optString("type")) {
                "markup" -> {
                    val kind = runCatching { MarkupKind.valueOf(o.optString("kind")) }
                        .getOrDefault(MarkupKind.HIGHLIGHT)
                    val rectsArr = o.optJSONArray("rects")
                    val rects = mutableListOf<NormalizedRect>()
                    if (rectsArr != null) {
                        for (r in 0 until rectsArr.length()) {
                            rectsArr.optJSONObject(r)?.let { rects.add(jsonToRect(it)) }
                        }
                    }
                    result.add(PdfAnnotation.TextMarkup(id, pageIdx, kind, rects, o.optLong("color", 0xFFFACC15L)))
                }
                "ink" -> {
                    val strokes = mutableListOf<List<NormalizedPoint>>()
                    val sArr = o.optJSONArray("strokes")
                    if (sArr != null) {
                        for (s in 0 until sArr.length()) {
                            val ptArr = sArr.optJSONArray(s) ?: continue
                            val pts = mutableListOf<NormalizedPoint>()
                            for (p in 0 until ptArr.length()) {
                                val po = ptArr.optJSONObject(p) ?: continue
                                pts.add(NormalizedPoint(po.optDouble("x").toFloat(), po.optDouble("y").toFloat()))
                            }
                            if (pts.isNotEmpty()) strokes.add(pts)
                        }
                    }
                    val pressures = mutableListOf<List<Float>>()
                    val pArr = o.optJSONArray("pressures")
                    if (pArr != null) {
                        for (s in 0 until pArr.length()) {
                            val listArr = pArr.optJSONArray(s) ?: continue
                            val vals = mutableListOf<Float>()
                            for (k in 0 until listArr.length()) {
                                vals.add(listArr.optDouble(k, 0.55).toFloat())
                            }
                            pressures.add(vals)
                        }
                    }
                    result.add(
                        PdfAnnotation.Ink(
                            id = id,
                            pageIndex = pageIdx,
                            strokes = strokes,
                            colorArgb = o.optLong("color", 0xFFE11D48L),
                            strokeWidthPt = o.optDouble("width", 2.5).toFloat(),
                            strokePressures = pressures
                        )
                    )
                }
                "shape" -> {
                    val kind = runCatching { com.example.freepdf.model.ShapeKind.valueOf(o.optString("kind")) }
                        .getOrDefault(com.example.freepdf.model.ShapeKind.RECTANGLE)
                    result.add(
                        PdfAnnotation.Shape(
                            id, pageIdx, kind,
                            NormalizedPoint(o.optDouble("sx").toFloat(), o.optDouble("sy").toFloat()),
                            NormalizedPoint(o.optDouble("ex").toFloat(), o.optDouble("ey").toFloat()),
                            o.optLong("color", 0xFF2563EBL),
                            o.optDouble("width", 2.5).toFloat()
                        )
                    )
                }
                "textbox" -> {
                    val bObj = o.optJSONObject("bounds") ?: continue
                    result.add(
                        PdfAnnotation.TextBox(
                            id, pageIdx, jsonToRect(bObj),
                            o.optString("text"),
                            o.optLong("color", 0xFF0F172AL),
                            o.optDouble("fontSize", 14.0).toFloat()
                        )
                    )
                }
                "note" -> {
                    result.add(
                        PdfAnnotation.StickyNote(
                            id, pageIdx,
                            NormalizedPoint(o.optDouble("x").toFloat(), o.optDouble("y").toFloat()),
                            o.optString("comment"),
                            o.optLong("color", 0xFFF59E0BL)
                        )
                    )
                }
                "stamp" -> {
                    val bObj = o.optJSONObject("bounds") ?: continue
                    result.add(
                        PdfAnnotation.Stamp(
                            id, pageIdx, jsonToRect(bObj),
                            o.optString("label", "APPROVED"),
                            o.optLong("color", 0xFFD92D46L)
                        )
                    )
                }
                "image" -> {
                    val bObj = o.optJSONObject("bounds") ?: continue
                    val imgPath = o.optString("imagePath")
                    if (File(imgPath).exists()) {
                        result.add(
                            PdfAnnotation.ImageItem(
                                id, pageIdx, jsonToRect(bObj), imgPath, o.optBoolean("isSignature", false)
                            )
                        )
                    }
                }
            }
        }
        return result
    }

    fun serializeFormFields(fields: List<PdfFormFieldItem>): JSONArray {
        val arr = JSONArray()
        fields.forEach { f ->
            arr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("pageIndex", f.pageIndex)
                put("type", f.type.name)
                put("bounds", rectToJson(f.bounds))
                put("value", f.value)
                put("checked", f.checked)
                put("isCustomCreated", f.isCustomCreated)
                put("options", JSONArray(f.options))
            })
        }
        return arr
    }

    fun deserializeFormFields(arr: JSONArray?): List<PdfFormFieldItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<PdfFormFieldItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val bObj = o.optJSONObject("bounds") ?: continue
            val type = runCatching { FormFieldType.valueOf(o.optString("type")) }
                .getOrDefault(FormFieldType.TEXT)
            val opts = mutableListOf<String>()
            o.optJSONArray("options")?.let { optArr ->
                for (j in 0 until optArr.length()) opts.add(optArr.optString(j))
            }
            list.add(
                PdfFormFieldItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    pageIndex = o.optInt("pageIndex", 0),
                    type = type,
                    bounds = jsonToRect(bObj),
                    value = o.optString("value"),
                    checked = o.optBoolean("checked", false),
                    options = opts,
                    isCustomCreated = o.optBoolean("isCustomCreated", false)
                )
            )
        }
        return list
    }

    fun serializeTextEdits(list: List<PdfTextBlockEdit>): JSONArray {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("pageIndex", e.pageIndex)
                put("orig", rectToJson(e.originalBounds))
                put("curr", rectToJson(e.currentBounds))
                put("origText", e.originalText)
                put("newText", e.newText)
                put("font", e.fontFamily.name)
                put("size", e.fontSizePt.toDouble())
                put("color", e.colorArgb)
                put("isNew", e.isNewText)
            })
        }
        return arr
    }

    fun deserializeTextEdits(arr: JSONArray?): List<PdfTextBlockEdit> {
        if (arr == null) return emptyList()
        val list = mutableListOf<PdfTextBlockEdit>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val orig = o.optJSONObject("orig") ?: continue
            val curr = o.optJSONObject("curr") ?: continue
            val font = runCatching { PdfFontFamily.valueOf(o.optString("font")) }
                .getOrDefault(PdfFontFamily.HELVETICA)
            list.add(
                PdfTextBlockEdit(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    pageIndex = o.optInt("pageIndex", 0),
                    originalBounds = jsonToRect(orig),
                    currentBounds = jsonToRect(curr),
                    originalText = o.optString("origText"),
                    newText = o.optString("newText"),
                    fontFamily = font,
                    fontSizePt = o.optDouble("size", 12.0).toFloat(),
                    colorArgb = o.optLong("color", 0xFF0F172AL),
                    isNewText = o.optBoolean("isNew", false)
                )
            )
        }
        return list
    }

    fun serializeEmbeddedImages(list: List<PdfEmbeddedImageItem>): JSONArray {
        val arr = JSONArray()
        list.forEach { img ->
            arr.put(JSONObject().apply {
                put("id", img.id)
                put("pageIndex", img.pageIndex)
                put("orig", rectToJson(img.originalBounds))
                put("curr", rectToJson(img.currentBounds))
                put("deleted", img.deleted)
            })
        }
        return arr
    }

    fun deserializeEmbeddedImages(arr: JSONArray?): List<PdfEmbeddedImageItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<PdfEmbeddedImageItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val orig = o.optJSONObject("orig") ?: continue
            val curr = o.optJSONObject("curr") ?: continue
            list.add(
                PdfEmbeddedImageItem(
                    id = o.optString("id"),
                    pageIndex = o.optInt("pageIndex", 0),
                    originalBounds = jsonToRect(orig),
                    currentBounds = jsonToRect(curr),
                    deleted = o.optBoolean("deleted", false)
                )
            )
        }
        return list
    }

    fun serializeHeaderFooter(cfg: HeaderFooterConfig): JSONObject = JSONObject().apply {
        put("hl", cfg.headerLeft)
        put("hc", cfg.headerCenter)
        put("hr", cfg.headerRight)
        put("fl", cfg.footerLeft)
        put("fc", cfg.footerCenter)
        put("fr", cfg.footerRight)
        put("pn", cfg.pageNumberEnabled)
        put("be", cfg.batesEnabled)
        put("bp", cfg.batesPrefix)
        put("bs", cfg.batesStartNumber)
        put("bd", cfg.batesDigits)
        put("fs", cfg.fontSizePt.toDouble())
        put("c", cfg.colorArgb)
    }

    fun deserializeHeaderFooter(o: JSONObject?): HeaderFooterConfig {
        if (o == null) return HeaderFooterConfig()
        return HeaderFooterConfig(
            headerLeft = o.optString("hl"),
            headerCenter = o.optString("hc"),
            headerRight = o.optString("hr"),
            footerLeft = o.optString("fl"),
            footerCenter = o.optString("fc"),
            footerRight = o.optString("fr"),
            pageNumberEnabled = o.optBoolean("pn", false),
            batesEnabled = o.optBoolean("be", false),
            batesPrefix = o.optString("bp", "DOC-"),
            batesStartNumber = o.optInt("bs", 1),
            batesDigits = o.optInt("bd", 6),
            fontSizePt = o.optDouble("fs", 9.0).toFloat(),
            colorArgb = o.optLong("c", 0xFF475569L)
        )
    }

    fun serializeWatermark(w: WatermarkConfig): JSONObject = JSONObject().apply {
        put("en", w.enabled)
        put("tx", w.text)
        put("fs", w.fontSizePt.toDouble())
        put("op", w.opacity.toDouble())
        put("rot", w.rotationDeg.toDouble())
        put("c", w.colorArgb)
    }

    fun deserializeWatermark(o: JSONObject?): WatermarkConfig {
        if (o == null) return WatermarkConfig()
        return WatermarkConfig(
            enabled = o.optBoolean("en", false),
            text = o.optString("tx", "CONFIDENTIAL"),
            fontSizePt = o.optDouble("fs", 44.0).toFloat(),
            opacity = o.optDouble("op", 0.2).toFloat(),
            rotationDeg = o.optDouble("rot", -35.0).toFloat(),
            colorArgb = o.optLong("c", 0xFFDC2626L)
        )
    }

    fun serializeBackground(bg: BackgroundConfig): JSONObject = JSONObject().apply {
        put("en", bg.enabled)
        put("c", bg.colorArgb)
        put("op", bg.opacity.toDouble())
    }

    fun deserializeBackground(o: JSONObject?): BackgroundConfig {
        if (o == null) return BackgroundConfig()
        return BackgroundConfig(
            enabled = o.optBoolean("en", false),
            colorArgb = o.optLong("c", 0xFFFEF9C3L),
            opacity = o.optDouble("op", 0.35).toFloat()
        )
    }

    fun serializeLinks(list: List<PdfLinkItem>): JSONArray {
        val arr = JSONArray()
        list.forEach { l ->
            arr.put(JSONObject().apply {
                put("id", l.id)
                put("pageIndex", l.pageIndex)
                put("bounds", rectToJson(l.bounds))
                put("label", l.label)
                put("custom", l.isCustomCreated)
                put("deleted", l.deleted)
                when (val t = l.target) {
                    is LinkTarget.ExternalUrl -> {
                        put("kind", "url")
                        put("url", t.url)
                    }
                    is LinkTarget.InternalPage -> {
                        put("kind", "page")
                        put("targetPage", t.targetPageIndex)
                    }
                }
            })
        }
        return arr
    }

    fun deserializeLinks(arr: JSONArray?): List<PdfLinkItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<PdfLinkItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val bObj = o.optJSONObject("bounds") ?: continue
            val target = when (o.optString("kind")) {
                "page" -> LinkTarget.InternalPage(o.optInt("targetPage", 0))
                else -> LinkTarget.ExternalUrl(o.optString("url"))
            }
            list.add(
                PdfLinkItem(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    pageIndex = o.optInt("pageIndex", 0),
                    bounds = jsonToRect(bObj),
                    label = o.optString("label"),
                    target = target,
                    isCustomCreated = o.optBoolean("custom", false),
                    deleted = o.optBoolean("deleted", false)
                )
            )
        }
        return list
    }

    fun serializeRedactionMarks(list: List<RedactionMark>): JSONArray {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("pageIndex", m.pageIndex)
                put("bounds", rectToJson(m.bounds))
            })
        }
        return arr
    }

    fun deserializeRedactionMarks(arr: JSONArray?): List<RedactionMark> {
        if (arr == null) return emptyList()
        val list = mutableListOf<RedactionMark>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val bObj = o.optJSONObject("bounds") ?: continue
            list.add(
                RedactionMark(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    pageIndex = o.optInt("pageIndex", 0),
                    bounds = jsonToRect(bObj)
                )
            )
        }
        return list
    }
}
