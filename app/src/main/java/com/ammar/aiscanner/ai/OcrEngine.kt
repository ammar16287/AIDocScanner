package com.ammar.aiscanner.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File

/** On-device text recognition (ML Kit, works offline). */
object OcrEngine {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    data class Page(val text: String, val rows: String)

    suspend fun read(context: Context, file: File): String = readDetailed(context, file)?.text.orEmpty()

    /** ML Kit's block order plus a row-by-row version (see [LayoutRows]). */
    suspend fun readPage(context: Context, file: File): Page {
        val result = readDetailed(context, file) ?: return Page("", "")
        val lines = result.textBlocks.flatMap { it.lines }.mapNotNull { l ->
            l.boundingBox?.let { b -> LayoutRows.Line(l.text, b.left, b.top, b.right, b.bottom) }
        }
        return Page(result.text, LayoutRows.join(lines))
    }

    /** Full result with line positions, used for the searchable-PDF text layer. */
    suspend fun readDetailed(context: Context, file: File): Text? = try {
        val image = InputImage.fromFilePath(context, Uri.fromFile(file))
        recognizer.process(image).await()
    } catch (e: Exception) {
        null
    }
}

/**
 * ML Kit groups text into column blocks, so on a receipt all item names come first and all
 * prices after them. This rebuilds visual rows from line positions, so "TOTAL Rs.  1,549.90"
 * stays on one line.
 */
object LayoutRows {
    data class Line(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val cy get() = (top + bottom) / 2f
        val h get() = (bottom - top).coerceAtLeast(1)
    }

    fun join(lines: List<Line>): String {
        val rows = mutableListOf<MutableList<Line>>()
        for (line in lines.sortedBy { it.cy }) {
            val row = rows.lastOrNull()
            val ref = row?.let { r -> r.sumOf { it.cy.toDouble() } / r.size }
            val tol = row?.let { r -> minOf(line.h, r.minOf { it.h }) * 0.5 }
            if (row != null && ref != null && tol != null && kotlin.math.abs(line.cy - ref) <= tol) row += line
            else rows += mutableListOf(line)
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.left }.joinToString("  ") { it.text } }
    }
}
