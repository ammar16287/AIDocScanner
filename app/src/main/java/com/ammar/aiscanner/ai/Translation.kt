package com.ammar.aiscanner.ai

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation as MlTranslation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await
import java.util.Locale

/** On-device translation (ML Kit). Each language model is ~30 MB and downloads once. */
object Translation {

    data class Language(val code: String, val name: String)

    /** All languages ML Kit can translate, sorted by display name. */
    val languages: List<Language> by lazy {
        TranslateLanguage.getAllLanguages()
            .map { Language(it, Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { c -> c.uppercase() }) }
            .sortedBy { it.name }
    }

    /** BCP-47 code of the text's language, or null if unknown. */
    suspend fun detect(text: String): String? = try {
        val code = LanguageIdentification.getClient().identifyLanguage(text.take(2000)).await()
        if (code == "und") null else code
    } catch (e: Exception) {
        null
    }

    suspend fun translate(text: String, target: String, onStatus: (String) -> Unit): String {
        val sourceTag = detect(text) ?: "en"
        val source = TranslateLanguage.fromLanguageTag(sourceTag)
            ?: throw IllegalArgumentException("The document's language ($sourceTag) can't be translated offline")
        if (source == target) return text
        val translator = MlTranslation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
        )
        try {
            onStatus("Downloading language pack (first time only)...")
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            onStatus("Translating...")
            // Translate line by line to keep the layout and stay under model input limits.
            val out = ArrayList<String>()
            for (line in text.lines()) {
                out += if (line.isBlank()) line else translator.translate(line).await()
            }
            return out.joinToString("\n")
        } finally {
            translator.close()
        }
    }
}
