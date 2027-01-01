package com.ammar.aiscanner.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Text-to-speech for a document's text (free accessibility feature). */
class ReadAloud(context: Context) {
    var speaking by mutableStateOf(false)
        private set
    private var ready = false
    private var pending: Pair<String, String?>? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        pending?.let { (t, lang) -> pending = null; speak(t, lang) }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { if (utteranceId == LAST) speaking = false }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { speaking = false }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { speaking = false }
        })
    }

    /** [language] is a BCP-47 code from language detection; falls back to the phone's language. */
    fun speak(text: String, language: String?) {
        if (!ready) {
            pending = text to language
            speaking = true
            return
        }
        val locale = language?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault()
        if (tts.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) tts.language = locale
        val max = TextToSpeech.getMaxSpeechInputLength() - 100
        val chunks = text.split(Regex("\\n\\s*\\n")).flatMap { it.chunked(max) }.filter { it.isNotBlank() }
        if (chunks.isEmpty()) return
        speaking = true
        chunks.forEachIndexed { i, c ->
            tts.speak(c, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null,
                if (i == chunks.lastIndex) LAST else "part$i")
        }
    }

    fun stop() {
        pending = null
        tts.stop()
        speaking = false
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    private companion object {
        const val LAST = "last"
    }
}

@Composable
fun rememberReadAloud(): ReadAloud {
    val context = LocalContext.current
    val ra = remember { ReadAloud(context) }
    DisposableEffect(ra) { onDispose { ra.shutdown() } }
    return ra
}
