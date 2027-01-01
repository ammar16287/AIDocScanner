package com.ammar.aiscanner.cloud

import android.content.Context
import com.ammar.aiscanner.data.AppDatabase
import com.ammar.aiscanner.data.ScanDocument
import com.ammar.aiscanner.data.pageList
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backs up all saved documents (records + page images) as one zip in the
 * user's private Google Drive app folder (hidden from their Drive file list), and
 * restores it on any device signed in to the same Google account.
 *
 * Needs an Android OAuth client in Google Cloud Console for this package and signing key,
 * with the Drive API enabled. No client secret is stored in the app.
 */
class DriveBackup(private val context: Context) {

    private val dao = AppDatabase.get(context).dao()
    private val docsRoot = File(context.filesDir, "docs")

    fun authorizationRequest(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Returns a token without UI if the user already granted access, else the result needing a resolution. */
    suspend fun authorize(): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(authorizationRequest()).await()

    // ---------- Backup ----------

    suspend fun backup(token: String, onProgress: (String) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        val docs = dao.allSaved()
        onProgress("Packing ${docs.size} documents...")
        val zip = File(context.cacheDir, BACKUP_NAME)
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            val manifest = JSONArray()
            docs.forEach { d ->
                manifest.put(toJson(d))
                d.pageList().forEach { path ->
                    val f = File(path)
                    if (f.exists()) {
                        out.putNextEntry(ZipEntry("docs/${d.id}/${f.name}"))
                        f.inputStream().use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }
            }
            out.putNextEntry(ZipEntry(MANIFEST))
            out.write(JSONObject().put("version", 1).put("documents", manifest).toString().toByteArray())
            out.closeEntry()
        }
        val old = listBackups(token)
        onProgress("Uploading to Google Drive...")
        upload(token, zip)
        // Keep only the newest backup.
        old.forEach { runCatching { delete(token, it) } }
        zip.delete()
        docs.size
    }

    // ---------- Restore ----------

    /** Restores documents that are missing locally or newer in the backup. Returns how many were restored. */
    suspend fun restore(token: String, keepLocks: Boolean, onProgress: (String) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        val fileId = listBackups(token).firstOrNull() ?: throw IllegalStateException("No backup found on Google Drive")
        onProgress("Downloading backup...")
        val zip = File(context.cacheDir, "restore.zip")
        request(token, "GET", "https://www.googleapis.com/drive/v3/files/$fileId?alt=media") { conn ->
            conn.inputStream.use { input -> zip.outputStream().use { input.copyTo(it) } }
        }
        onProgress("Restoring documents...")
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var manifest: JSONObject? = null
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val target = File(staging, e.name).canonicalFile
                // Zip-slip guard: never write outside the staging folder.
                if (!target.path.startsWith(staging.canonicalPath + File.separator)) throw SecurityException("Bad backup entry")
                if (e.name == MANIFEST) {
                    manifest = JSONObject(zin.readBytes().decodeToString())
                } else if (!e.isDirectory) {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zin.copyTo(it) }
                }
                e = zin.nextEntry
            }
        }
        val items = manifest?.optJSONArray("documents") ?: JSONArray()
        var restored = 0
        for (i in 0 until items.length()) {
            val backed = fromJson(items.getJSONObject(i))
            val local = dao.get(backed.id)
            if (local != null && local.updatedAt >= backed.updatedAt) continue
            val dir = File(docsRoot, backed.id).apply { mkdirs() }
            val pages = backed.pageList().mapNotNull { oldPath ->
                val name = File(oldPath).name
                val src = File(staging, "docs/${backed.id}/$name")
                if (!src.exists()) return@mapNotNull null
                val dst = File(dir, name)
                src.copyTo(dst, overwrite = true)
                dst.absolutePath
            }
            // PINs are per device: without one here, a locked document could never be opened.
            dao.upsert(backed.copy(pages = pages.joinToString("\n"), locked = backed.locked && keepLocks))
            restored++
        }
        staging.deleteRecursively()
        zip.delete()
        restored
    }

    // ---------- Drive REST ----------

    private fun listBackups(token: String): List<String> {
        val q = URLEncoder.encode("name = '$BACKUP_NAME' and trashed = false", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$q&orderBy=modifiedTime%20desc&fields=files(id)"
        return request(token, "GET", url) { conn ->
            val files = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("files") ?: JSONArray()
            (0 until files.length()).map { files.getJSONObject(it).getString("id") }
        }
    }

    private fun upload(token: String, file: File) {
        val meta = JSONObject().put("name", BACKUP_NAME).put("parents", JSONArray().put("appDataFolder")).toString()
        val session = request(
            token, "POST",
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable",
            body = meta.toByteArray(), contentType = "application/json; charset=UTF-8",
            extra = mapOf("X-Upload-Content-Type" to "application/zip", "X-Upload-Content-Length" to file.length().toString())
        ) { it.getHeaderField("Location") } ?: throw IllegalStateException("Drive didn't start the upload")

        val conn = URL(session).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "PUT"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/zip")
            conn.setFixedLengthStreamingMode(file.length())
            conn.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
            if (conn.responseCode !in 200..299) throw IllegalStateException("Upload failed (${conn.responseCode})")
        } finally {
            conn.disconnect()
        }
    }

    private fun delete(token: String, fileId: String) =
        request(token, "DELETE", "https://www.googleapis.com/drive/v3/files/$fileId") { }

    private fun <T> request(
        token: String,
        method: String,
        url: String,
        body: ByteArray? = null,
        contentType: String? = null,
        extra: Map<String, String> = emptyMap(),
        read: (HttpURLConnection) -> T
    ): T {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            extra.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                contentType?.let { conn.setRequestProperty("Content-Type", it) }
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            if (code == 401) throw IllegalStateException("Google sign-in expired. Try again.")
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                throw IllegalStateException("Drive error $code ${err.take(200)}")
            }
            return read(conn)
        } finally {
            conn.disconnect()
        }
    }

    // ---------- JSON ----------

    private fun toJson(d: ScanDocument) = JSONObject()
        .put("id", d.id).put("title", d.title).put("folder", d.folder).put("category", d.category)
        .put("pages", d.pages).put("ocrText", d.ocrText).put("summary", d.summary).put("tags", d.tags)
        .put("locked", d.locked).put("merchant", d.merchant).put("receiptDate", d.receiptDate)
        .put("total", d.total).put("tax", d.tax).put("currency", d.currency)
        .put("createdAt", d.createdAt).put("updatedAt", d.updatedAt)

    private fun fromJson(o: JSONObject) = ScanDocument(
        id = o.getString("id"),
        title = o.optString("title"),
        folder = o.optString("folder", "General"),
        category = o.optString("category", "Document"),
        pages = o.optString("pages"),
        ocrText = o.optString("ocrText"),
        summary = o.optString("summary"),
        tags = o.optString("tags"),
        locked = o.optBoolean("locked"),
        saved = true,
        merchant = o.optString("merchant"),
        receiptDate = o.optString("receiptDate"),
        total = o.optString("total"),
        tax = o.optString("tax"),
        currency = o.optString("currency"),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
    )

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val BACKUP_NAME = "aiscanner-backup.zip"
        private const val MANIFEST = "manifest.json"
    }
}
