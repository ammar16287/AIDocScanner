@file:OptIn(ExperimentalMaterial3Api::class)

package com.ammar.aiscanner.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FormatColorReset
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ammar.aiscanner.data.AnnotationOp
import com.ammar.aiscanner.data.AnnotationRenderer
import com.ammar.aiscanner.data.pageList
import com.ammar.aiscanner.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Tool(val label: String) { PEN("Pen"), HIGHLIGHT("Highlight"), TEXT("Text"), WHITEOUT("Erase box") }

private val inkColors = listOf(Color(0xFF111111), Color(0xFF1A47E0), Color(0xFFD32F2F), Color(0xFF2E7D32))
private val highlightColors = listOf(Color(0xFFFFEB3B), Color(0xFF76FF03), Color(0xFFFF80AB), Color(0xFF40C4FF))

/** Highlight, draw, type into blanks and white-out on one page. */
@Composable
fun AnnotateScreen(vm: AppViewModel, id: String, pageIndex: Int, onDone: () -> Unit) {
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(id, pageIndex) {
        val path = vm.getDoc(id)?.pageList()?.getOrNull(pageIndex) ?: return@LaunchedEffect
        image = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }

    val ops = remember { mutableStateListOf<AnnotationOp>() }
    var current by remember { mutableStateOf<AnnotationOp?>(null) }
    var tool by remember { mutableStateOf(Tool.HIGHLIGHT) }
    var colorIndex by remember { mutableStateOf(0) }
    /** Tap position for the Text tool, as page fractions (0..1). */
    var textAt by remember { mutableStateOf<Offset?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }

    fun leave() { if (ops.isEmpty()) onDone() else confirmLeave = true }
    BackHandler { leave() }

    val palette = if (tool == Tool.HIGHLIGHT) highlightColors else inkColors
    val color = palette[colorIndex.coerceIn(0, palette.lastIndex)]

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Fill & annotate") },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.Default.Close, "Close") } },
                actions = {
                    IconButton(onClick = { if (ops.isNotEmpty()) ops.removeAt(ops.lastIndex) }, enabled = ops.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.Undo, "Undo")
                    }
                    TextButton(
                        onClick = {
                            vm.annotate(id, pageIndex, ops.toList())
                            onDone()
                        },
                        enabled = ops.isNotEmpty()
                    ) { Text("Save") }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tool.entries.forEach { t ->
                            FilterChip(
                                selected = tool == t,
                                onClick = { tool = t; colorIndex = 0 },
                                label = { Text(t.label) },
                                leadingIcon = {
                                    Icon(
                                        when (t) {
                                            Tool.PEN -> Icons.Default.Draw
                                            Tool.HIGHLIGHT -> Icons.Default.Highlight
                                            Tool.TEXT -> Icons.Default.TextFields
                                            Tool.WHITEOUT -> Icons.Default.FormatColorReset
                                        }, null, Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                    }
                    if (tool != Tool.WHITEOUT) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            palette.forEachIndexed { i, c ->
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .background(c, CircleShape)
                                        .border(
                                            if (i == colorIndex) 3.dp else 1.dp,
                                            if (i == colorIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            CircleShape
                                        )
                                        .clickable { colorIndex = i }
                                )
                            }
                        }
                    }
                    Text(
                        when (tool) {
                            Tool.PEN -> "Draw with your finger"
                            Tool.HIGHLIGHT -> "Drag over text to highlight it"
                            Tool.TEXT -> "Tap where you want to type (e.g. a blank on a form)"
                            Tool.WHITEOUT -> "Drag a box to cover something with white"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) { pad ->
        Box(
            Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val img = image
            if (img == null) {
                CircularProgressIndicator()
            } else {
                var size by remember { mutableStateOf(IntSize.Zero) }
                fun norm(o: Offset) = (o.x / size.width).coerceIn(0f, 1f) to (o.y / size.height).coerceIn(0f, 1f)
                val inkArgb = color.toArgb()
                Canvas(
                    Modifier
                        .aspectRatio(img.width.toFloat() / img.height)
                        .fillMaxWidth()
                        .onSizeChanged { size = it }
                        .pointerInput(tool, inkArgb) {
                            if (tool == Tool.TEXT) {
                                detectTapGestures { o -> norm(o).let { (x, y) -> textAt = Offset(x, y) } }
                            } else {
                                // Record from the exact touch-down point (detectDragGestures would drop
                                // everything before the touch slop, so strokes started late).
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    val (sx, sy) = norm(down.position)
                                    current = when (tool) {
                                        Tool.WHITEOUT -> AnnotationOp.Whiteout(sx, sy, sx, sy)
                                        else -> AnnotationOp.Stroke(
                                            listOf(sx to sy), inkArgb,
                                            width = if (tool == Tool.HIGHLIGHT) 0.03f else 0.005f,
                                            highlighter = tool == Tool.HIGHLIGHT
                                        )
                                    }
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val (x, y) = norm(change.position)
                                        current = when (val c = current) {
                                            is AnnotationOp.Stroke -> c.copy(points = c.points + (x to y))
                                            is AnnotationOp.Whiteout -> c.copy(right = x, bottom = y)
                                            else -> c
                                        }
                                        change.consume()
                                    }
                                    current?.let { ops.add(it) }
                                    current = null
                                }
                            }
                        }
                ) {
                    drawImage(
                        img,
                        dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt())
                    )
                    drawIntoCanvas { c ->
                        AnnotationRenderer.draw(c.nativeCanvas, this.size.width, this.size.height, ops + listOfNotNull(current))
                    }
                }
            }
        }
    }

    textAt?.let { at ->
        var text by remember(at) { mutableStateOf("") }
        var big by remember(at) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { textAt = null },
            title = { Text("Add text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Text") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !big, onClick = { big = false }, label = { Text("Normal") })
                        FilterChip(selected = big, onClick = { big = true }, label = { Text("Large") })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) {
                        ops.add(AnnotationOp.Text(at.x, at.y, text, color.toArgb(), size = if (big) 0.045f else 0.028f))
                    }
                    textAt = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { textAt = null }) { Text("Cancel") } }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Discard changes?") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onDone() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep editing") } }
        )
    }
}
