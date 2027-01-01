package com.ammar.aiscanner.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One scanned document. Page images live in files/docs/<id>/ and their
 * paths are stored in [pages] (newline separated, in page order).
 * [saved] is false while the scan is still a draft in Review.
 */
@Entity(tableName = "documents")
data class ScanDocument(
    @PrimaryKey val id: String,
    val title: String,
    val folder: String = "General",
    val category: String = "Document",
    val pages: String = "",
    val ocrText: String = "",
    val summary: String = "",
    val tags: String = "",
    val locked: Boolean = false,
    // Receipt / invoice details (filled by ReceiptParser, editable by the user)
    val merchant: String = "",
    /** yyyy-MM-dd, or blank if unknown. */
    val receiptDate: String = "",
    val total: String = "",
    val tax: String = "",
    val currency: String = "",
    val saved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun ScanDocument.pageList(): List<String> =
    if (pages.isBlank()) emptyList() else pages.split("\n").filter { it.isNotBlank() }

fun ScanDocument.isReceipt(): Boolean =
    category == "Receipt" || category == "Invoice" || total.isNotBlank()

fun ScanDocument.tagList(): List<String> =
    tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }

enum class ExportFormat(val label: String, val mime: String, val ext: String) {
    PDF("PDF", "application/pdf", "pdf"),
    PDF_PASSWORD("PDF with password", "application/pdf", "pdf"),
    JPG("JPG", "image/jpeg", "jpg"),
    TXT("TXT", "text/plain", "txt"),
    DOCX("DOCX (Word)", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx")
}

enum class EnhanceMode(val label: String) {
    AUTO("Auto enhance"),
    GRAY("Grayscale"),
    BW("Black & white")
}
