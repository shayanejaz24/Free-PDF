package com.example.freepdf.engine

import com.example.freepdf.model.FormFieldType
import com.example.freepdf.model.MarkupKind
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfAnnotation
import com.example.freepdf.model.PdfFontFamily
import com.example.freepdf.model.PdfFormFieldItem
import com.example.freepdf.model.ShapeKind
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceCharacteristicsDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDListBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Handles PDFBox AcroForm inspection, interactive field creation/filling/flattening,
 * and burning Phase 2 annotations (markups, ink, shapes, text boxes, notes, stamps, images, signatures)
 * cleanly into exported PDF pages.
 */
object PdfAnnotationEngine {

    fun extractFormFields(doc: PDDocument): List<PdfFormFieldItem> {
        val acroForm = doc.documentCatalog?.acroForm ?: return emptyList()
        val result = mutableListOf<PdfFormFieldItem>()
        val pages = doc.pages

        for (field in acroForm.fieldTree) {
            val fieldName = field.fullyQualifiedName ?: continue
            val widgets = field.widgets
            if (widgets.isNullOrEmpty()) continue

            for ((wIdx, widget) in widgets.withIndex()) {
                val page = widget.page ?: continue
                val pageIndex = pages.indexOf(page)
                if (pageIndex < 0) continue

                val rect = widget.rectangle ?: continue
                val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
                val normRect = pdfRectToNormalized(rect, box)

                val item = when (field) {
                    is PDCheckBox -> PdfFormFieldItem(
                        id = "${fieldName}_$wIdx",
                        name = fieldName,
                        pageIndex = pageIndex,
                        type = FormFieldType.CHECKBOX,
                        bounds = normRect,
                        value = field.valueAsString ?: "",
                        checked = field.isChecked
                    )
                    is PDRadioButton -> {
                        val opts = field.onValues?.toList().orEmpty()
                        val selectedOpt = opts.getOrNull(wIdx) ?: field.valueAsString ?: "Choice${wIdx + 1}"
                        PdfFormFieldItem(
                            id = "${fieldName}_$wIdx",
                            name = fieldName,
                            pageIndex = pageIndex,
                            type = FormFieldType.RADIO,
                            bounds = normRect,
                            value = selectedOpt,
                            checked = field.valueAsString == selectedOpt,
                            options = opts.ifEmpty { listOf("Option 1", "Option 2") }
                        )
                    }
                    is PDComboBox -> PdfFormFieldItem(
                        id = "${fieldName}_$wIdx",
                        name = fieldName,
                        pageIndex = pageIndex,
                        type = FormFieldType.DROPDOWN,
                        bounds = normRect,
                        value = field.value?.firstOrNull().orEmpty(),
                        options = field.options?.toList().orEmpty()
                    )
                    is PDListBox -> PdfFormFieldItem(
                        id = "${fieldName}_$wIdx",
                        name = fieldName,
                        pageIndex = pageIndex,
                        type = FormFieldType.DROPDOWN,
                        bounds = normRect,
                        value = field.value?.firstOrNull().orEmpty(),
                        options = field.options?.toList().orEmpty()
                    )
                    is PDTextField -> PdfFormFieldItem(
                        id = "${fieldName}_$wIdx",
                        name = fieldName,
                        pageIndex = pageIndex,
                        type = FormFieldType.TEXT,
                        bounds = normRect,
                        value = field.value ?: ""
                    )
                    else -> PdfFormFieldItem(
                        id = "${fieldName}_$wIdx",
                        name = fieldName,
                        pageIndex = pageIndex,
                        type = FormFieldType.TEXT,
                        bounds = normRect,
                        value = field.valueAsString ?: ""
                    )
                }
                result.add(item)
            }
        }
        return result
    }

    fun applyAnnotationsAndForms(
        doc: PDDocument,
        annotations: List<PdfAnnotation>,
        formFields: List<PdfFormFieldItem>,
        flattenForms: Boolean
    ) {
        val byPage = annotations.groupBy { it.pageIndex }
        byPage.forEach { (pageIndex, pageAnns) ->
            if (pageIndex in 0 until doc.numberOfPages) {
                val page = doc.getPage(pageIndex)
                drawPageAnnotations(doc, page, pageAnns)
            }
        }

        if (formFields.isNotEmpty()) {
            applyFormFields(doc, formFields, flattenForms)
        }
    }

