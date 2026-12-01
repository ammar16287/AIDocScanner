@file:OptIn(ExperimentalMaterial3Api::class)

package com.ammar.aiscanner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ammar.aiscanner.ui.AppViewModel

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    var key by remember { mutableStateOf(vm.prefs.geminiKey) }
    var model by remember { mutableStateOf(vm.prefs.geminiModel) }
    var showKey by remember { mutableStateOf(false) }
    // 0 = none, 1 = verify old PIN, 2 = set new PIN
    var pinStep by remember { mutableIntStateOf(0) }
    var hasPin by remember { mutableStateOf(vm.prefs.hasPin) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("AI engine", style = MaterialTheme.typography.titleMedium)
            Text(
                "The app works fully offline: on-device ML Kit reads the text and smart rules classify it. " +
                    "Add a free Gemini API key from aistudio.google.com for smarter titles, summaries and answers. " +
                    "Only the extracted text is sent, never the images.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text("Gemini API key (optional)") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show key")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Gemini model") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = {
                vm.saveSettings(key, model)
                vm.toast("AI settings saved")
            }) { Text("Save AI settings") }

            HorizontalDivider()
            Text("Security", style = MaterialTheme.typography.titleMedium)
            Text(
                "Locked documents need your PIN to open, and their text is hidden from search.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { pinStep = if (hasPin) 1 else 2 }) {
                Text(if (hasPin) "Change PIN" else "Create PIN")
            }

            HorizontalDivider()
            Text("Backup", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your documents are included in Android's automatic Google backup (up to 25 MB of app data). " +
                    "Use Share or To phone to keep extra copies anywhere you like.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()
            Text(
                "AI Document Scanner · version 1.0",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (pinStep == 1) {
        PinDialog(vm.prefs, PinMode.VERIFY, onDismiss = { pinStep = 0 }, onSuccess = { pinStep = 2 })
    }
    if (pinStep == 2) {
        PinDialog(
            vm.prefs, PinMode.SET,
            onDismiss = { pinStep = 0 },
            onSuccess = {
                pinStep = 0
                hasPin = true
                vm.toast("PIN saved")
            }
        )
    }
}
