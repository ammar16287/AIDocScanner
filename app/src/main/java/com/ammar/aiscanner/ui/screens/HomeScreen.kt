@file:OptIn(ExperimentalMaterial3Api::class)

package com.ammar.aiscanner.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ammar.aiscanner.data.ScanDocument
import com.ammar.aiscanner.data.pageList
import com.ammar.aiscanner.data.tagList
import com.ammar.aiscanner.ui.AppViewModel
import com.ammar.aiscanner.ui.rememberDocumentScanner
import java.io.File

@Composable
fun HomeScreen(
    vm: AppViewModel,
    openDoc: (String) -> Unit,
    openReview: (String) -> Unit,
    openSettings: () -> Unit
) {
    val docs by vm.visibleDocuments.collectAsStateWithLifecycle()
    val all by vm.documents.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val folder by vm.folder.collectAsStateWithLifecycle()
    var showSources by remember { mutableStateOf(false) }
    var pinFor by remember { mutableStateOf<String?>(null) }

    // Stage 2 - Capture: three sources
    val scan = rememberDocumentScanner { uris -> vm.createFromImages(uris, openReview) }
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris -> if (uris.isNotEmpty()) vm.createFromImages(uris, openReview) }
    val pickPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.createFromPdf(uri, openReview) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("AI Scanner", fontWeight = FontWeight.Bold)
                        Text(
                            "${all.size} document${if (all.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = openSettings) { Icon(Icons.Default.Settings, "Settings") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showSources = true },
                icon = { Icon(Icons.Default.DocumentScanner, null) },
                text = { Text("Scan") }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                placeholder = { Text("Search titles, text, tags") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Default.Close, "Clear") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(selected = folder == null, onClick = { vm.folder.value = null }, label = { Text("All") })
                }
                items(folders) { f ->
                    FilterChip(
                        selected = folder == f,
                        onClick = { vm.folder.value = f },
                        label = { Text(f) },
                        leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(18.dp)) }
                    )
                }
            }
            if (docs.isEmpty()) {
                EmptyState(hasAny = all.isNotEmpty())
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(docs, key = { it.id }) { d ->
                        DocumentCard(d) {
                            val needsPin = d.locked && !vm.isUnlocked(d.id)
                            if (needsPin) pinFor = d.id
                            if (!needsPin) openDoc(d.id)
                        }
                    }
                }
            }
        }
    }

    if (showSources) {
        ModalBottomSheet(onDismissRequest = { showSources = false }) {
            Text(
                "Choose source",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            SourceRow(Icons.Default.CameraAlt, "Scan with camera", "AI edge detection, auto-capture, multi-page") {
                showSources = false
                scan()
            }
            SourceRow(Icons.Default.PhotoLibrary, "Import photos", "Pick images from your gallery") {
                showSources = false
                pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            SourceRow(Icons.Default.PictureAsPdf, "Import PDF", "Turn an existing PDF into searchable pages") {
                showSources = false
                pickPdf.launch(arrayOf("application/pdf"))
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    pinFor?.let { id ->
        PinDialog(
            prefs = vm.prefs,
            mode = PinMode.VERIFY,
            onDismiss = { pinFor = null },
            onSuccess = {
                vm.markUnlocked(id)
                pinFor = null
                openDoc(id)
            }
        )
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun DocumentCard(d: ScanDocument, onClick: () -> Unit) {
    val pages = d.pageList()
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 60.dp, height = 80.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val first = pages.firstOrNull()
                if (d.locked) {
                    Icon(Icons.Default.Lock, "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (first != null) {
                    AsyncImage(
                        model = File(first),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    d.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${d.category} · ${pages.size} page${if (pages.size == 1) "" else "s"} · ${d.folder}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatDate(d.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val tags = d.tagList()
                if (tags.isNotEmpty()) {
                    Text(
                        tags.take(3).joinToString("  ") { "#$it" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(hasAny: Boolean) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            if (hasAny) Icons.Default.Search else Icons.Default.DocumentScanner,
            null,
            Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (hasAny) "No matches" else "No documents yet",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (hasAny) "Try another word or folder." else "Tap Scan to capture your first document.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
