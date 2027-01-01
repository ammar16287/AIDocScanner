package com.ammar.aiscanner.ai

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Insight(
    val category: String,
    val title: String,
    val tags: List<String>,
    val summary: String
)

/**
 * Offline "smart classify": keyword scoring for the document type, plus
 * regex extraction of dates, totals, emails and phone numbers.
 */
object SmartClassifier {

    private val rules: List<Pair<String, List<String>>> = listOf(
        "Receipt" to listOf("receipt", "subtotal", "cash", "change due", "thank you", "pos", "qty", "store", "cashier", "total"),
        "Invoice" to listOf("invoice", "bill to", "due date", "invoice no", "amount due", "payment terms", "ship to", "vat", "ntn", "balance due"),
        "ID Card" to listOf("identity", "national", "date of birth", "nationality", "passport", "licence", "license", "cnic", "id no", "date of expiry"),
        "Business Card" to listOf("www.", "mobile", "tel", "ceo", "manager", "director", "linkedin", "fax"),
        "Contract" to listOf("agreement", "hereby", "party", "parties", "terms and conditions", "witness", "clause", "shall"),
        "Letter" to listOf("dear", "sincerely", "regards", "subject:", "to whom it may concern", "yours"),
        "Form" to listOf("name:", "address:", "signature:", "please fill", "applicant", "form", "date:"),
        "Notes" to listOf("note", "todo", "meeting", "agenda", "lecture", "chapter", "homework")
    )

    private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val PHONE = Regex("\\+?\\d[\\d\\s-]{8,}\\d")
    private val DATE = Regex(
        "\\b(\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}\\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\.?,?\\s+\\d{2,4})\\b",
        RegexOption.IGNORE_CASE
    )
    private val AMOUNT = Regex("(?:Rs\\.?|PKR|USD|\\$|€|£)\\s?\\d[\\d,]*(?:\\.\\d{1,2})?", RegexOption.IGNORE_CASE)
    private val NUMBER = Regex("\\d[\\d,]*(?:\\.\\d{1,2})?")

    fun emails(text: String) = EMAIL.findAll(text).map { it.value }.distinct().take(3).toList()
    fun phones(text: String) = PHONE.findAll(text).map { it.value.trim() }.filter { p -> p.count { it.isDigit() } in 10..15 }.distinct().take(3).toList()
    fun dates(text: String) = DATE.findAll(text).map { it.value }.filter(::plausibleDate).distinct().take(3).toList()

    /** Rejects number groups that only look like dates, e.g. a "70/15/15" ratio. */
    private fun plausibleDate(s: String): Boolean {
        val parts = Regex("\\d+").findAll(s).map { it.value.toInt() }.toList()
        if (parts.size != 3 || s.any { it.isLetter() }) return true // "1 Dec 2026", ISO etc. are checked by the regex
        val (a, b, c) = parts
        return if (a > 31) a in 1900..2100 && b in 1..12 && c in 1..31 // yyyy-mm-dd
        else a in 1..31 && b in 1..31 && (a <= 12 || b <= 12) && (c < 100 || c in 1900..2100)
    }
    fun amounts(text: String) = AMOUNT.findAll(text).map { it.value }.distinct().take(5).toList()

    /** The amount on the last "total" line (ignores subtotal). */
    fun findTotal(text: String): String? {
        val lines = text.lines()
        for (i in lines.indices.reversed()) {
            val l = lines[i].lowercase()
            if ("total" in l && "subtotal" !in l && "sub total" !in l) {
                NUMBER.findAll(lines[i]).lastOrNull()?.let { return it.value }
                lines.getOrNull(i + 1)?.let { next -> NUMBER.findAll(next).lastOrNull()?.let { return it.value } }
            }
        }
        return null
    }

    fun analyze(text: String): Insight {
        if (text.isBlank()) {
            val stamp = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date())
            return Insight("Photo", "Scan $stamp", listOf("photo"), "No text was found on these pages.")
        }
        val lower = text.lowercase()
        val best = rules.map { (cat, kws) -> cat to kws.count { lower.contains(it) } }
            .maxByOrNull { it.second }
        val category = if (best == null || best.second < 2) "Document" else best.first

        val emails = emails(text)
        val phones = phones(text)
        val dates = dates(text)
        val total = findTotal(text)

        val headline = text.lines().map { it.trim() }
            .firstOrNull { line -> line.length in 3..40 && line.count { it.isLetter() } >= 3 }
        val title = buildString {
            append(category)
            headline?.let { append(" - ").append(it.take(28)) }
            dates.firstOrNull()?.let { append(" - ").append(it) }
        }

        val tags = buildList {
            add(category.lowercase())
            if (total != null) add("has-total")
            emails.firstOrNull()?.substringAfter('@')?.substringBefore('.')?.let { add(it.lowercase()) }
        }.distinct()

        val summary = buildString {
            append("Type: ").append(category)
            dates.firstOrNull()?.let { append("\nDate: ").append(it) }
            total?.let { append("\nTotal: ").append(it) }
            emails.firstOrNull()?.let { append("\nEmail: ").append(it) }
            phones.firstOrNull()?.let { append("\nPhone: ").append(it) }
            val preview = text.replace(Regex("\\s+"), " ").trim().take(160)
            append("\nStarts with: \"").append(preview).append(if (text.length > 160) "...\"" else "\"")
        }
        return Insight(category, title, tags, summary)
    }
}
