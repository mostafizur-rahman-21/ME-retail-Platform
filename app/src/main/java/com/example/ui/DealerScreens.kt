package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.LedgerExportFormatter
import com.example.core.formatInr
import com.example.model.ApprovalStatus
import com.example.model.CatalogItem
import com.example.model.DealerBankAccount
import com.example.model.FeatureState
import com.example.model.KhataCalculator
import com.example.model.LedgerEntry
import com.example.model.LedgerEntryType
import com.example.model.OrderLineItem
import com.example.model.OrderStatus
import com.example.model.PaymentMode
import com.example.model.PlatformAccount
import com.example.model.PlatformModules
import com.example.model.StockStatus
import com.example.model.UpiPayment
import com.example.model.UpiPaymentStatus
import com.example.model.UserRole
import com.example.model.WholesaleOrder
import com.example.ui.theme.LocalMeSemanticColors

private fun activeDealerFilterId(snapshot: DashboardSnapshot): String? {
    return if (snapshot.effectiveRole == UserRole.DEALER) {
        snapshot.effectiveAccount?.id ?: "dealer_1"
    } else null
}

@Composable
fun DealerIndividualLedgersScreen(
    snapshot: DashboardSnapshot,
    onSwitchMode: (LedgerEntry) -> Unit,
    onSoftDelete: (LedgerEntry) -> Unit,
    onPostCashIn: (dealerId: String, retailerId: String, amount: Double, note: String) -> Unit,
    onExportFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val switchState = snapshot.resolvedFlags[PlatformModules.CASH_CREDIT_SWITCH] ?: FeatureState.ACTIVE
    val deleteState = snapshot.resolvedFlags[PlatformModules.TRANSACTION_DELETE] ?: FeatureState.ACTIVE
    val cashInState = snapshot.resolvedFlags[PlatformModules.CASH_ENTRY] ?: FeatureState.ACTIVE

    var selectedRetailerId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showQuickCashIn by remember { mutableStateOf(false) }

    val scopedRetailers = remember(snapshot.retailers, dealerScopeId) {
        snapshot.retailers.filter { dealerScopeId == null || it.dealerId == dealerScopeId }
    }
    val selectedRetailer = scopedRetailers.firstOrNull { it.id == selectedRetailerId }
    if (selectedRetailer != null) {
        BackHandler { selectedRetailerId = null }
    }

    val retailerEntries = remember(selectedRetailer?.id, snapshot.ledgerEntries) {
        if (selectedRetailer == null) emptyList()
        else snapshot.ledgerEntries.filter { !it.deleted && it.retailerId == selectedRetailer.id }
    }
    val retailerSummary = remember(selectedRetailer, snapshot.ledgerEntries, snapshot.upiPayments) {
        KhataCalculator.calculateRetailerSummary(
            retailer = selectedRetailer,
            entries = snapshot.ledgerEntries,
            upiPayments = snapshot.upiPayments
        )
    }

    if (showQuickCashIn && selectedRetailer != null) {
        var amountInput by remember {
            mutableStateOf(
                retailerSummary.balanceDue.takeIf { it > 0 }?.toInt()?.toString() ?: ""
            )
        }
        var noteInput by remember { mutableStateOf("Cash collected against Khata") }
        AlertDialog(
            onDismissRequest = { showQuickCashIn = false },
            icon = { Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Quick Cash In • ${selectedRetailer.shopName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Current Due: ${formatInr(retailerSummary.balanceDue)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Cash Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Receipt Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountInput.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onPostCashIn(
                                selectedRetailer.dealerId ?: dealerScopeId ?: "dealer_1",
                                selectedRetailer.id,
                                amt,
                                noteInput
                            )
                            showQuickCashIn = false
                        }
                    },
                    enabled = cashInState == FeatureState.ACTIVE && (amountInput.toDoubleOrNull() ?: 0.0) > 0.0
                ) { Text("Record Cash") }
            },
            dismissButton = {
                TextButton(onClick = { showQuickCashIn = false }) { Text("Cancel") }
            }
        )
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val ret = selectedRetailer
        if (uri != null && ret != null) {
            runCatching {
                val csv = LedgerExportFormatter.buildCsvStatement(ret, retailerSummary, retailerEntries)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onExportFeedback("Exported CSV ledger for ${ret.shopName}")
            }.onFailure {
                onExportFeedback("Export failed: ${it.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (selectedRetailer == null) {
            ScreenSubHeader(
                title = "Individual Retailer Ledgers",
                subtitle = "Inspect each retailer's separate Khata & export",
                onBack = onBack
            )

            val filteredRetailers = scopedRetailers.filter { ret ->
                searchQuery.isBlank() ||
                    ret.name.contains(searchQuery, ignoreCase = true) ||
                    ret.shopName.contains(searchQuery, ignoreCase = true) ||
                    ret.phone.contains(searchQuery, ignoreCase = true)
            }
            val totalReceivable = remember(scopedRetailers, snapshot.ledgerEntries) {
                scopedRetailers.sumOf { KhataCalculator.calculateBalanceDue(snapshot.ledgerEntries, it.id).coerceAtLeast(0.0) }
            }

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total Receivables", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(totalReceivable), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Surface(color = semantics.tileSurfaceTint, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    "${scopedRetailers.size} Retailers",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search Retailer / Shop / Phone") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (filteredRetailers.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = "No matching retailers found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(filteredRetailers, key = { it.id }) { retailer ->
                        val summary = KhataCalculator.calculateRetailerSummary(
                            retailer = retailer,
                            entries = snapshot.ledgerEntries,
                            upiPayments = snapshot.upiPayments
                        )
                        val count = snapshot.ledgerEntries.count { !it.deleted && it.retailerId == retailer.id }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                                .clickable { selectedRetailerId = retailer.id }
                                .testTag("retailer_ledger_card_${retailer.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = retailer.shopName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${retailer.name} • ${retailer.phone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(color = semantics.tileSurfaceTint, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = "$count entries",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (summary.isOverLimit) {
                                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                                                Text(
                                                    text = "OVER LIMIT",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatInr(summary.balanceDue),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summary.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Limit: ${formatInr(summary.creditLimit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open Ledger",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            ScreenSubHeader(
                title = selectedRetailer.shopName,
                subtitle = "${selectedRetailer.name} • Individual Khata Statement",
                onBack = { selectedRetailerId = null }
            )

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Balance Due",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    formatInr(retailerSummary.balanceDue),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (retailerSummary.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Credit Limit: ${formatInr(retailerSummary.creditLimit)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Paid: ${formatInr(retailerSummary.totalCreditedPaid)}", style = MaterialTheme.typography.bodySmall, color = semantics.success)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val textStatement = LedgerExportFormatter.buildTextStatement(
                                            selectedRetailer,
                                            retailerSummary,
                                            retailerEntries
                                        )
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "${selectedRetailer.shopName} Khata Ledger")
                                            putExtra(Intent.EXTRA_TEXT, textStatement)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Retailer Ledger"))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_individual_ledger_button")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                                Button(
                                    onClick = {
                                        val safeName = selectedRetailer.shopName
                                            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                            .lowercase()
                                        csvExportLauncher.launch("khata_${safeName}.csv")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_csv_ledger_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export CSV")
                                }
                            }
                            OutlinedButton(
                                onClick = { showQuickCashIn = true },
                                enabled = cashInState == FeatureState.ACTIVE,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Record Cash In for ${selectedRetailer.name}")
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Transactions (${retailerEntries.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (retailerEntries.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = "No ledger entries recorded for ${selectedRetailer.shopName} yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(retailerEntries, key = { it.id }) { entry ->
                        val isOrderEntry =
                            entry.entryType == LedgerEntryType.CREDIT_ORDER.wire ||
                                entry.entryType == LedgerEntryType.CASH_ORDER.wire
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        LedgerEntryType.fromWire(entry.entryType).label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        formatInr(entry.amount),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    entry.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (isOrderEntry) {
                                        OutlinedButton(
                                            onClick = { onSwitchMode(entry) },
                                            enabled = switchState == FeatureState.ACTIVE
                                        ) {
                                            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Switch Cash/Credit")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onSoftDelete(entry) },
                                        enabled = deleteState == FeatureState.ACTIVE
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Soft Delete", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DealerCashInScreen(
    snapshot: DashboardSnapshot,
    onPostCashIn: (dealerId: String, retailerId: String, amount: Double, note: String) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val featureState = snapshot.resolvedFlags[PlatformModules.CASH_ENTRY] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE
    val approvedRetailers = remember(snapshot.retailers, dealerScopeId) {
        snapshot.retailers.filter {
            it.approvalStatus == ApprovalStatus.APPROVED.wire &&
                (dealerScopeId == null || it.dealerId == dealerScopeId)
        }
    }
    var searchQuery by remember { mutableStateOf("") }
    val filteredRetailers = approvedRetailers.filter { ret ->
        searchQuery.isBlank() ||
            ret.shopName.contains(searchQuery, ignoreCase = true) ||
            ret.name.contains(searchQuery, ignoreCase = true) ||
            ret.phone.contains(searchQuery, ignoreCase = true)
    }

    var selectedRetailerId by remember(approvedRetailers) {
        mutableStateOf(approvedRetailers.firstOrNull()?.id)
    }
    val selectedRetailer = approvedRetailers.firstOrNull { it.id == selectedRetailerId }
    val selectedDue = remember(selectedRetailer?.id, snapshot.ledgerEntries) {
        selectedRetailer?.let { KhataCalculator.calculateBalanceDue(snapshot.ledgerEntries, it.id) } ?: 0.0
    }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Cash In Collection",
            subtitle = "Post manual cash payment (balance_effect = -amount)",
            featureState = featureState,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Select Retailer (${approvedRetailers.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search Retailer / Shop") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            filteredRetailers.forEach { ret ->
                                val due = KhataCalculator.calculateBalanceDue(snapshot.ledgerEntries, ret.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedRetailerId = ret.id }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedRetailer?.id == ret.id,
                                        onClick = { selectedRetailerId = ret.id }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ret.shopName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${ret.name} • Due: ${formatInr(due)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        if (selectedDue > 0.0) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = false,
                                    onClick = { amountText = selectedDue.toInt().toString() },
                                    label = { Text("Settle Full Due (${formatInr(selectedDue)})") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { amountText = (selectedDue / 2.0).toInt().coerceAtLeast(1).toString() },
                                    label = { Text("50% Due") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Cash Amount Collected (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cash_in_amount_input")
                        )
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("Receipt / Collection Note") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val ret = selectedRetailer ?: return@Button
                                val amt = amountText.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    onPostCashIn(ret.dealerId ?: dealerScopeId ?: "dealer_1", ret.id, amt, noteText)
                                    amountText = ""
                                    noteText = ""
                                }
                            },
                            enabled = writeAllowed && selectedRetailer != null && (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("post_cash_in_button")
                        ) {
                            Text("Post Cash In Entry")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DealerConfirmUpiScreen(
    snapshot: DashboardSnapshot,
    onConfirmOrReject: (UpiPayment, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val featureState = snapshot.resolvedFlags[PlatformModules.UPI_PAY] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE
    var showAllHistory by remember { mutableStateOf(false) }

    val scopedPayments = remember(snapshot.upiPayments, dealerScopeId) {
        snapshot.upiPayments.filter { dealerScopeId == null || it.dealerId == dealerScopeId }
    }
    val pending = scopedPayments.filter {
        it.status == UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire || it.status == UpiPaymentStatus.INITIATED.wire
    }
    val displayed = if (showAllHistory) scopedPayments else pending

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Confirm UPI Payments",
            subtitle = "${pending.size} awaiting verification",
            featureState = featureState,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showAllHistory,
                        onClick = { showAllHistory = false },
                        label = { Text("Pending (${pending.size})") }
                    )
                    FilterChip(
                        selected = showAllHistory,
                        onClick = { showAllHistory = true },
                        label = { Text("All History (${scopedPayments.size})") }
                    )
                }
            }

            if (displayed.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Text(
                            text = if (showAllHistory) "No UPI payments recorded yet." else "All retailer UPI payments have been verified.",
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                items(displayed, key = { it.id }) { pay ->
                    val status = UpiPaymentStatus.fromWire(pay.status)
                    val isPending = status == UpiPaymentStatus.PENDING_DEALER_CONFIRM || status == UpiPaymentStatus.INITIATED
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pay.shopName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(formatInr(pay.amount), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("Sender: ${pay.retailerName} • ${pay.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("UPI: ${pay.targetUpiId} • Ref: ${pay.gatewayOrderId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!isPending) {
                                    Surface(
                                        color = if (status == UpiPaymentStatus.CONFIRMED) semantics.successContainer else MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (status == UpiPaymentStatus.CONFIRMED) semantics.success else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (isPending) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onConfirmOrReject(pay, false) },
                                        enabled = writeAllowed,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Reject", color = MaterialTheme.colorScheme.error)
                                    }
                                    Button(
                                        onClick = { onConfirmOrReject(pay, true) },
                                        enabled = writeAllowed,
                                        colors = ButtonDefaults.buttonColors(containerColor = semantics.success),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("confirm_upi_${pay.id}")
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Confirm")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DealerOrdersScreen(
    snapshot: DashboardSnapshot,
    onAcceptOrder: (WholesaleOrder, List<OrderLineItem>, PaymentMode, String) -> Unit,
    onUpdateOrderStatus: (WholesaleOrder, OrderStatus) -> Unit,
    onDeleteOrder: (WholesaleOrder) -> Unit,
    onSwitchLedgerMode: (LedgerEntry) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val featureState = snapshot.resolvedFlags[PlatformModules.ORDER_REQUEST] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE
    val switchState = snapshot.resolvedFlags[PlatformModules.CASH_CREDIT_SWITCH] ?: FeatureState.ACTIVE
    val isAdminRole = snapshot.effectiveRole == UserRole.ADMIN
    val canDeleteOrders = writeAllowed || isAdminRole

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    var negotiatingOrder by remember { mutableStateOf<WholesaleOrder?>(null) }
    var orderToDelete by remember { mutableStateOf<WholesaleOrder?>(null) }

    val scopedOrders = remember(snapshot.orders, dealerScopeId) {
        snapshot.orders.filter { dealerScopeId == null || it.dealerId == dealerScopeId }
    }
    val filteredOrders = scopedOrders.filter { ord ->
        val matchesStatus = statusFilter == null || OrderStatus.fromWire(ord.status) == statusFilter
        val matchesSearch = searchQuery.isBlank() ||
            ord.orderNumber.contains(searchQuery, ignoreCase = true) ||
            ord.retailerName.contains(searchQuery, ignoreCase = true)
        matchesStatus && matchesSearch
    }

    if (negotiatingOrder != null) {
        OrderNegotiationDialog(
            order = negotiatingOrder!!,
            onDismiss = { negotiatingOrder = null },
            onAccept = { lines, mode, note ->
                onAcceptOrder(negotiatingOrder!!, lines, mode, note)
                negotiatingOrder = null
            }
        )
    }

    if (orderToDelete != null) {
        val target = orderToDelete!!
        val hasLinkedLedger = snapshot.ledgerEntries.any { !it.deleted && it.orderId == target.id }
        AlertDialog(
            onDismissRequest = { orderToDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete Order ${target.orderNumber}?") },
            text = {
                Text(
                    if (hasLinkedLedger) {
                        "This order (${target.retailerName} • ${formatInr(target.finalTotal)}) has already been posted to Khata. Deleting it will permanently remove the order AND automatically reverse its Khata ledger charge."
                    } else {
                        "Remove order ${target.orderNumber} (${target.retailerName} • ${formatInr(target.finalTotal)})?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteOrder(target)
                        orderToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_order_button")
                ) {
                    Text("Delete Order")
                }
            },
            dismissButton = {
                TextButton(onClick = { orderToDelete = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Order Desk & Negotiation",
            subtitle = "Negotiate, deliver, switch mode or delete mistaken orders",
            featureState = featureState,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Order # or Retailer") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${scopedOrders.size})") }
                    )
                    OrderStatus.entries.forEach { st ->
                        val count = scopedOrders.count { OrderStatus.fromWire(it.status) == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text("${st.label} ($count)") }
                        )
                    }
                }
            }

            if (filteredOrders.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Text(
                            text = "No matching orders found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredOrders, key = { it.id }) { order ->
                    val status = OrderStatus.fromWire(order.status)
                    val linkedLedgerEntry = snapshot.ledgerEntries.firstOrNull { !it.deleted && it.orderId == order.id }
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${order.orderNumber} • ${order.retailerName}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Total: ${formatInr(order.finalTotal)} • Mode: ${order.paymentMode.uppercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Surface(color = semantics.tileSurfaceTint, shape = RoundedCornerShape(8.dp)) {
                                        Text(status.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
                                    }
                                    IconButton(
                                        onClick = { orderToDelete = order },
                                        enabled = canDeleteOrders,
                                        modifier = Modifier.testTag("delete_order_${order.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete Order",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            order.lineItems.forEach { line ->
                                Text(
                                    "• ${line.itemName}: ${line.approvedQty} ${line.unit} @ ${formatInr(line.approvedPrice)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (status == OrderStatus.REQUESTED) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onUpdateOrderStatus(order, OrderStatus.REJECTED) },
                                        enabled = writeAllowed,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Reject", color = MaterialTheme.colorScheme.error)
                                    }
                                    Button(
                                        onClick = { negotiatingOrder = order },
                                        enabled = writeAllowed,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .testTag("negotiate_order_${order.id}")
                                    ) {
                                        Text("Negotiate & Accept")
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (status == OrderStatus.ACCEPTED) {
                                        OutlinedButton(
                                            onClick = { onUpdateOrderStatus(order, OrderStatus.DELIVERED) },
                                            enabled = writeAllowed,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Mark Delivered")
                                        }
                                    }
                                    if (linkedLedgerEntry != null) {
                                        OutlinedButton(
                                            onClick = { onSwitchLedgerMode(linkedLedgerEntry) },
                                            enabled = switchState == FeatureState.ACTIVE || isAdminRole,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Switch Cash/Credit")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderNegotiationDialog(
    order: WholesaleOrder,
    onDismiss: () -> Unit,
    onAccept: (List<OrderLineItem>, PaymentMode, String) -> Unit
) {
    val qtyTexts = remember(order.id) {
        mutableStateMapOf<Int, String>().apply {
            order.lineItems.forEachIndexed { i, line -> put(i, line.approvedQty.toString()) }
        }
    }
    val priceTexts = remember(order.id) {
        mutableStateMapOf<Int, String>().apply {
            order.lineItems.forEachIndexed { i, line -> put(i, line.approvedPrice.toString()) }
        }
    }
    var note by remember { mutableStateOf(order.dealerNote) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CREDIT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Negotiate ${order.orderNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                order.lineItems.forEachIndexed { index, line ->
                    Text(line.itemName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyTexts[index] ?: line.approvedQty.toString(),
                            onValueChange = { qtyTexts[index] = it },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = priceTexts[index] ?: line.approvedPrice.toString(),
                            onValueChange = { priceTexts[index] = it },
                            label = { Text("Unit ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paymentMode == PaymentMode.CREDIT,
                        onClick = { paymentMode = PaymentMode.CREDIT },
                        label = { Text("Credit (+Due)") }
                    )
                    FilterChip(
                        selected = paymentMode == PaymentMode.CASH,
                        onClick = { paymentMode = PaymentMode.CASH },
                        label = { Text("Cash (Paid)") }
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Dealer Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val negotiated = order.lineItems.mapIndexed { idx, line ->
                        val q = qtyTexts[idx]?.toLongOrNull() ?: line.approvedQty
                        val p = priceTexts[idx]?.toDoubleOrNull() ?: line.approvedPrice
                        line.copy(approvedQty = q, approvedPrice = p, lineTotal = q * p)
                    }
                    onAccept(negotiated, paymentMode, note)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Accept Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DealerLedgerCorrectionsScreen(
    snapshot: DashboardSnapshot,
    onSwitchMode: (LedgerEntry) -> Unit,
    onSoftDelete: (LedgerEntry) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val switchState = snapshot.resolvedFlags[PlatformModules.CASH_CREDIT_SWITCH] ?: FeatureState.ACTIVE
    val deleteState = snapshot.resolvedFlags[PlatformModules.TRANSACTION_DELETE] ?: FeatureState.ACTIVE
    var searchQuery by remember { mutableStateOf("") }

    val retailerNames = remember(snapshot.retailers) {
        snapshot.retailers.associate { it.id to it.shopName }
    }
    val activeEntries = snapshot.ledgerEntries.filter { entry ->
        !entry.deleted &&
            (dealerScopeId == null || entry.dealerId == dealerScopeId) &&
            (searchQuery.isBlank() ||
                entry.note.contains(searchQuery, ignoreCase = true) ||
                (retailerNames[entry.retailerId]?.contains(searchQuery, ignoreCase = true) == true))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Master Khata & Corrections",
            subtitle = "Cash <-> Credit switch • Soft-delete • Share statement",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Retailer or Note") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        val totalDue = KhataCalculator.calculateBalanceDue(
                            snapshot.ledgerEntries.filter { dealerScopeId == null || it.dealerId == dealerScopeId }
                        )
                        val sb = StringBuilder("ME Retail Khata Statement\n")
                        sb.append("Total Balance Due: ${formatInr(totalDue)}\n\n")
                        activeEntries.take(30).forEach { e ->
                            val shop = retailerNames[e.retailerId] ?: e.retailerId
                            sb.append("• [$shop] ${e.entryType}: ${formatInr(e.amount)} (effect ${formatInr(e.balanceEffect)}) - ${e.note}\n")
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, sb.toString())
                        }
                        context.startActivity(Intent.createChooser(share, "Share Khata Statement"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Formatted Khata Statement")
                }
            }

            items(activeEntries, key = { it.id }) { entry ->
                val isOrderEntry =
                    entry.entryType == LedgerEntryType.CREDIT_ORDER.wire ||
                        entry.entryType == LedgerEntryType.CASH_ORDER.wire
                val shopName = retailerNames[entry.retailerId] ?: entry.retailerId
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(LedgerEntryType.fromWire(entry.entryType).label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(shopName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(formatInr(entry.amount), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(entry.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isOrderEntry) {
                                OutlinedButton(
                                    onClick = { onSwitchMode(entry) },
                                    enabled = switchState == FeatureState.ACTIVE
                                ) {
                                    Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Switch Cash/Credit")
                                }
                            }
                            OutlinedButton(
                                onClick = { onSoftDelete(entry) },
                                enabled = deleteState == FeatureState.ACTIVE
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Soft Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DealerCatalogManagementScreen(
    snapshot: DashboardSnapshot,
    onSaveItem: (String?, String, String, String, Double, Long, StockStatus, Boolean) -> Unit,
    onDeleteItem: (CatalogItem) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val featureState = snapshot.resolvedFlags[PlatformModules.LIVE_CATALOG] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE || snapshot.effectiveRole == UserRole.ADMIN
    val dealerId = dealerScopeId ?: snapshot.dealers.firstOrNull()?.id ?: "dealer_1"

    var searchQuery by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<CatalogItem?>(null) }
    var itemToDelete by remember { mutableStateOf<CatalogItem?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    val scopedItems = snapshot.items.filter { item ->
        (dealerScopeId == null || item.dealerId == dealerScopeId) &&
            (searchQuery.isBlank() || item.name.contains(searchQuery, ignoreCase = true) || item.unit.contains(searchQuery, ignoreCase = true))
    }

    if (itemToDelete != null) {
        val target = itemToDelete!!
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete Catalog Item?") },
            text = { Text("Remove '${target.name}' (${formatInr(target.livePrice)} / ${target.unit}) from the wholesale catalog?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(target)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreate || editingItem != null) {
        CatalogItemDialog(
            initial = editingItem,
            onDismiss = {
                showCreate = false
                editingItem = null
            },
            onSave = { name, unit, price, qty, status, active ->
                onSaveItem(editingItem?.id, editingItem?.dealerId ?: dealerId, name, unit, price, qty, status, active)
                showCreate = false
                editingItem = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Manage Live Catalog",
            subtitle = "Add, edit, delete wholesale items & stock",
            featureState = featureState,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Button(
                    onClick = { showCreate = true },
                    enabled = writeAllowed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Catalog Item")
                }
            }
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Catalog Item") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(scopedItems, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                if (!item.active) {
                                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text("HIDDEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                            Text(
                                "${formatInr(item.livePrice)} / ${item.unit} • Stock: ${item.stockQty} (${StockStatus.fromWire(item.stockStatus).label})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { editingItem = item }, enabled = writeAllowed) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit Item", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { itemToDelete = item }, enabled = writeAllowed) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete Item", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogItemDialog(
    initial: CatalogItem?,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Long, StockStatus, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: "Bag") }
    var price by remember { mutableStateOf(initial?.livePrice?.toString() ?: "") }
    var qty by remember { mutableStateOf(initial?.stockQty?.toString() ?: "50") }
    var status by remember { mutableStateOf(StockStatus.fromWire(initial?.stockStatus)) }
    var active by remember { mutableStateOf(initial?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Wholesale Item" else "Edit ${initial.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (Bag, Tin, Carton)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Live Price (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it },
                    label = { Text("Stock Qty") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Visible to Retailers", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, unit, price.toDoubleOrNull() ?: 0.0, qty.toLongOrNull() ?: 0L, status, active)
                },
                enabled = name.isNotBlank() && unit.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DealerOfflineLiftingScreen(
    snapshot: DashboardSnapshot,
    onRecordLifting: (String, PlatformAccount, CatalogItem, Long, Double, PaymentMode, String) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val dealerScopeId = activeDealerFilterId(snapshot)
    val featureState = snapshot.resolvedFlags[PlatformModules.OFFLINE_LIFTING] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE || snapshot.effectiveRole == UserRole.ADMIN
    val retailers = remember(snapshot.retailers, dealerScopeId) {
        snapshot.retailers.filter {
            it.approvalStatus == ApprovalStatus.APPROVED.wire &&
                (dealerScopeId == null || it.dealerId == dealerScopeId)
        }
    }
    val items = remember(snapshot.items, dealerScopeId) {
        snapshot.items.filter { dealerScopeId == null || it.dealerId == dealerScopeId }
    }
    val liftingsHistory = remember(snapshot.offlineLiftings, dealerScopeId) {
        snapshot.offlineLiftings.filter { dealerScopeId == null || it.dealerId == dealerScopeId }
    }

    var retailerQuery by remember { mutableStateOf("") }
    var itemQuery by remember { mutableStateOf("") }
    var selectedRetailerId by remember(retailers) { mutableStateOf(retailers.firstOrNull()?.id) }
    var selectedItemId by remember(items) { mutableStateOf(items.firstOrNull()?.id) }

    val selectedRetailer = retailers.firstOrNull { it.id == selectedRetailerId }
    val selectedItem = items.firstOrNull { it.id == selectedItemId }

    var qtyText by remember { mutableStateOf("5") }
    var customPriceText by remember(selectedItem?.id) { mutableStateOf(selectedItem?.livePrice?.toString() ?: "") }
    var paymentMode by remember { mutableStateOf(PaymentMode.CREDIT) }
    var note by remember { mutableStateOf("Walk-in wholesale lifting") }

    val filteredRetailers = retailers.filter {
        retailerQuery.isBlank() || it.shopName.contains(retailerQuery, ignoreCase = true) || it.name.contains(retailerQuery, ignoreCase = true)
    }
    val filteredItems = items.filter {
        itemQuery.isBlank() || it.name.contains(itemQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Offline Liftings",
            subtitle = "Record walk-in & phone purchases across all retailers",
            featureState = featureState,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Retailer (${retailers.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedTextField(
                            value = retailerQuery,
                            onValueChange = { retailerQuery = it },
                            label = { Text("Filter Retailer") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filteredRetailers.forEach { r ->
                                FilterChip(
                                    selected = selectedRetailer?.id == r.id,
                                    onClick = { selectedRetailerId = r.id },
                                    label = { Text(r.shopName) }
                                )
                            }
                        }
                        Text("Item (${items.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedTextField(
                            value = itemQuery,
                            onValueChange = { itemQuery = it },
                            label = { Text("Filter Item") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            filteredItems.forEach { item ->
                                FilterChip(
                                    selected = selectedItem?.id == item.id,
                                    onClick = {
                                        selectedItemId = item.id
                                        customPriceText = item.livePrice.toString()
                                    },
                                    label = { Text("${item.name} (${formatInr(item.livePrice)} / ${item.unit})") }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it },
                                label = { Text("Quantity") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customPriceText,
                                onValueChange = { customPriceText = it },
                                label = { Text("Unit Rate (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = paymentMode == PaymentMode.CREDIT,
                                onClick = { paymentMode = PaymentMode.CREDIT },
                                label = { Text("Credit (+Khata)") }
                            )
                            FilterChip(
                                selected = paymentMode == PaymentMode.CASH,
                                onClick = { paymentMode = PaymentMode.CASH },
                                label = { Text("Cash (Paid)") }
                            )
                        }
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Note") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val r = selectedRetailer ?: return@Button
                                val it = selectedItem ?: return@Button
                                val q = qtyText.toLongOrNull() ?: 0L
                                val unitPrice = customPriceText.toDoubleOrNull() ?: it.livePrice
                                if (q > 0L && unitPrice >= 0.0) {
                                    onRecordLifting(r.dealerId ?: dealerScopeId ?: "dealer_1", r, it, q, unitPrice, paymentMode, note)
                                }
                            },
                            enabled = writeAllowed && selectedRetailer != null && selectedItem != null && (qtyText.toLongOrNull() ?: 0L) > 0L,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Record Offline Lifting")
                        }
                    }
                }
            }

            if (liftingsHistory.isNotEmpty()) {
                item {
                    Text(
                        "Recent Offline Liftings (${liftingsHistory.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(liftingsHistory.take(25), key = { it.id }) { lift ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${lift.retailerName} • ${lift.itemName}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text("${lift.quantity} ${lift.unit} @ ${formatInr(lift.unitPrice)} • ${lift.paymentMode.uppercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(formatInr(lift.totalAmount), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DealerBankSwitcherScreen(
    snapshot: DashboardSnapshot,
    onSelectBank: (String, String) -> Unit,
    onSaveBank: (existingId: String?, dealerId: String, label: String, upiId: String, dailyLimit: Double, active: Boolean, selected: Boolean) -> Unit,
    onDeleteBank: (DealerBankAccount) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val dealerId = snapshot.effectiveAccount?.id?.takeIf { snapshot.effectiveRole == UserRole.DEALER }
        ?: snapshot.dealers.firstOrNull()?.id ?: "dealer_1"
    val banks = snapshot.bankAccounts.filter { it.dealerId == dealerId }

    var showCreate by remember { mutableStateOf(false) }
    var editingBank by remember { mutableStateOf<DealerBankAccount?>(null) }
    var bankToDelete by remember { mutableStateOf<DealerBankAccount?>(null) }

    if (showCreate || editingBank != null) {
        val initial = editingBank
        var label by remember(initial?.id) { mutableStateOf(initial?.label ?: "") }
        var upiId by remember(initial?.id) { mutableStateOf(initial?.upiId ?: "") }
        var limit by remember(initial?.id) { mutableStateOf(initial?.dailyLimit?.toInt()?.toString() ?: "250000") }
        var active by remember(initial?.id) { mutableStateOf(initial?.active ?: true) }
        AlertDialog(
            onDismissRequest = {
                showCreate = false
                editingBank = null
            },
            title = { Text(if (initial == null) "Add UPI Bank Account" else "Edit ${initial.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Account Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID (e.g. me@okaxis)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it },
                        label = { Text("Daily Limit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBank(
                            initial?.id,
                            initial?.dealerId ?: dealerId,
                            label,
                            upiId,
                            limit.toDoubleOrNull() ?: 100000.0,
                            active,
                            initial?.selected ?: (banks.isEmpty())
                        )
                        showCreate = false
                        editingBank = null
                    },
                    enabled = label.isNotBlank() && upiId.contains("@")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreate = false
                    editingBank = null
                }) { Text("Cancel") }
            }
        )
    }

    if (bankToDelete != null) {
        val target = bankToDelete!!
        AlertDialog(
            onDismissRequest = { bankToDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete UPI Account?") },
            text = { Text("Remove ${target.label} (${target.upiId})?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBank(target)
                        bankToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { bankToDelete = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Active Receiving UPI Bank",
            subtitle = "Manage & route retailer UPI checkouts",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Button(
                    onClick = { showCreate = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Receiving UPI Bank")
                }
            }

            items(banks, key = { it.id }) { bank ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (bank.selected) semantics.tileSurfaceTint else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (bank.selected) MaterialTheme.colorScheme.primary else semantics.cardBorder,
                            RoundedCornerShape(18.dp)
                        )
                        .clickable { if (bank.active) onSelectBank(dealerId, bank.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bank.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(bank.upiId, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Daily limit: ${formatInr(bank.dailyLimit)} • ${if (bank.active) "Active" else "Paused"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (bank.selected) {
                                Surface(color = semantics.successContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = semantics.success, modifier = Modifier.padding(8.dp))
                                }
                            } else {
                                OutlinedButton(onClick = { onSelectBank(dealerId, bank.id) }, enabled = bank.active) {
                                    Text("Select")
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { editingBank = bank }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit")
                            }
                            OutlinedButton(onClick = { bankToDelete = bank }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
