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
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import com.ammar.aiscanner.ui.theme.Brand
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
    openSettings: () -> Unit,
    openExpenses: () -> Unit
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
    val scanIdCard = rememberDocumentScanner(pageLimit = 2) { uris -> vm.createIdCard(uris, openReview) }
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris -> if (uris.isNotEmpty()) vm.createFromImages(uris, openReview) }
    val pickPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.createFromPdf(uri, openReview) }

    Scaffold(
        bottomBar = { com.ammar.aiscanner.ads.BannerAd() },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandLogo(36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("AI Doc Scanner", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${all.size} document${if (all.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = openExpenses) { Icon(Icons.Default.ReceiptLong, "Expenses") }
                    IconButton(onClick = openSettings) { Icon(Icons.Default.Settings, "Settings") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showSources = true },
                icon = { Icon(Icons.Default.DocumentScanner, null) },
                text = { Text("Scan") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero: main scan action + quick actions
            if (query.isBlank()) {
                item {
                    ScanHero(
                        onScan = scan,
                        onIdCard = {
                            vm.toast("Scan the front, then the back")
                            scanIdCard()
                        },
                        onPhotos = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onPdf = { pickPdf.launch(arrayOf("application/pdf")) },
                        onExpenses = openExpenses
                    )
                }
            }
            item {
                TextField(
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
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
            if (docs.isEmpty()) {
                item { EmptyState(hasAny = all.isNotEmpty()) }
            } else {
                item {
                    Text(
                        if (query.isBlank()) "Recent documents" else "Results",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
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
            SourceRow(Icons.Default.Badge, "ID card (both sides)", "Front and back on one A4 page") {
                showSources = false
                vm.toast("Scan the front, then the back")
                scanIdCard()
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
private fun ScanHero(
    onScan: () -> Unit,
    onIdCard: () -> Unit,
    onPhotos: () -> Unit,
    onPdf: () -> Unit,
    onExpenses: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brand.gradient)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Scan a document", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Auto edges, cleanup and text recognition",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onScan),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CameraAlt, "Scan with camera", tint = Brand.Violet, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(Icons.Default.Badge, "ID card", Modifier.weight(1f), onClick = onIdCard)
            QuickAction(Icons.Default.PhotoLibrary, "Photos", Modifier.weight(1f), onClick = onPhotos)
            QuickAction(Icons.Default.PictureAsPdf, "PDF", Modifier.weight(1f), onClick = onPdf)
            QuickAction(Icons.Default.ReceiptLong, "Expenses", Modifier.weight(1f), onClick = onExpenses)
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun DocumentCard(d: ScanDocument, onClick: () -> Unit) {
    val pages = d.pageList()
    val style = categoryStyle(d.category)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 64.dp, height = 84.dp)
                    .clip(RoundedCornerShape(12.dp))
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
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    d.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(style.color.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(style.icon, null, Modifier.size(14.dp), tint = style.color)
                        Spacer(Modifier.width(4.dp))
                        Text(d.category, style = MaterialTheme.typography.labelMedium, color = style.color)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${pages.size} page${if (pages.size == 1) "" else "s"} · ${d.folder}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            if (d.locked) {
                Icon(Icons.Default.Lock, "Locked", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyState(hasAny: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (hasAny) {
            Icon(Icons.Default.Search, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        } else {
            BrandLogo(80.dp, elevation = 8.dp)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            if (hasAny) "No matches" else "No documents yet",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (hasAny) "Try another word or folder." else "Tap the camera above or Scan to capture your first document.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
