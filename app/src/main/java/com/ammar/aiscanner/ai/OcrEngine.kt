package com.ammar.aiscanner.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File

/** On-device text recognition (ML Kit, works offline). */
object OcrEngine {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(context: Context, file: File): String = try {
        val image = InputImage.fromFilePath(context, Uri.fromFile(file))
        recognizer.process(image).await().text
    } catch (e: Exception) {
        ""
    }
}
