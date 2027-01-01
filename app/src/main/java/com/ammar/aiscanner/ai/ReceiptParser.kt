package com.ammar.aiscanner.ai

import java.text.SimpleDateFormat
import java.util.Locale

data class ReceiptInfo(
    val merchant: String,
    /** yyyy-MM-dd or blank. */
    val date: String,
    val total: String,
    val tax: String,
    val currency: String
)

/** Offline extraction of merchant, date, total and tax from receipt / invoice text. */
object ReceiptParser {

    private val NUMBER = Regex("\\d{1,3}(?:[,\\s]\\d{3})*(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?")
    private val NUMERIC_DATE = Regex("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})\\b")
    private val ISO_DATE = Regex("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val DAY_MONTH = Regex("\\b(\\d{1,2})\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?,?\\s+(\\d{2,4})\\b", RegexOption.IGNORE_CASE)
    private val MONTH_DAY = Regex("\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2}),?\\s+(\\d{2,4})\\b", RegexOption.IGNORE_CASE)
    private val TAX = Regex("\\b(tax|vat|gst|hst|pst|sales tax|service tax)\\b", RegexOption.IGNORE_CASE)
    private val TOTAL = Regex("\\b(grand total|total amount|amount due|balance due|total|net amount|amount payable)\\b", RegexOption.IGNORE_CASE)
    private val SKIP_MERCHANT = Regex("(receipt|invoice|welcome|tax|date|time|tel|phone|www\\.|http|^#)", RegexOption.IGNORE_CASE)

    /**
     * OCR often inserts spaces inside amounts: "2, 205.00" or "2,100. 00".
     * Re-join them so "2,205.00" is read as one number.
     */
    fun cleanNumbers(text: String): String = text
        .replace(Regex("(\\d),\\s+(\\d{3})(?!\\d)"), "$1,$2")
        .replace(Regex("(\\d)\\.\\s+(\\d{2})(?!\\d)"), "$1.$2")

    fun parse(rawText: String): ReceiptInfo {
        val text = cleanNumbers(rawText)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return ReceiptInfo(
            merchant = merchant(lines),
            date = date(text),
            total = total(lines),
            tax = tax(lines),
            currency = currency(text)
        )
    }

    private fun merchant(lines: List<String>): String =
        lines.take(6).firstOrNull { l ->
            l.length in 3..40 && l.count { it.isLetter() } >= 3 &&
                l.count { it.isDigit() } <= 2 && !SKIP_MERCHANT.containsMatchIn(l)
        }.orEmpty()

    /** Returns the amount in normalized form ("1234.50"), or blank. */
    fun normalize(raw: String): String {
        val cleaned = raw.replace(Regex("[,\\s]"), "")
        return cleaned.toDoubleOrNull()?.let { "%.2f".format(Locale.US, it) }.orEmpty()
    }

    private fun lastAmount(line: String): String? =
        NUMBER.findAll(line).map { it.value }.lastOrNull()?.let(::normalize)?.ifBlank { null }

    private fun total(lines: List<String>): String {
        for (i in lines.indices.reversed()) {
            val l = lines[i]
            if (TOTAL.containsMatchIn(l) && !l.contains("sub", ignoreCase = true) && !TAX.containsMatchIn(l)) {
                lastAmount(l)?.let { return it }
                lines.getOrNull(i + 1)?.let(::lastAmount)?.let { return it }
            }
        }
        // Fallback: the largest amount with decimals on the receipt.
        return lines.flatMap { l -> NUMBER.findAll(l).map { it.value }.filter { "." in it } }
            .mapNotNull { normalize(it).toDoubleOrNull() }
            .maxOrNull()?.let { "%.2f".format(Locale.US, it) }.orEmpty()
    }

    private fun tax(lines: List<String>): String {
        lines.forEachIndexed { i, l ->
            if (TAX.containsMatchIn(l) && !l.contains("incl", ignoreCase = true) && !l.contains("ntn", ignoreCase = true)) {
                // Skip percentages like "VAT 15%": take the last number that isn't followed by %.
                val amounts = NUMBER.findAll(l).filter { m -> l.getOrNull(m.range.last + 1) != '%' }.map { it.value }
                amounts.lastOrNull()?.let(::normalize)?.ifBlank { null }?.let { return it }
                lines.getOrNull(i + 1)?.let(::lastAmount)?.let { return it }
            }
        }
        return ""
    }

    private fun currency(text: String): String = when {
        Regex("\\b(Rs\\.?|PKR)", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "PKR"
        Regex("\\bINR\\b|₹").containsMatchIn(text) -> "INR"
        Regex("\\bAED\\b|د\\.إ").containsMatchIn(text) -> "AED"
        Regex("\\bSAR\\b").containsMatchIn(text) -> "SAR"
        text.contains("€") || Regex("\\bEUR\\b").containsMatchIn(text) -> "EUR"
        text.contains("£") || Regex("\\bGBP\\b").containsMatchIn(text) -> "GBP"
        text.contains("$") || Regex("\\bUSD\\b").containsMatchIn(text) -> "USD"
        else -> ""
    }

    private fun date(text: String): String {
        ISO_DATE.find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return iso(y.toInt(), mo.toInt(), d.toInt())
        }
        NUMERIC_DATE.find(text)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val y = m.groupValues[3].toInt()
            // Day-first unless that's impossible (e.g. 12/25/2024).
            return if (b > 12 && a <= 12) iso(y, a, b) else iso(y, b, a)
        }
        DAY_MONTH.find(text)?.let { m ->
            return iso(m.groupValues[3].toInt(), MONTHS.indexOf(m.groupValues[2].lowercase().take(3)) + 1, m.groupValues[1].toInt())
        }
        MONTH_DAY.find(text)?.let { m ->
            return iso(m.groupValues[3].toInt(), MONTHS.indexOf(m.groupValues[1].lowercase().take(3)) + 1, m.groupValues[2].toInt())
        }
        return ""
    }

    private fun iso(year: Int, month: Int, day: Int): String {
        val y = if (year < 100) 2000 + year else year
        if (month !in 1..12 || day !in 1..31 || y !in 1990..2100) return ""
        return "%04d-%02d-%02d".format(Locale.US, y, month, day)
    }

    fun isoFromMillis(millis: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(millis)
}
