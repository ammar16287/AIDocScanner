package com.ammar.aiscanner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max

/** Stores page images on disk and document records in Room; builds exports. */
class DocumentRepository(private val context: Context) {

    private val dao = AppDatabase.get(context).dao()
    private val root = File(context.filesDir, "docs").apply { mkdirs() }

    fun observeSaved(): Flow<List<ScanDocument>> = dao.observeSaved()
    fun observe(id: String): Flow<ScanDocument?> = dao.observe(id)
    suspend fun get(id: String): ScanDocument? = dao.get(id)

    suspend fun update(doc: ScanDocument) =
        dao.upsert(doc.copy(updatedAt = System.currentTimeMillis()))

    suspend fun delete(id: String) {
        dao.delete(id)
        withContext(Dispatchers.IO) { File(root, id).deleteRecursively() }
    }

    /** Removes drafts the user abandoned more than 6 hours ago. */
    suspend fun cleanupDrafts() {
        val cutoff = System.currentTimeMillis() - 6 * 60 * 60 * 1000L
        dao.drafts().filter { it.updatedAt < cutoff }.forEach { delete(it.id) }
    }

    // ---------- Import ----------

    private fun docDir(id: String) = File(root, id).apply { mkdirs() }

    private fun newPageFile(dir: File) =
        File(dir, "p_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")

