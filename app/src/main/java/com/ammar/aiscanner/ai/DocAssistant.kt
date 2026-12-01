package com.ammar.aiscanner.ai

import com.ammar.aiscanner.util.Prefs

/**
 * Classifies documents and answers questions about them.
 * Uses Gemini when a key is set in Settings, otherwise works fully offline.
 */
class DocAssistant(private val prefs: Prefs) {

    val usesCloud: Boolean get() = prefs.geminiKey.isNotBlank()

    suspend fun analyze(text: String): Insight {
        val local = SmartClassifier.analyze(text)
        if (!usesCloud || text.isBlank()) return local
        return try {
            val prompt = """
                You classify scanned documents. Reply with exactly 3 lines and nothing else:
                CATEGORY: <one of Receipt, Invoice, ID Card, Business Card, Contract, Letter, Form, Notes, Document>
                TITLE: <short file title, max 6 words>
                SUMMARY: <one or two sentences with the key facts such as date, total, names>

                Document text:
            """.trimIndent() + "\n" + text.take(6000)
            val out = GeminiClient.generate(prefs.geminiKey, prefs.geminiModel, prompt)
            fun field(name: String) = out.lines()
                .firstOrNull { it.trim().startsWith("$name:", ignoreCase = true) }
                ?.substringAfter(":")?.trim()?.trim('*', ' ')
                ?.takeIf { it.isNotBlank() }
            val category = field("CATEGORY") ?: local.category
            Insight(
                category = category,
                title = field("TITLE") ?: local.title,
                tags = (listOf(category.lowercase()) + local.tags).distinct(),
                summary = field("SUMMARY") ?: local.summary
            )
        } catch (e: Exception) {
            local
        }
    }

    suspend fun ask(question: String, text: String): String {
        if (text.isBlank()) return "No text was found in this document, so there is nothing to answer from."
        if (usesCloud) {
            try {
                return GeminiClient.generate(
                    prefs.geminiKey, prefs.geminiModel,
                    "Answer the question using only this scanned document. Be brief. " +
                        "If the answer is not in it, say so.\n\nDocument:\n${text.take(12000)}\n\nQuestion: $question"
                )
            } catch (e: Exception) {
                return "(Gemini unavailable: ${e.message?.take(80)}. Offline answer below.)\n" + offlineAnswer(question, text)
            }
        }
        return offlineAnswer(question, text)
    }

    private fun offlineAnswer(question: String, text: String): String {
        val q = question.lowercase()
        if ("summar" in q || "about" in q) return SmartClassifier.analyze(text).summary
        if ("total" in q || "amount" in q || "how much" in q || "price" in q || "pay" in q) {
            val total = SmartClassifier.findTotal(text)
            val amounts = SmartClassifier.amounts(text)
            if (total != null) return "Total: $total" + if (amounts.isNotEmpty()) "\nAmounts found: ${amounts.joinToString(", ")}" else ""
            if (amounts.isNotEmpty()) return "Amounts found: ${amounts.joinToString(", ")}"
        }
        if ("date" in q || "when" in q) {
            SmartClassifier.dates(text).takeIf { it.isNotEmpty() }?.let { return "Dates found: ${it.joinToString(", ")}" }
        }
        if ("email" in q || "mail" in q) {
            SmartClassifier.emails(text).takeIf { it.isNotEmpty() }?.let { return "Email: ${it.joinToString(", ")}" }
        }
        if ("phone" in q || "number" in q || "contact" in q || "call" in q) {
            SmartClassifier.phones(text).takeIf { it.isNotEmpty() }?.let { return "Phone: ${it.joinToString(", ")}" }
        }

        val words = q.split(Regex("\\W+")).filter { it.length > 2 && it !in STOP_WORDS }
        val sentences = text.split(Regex("(?<=[.!?])\\s+|\\n")).map { it.trim() }.filter { it.length > 3 }
        val ranked = sentences
            .map { s -> s to words.count { w -> s.lowercase().contains(w) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(3)
        return if (ranked.isEmpty()) {
            "I couldn't find that in the document. (Offline mode: add a Gemini API key in Settings for smarter answers.)"
        } else {
            "From the document:\n" + ranked.joinToString("\n") { "- " + it.first }
        }
    }

    companion object {
        private val STOP_WORDS = setOf(
            "the", "and", "what", "which", "who", "where", "how", "does", "this", "that", "for",
            "are", "was", "with", "from", "document", "please", "tell", "about", "there", "any", "is"
        )
    }
}
