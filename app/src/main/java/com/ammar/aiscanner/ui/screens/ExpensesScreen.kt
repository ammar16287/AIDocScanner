@file:OptIn(ExperimentalMaterial3Api::class)

package com.ammar.aiscanner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ammar.aiscanner.ai.ReceiptParser
import com.ammar.aiscanner.data.ScanDocument
import com.ammar.aiscanner.ui.AppViewModel
import com.ammar.aiscanner.util.FileShare
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Effective yyyy-MM-dd for a receipt: the parsed date, or the scan date. */
private fun ScanDocument.day(): String = receiptDate.ifBlank { ReceiptParser.isoFromMillis(createdAt) }

private fun money(v: Double) = "%,.2f".format(Locale.US, v)

/** Receipts grouped by month, with totals and Excel / CSV export. */
@Composable
fun ExpensesScreen(vm: AppViewModel, onBack: () -> Unit, openDoc: (String) -> Unit) {
    val all by vm.receipts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val month = remember { mutableStateOf(Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }) }
    val key = SimpleDateFormat("yyyy-MM", Locale.US).format(month.value.time)
    val label = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(month.value.time)
    val inMonth = all.filter { it.day().startsWith(key) }.sortedBy { it.day() }
    var editing by remember { mutableStateOf<ScanDocument?>(null) }

    fun shift(delta: Int) {
        month.value = (month.value.clone() as Calendar).apply { add(Calendar.MONTH, delta) }
    }

    fun export(excel: Boolean) = scope.launch {
        val f = vm.exportExpenses(inMonth, label, excel) ?: return@launch
        FileShare.share(
            context, listOf(f),
            if (excel) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" else "text/csv"
        )
    }

    // Totals per currency (receipts may mix currencies).
    val byCurrency = inMonth.groupBy { it.currency.ifBlank { "—" } }
        .mapValues { (_, l) -> l.sumOf { it.total.toDoubleOrNull() ?: 0.0 } to l.sumOf { it.tax.toDoubleOrNull() ?: 0.0 } }

    Scaffold(
        bottomBar = { com.ammar.aiscanner.ads.BannerAd() },
        topBar = {
            TopAppBar(
                title = { Text("Expenses") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { shift(-1) }) { Icon(Icons.Default.ChevronLeft, "Previous month") }
                    Text(label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { shift(1) }) { Icon(Icons.Default.ChevronRight, "Next month") }
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.ui.graphics.Color.White),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().background(com.ammar.aiscanner.ui.theme.Brand.gradient).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${inMonth.size} receipt${if (inMonth.size == 1) "" else "s"}", style = MaterialTheme.typography.titleMedium)
                        if (byCurrency.isEmpty()) {
                            Text("Total: 0.00", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        byCurrency.forEach { (cur, t) ->
                            Text(
                                "Total: ${money(t.first)} ${if (cur == "—") "" else cur}",
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
                            )
                            Text("Tax: ${money(t.second)} ${if (cur == "—") "" else cur}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { export(true) }, enabled = inMonth.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.TableChart, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Excel")
                    }
                    OutlinedButton(onClick = { export(false) }, enabled = inMonth.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        Text("CSV")
                    }
                }
            }
            if (inMonth.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "No receipts this month. Scan a receipt or invoice and it appears here automatically.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
            items(inMonth, key = { it.id }) { d ->
                Card(onClick = { editing = d }, modifier = Modifier.fillMaxWidth(), colors = appCardColors(), border = appCardBorder()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CategoryIcon(d.category, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.merchant.ifBlank { d.title }, style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                d.day() + (if (d.tax.isNotBlank()) " · tax ${formatAmount(d.tax)}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            (formatAmount(d.total).ifBlank { "—" }) + (if (d.currency.isNotBlank()) " ${d.currency}" else ""),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    editing?.let { d ->
        ReceiptEditDialog(
            doc = d,
            onDismiss = { editing = null },
            onOpen = { editing = null; openDoc(d.id) },
            onSave = { m, dt, t, tx, c ->
                vm.updateReceipt(d.id, m, dt, t, tx, c)
                editing = null
            }
        )
    }
}

@Composable
fun ReceiptEditDialog(
    doc: ScanDocument,
    onDismiss: () -> Unit,
    onOpen: (() -> Unit)? = null,
    onSave: (merchant: String, date: String, total: String, tax: String, currency: String) -> Unit
) {
    var merchant by remember { mutableStateOf(doc.merchant) }
    var date by remember { mutableStateOf(doc.day()) }
    var total by remember { mutableStateOf(doc.total) }
    var tax by remember { mutableStateOf(doc.tax) }
    var currency by remember { mutableStateOf(doc.currency) }
    val dateOk = date.isBlank() || Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receipt details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(merchant, { merchant = it }, label = { Text("Merchant") }, singleLine = true)
                OutlinedTextField(
                    date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true,
                    isError = !dateOk
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        total, { total = it }, label = { Text("Total") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        tax, { tax = it }, label = { Text("Tax") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(currency, { currency = it.take(3) }, label = { Text("Currency (e.g. PKR, USD)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(merchant, date, total, tax, currency) }, enabled = dateOk) { Text("Save") }
        },
        dismissButton = {
            Box {
                Row {
                    if (onOpen != null) TextButton(onClick = onOpen) { Text("Open") }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    )
}
