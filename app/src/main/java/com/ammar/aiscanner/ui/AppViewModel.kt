package com.ammar.aiscanner.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ammar.aiscanner.ai.DocAssistant
import com.ammar.aiscanner.ai.OcrEngine
import com.ammar.aiscanner.ai.ReceiptParser
import com.ammar.aiscanner.cloud.DriveBackup
import com.ammar.aiscanner.data.AnnotationOp
import com.ammar.aiscanner.data.ExpenseExport
import com.ammar.aiscanner.data.isReceipt
import com.ammar.aiscanner.data.DocumentRepository
import com.ammar.aiscanner.data.EnhanceMode
import com.ammar.aiscanner.data.ExportFormat
import com.ammar.aiscanner.data.ScanDocument
import com.ammar.aiscanner.data.pageList
import com.ammar.aiscanner.util.Prefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.Collections
import java.util.UUID

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    private val repo = DocumentRepository(app)
    private val assistant = DocAssistant(prefs)
    val drive = DriveBackup(app)

    /** Non-null while a long task runs; shown as a progress dialog. */
    val processing = MutableStateFlow<String?>(null)
    val query = MutableStateFlow("")
    val folder = MutableStateFlow<String?>(null)
    private val unlocked = mutableSetOf<String>()

    val documents: StateFlow<List<ScanDocument>> =
        repo.observeSaved().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val folders: StateFlow<List<String>> = documents
        .map { list -> (listOf("General") + list.map { it.folder }).distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf("General"))

    val visibleDocuments: StateFlow<List<ScanDocument>> =
        combine(documents, query, folder) { docs, q, f ->
            docs.filter { d ->
                (f == null || d.folder == f) && (
                    q.isBlank() ||
                        listOf(d.title, d.category, d.tags, d.folder).any { it.contains(q, ignoreCase = true) } ||
                        (!d.locked && d.ocrText.contains(q, ignoreCase = true))
                    )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch { repo.cleanupDrafts() }
    }

    fun observe(id: String): Flow<ScanDocument?> = repo.observe(id)
    suspend fun getDoc(id: String): ScanDocument? = repo.get(id)

    fun isUnlocked(id: String) = id in unlocked
    fun markUnlocked(id: String) { unlocked += id }

    fun toast(msg: String) = Toast.makeText(getApplication<Application>(), msg, Toast.LENGTH_SHORT).show()

    // ---------- Capture -> AI processing ----------

    private suspend fun runAi(doc: ScanDocument, pages: List<String>, keepTitle: Boolean): ScanDocument {
        val texts = mutableListOf<String>()
        val rowTexts = mutableListOf<String>()
        pages.forEachIndexed { i, p ->
            processing.value = "Reading text (OCR)... page ${i + 1} of ${pages.size}"
            val page = OcrEngine.readPage(getApplication<Application>(), File(p))
            if (page.text.isNotBlank()) texts += page.text
            if (page.rows.isNotBlank()) rowTexts += page.rows
        }
        var text = texts.joinToString("\n\n")
        processing.value = if (assistant.usesCloud) "Gemini is classifying..." else "AI is classifying..."
        var insight = assistant.analyze(text)
        val isReceipt = insight.category == "Receipt" || insight.category == "Invoice"
        if (isReceipt && rowTexts.isNotEmpty()) {
            // Receipts are tables: keep each item and its price on one line, then re-read totals from that.
            text = ReceiptParser.cleanNumbers(rowTexts.joinToString("\n\n"))
            insight = assistant.analyze(text).let { if (it.category == "Receipt" || it.category == "Invoice") it else it.copy(category = insight.category) }
        }
        val receipt = if (isReceipt) ReceiptParser.parse(text) else null
        return doc.copy(
            merchant = receipt?.merchant ?: doc.merchant,
            receiptDate = receipt?.date?.ifBlank { null } ?: doc.receiptDate.ifBlank {
                if (receipt != null) ReceiptParser.isoFromMillis(doc.createdAt) else ""
            },
            total = receipt?.total ?: doc.total,
            tax = receipt?.tax ?: doc.tax,
            currency = receipt?.currency ?: doc.currency,
            pages = pages.joinToString("\n"),
            ocrText = text,
            category = insight.category,
            title = if (keepTitle) doc.title else insight.title,
            summary = insight.summary,
            tags = if (keepTitle && doc.tags.isNotBlank()) doc.tags else insight.tags.joinToString(", ")
        )
    }

    private fun createDoc(onReady: (String) -> Unit, importPages: suspend (String) -> List<String>): Job =
        viewModelScope.launch {
            try {
                processing.value = "Saving pages..."
                val id = UUID.randomUUID().toString()
                val pages = importPages(id)
                if (pages.isEmpty()) {
                    toast("Couldn't read any pages")
                    return@launch
                }
                repo.update(runAi(ScanDocument(id = id, title = "Scan"), pages, keepTitle = false))
                onReady(id)
            } catch (e: Exception) {
                toast("Something went wrong: ${e.message}")
            } finally {
                processing.value = null
            }
        }

    fun createFromImages(uris: List<Uri>, onReady: (String) -> Unit) =
        createDoc(onReady) { id -> repo.importImages(id, uris) }

    /** ID card mode: front + back on one A4 page. */
    fun createIdCard(uris: List<Uri>, onReady: (String) -> Unit) =
        createDoc(onReady) { id -> repo.composeIdCard(id, uris) }

    fun createFromPdf(uri: Uri, onReady: (String) -> Unit) =
        createDoc(onReady) { id -> repo.importPdf(id, uri) }

    /** "No - rescan": add more pages, or replace all pages. */
    fun rescan(id: String, uris: List<Uri>, replace: Boolean) = viewModelScope.launch {
        val doc = repo.get(id) ?: return@launch
        try {
            processing.value = "Saving pages..."
            val newPages = repo.importImages(id, uris)
            if (newPages.isEmpty()) return@launch
            val pages = if (replace) {
                doc.pageList().forEach { repo.deletePageFile(it) }
                newPages
            } else {
                doc.pageList() + newPages
            }
            repo.update(runAi(doc, pages, keepTitle = doc.saved))
        } catch (e: Exception) {
            toast("Rescan failed: ${e.message}")
        } finally {
            processing.value = null
        }
    }

    fun reanalyze(id: String) = viewModelScope.launch {
        val doc = repo.get(id) ?: return@launch
        try {
            repo.update(runAi(doc, doc.pageList(), keepTitle = false))
        } finally {
            processing.value = null
        }
    }

    // ---------- Review & edit ----------

    private fun editPages(id: String, label: String?, block: suspend (MutableList<String>) -> Unit) =
        viewModelScope.launch {
            val doc = repo.get(id) ?: return@launch
            try {
                if (label != null) processing.value = label
                val pages = doc.pageList().toMutableList()
                block(pages)
                repo.update(doc.copy(pages = pages.joinToString("\n")))
            } catch (e: Exception) {
                toast("Edit failed: ${e.message}")
            } finally {
                processing.value = null
            }
        }

    fun rotate(id: String, index: Int) = editPages(id, "Rotating...") { p ->
        if (index in p.indices) p[index] = repo.rotate(p[index])
    }

    fun enhance(id: String, index: Int, mode: EnhanceMode) = editPages(id, "Enhancing...") { p ->
        if (index in p.indices) p[index] = repo.enhance(p[index], mode)
    }

    fun sign(id: String, index: Int, signature: Bitmap) = editPages(id, "Adding signature...") { p ->
        if (index in p.indices) p[index] = repo.stampSignature(p[index], signature)
    }

    fun movePage(id: String, index: Int, delta: Int) = editPages(id, null) { p ->
        val target = index + delta
        if (index in p.indices && target in p.indices) Collections.swap(p, index, target)
    }

    fun deletePage(id: String, index: Int) = editPages(id, null) { p ->
        if (p.size > 1 && index in p.indices) repo.deletePageFile(p.removeAt(index))
    }

    fun annotate(id: String, index: Int, ops: List<AnnotationOp>) = editPages(id, "Saving changes...") { p ->
        if (index in p.indices && ops.isNotEmpty()) p[index] = repo.annotate(p[index], ops)
    }

    fun updateText(id: String, text: String) = viewModelScope.launch {
        repo.get(id)?.let { repo.update(it.copy(ocrText = text)) }
    }

    // ---------- Save & organize ----------

    fun finalizeSave(id: String, title: String, folder: String, tags: String, onDone: () -> Unit) =
        viewModelScope.launch {
            val doc = repo.get(id) ?: return@launch
            repo.update(
                doc.copy(
                    title = title.trim().ifBlank { doc.title },
                    folder = folder.trim().ifBlank { "General" },
                    tags = tags.trim(),
                    saved = true
                )
            )
            onDone()
            autoBackup()
        }

    fun discard(id: String) = viewModelScope.launch {
        val doc = repo.get(id)
        if (doc != null && !doc.saved) repo.delete(id)
    }

    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }

    fun setLocked(id: String, locked: Boolean) = viewModelScope.launch {
        repo.get(id)?.let { repo.update(it.copy(locked = locked)) }
        if (locked) unlocked -= id else unlocked += id
    }

    // ---------- Share & use ----------

    suspend fun export(doc: ScanDocument, format: ExportFormat, password: String? = null): List<File> {
        processing.value = "Preparing ${format.label}..."
        return try {
            repo.export(
                doc, format,
                password = password
            ) { processing.value = it }
        } catch (e: Exception) {
            toast("Export failed: ${e.message}")
            emptyList()
        } finally {
            processing.value = null
        }
    }

    suspend fun ask(doc: ScanDocument, question: String): String = assistant.ask(question, doc.ocrText)

    // ---------- Receipts & expenses ----------

    val receipts: StateFlow<List<ScanDocument>> = documents
        .map { list -> list.filter { it.isReceipt() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun updateReceipt(id: String, merchant: String, date: String, total: String, tax: String, currency: String) =
        viewModelScope.launch {
            repo.get(id)?.let {
                repo.update(
                    it.copy(
                        merchant = merchant.trim(),
                        receiptDate = date.trim(),
                        total = ReceiptParser.normalize(total).ifBlank { total.trim() },
                        tax = ReceiptParser.normalize(tax).ifBlank { tax.trim() },
                        currency = currency.trim().uppercase(),
                        category = if (it.isReceipt()) it.category else "Receipt"
                    )
                )
            }
        }

    /** Writes the given receipts as .xlsx or .csv into the share cache. */
    suspend fun exportExpenses(docs: List<ScanDocument>, label: String, excel: Boolean): File? {
        val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
        val name = "Expenses_" + label.replace(Regex("[^A-Za-z0-9]+"), "_")
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (excel) ExpenseExport.xlsx(docs, File(dir, "$name.xlsx"), label)
            else ExpenseExport.csv(docs, File(dir, "$name.csv"))
        }
    }

    // ---------- Batch OCR ----------

    /** Re-reads the text of every saved document (keeps titles, folders and tags). */
    fun batchOcr() = viewModelScope.launch {
        val all = documents.value
        try {
            all.forEachIndexed { n, doc ->
                val pages = doc.pageList()
                val texts = pages.mapIndexed { i, p ->
                    processing.value = "Reading text: document ${n + 1} of ${all.size}, page ${i + 1}/${pages.size}"
                    OcrEngine.read(getApplication<Application>(), File(p))
                }.filter { it.isNotBlank() }
                repo.get(doc.id)?.let { repo.update(it.copy(ocrText = texts.joinToString("\n\n"))) }
            }
            toast("Text refreshed in ${all.size} documents")
        } finally {
            processing.value = null
        }
    }

    // ---------- Google Drive backup ----------

    fun backupNow(token: String) = viewModelScope.launch {
        try {
            val n = drive.backup(token) { processing.value = it }
            prefs.lastBackup = System.currentTimeMillis()
            lastBackup.value = prefs.lastBackup
            toast("Backed up $n documents to Google Drive")
        } catch (e: Exception) {
            toast("Backup failed: ${e.message}")
        } finally {
            processing.value = null
        }
    }

    fun restoreNow(token: String) = viewModelScope.launch {
        try {
            val n = drive.restore(token, keepLocks = prefs.hasPin) { processing.value = it }
            toast(if (n == 0) "Everything is already up to date" else "Restored $n documents")
        } catch (e: Exception) {
            toast("Restore failed: ${e.message}")
        } finally {
            processing.value = null
        }
    }

    val lastBackup = MutableStateFlow(prefs.lastBackup)

    /** Silent backup after saving, if enabled and Google access was already granted. */
    private fun autoBackup() {
        if (!prefs.autoBackup) return
        viewModelScope.launch {
            try {
                val auth = drive.authorize()
                val token = auth.accessToken
                if (!auth.hasResolution() && token != null) {
                    drive.backup(token)
                    prefs.lastBackup = System.currentTimeMillis()
                    lastBackup.value = prefs.lastBackup
                }
            } catch (e: Exception) {
                // Silent: the user can back up manually from Settings.
            }
        }
    }

    fun saveSettings(key: String, model: String) {
        prefs.geminiKey = key.trim()
        prefs.geminiModel = model.trim().ifBlank { Prefs.DEFAULT_MODEL }
    }
}
