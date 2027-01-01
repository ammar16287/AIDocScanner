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
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import com.ammar.aiscanner.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.Identity
import com.ammar.aiscanner.ui.findActivity
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

/** Same page as the one given in Play Console; its source is store/privacy-policy.html. */
private const val PRIVACY_POLICY_URL = "https://ammar16287.github.io/AIDocScanner/store/privacy-policy.html"

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var key by remember { mutableStateOf(vm.prefs.geminiKey) }
    var model by remember { mutableStateOf(vm.prefs.geminiModel) }
    var showKey by remember { mutableStateOf(false) }
    // 0 = none, 1 = verify old PIN, 2 = set new PIN
    var pinStep by remember { mutableIntStateOf(0) }
    var hasPin by remember { mutableStateOf(vm.prefs.hasPin) }
    val adPrivacy by com.ammar.aiscanner.ads.AdsManager.privacyOptionsRequired.collectAsStateWithLifecycle()
    val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()
    var autoBackup by remember { mutableStateOf(vm.prefs.autoBackup) }
    val scope = rememberCoroutineScope()
    /** What to do once Google grants Drive access. */
    var afterAuth by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val action = afterAuth
        afterAuth = null
        if (res.resultCode == Activity.RESULT_OK && action != null) {
            try {
                val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(res.data).accessToken
                if (token != null) action(token) else vm.toast("Google didn't grant Drive access")
            } catch (e: Exception) {
                vm.toast("Google sign-in failed: ${e.message}")
            }
        }
    }
    fun withDrive(action: (String) -> Unit) {
        scope.launch {
            try {
                val auth = vm.drive.authorize()
                val pending = auth.pendingIntent
                val token = auth.accessToken
                if (auth.hasResolution() && pending != null) {
                    afterAuth = action
                    authLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else if (token != null) {
                    action(token)
                }
            } catch (e: Exception) {
                vm.toast("Google sign-in failed: ${e.message}")
            }
        }
    }
    var confirmRestore by remember { mutableStateOf(false) }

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
            Text("Google Drive backup", style = MaterialTheme.typography.titleMedium)
            Text(
                "Keep a copy of all your documents in a private folder of your Google Drive, " +
                    "and restore them on a new phone." +
                    if (lastBackup > 0) "\nLast backup: ${formatDate(lastBackup)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { withDrive { vm.backupNow(it) } }) { Text("Back up now") }
                OutlinedButton(onClick = { confirmRestore = true }) { Text("Restore") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Back up automatically after each save", modifier = Modifier.weight(1f))
                Switch(
                    checked = autoBackup,
                    onCheckedChange = { on ->
                        if (on) {
                            // Ask for Drive access now so later backups can run silently.
                            withDrive { token ->
                                autoBackup = true
                                vm.prefs.autoBackup = true
                                vm.backupNow(token)
                            }
                        } else {
                            autoBackup = false
                            vm.prefs.autoBackup = false
                        }
                    }
                )
            }

            HorizontalDivider()
            Text("Batch OCR", style = MaterialTheme.typography.titleMedium)
            Text(
                "Re-read the text of every document, e.g. after the OCR engine improves. Titles and folders are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { vm.batchOcr() }) { Text("Re-read all documents") }

            if (adPrivacy) {
                HorizontalDivider()
                Text("Ads", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Ads keep this app free. Change how Google uses your data for ads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = {
                    context.findActivity()?.let { a ->
                        com.ammar.aiscanner.ads.AdsManager.showPrivacyOptions(a) { err -> if (err != null) vm.toast(err) }
                    }
                }) { Text("Privacy & ad choices") }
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
            TextButton(onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
                } catch (e: ActivityNotFoundException) {
                    vm.toast("No browser found")
                }
            }) { Text("Privacy policy") }
            Text(
                "AI Document Scanner · version ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore from Google Drive?") },
            text = { Text("Documents from your latest backup are added to this phone. Newer copies already on this phone are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    withDrive { vm.restoreNow(it) }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } }
        )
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
