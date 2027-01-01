@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ammar.aiscanner.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ammar.aiscanner.ai.Translation
import com.ammar.aiscanner.data.ExportFormat
import com.ammar.aiscanner.data.isReceipt
import com.ammar.aiscanner.ui.rememberReadAloud
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import com.ammar.aiscanner.data.pageList
import com.ammar.aiscanner.data.tagList
import com.ammar.aiscanner.ui.AppViewModel
import com.ammar.aiscanner.util.FileShare
import kotlinx.coroutines.launch
import java.io.File

/** Stage 6b - Share & use: share, save to phone, copy text, ask AI, lock with PIN. */
@Composable
fun DocumentScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val docState by vm.observe(id).collectAsStateWithLifecycle(initialValue = null)
    val d = docState
    if (d == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val pages = d.pageList()
    val pager = rememberPagerState(pageCount = { pages.size })

    var shareMenu by remember { mutableStateOf(false) }
    var saveMenu by remember { mutableStateOf(false) }
    var pendingFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var pendingPassword by remember { mutableStateOf<String?>(null) }
    /** Non-null while asking for a PDF password: true = then share, false = then save to phone. */
    var askPasswordForShare by remember { mutableStateOf<Boolean?>(null) }
    var showTranslate by remember { mutableStateOf(false) }
    var editReceipt by remember { mutableStateOf(false) }
    val reader = rememberReadAloud()
    var showPinSetup by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    val chat = remember(id) { mutableStateListOf<Pair<String, String>>() }
    var question by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            scope.launch {
                val current = vm.getDoc(id) ?: return@launch
                val files = vm.export(current, pendingFormat, pendingPassword)
                pendingPassword = null
                if (files.isEmpty()) return@launch
                val n = FileShare.saveToTree(context, tree, files, pendingFormat.mime)
                vm.toast(if (n > 0) "Saved $n file(s) to your phone" else "Couldn't save to that folder")
            }
        }
    }

    fun toggleLock() {
        if (d.locked) {
            vm.setLocked(id, false)
        } else if (vm.prefs.hasPin) {
            vm.setLocked(id, true)
            vm.toast("Locked. Your PIN is needed to open it.")
        } else {
            showPinSetup = true
        }
    }

    fun send(q: String) {
        if (q.isBlank() || asking) return
        question = ""
        asking = true
        scope.launch {
            val answer = vm.ask(d, q.trim())
            chat.add(q.trim() to answer)
            asking = false
        }
    }

    Scaffold(
        bottomBar = { com.ammar.aiscanner.ads.BannerAd() },
        topBar = {
            TopAppBar(
                title = { Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { toggleLock() }) {
                        Icon(
                            if (d.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                            if (d.locked) "Unlock" else "Lock with PIN"
                        )
                    }
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit pages") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
                }
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Pages
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { i ->
                        AsyncImage(
                            model = File(pages[i]),
                            contentDescription = "Page ${i + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(8.dp)
                        )
                    }
                    Text(
                        "${pager.currentPage + 1} / ${pages.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // Category, folder, tags
            item {
                Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {},
                        label = { Text(d.category) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = {},
                        label = { Text(d.folder) },
                        leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) }
                    )
                    d.tagList().forEach { t -> SuggestionChip(onClick = {}, label = { Text("#$t") }) }
                }
                Text(
                    "Updated ${formatDate(d.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                }
            }

            // Actions
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        Button(onClick = { shareMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        FormatMenu(shareMenu, { shareMenu = false }) { f ->
                            shareMenu = false
                            if (f == ExportFormat.PDF_PASSWORD) {
                                askPasswordForShare = true
                            } else {
                                scope.launch {
                                    val files = vm.export(d, f)
                                    if (files.isNotEmpty()) FileShare.share(context, files, f.mime)
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { saveMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("To phone")
                        }
                        FormatMenu(saveMenu, { saveMenu = false }) { f ->
                            saveMenu = false
                            pendingFormat = f
                            if (f == ExportFormat.PDF_PASSWORD) askPasswordForShare = false
                            else folderPicker.launch(null)
                        }
                    }
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(d.ocrText))
                        vm.toast("Text copied")
                    }) {
                        Icon(Icons.Default.ContentCopy, "Copy text", Modifier.size(18.dp))
                    }
                }
            }

            // Tools: read aloud, translate, receipt details
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            if (reader.speaking) reader.stop()
                            else if (d.ocrText.isBlank()) vm.toast("No text to read")
                            else scope.launch { reader.speak(d.ocrText, Translation.detect(d.ocrText)) }
                        },
                        label = { Text(if (reader.speaking) "Stop reading" else "Read aloud") },
                        leadingIcon = {
                            Icon(if (reader.speaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp, null, Modifier.size(18.dp))
                        }
                    )
                    AssistChip(
                        onClick = {
                            if (d.ocrText.isBlank()) vm.toast("No text to translate")
                            else showTranslate = true
                        },
                        label = { Text("Translate") },
                        leadingIcon = { Icon(Icons.Default.Translate, null, Modifier.size(18.dp)) }
                    )
                    if (!d.isReceipt()) {
                        AssistChip(
                            onClick = { editReceipt = true },
                            label = { Text("Mark as receipt") },
                            leadingIcon = { Icon(Icons.Default.ReceiptLong, null, Modifier.size(18.dp)) }
                        )
                    }
                }
            }

            if (d.isReceipt()) {
                item {
                    Card(onClick = { editReceipt = true }, modifier = Modifier.fillMaxWidth(), colors = appCardColors(), border = appCardBorder()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Receipt details", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.Edit, "Edit receipt", Modifier.size(18.dp))
                            }
                            Text("Merchant: ${d.merchant.ifBlank { "—" }}")
                            Text("Date: ${d.receiptDate.ifBlank { "—" }}")
                            Text(
                                "Total: ${formatAmount(d.total).ifBlank { "—" }} ${d.currency}" +
                                    if (d.tax.isNotBlank()) "   ·   Tax: ${formatAmount(d.tax)}" else "",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // AI summary
            item {
                Card(Modifier.fillMaxWidth(), colors = appCardColors(), border = appCardBorder()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("AI summary", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(d.summary.ifBlank { "No summary yet." }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Ask AI
            item {
                Card(Modifier.fillMaxWidth(), colors = appCardColors(), border = appCardBorder()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ask AI about this document", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (vm.prefs.geminiKey.isBlank()) "Offline mode. Add a Gemini key in Settings for smarter answers."
                            else "Powered by Gemini. Only the text is sent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        chat.forEach { (q, a) ->
                            Text("You: $q", fontWeight = FontWeight.SemiBold)
                            Text(a, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (asking) LinearProgressIndicator(Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Summarize", "What is the total?", "Any dates?", "Contact details?").forEach { s ->
                                SuggestionChip(onClick = { send(s) }, label = { Text(s) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = question,
                                onValueChange = { question = it },
                                placeholder = { Text("Ask a question") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { send(question) },
                                enabled = question.isNotBlank() && !asking
                            ) { Icon(Icons.AutoMirrored.Filled.Send, "Ask") }
                        }
                    }
                }
            }

            // Extracted text
            item {
                Card(Modifier.fillMaxWidth(), colors = appCardColors(), border = appCardBorder()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { showText = !showText },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Extracted text (${d.ocrText.length} characters)",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(if (showText) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                        }
                        if (showText) {
                            Spacer(Modifier.height(8.dp))
                            SelectionContainer {
                                Text(d.ocrText.ifBlank { "No text found." }, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    askPasswordForShare?.let { share ->
        PdfPasswordDialog(
            onDismiss = { askPasswordForShare = null },
            onConfirm = { pw ->
                askPasswordForShare = null
                if (share) {
                    scope.launch {
                        val files = vm.export(d, ExportFormat.PDF_PASSWORD, pw)
                        if (files.isNotEmpty()) FileShare.share(context, files, ExportFormat.PDF_PASSWORD.mime)
                    }
                } else {
                    pendingFormat = ExportFormat.PDF_PASSWORD
                    pendingPassword = pw
                    folderPicker.launch(null)
                }
            }
        )
    }

    if (showTranslate) {
        TranslateDialog(vm = vm, text = d.ocrText, title = d.title, onDismiss = { showTranslate = false })
    }

    if (editReceipt) {
        ReceiptEditDialog(
            doc = d,
            onDismiss = { editReceipt = false },
            onSave = { m, dt, t, tx, c ->
                vm.updateReceipt(id, m, dt, t, tx, c)
                editReceipt = false
            }
        )
    }

    if (showPinSetup) {
        PinDialog(
            prefs = vm.prefs,
            mode = PinMode.SET,
            onDismiss = { showPinSetup = false },
            onSuccess = {
                showPinSetup = false
                vm.setLocked(id, true)
                vm.toast("PIN created. Document locked.")
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete document?") },
            text = { Text("\"${d.title}\" and all its pages will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(id)
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