    private fun drawPageAnnotations(
        doc: PDDocument,
        page: PDPage,
        annotations: List<PdfAnnotation>
    ) {
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER

        // Add sticky note popup annotations to the page annotation dictionary
        for (ann in annotations) {
            if (ann is PdfAnnotation.StickyNote) {
                val px = box.lowerLeftX + ann.position.x * box.width
                val py = box.lowerLeftY + (1f - ann.position.y) * box.height
                val note = PDAnnotationText().apply {
                    name = ann.id
                    contents = ann.comment
                    rectangle = PDRectangle(px - 10f, py - 10f, 20f, 20f)
                    color = argbToPdColor(ann.colorArgb)
                }
                page.annotations.add(note)
            }
        }

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            for (ann in annotations) {
                when (ann) {
                    is PdfAnnotation.TextMarkup -> drawTextMarkup(cs, box, ann)
                    is PdfAnnotation.Ink -> drawInk(cs, box, ann)
                    is PdfAnnotation.Shape -> drawShape(cs, box, ann)
                    is PdfAnnotation.TextBox -> drawTextBox(doc, cs, box, ann)
                    is PdfAnnotation.StickyNote -> drawStickyPinVisual(cs, box, ann)
                    is PdfAnnotation.Stamp -> drawStamp(doc, cs, box, ann)
                    is PdfAnnotation.ImageItem -> drawImageItem(doc, cs, box, ann)
                }
            }
        }
    }

    private fun drawTextMarkup(
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.TextMarkup
    ) {
        val (r, g, b) = argbToRgbInts(ann.colorArgb)
        for (rect in ann.rects) {
            val pdfRect = normalizedToPdfRect(rect, box)
            when (ann.kind) {
                MarkupKind.HIGHLIGHT -> {
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = 0.35f
                    }
                    cs.saveGraphicsState()
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(r, g, b)
                    cs.addRect(pdfRect.lowerLeftX, pdfRect.lowerLeftY, pdfRect.width, pdfRect.height)
                    cs.fill()
                    cs.restoreGraphicsState()
                }
                MarkupKind.UNDERLINE -> {
                    cs.setStrokingColor(r, g, b)
                    cs.setLineWidth(1.5f)
                    cs.moveTo(pdfRect.lowerLeftX, pdfRect.lowerLeftY + 1f)
                    cs.lineTo(pdfRect.upperRightX, pdfRect.lowerLeftY + 1f)
                    cs.stroke()
                }
                MarkupKind.STRIKETHROUGH -> {
                    val midY = pdfRect.lowerLeftY + pdfRect.height / 2f
                    cs.setStrokingColor(r, g, b)
                    cs.setLineWidth(1.5f)
                    cs.moveTo(pdfRect.lowerLeftX, midY)
                    cs.lineTo(pdfRect.upperRightX, midY)
                    cs.stroke()
                }
            }
        }
    }

    private fun drawInk(
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.Ink
    ) {
        val (r, g, b) = argbToRgbInts(ann.colorArgb)
        val baseWidth = ann.strokeWidthPt.coerceIn(0.8f, 14f)
        cs.setStrokingColor(r, g, b)
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)

        ann.strokes.forEachIndexed { strokeIdx, stroke ->
            if (stroke.size < 2) return@forEachIndexed
            val pressures = ann.strokePressures.getOrNull(strokeIdx)
            if (pressures != null && pressures.size == stroke.size) {
                for (i in 0 until stroke.size - 1) {
                    val p0 = stroke[i]
                    val p1 = stroke[i + 1]
                    val avgPressure = ((pressures[i] + pressures[i + 1]) * 0.5f).coerceIn(0.15f, 1.25f)
                    cs.setLineWidth((baseWidth * (0.45f + 0.95f * avgPressure)).coerceIn(0.6f, 20f))
                    cs.moveTo(
                        box.lowerLeftX + p0.x * box.width,
                        box.lowerLeftY + (1f - p0.y) * box.height
                    )
                    cs.lineTo(
                        box.lowerLeftX + p1.x * box.width,
                        box.lowerLeftY + (1f - p1.y) * box.height
                    )
                    cs.stroke()
                }
            } else {
                cs.setLineWidth(baseWidth)
                val first = stroke.first()
                cs.moveTo(
                    box.lowerLeftX + first.x * box.width,
                    box.lowerLeftY + (1f - first.y) * box.height
                )
                for (i in 1 until stroke.size) {
                    val pt = stroke[i]
                    cs.lineTo(
                        box.lowerLeftX + pt.x * box.width,
                        box.lowerLeftY + (1f - pt.y) * box.height
                    )
                }
                cs.stroke()
            }
        }
    }

    private fun drawShape(
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.Shape
    ) {
        val (r, g, b) = argbToRgbInts(ann.colorArgb)
        cs.setStrokingColor(r, g, b)
        cs.setLineWidth(ann.strokeWidthPt.coerceIn(0.8f, 12f))

        val x1 = box.lowerLeftX + ann.start.x * box.width
        val y1 = box.lowerLeftY + (1f - ann.start.y) * box.height
        val x2 = box.lowerLeftX + ann.end.x * box.width
        val y2 = box.lowerLeftY + (1f - ann.end.y) * box.height

        when (ann.shapeKind) {
            ShapeKind.RECTANGLE -> {
                val left = min(x1, x2)
                val bottom = min(y1, y2)
                cs.addRect(left, bottom, max(2f, kotlin.math.abs(x2 - x1)), max(2f, kotlin.math.abs(y2 - y1)))
                cs.stroke()
            }
            ShapeKind.ELLIPSE -> {
                val left = min(x1, x2)
                val bottom = min(y1, y2)
                val w = max(4f, kotlin.math.abs(x2 - x1))
                val h = max(4f, kotlin.math.abs(y2 - y1))
                val cx = left + w / 2f
                val cy = bottom + h / 2f
                val rx = w / 2f
                val ry = h / 2f
                val k = 0.5522847498f
                cs.moveTo(cx + rx, cy)
                cs.curveTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry)
                cs.curveTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy)
                cs.curveTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry)
                cs.curveTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy)
                cs.closePath()
                cs.stroke()
            }
            ShapeKind.LINE -> {
                cs.moveTo(x1, y1)
                cs.lineTo(x2, y2)
                cs.stroke()
            }
            ShapeKind.ARROW -> {
                cs.moveTo(x1, y1)
                cs.lineTo(x2, y2)
                cs.stroke()

                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val headLen = max(10.0, ann.strokeWidthPt * 4.2)
                val wingAngle = Math.toRadians(28.0)
                val ax1 = (x2 - headLen * cos(angle - wingAngle)).toFloat()
                val ay1 = (y2 - headLen * sin(angle - wingAngle)).toFloat()
                val ax2 = (x2 - headLen * cos(angle + wingAngle)).toFloat()
                val ay2 = (y2 - headLen * sin(angle + wingAngle)).toFloat()
                cs.moveTo(ax1, ay1)
                cs.lineTo(x2, y2)
                cs.lineTo(ax2, ay2)
                cs.stroke()
            }
        }
    }

    private fun drawTextBox(
        doc: PDDocument,
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.TextBox
    ) {
        val (r, g, b) = argbToRgbInts(ann.colorArgb)
        val pdfRect = normalizedToPdfRect(ann.bounds, box)
        val fontSize = ann.fontSizePt.coerceIn(8f, 42f)
        val lines = ann.text.lines().ifEmpty { listOf("") }
        val font = PdfFontProvider.resolveFontForText(doc, ann.text, PdfFontFamily.HELVETICA)
        var y = pdfRect.upperRightY - fontSize
        cs.setNonStrokingColor(r, g, b)
        for (line in lines) {
            val safe = PdfFontProvider.filterEncodableText(font, line).trimEnd()
            if (safe.isNotEmpty()) {
                cs.beginText()
                cs.setFont(font, fontSize)
                cs.newLineAtOffset(pdfRect.lowerLeftX + 2f, y)
                cs.showText(safe)
                cs.endText()
            }
            y -= fontSize * 1.25f
        }
    }

    private fun drawStickyPinVisual(
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.StickyNote
    ) {
        val (r, g, b) = argbToRgbInts(ann.colorArgb)
        val px = box.lowerLeftX + ann.position.x * box.width
        val py = box.lowerLeftY + (1f - ann.position.y) * box.height
        cs.setNonStrokingColor(r, g, b)
        cs.addRect(px - 8f, py - 8f, 16f, 16f)
        cs.fill()
    }

    private fun drawStamp(
        doc: PDDocument,
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.Stamp
    ) {
        val (r, g, b) = argbToRgbInts(ann.colorArgb)
        val pdfRect = normalizedToPdfRect(ann.bounds, box)
        cs.setStrokingColor(r, g, b)
        cs.setLineWidth(2f)
        cs.addRect(pdfRect.lowerLeftX, pdfRect.lowerLeftY, pdfRect.width, pdfRect.height)
        cs.stroke()

        val rawLabel = ann.label.uppercase()
        val font = PdfFontProvider.resolveFontForText(doc, rawLabel, PdfFontFamily.HELVETICA, bold = true)
        val label = PdfFontProvider.filterEncodableText(font, rawLabel).trim()
        val fontSize = (pdfRect.height * 0.45f).coerceIn(10f, 20f)
        cs.setNonStrokingColor(r, g, b)
        if (label.isNotEmpty()) {
            cs.beginText()
            cs.setFont(font, fontSize)
            cs.newLineAtOffset(pdfRect.lowerLeftX + 8f, pdfRect.lowerLeftY + (pdfRect.height - fontSize) / 2f + 2f)
            cs.showText(label)
            cs.endText()
        }
    }

    private fun drawImageItem(
        doc: PDDocument,
        cs: PDPageContentStream,
        box: PDRectangle,
        ann: PdfAnnotation.ImageItem
    ) {
        val imgFile = File(ann.imagePath)
        if (!imgFile.exists()) return
        val pdImage = PDImageXObject.createFromFile(imgFile.absolutePath, doc)
        val pdfRect = normalizedToPdfRect(ann.bounds, box)
        cs.drawImage(pdImage, pdfRect.lowerLeftX, pdfRect.lowerLeftY, pdfRect.width, pdfRect.height)
    }

    private fun applyFormFields(
        doc: PDDocument,
        formFields: List<PdfFormFieldItem>,
        flattenForms: Boolean
    ) {
        val catalog = doc.documentCatalog
        val acroForm = catalog.acroForm ?: PDAcroForm(doc).also {
            it.defaultResources = PDResources().apply {
                put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            }
            it.defaultAppearance = "/Helv 11 Tf 0 g"
            catalog.acroForm = it
        }
        if (acroForm.defaultResources == null) {
            acroForm.defaultResources = PDResources().apply {
                put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            }
        }

        // Update existing fields
        for (item in formFields.filterNot { it.isCustomCreated }) {
            val field = acroForm.getField(item.name) ?: continue
            runCatching {
                when (field) {
                    is PDCheckBox -> if (item.checked) field.check() else field.unCheck()
                    is PDRadioButton -> if (item.checked && item.value.isNotEmpty()) field.setValue(item.value)
                    is PDComboBox -> if (item.value.isNotEmpty()) field.setValue(item.value)
                    is PDListBox -> if (item.value.isNotEmpty()) field.setValue(item.value)
                    is PDTextField -> field.setValue(item.value)
                    else -> field.setValue(item.value)
                }
            }
        }

        // Create user-authored form fields
        for (item in formFields.filter { it.isCustomCreated }) {
            if (item.pageIndex !in 0 until doc.numberOfPages) continue
            val page = doc.getPage(item.pageIndex)
            val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
            val pdfRect = normalizedToPdfRect(item.bounds, box)
            val uniqueName = "${item.name}_${item.id.take(6)}"

            val appearance = PDAppearanceCharacteristicsDictionary(
                COSDictionary()
            ).apply {
                borderColour = PDColor(floatArrayOf(0.2f, 0.25f, 0.35f), PDDeviceRGB.INSTANCE)
                background = PDColor(floatArrayOf(0.96f, 0.97f, 1f), PDDeviceRGB.INSTANCE)
            }

            when (item.type) {
                FormFieldType.TEXT -> {
                    val tf = PDTextField(acroForm).apply {
                        partialName = uniqueName
                        defaultAppearance = "/Helv 11 Tf 0 g"
                    }
                    val widget = tf.widgets.firstOrNull() ?: PDAnnotationWidget().also { tf.widgets = listOf(it) }
                    widget.rectangle = pdfRect
                    widget.page = page
                    widget.appearanceCharacteristics = appearance
                    page.annotations.add(widget)
                    acroForm.fields.add(tf)
                    if (item.value.isNotEmpty()) tf.setValue(item.value)
                }
                FormFieldType.CHECKBOX -> {
                    val cb = PDCheckBox(acroForm).apply {
                        partialName = uniqueName
                    }
                    val widget = cb.widgets.firstOrNull() ?: PDAnnotationWidget().also { cb.widgets = listOf(it) }
                    widget.rectangle = pdfRect
                    widget.page = page
                    widget.appearanceCharacteristics = appearance
                    page.annotations.add(widget)
                    acroForm.fields.add(cb)
                    if (item.checked) runCatching { cb.check() }
                }
                FormFieldType.RADIO -> {
                    val rb = PDRadioButton(acroForm).apply {
                        partialName = uniqueName
                        exportValues = item.options.ifEmpty { listOf("Yes") }
                    }
                    val widget = PDAnnotationWidget().apply {
                        rectangle = pdfRect
                        this.page = page
                        appearanceCharacteristics = appearance
                        setAppearanceState(if (item.checked) "Yes" else "Off")
                    }
                    rb.widgets = listOf(widget)
                    page.annotations.add(widget)
                    acroForm.fields.add(rb)
                    if (item.checked) runCatching { rb.setValue(item.options.firstOrNull() ?: "Yes") }
                }
                FormFieldType.DROPDOWN -> {
                    val combo = PDComboBox(acroForm).apply {
                        partialName = uniqueName
                        defaultAppearance = "/Helv 11 Tf 0 g"
                        setOptions(item.options.ifEmpty { listOf("Option A", "Option B", "Option C") })
                    }
                    val widget = combo.widgets.firstOrNull() ?: PDAnnotationWidget().also { combo.widgets = listOf(it) }
                    widget.rectangle = pdfRect
                    widget.page = page
                    widget.appearanceCharacteristics = appearance
                    page.annotations.add(widget)
                    acroForm.fields.add(combo)
                    if (item.value.isNotEmpty()) runCatching { combo.setValue(item.value) }
                }
            }
        }

        if (flattenForms) {
            runCatching { acroForm.flatten() }
        }
    }

    fun pdfRectToNormalized(rect: PDRectangle, pageBox: PDRectangle): NormalizedRect {
        val pw = max(1f, pageBox.width)
        val ph = max(1f, pageBox.height)
        val left = ((rect.lowerLeftX - pageBox.lowerLeftX) / pw).coerceIn(0f, 1f)
        val right = ((rect.upperRightX - pageBox.lowerLeftX) / pw).coerceIn(0f, 1f)
        val top = (1f - (rect.upperRightY - pageBox.lowerLeftY) / ph).coerceIn(0f, 1f)
        val bottom = (1f - (rect.lowerLeftY - pageBox.lowerLeftY) / ph).coerceIn(0f, 1f)
        return NormalizedRect(
            left = min(left, right),
            top = min(top, bottom),
            right = max(left, right),
            bottom = max(top, bottom)
        )
    }

    fun normalizedToPdfRect(norm: NormalizedRect, pageBox: PDRectangle): PDRectangle {
        val x = pageBox.lowerLeftX + norm.left * pageBox.width
        val w = max(2f, (norm.right - norm.left) * pageBox.width)
        val y = pageBox.lowerLeftY + (1f - norm.bottom) * pageBox.height
        val h = max(2f, (norm.bottom - norm.top) * pageBox.height)
        return PDRectangle(x, y, w, h)
    }

    private fun argbToRgbInts(argb: Long): Triple<Int, Int, Int> {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return Triple(r, g, b)
    }

    private fun argbToPdColor(argb: Long): PDColor {
        val (r, g, b) = argbToRgbInts(argb)
        return PDColor(floatArrayOf(r / 255f, g / 255f, b / 255f), PDDeviceRGB.INSTANCE)
    }
}
