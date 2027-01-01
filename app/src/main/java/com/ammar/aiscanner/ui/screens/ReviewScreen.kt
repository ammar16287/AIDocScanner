@file:OptIn(ExperimentalMaterial3Api::class)

package com.ammar.aiscanner.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ammar.aiscanner.data.EnhanceMode
import com.ammar.aiscanner.data.pageList
import com.ammar.aiscanner.ui.AppViewModel
import com.ammar.aiscanner.ui.rememberDocumentScanner
import java.io.File

/** Stage 5 - Review & edit, ending with the "Looks good?" decision. */
@Composable
fun ReviewScreen(
    vm: AppViewModel,
    id: String,
    onBack: () -> Unit,
    onLooksGood: () -> Unit,
    onAnnotate: (Int) -> Unit
) {
    val docState by vm.observe(id).collectAsStateWithLifecycle(initialValue = null)
    val d = docState
    if (d == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val pages = d.pageList()
    var selected by remember { mutableIntStateOf(0) }
    val sel = selected.coerceIn(0, maxOf(0, pages.lastIndex))

    var showEnhance by remember { mutableStateOf(false) }
    var showSign by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var showRescan by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var replaceAll by remember { mutableStateOf(false) }

    val scan = rememberDocumentScanner { uris -> vm.rescan(id, uris, replaceAll) }

    fun leave() {
        if (d.saved) onBack() else confirmDiscard = true
    }
    BackHandler { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review & edit") },
                navigationIcon = {
                    IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { vm.reanalyze(id) }) { Icon(Icons.Default.AutoAwesome, "Re-run AI") }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Text("Looks good?", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { showRescan = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("No, rescan")
                        }
                        Button(onClick = onLooksGood, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Yes, save")
                        }
                    }
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // Large preview of the selected page
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                pages.getOrNull(sel)?.let { path ->
                    AsyncImage(
                        model = File(path),
                        contentDescription = "Page ${sel + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp)
                    )
                }
                Text(
                    "${sel + 1} / ${pages.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            // Page strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(pages) { i, p ->
                    val isSel = i == sel
                    AsyncImage(
                        model = File(p),
                        contentDescription = "Page ${i + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 50.dp, height = 66.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                if (isSel) 2.dp else 1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { selected = i }
                    )
                }
            }

            // Page tools
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                ToolButton(Icons.Default.RotateRight, "Rotate") { vm.rotate(id, sel) }
                ToolButton(Icons.Default.AutoFixHigh, "Enhance") { showEnhance = true }
                ToolButton(Icons.Default.Draw, "Sign") { showSign = true }
                ToolButton(Icons.Default.EditNote, "Annotate") { onAnnotate(sel) }
                ToolButton(Icons.Default.ChevronLeft, "Move left", enabled = sel > 0) {
                    vm.movePage(id, sel, -1)
                    selected = sel - 1
                }
                ToolButton(Icons.Default.ChevronRight, "Move right", enabled = sel < pages.lastIndex) {
                    vm.movePage(id, sel, 1)
                    selected = sel + 1
                }
                ToolButton(Icons.Default.Delete, "Delete", enabled = pages.size > 1) { vm.deletePage(id, sel) }
                ToolButton(Icons.Default.TextFields, "Edit text") { showText = true }
            }

            // What the AI understood
            Card(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), colors = appCardColors(), border = appCardBorder()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = { showText = true },
                        label = { Text(d.category) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp)) }
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (d.ocrText.isBlank()) "No text found" else "${d.ocrText.length} characters of text found",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showEnhance) {
        AlertDialog(
            onDismissRequest = { showEnhance = false },
            title = { Text("Enhance page ${sel + 1}") },
            text = {
                Column {
                    EnhanceMode.entries.forEach { mode ->
                        TextButton(
                            onClick = {
                                showEnhance = false
                                vm.enhance(id, sel, mode)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(mode.label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showEnhance = false }) { Text("Cancel") } }
        )
    }

    if (showSign) {
        SignatureDialog(
            onDismiss = { showSign = false },
            onApply = { bmp ->
                showSign = false
                vm.sign(id, sel, bmp)
            }
        )
    }

    if (showText) {
        TextEditDialog(
            initial = d.ocrText,
            onDismiss = { showText = false },
            onSave = {
                vm.updateText(id, it)
                showText = false
            }
        )
    }

    if (showRescan) {
        AlertDialog(
            onDismissRequest = { showRescan = false },
            title = { Text("Rescan") },
            text = { Text("Add more pages to this document, or retake the whole thing?") },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        showRescan = false
                        replaceAll = true
                        scan()
                    }) { Text("Retake all") }
                    TextButton(onClick = {
                        showRescan = false
                        replaceAll = false
                        scan()
                    }) { Text("Add pages") }
                }
            },
            dismissButton = { TextButton(onClick = { showRescan = false }) { Text("Cancel") } }
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this scan?") },
            text = { Text("The pages you just scanned will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    vm.discard(id)
                    onBack()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } }
        )
    }
}
