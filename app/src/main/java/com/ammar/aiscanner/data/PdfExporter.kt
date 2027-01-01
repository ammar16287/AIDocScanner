package com.ammar.aiscanner.data

import android.content.Context
import android.graphics.BitmapFactory
import com.ammar.aiscanner.ai.OcrEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import java.io.File
import java.util.UUID

/**
 * Builds PDFs with PdfBox:
 *  - an invisible OCR text layer behind each page image, so any PDF reader can search and copy text.
 *  - [password]: AES-256 encryption; the password is needed to open the file.
 */
class PdfExporter(private val context: Context) {

    init { PDFBoxResourceLoader.init(context.applicationContext) }

    suspend fun write(
        doc: ScanDocument,
        out: File,
        password: String?,
        onPage: (Int, Int) -> Unit = { _, _ -> }
    ): File {
        val pages = doc.pageList()
        PDDocument().use { pdf ->
            pdf.documentInformation.title = doc.title
            pdf.documentInformation.creator = "AI Doc Scanner"
            pages.forEachIndexed { i, path ->
                onPage(i + 1, pages.size)
                val file = File(path)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@forEachIndexed

                val pw = A4_WIDTH
                val scale = pw / bounds.outWidth
                val ph = bounds.outHeight * scale
                val page = PDPage(PDRectangle(pw, ph))
                pdf.addPage(page)
                val image = file.inputStream().use { JPEGFactory.createFromStream(pdf, it) }

                PDPageContentStream(pdf, page).use { cs ->
                    cs.drawImage(image, 0f, 0f, pw, ph)
                    addTextLayer(cs, file, scale, ph)
                }
            }
            if (!password.isNullOrEmpty()) {
                val policy = StandardProtectionPolicy(UUID.randomUUID().toString(), password, AccessPermission())
                policy.encryptionKeyLength = 256
                pdf.protect(policy)
            }
            pdf.save(out)
        }
        return out
    }

    /** Invisible text (render mode NEITHER) placed exactly over each OCR line. */
    private suspend fun addTextLayer(cs: PDPageContentStream, file: File, scale: Float, ph: Float) {
        val result = OcrEngine.readDetailed(context, file) ?: return
        val font = PDType1Font.HELVETICA
        for (block in result.textBlocks) for (line in block.lines) {
            val box = line.boundingBox ?: continue
            val text = encodable(font, line.text)
            if (text.isBlank() || box.width() <= 0 || box.height() <= 0) continue
            val fontSize = (box.height() * scale * 0.85f).coerceAtLeast(1f)
            val natural = font.getStringWidth(text) / 1000f * fontSize
            if (natural <= 0f) continue
            try {
                cs.beginText()
                cs.setRenderingMode(RenderingMode.NEITHER)
                cs.setFont(font, fontSize)
                cs.setHorizontalScaling(box.width() * scale / natural * 100f)
                cs.newLineAtOffset(box.left * scale, ph - box.bottom * scale + box.height() * scale * 0.2f)
                cs.showText(text)
                cs.endText()
            } catch (e: Exception) {
                // Skip a line the font can't render.
            }
        }
    }

    /** Standard PDF fonts only cover Latin-1; drop anything else rather than failing the export. */
    private fun encodable(font: PDFont, s: String): String = buildString {
        s.forEach { c ->
            val ok = try {
                font.encode(c.toString()); true
            } catch (e: Exception) {
                false
            }
            if (ok) append(c)
        }
    }

    companion object {
        private const val A4_WIDTH = 595f
    }
}