    /** Copies scanned or picked images into app storage. Returns their paths. */
    suspend fun importImages(id: String, uris: List<Uri>): List<String> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { uri ->
                val bmp = try { decodeScaled(uri, MAX_DIM) } catch (e: Exception) { null }
                    ?: return@mapNotNull null
                val f = newPageFile(docDir(id))
                saveJpeg(bmp, f)
                bmp.recycle()
                f.absolutePath
            }
        }

    /**
     * ID card mode: puts the front and back scans onto one A4 page at real card size
     * (85.6 x 54 mm at 200 dpi), front on the top half and back on the bottom half.
     */
    suspend fun composeIdCard(id: String, uris: List<Uri>): List<String> = withContext(Dispatchers.IO) {
        val sides = uris.take(2).mapNotNull { uri -> try { decodeScaled(uri, MAX_DIM) } catch (e: Exception) { null } }
        if (sides.isEmpty()) return@withContext emptyList()
        val dpi = 200f
        val mm = dpi / 25.4f
        val pageW = (210 * mm).toInt()
        val pageH = (297 * mm).toInt()
        val page = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(page)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        sides.forEachIndexed { i, bmp ->
            // Box is landscape (85.6 x 54 mm) for landscape cards, portrait otherwise.
            val landscape = bmp.width >= bmp.height
            val boxW = (if (landscape) 85.6f else 54f) * mm
            val boxH = (if (landscape) 54f else 85.6f) * mm
            val s = minOf(boxW / bmp.width, boxH / bmp.height)
            val w = bmp.width * s
            val h = bmp.height * s
            val cx = pageW / 2f
            val cy = if (i == 0) pageH * 0.28f else pageH * 0.68f
            canvas.drawBitmap(bmp, null, RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), paint)
            bmp.recycle()
        }
        val f = newPageFile(docDir(id))
        saveJpeg(page, f)
        page.recycle()
        listOf(f.absolutePath)
    }

    /** Burns highlights, pen strokes and typed text into the page image. */
    suspend fun annotate(path: String, ops: List<AnnotationOp>): String = transform(path) { src ->
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        AnnotationRenderer.draw(Canvas(out), out.width.toFloat(), out.height.toFloat(), ops)
        out
    }

    /** Renders each page of a PDF to an image. */
    suspend fun importPdf(id: String, uri: Uri): List<String> = withContext(Dispatchers.IO) {
        val out = mutableListOf<String>()
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext out
        val renderer = PdfRenderer(pfd)
        try {
            val count = minOf(renderer.pageCount, 50)
            for (i in 0 until count) {
                val page = renderer.openPage(i)
                try {
                    val scale = (1600f / page.width).coerceIn(1f, 3f)
                    val w = (page.width * scale).toInt()
                    val h = (page.height * scale).toInt()
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val f = newPageFile(docDir(id))
                    saveJpeg(bmp, f)
                    bmp.recycle()
                    out += f.absolutePath
                } finally {
                    page.close()
                }
            }
        } finally {
            renderer.close()
            pfd.close()
        }
        out
    }

    // ---------- Page edits (each writes a new file so thumbnails refresh) ----------

    suspend fun rotate(path: String, degrees: Float = 90f): String = transform(path) { src ->
        val m = Matrix().apply { postRotate(degrees) }
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    suspend fun enhance(path: String, mode: EnhanceMode): String = transform(path) { src ->
        val cm = ColorMatrix()
        when (mode) {
            EnhanceMode.AUTO -> {
                cm.setSaturation(1.1f)
                cm.postConcat(contrast(1.3f, 12f))
            }
            EnhanceMode.GRAY -> {
                cm.setSaturation(0f)
                cm.postConcat(contrast(1.15f, 6f))
            }
            EnhanceMode.BW -> {
                cm.setSaturation(0f)
                cm.postConcat(contrast(2.6f, 20f))
            }
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        out
    }

    /** Places the signature at the bottom-right of the page. */
    suspend fun stampSignature(path: String, signature: Bitmap): String = transform(path) { src ->
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val sigW = out.width * 0.35f
        val sigH = sigW * signature.height / signature.width
        val margin = out.width * 0.05f
        val dst = RectF(out.width - sigW - margin, out.height - sigH - margin, out.width - margin, out.height - margin)
        canvas.drawBitmap(signature, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        out
    }

    private suspend fun transform(path: String, block: (Bitmap) -> Bitmap): String =
        withContext(Dispatchers.IO) {
            val old = File(path)
            val src = BitmapFactory.decodeFile(path) ?: return@withContext path
            val result = block(src)
            val f = newPageFile(old.parentFile ?: root)
            saveJpeg(result, f)
            if (result != src) result.recycle()
            src.recycle()
            old.delete()
            f.absolutePath
        }

    fun deletePageFile(path: String) {
        File(path).delete()
    }

    // ---------- Export ----------

    private val pdfExporter by lazy { PdfExporter(context) }

    suspend fun export(
        doc: ScanDocument,
        format: ExportFormat,
        password: String? = null,
        onProgress: (String) -> Unit = {}
    ): List<File> =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { deleteRecursively(); mkdirs() }
            val base = safeName(doc.title)
            when (format) {
                ExportFormat.PDF, ExportFormat.PDF_PASSWORD -> listOf(
                    pdfExporter.write(
                        doc, File(dir, "$base.pdf"),
                        password = if (format == ExportFormat.PDF_PASSWORD) password else null
                    ) { i, n -> onProgress("Making text searchable... page $i of $n") }
                )
                ExportFormat.JPG -> {
                    val pages = doc.pageList()
                    pages.mapIndexed { i, p ->
                        val name = if (pages.size == 1) "$base.jpg" else "${base}_${i + 1}.jpg"
                        File(p).copyTo(File(dir, name), overwrite = true)
                    }
                }
                ExportFormat.TXT -> listOf(File(dir, "$base.txt").apply { writeText(doc.ocrText) })
                ExportFormat.DOCX -> listOf(writeDocx(doc, File(dir, "$base.docx")))
            }
        }

    private fun writeDocx(doc: ScanDocument, out: File): File {
        fun esc(s: String) = s.filter { it == '\t' || it >= ' ' }
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val body = StringBuilder()
        body.append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"36\"/></w:rPr><w:t xml:space=\"preserve\">")
            .append(esc(doc.title)).append("</w:t></w:r></w:p>")
        if (doc.summary.isNotBlank()) {
            doc.summary.lines().forEach { line ->
                body.append("<w:p><w:r><w:rPr><w:i/><w:color w:val=\"555555\"/></w:rPr><w:t xml:space=\"preserve\">")
                    .append(esc(line)).append("</w:t></w:r></w:p>")
            }
            body.append("<w:p/>")
        }
        doc.ocrText.lines().forEach { line ->
            body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(esc(line)).append("</w:t></w:r></w:p>")
        }
        val documentXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
            body + "<w:sectPr/></w:body></w:document>"

        ZipOutputStream(out.outputStream()).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", RELS)
            put("word/document.xml", documentXml)
        }
        return out
    }

    // ---------- Helpers ----------

    private fun decodeScaled(uri: Uri, maxDim: Int): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (cr.openInputStream(uri) ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = (cr.openInputStream(uri) ?: return null).use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val largest = max(bmp.width, bmp.height)
        if (largest > maxDim) {
            val s = maxDim.toFloat() / largest
            val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
            if (scaled != bmp) bmp.recycle()
            bmp = scaled
        }

        val rotation = try {
            cr.openInputStream(uri)?.use { exifRotation(ExifInterface(it)) } ?: 0
        } catch (e: Exception) {
            0
        }
        if (rotation != 0) {
            val m = Matrix().apply { postRotate(rotation.toFloat()) }
            val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (r != bmp) bmp.recycle()
            bmp = r
        }
        return bmp
    }

    private fun exifRotation(e: ExifInterface): Int =
        when (e.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    private fun saveJpeg(bmp: Bitmap, file: File) {
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    private fun contrast(c: Float, brightness: Float): ColorMatrix {
        val t = (1f - c) * 128f + brightness
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun safeName(title: String): String =
        title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '_').take(60).ifBlank { "scan" }

    companion object {
        private const val MAX_DIM = 2400

        private const val CONTENT_TYPES =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
                "</Types>"

        private const val RELS =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
                "</Relationships>"
    }
}
