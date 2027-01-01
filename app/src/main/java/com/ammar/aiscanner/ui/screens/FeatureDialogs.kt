package com.ammar.aiscanner.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ammar.aiscanner.ai.Translation
import com.ammar.aiscanner.ui.AppViewModel
import com.ammar.aiscanner.util.FileShare
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.File

/** Asks for the password of a protected PDF (entered twice). */
@Composable
fun PdfPasswordDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val tooShort = pw.length < 4
    val mismatch = confirm.isNotEmpty() && confirm != pw
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Protect PDF with password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Anyone opening the PDF will need this password. It can't be recovered, so keep it safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it }, label = { Text("Password") },
                    supportingText = { Text("At least 4 characters") },
                    singleLine = true,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show password")
                        }
                    }
                )
                OutlinedTextField(
                    value = confirm, onValueChange = { confirm = it }, label = { Text("Confirm password") },
                    singleLine = true, isError = mismatch,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pw) }, enabled = !tooShort && confirm == pw) { Text("Create PDF") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Pick a language, translate on the device, then copy or share the result. */
@Composable
fun TranslateDialog(vm: AppViewModel, text: String, title: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var filter by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableStateOf<Translation.Language?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun start(lang: Translation.Language) {
        target = lang
        job = scope.launch {
            try {
                // A stalled language-pack download must not trap the user in this dialog.
                result = withTimeout(120_000) { Translation.translate(text, lang.code) { status = it } }
            } catch (e: TimeoutCancellationException) {
                vm.toast("Couldn't download the language pack. Check your internet connection and try again.")
                target = null
            } catch (e: CancellationException) {
                target = null
                throw e
            } catch (e: Exception) {
                vm.toast("Translation failed: ${e.message}")
                target = null
            } finally {
                status = null
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        status = null
        target = null
    }

    AlertDialog(
        onDismissRequest = { if (status != null) cancel(); onDismiss() },
        title = { Text(target?.let { "Translate to ${it.name}" } ?: "Translate to...") },
        text = {
            val res = result
            when {
                status != null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(status.orEmpty())
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                res != null -> SelectionContainer {
                    Text(res, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
                }
                else -> Column {
                    OutlinedTextField(
                        value = filter, onValueChange = { filter = it },
                        placeholder = { Text("Search languages") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(Translation.languages.filter { it.name.contains(filter, ignoreCase = true) }) { lang ->
                            Text(
                                lang.name,
                                Modifier.fillMaxWidth().clickable { start(lang) }.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val res = result
            if (res != null) {
                Row {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(res))
                        vm.toast("Translation copied")
                    }) { Text("Copy") }
                    TextButton(onClick = {
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val safe = title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '_').ifBlank { "scan" }
                        val f = File(dir, "${safe}_${target?.code ?: "tr"}.txt").apply { writeText(res) }
                        FileShare.share(context, listOf(f), "text/plain")
                    }) { Text("Share") }
                }
            }
        },
        dismissButton = {
            if (status != null) TextButton(onClick = { cancel() }) { Text("Cancel") }
            else TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
