package com.ammar.aiscanner.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object FileShare {

    private fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)

    fun share(context: Context, files: List<File>, mime: String) {
        if (files.isEmpty()) return
        val uris = ArrayList(files.map { uriFor(context, it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris[0])
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share document"))
    }

    /** Writes the files into a folder the user picked. Returns how many were saved. */
    suspend fun saveToTree(context: Context, tree: Uri, files: List<File>, mime: String): Int =
        withContext(Dispatchers.IO) {
            val cr = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            var saved = 0
            files.forEach { f ->
                try {
                    val target = DocumentsContract.createDocument(cr, parent, mime, f.name) ?: return@forEach
                    cr.openOutputStream(target)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                    saved++
                } catch (e: Exception) {
                    // skip this file
                }
            }
            saved
        }
}
