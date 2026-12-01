package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.AppConfig
import com.example.core.formatInr
import com.example.model.ApprovalStatus
import com.example.model.DealerBankAccount
import com.example.model.FeatureState
import com.example.model.LedgerEntry
import com.example.model.PlatformAccount
import com.example.model.PlatformModules
import com.example.model.UpiPayment
import com.example.model.UpiPaymentStatus
import com.example.model.UserRole
import com.example.ui.theme.LocalMeSemanticColors

@Composable
fun AdminGatewayCommandScreen(
    snapshot: DashboardSnapshot,
    onToggleEmergencyPause: (Boolean) -> Unit,
    onSelectBank: (String, String) -> Unit,
    onSaveBank: (String?, String, String, String, Double, Boolean, Boolean) -> Unit,
    onDeleteBank: (DealerBankAccount) -> Unit,
    onConfirmOrRejectUpi: (UpiPayment, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    var showAddBank by remember { mutableStateOf(false) }
    var editingBank by remember { mutableStateOf<DealerBankAccount?>(null) }
    var bankToDelete by remember { mutableStateOf<DealerBankAccount?>(null) }

    val pendingUpi = snapshot.upiPayments.filter {
        it.status == UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire || it.status == UpiPaymentStatus.INITIATED.wire
    }

    if (showAddBank || editingBank != null) {
        val initial = editingBank
        var label by remember(initial?.id) { mutableStateOf(initial?.label ?: "") }
        var upiId by remember(initial?.id) { mutableStateOf(initial?.upiId ?: "") }
        var limit by remember(initial?.id) { mutableStateOf(initial?.dailyLimit?.toInt()?.toString() ?: "250000") }
        var active by remember(initial?.id) { mutableStateOf(initial?.active ?: true) }
        var selectedDealerId by remember(initial?.id, snapshot.dealers) {
            mutableStateOf(initial?.dealerId ?: snapshot.dealers.firstOrNull()?.id ?: "dealer_1")
        }
        AlertDialog(
            onDismissRequest = {
                showAddBank = false
                editingBank = null
            },
            title = { Text(if (initial == null) "Add Receiving UPI Bank" else "Edit ${initial.label}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (snapshot.dealers.size > 1) {
                        Text("Assigned Dealer", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            snapshot.dealers.forEach { dealer ->
                                FilterChip(
                                    selected = selectedDealerId == dealer.id,
                                    onClick = { selectedDealerId = dealer.id },
                                    label = { Text(dealer.name) }
                                )
                            }
                        }
                    }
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
                            selectedDealerId,
                            label,
                            upiId,
                            limit.toDoubleOrNull() ?: 100000.0,
                            active,
                            initial?.selected ?: false
                        )
                        showAddBank = false
                        editingBank = null
                    },
                    enabled = label.isNotBlank() && upiId.contains("@")
                ) { Text("Save Bank") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddBank = false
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
            title = { Text("Delete UPI Bank?") },
            text = { Text("Remove ${target.label} (${target.upiId}) from receiving accounts?") },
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
            title = "Pay Accounts & Gateway",
            subtitle = "Multi-merchant UPI routing, banks & emergency pause",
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
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (snapshot.workspace.emergencyUpiPause) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Emergency Global UPI Pause",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                "Immediately freezes all retailer UPI gateway checkouts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = snapshot.workspace.emergencyUpiPause,
                            onCheckedChange = onToggleEmergencyPause
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = { showAddBank = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add UPI Bank Account")
                }
            }

            items(snapshot.bankAccounts, key = { it.id }) { bank ->
                val dealerName = snapshot.dealers.firstOrNull { it.id == bank.dealerId }?.name ?: bank.dealerId
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bank.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(bank.upiId, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Dealer: $dealerName • Limit: ${formatInr(bank.dailyLimit)} • ${if (bank.active) "Active" else "Paused"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (bank.selected) {
                                Surface(color = semantics.successContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text("SELECTED", style = MaterialTheme.typography.labelSmall, color = semantics.success, modifier = Modifier.padding(8.dp))
                                }
                            } else {
                                OutlinedButton(onClick = { onSelectBank(bank.dealerId, bank.id) }, enabled = bank.active) {
                                    Text("Set Active")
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

            if (pendingUpi.isNotEmpty()) {
                item {
                    Text(
                        "Pending UPI Approvals (${pendingUpi.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(pendingUpi, key = { "gw_${it.id}" }) { pay ->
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
                                Text(pay.shopName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(formatInr(pay.amount), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("UPI: ${pay.targetUpiId} • Ref: ${pay.gatewayOrderId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onConfirmOrRejectUpi(pay, false) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reject", color = MaterialTheme.colorScheme.error)
                                }
                                Button(
                                    onClick = { onConfirmOrRejectUpi(pay, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = semantics.success),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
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

private enum class UserGovernanceFilter(val label: String) {
    ALL("All"),
    DEALERS("Dealers"),
    RETAILERS("Retailers"),
    PENDING("Pending"),
    RESTRICTED("Suspended/Banned")
}

@Composable
fun AdminUsersGovernanceScreen(
    snapshot: DashboardSnapshot,
    onViewAs: (PlatformAccount) -> Unit,
    onUpdateGovernance: (PlatformAccount, ApprovalStatus?, Double?, Boolean?, Boolean) -> Unit,
    onUpdateProfile: (PlatformAccount, String, String, String, String, UserRole, String?, String?, Double, String?, String?) -> Unit,
    onCreateAccount: (String, String, String, String, String, UserRole, String?, String?, Double) -> Unit,
    onDeleteAccount: (PlatformAccount) -> Unit,
    onAdminResetPassword: (PlatformAccount, String) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    var showCreateUser by remember { mutableStateOf(false) }
    var accountToEdit by remember { mutableStateOf<PlatformAccount?>(null) }
    var accountToDelete by remember { mutableStateOf<PlatformAccount?>(null) }
    var accountToResetPassword by remember { mutableStateOf<PlatformAccount?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(UserGovernanceFilter.ALL) }

    val nonAdminAccounts = remember(snapshot.accounts) {
        snapshot.accounts.filter { it.role != UserRole.ADMIN.wire }
    }
    val filteredAccounts = nonAdminAccounts.filter { acc ->
        val matchesSearch = searchQuery.isBlank() ||
            acc.name.contains(searchQuery, ignoreCase = true) ||
            acc.shopName.contains(searchQuery, ignoreCase = true) ||
            acc.email.contains(searchQuery, ignoreCase = true) ||
            acc.phone.contains(searchQuery, ignoreCase = true)
        val status = ApprovalStatus.fromWire(acc.approvalStatus)
        val matchesFilter = when (activeFilter) {
            UserGovernanceFilter.ALL -> true
            UserGovernanceFilter.DEALERS -> acc.role == UserRole.DEALER.wire
            UserGovernanceFilter.RETAILERS -> acc.role == UserRole.RETAILER.wire
            UserGovernanceFilter.PENDING -> status == ApprovalStatus.PENDING
            UserGovernanceFilter.RESTRICTED -> acc.banned || status == ApprovalStatus.SUSPENDED || status == ApprovalStatus.REJECTED
        }
        matchesSearch && matchesFilter
    }

    if (accountToDelete != null) {
        val target = accountToDelete!!
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete ${UserRole.fromWire(target.role).label}?") },
            text = {
                Text("Are you sure you want to permanently remove ${target.name} (${target.shopName})? This deletes their account login and profile.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAccount(target)
                        accountToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_user_button")
                ) {
                    Text("Delete User")
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (accountToResetPassword != null) {
        val target = accountToResetPassword!!
        var newPwd by remember { mutableStateOf("") }
        var showPwd by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { accountToResetPassword = null },
            icon = { Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Set Password for ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Email: ${target.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = newPwd,
                        onValueChange = { newPwd = it },
                        label = { Text("New Password (min 4 chars)") },
                        visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPwd = !showPwd }) {
                                Icon(if (showPwd) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle password")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAdminResetPassword(target, newPwd)
                        accountToResetPassword = null
                    },
                    enabled = newPwd.length >= 4
                ) { Text("Update Password") }
            },
            dismissButton = {
                TextButton(onClick = { accountToResetPassword = null }) { Text("Cancel") }
            }
        )
    }

    if (accountToEdit != null) {
        val target = accountToEdit!!
        var name by remember(target.id) { mutableStateOf(target.name) }
        var shop by remember(target.id) { mutableStateOf(target.shopName) }
        var phone by remember(target.id) { mutableStateOf(target.phone) }
        var email by remember(target.id) { mutableStateOf(target.email) }
        var role by remember(target.id) { mutableStateOf(UserRole.fromWire(target.role)) }
        var dealerCode by remember(target.id) { mutableStateOf(target.dealerCode ?: "") }
        var assignedDealerId by remember(target.id) {
            mutableStateOf(target.dealerId ?: snapshot.dealers.firstOrNull()?.id ?: "")
        }
        var limit by remember(target.id) { mutableStateOf(target.creditLimit.toInt().toString()) }
        var license by remember(target.id) { mutableStateOf(target.licenseDetails ?: "") }
        var address by remember(target.id) { mutableStateOf(target.address ?: "") }

        AlertDialog(
            onDismissRequest = { accountToEdit = null },
            title = { Text("Edit Profile • ${target.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = role == UserRole.DEALER, onClick = { role = UserRole.DEALER }, label = { Text("Dealer") })
                        FilterChip(selected = role == UserRole.RETAILER, onClick = { role = UserRole.RETAILER }, label = { Text("Retailer") })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = shop, onValueChange = { shop = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Login Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (role == UserRole.DEALER) {
                        OutlinedTextField(value = dealerCode, onValueChange = { dealerCode = it }, label = { Text("Dealer Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else {
                        if (snapshot.dealers.isNotEmpty()) {
                            Text("Assigned Dealer", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                snapshot.dealers.forEach { dealer ->
                                    FilterChip(
                                        selected = assignedDealerId == dealer.id,
                                        onClick = { assignedDealerId = dealer.id },
                                        label = { Text(dealer.name) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = limit,
                            onValueChange = { limit = it },
                            label = { Text("Credit Limit (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(value = license, onValueChange = { license = it }, label = { Text("GST / FSSAI / License") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Shop Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(
                            target,
                            name,
                            shop,
                            phone,
                            email,
                            role,
                            if (role == UserRole.DEALER) dealerCode else null,
                            if (role == UserRole.RETAILER) assignedDealerId else null,
                            limit.toDoubleOrNull() ?: target.creditLimit,
                            license,
                            address
                        )
                        accountToEdit = null
                    },
                    enabled = name.isNotBlank() && shop.isNotBlank() && phone.length >= 3 && email.contains("@")
                ) { Text("Save Profile") }
            },
            dismissButton = {
                TextButton(onClick = { accountToEdit = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateUser) {
        var name by remember { mutableStateOf("") }
        var shop by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var showPassword by remember { mutableStateOf(false) }
        var role by remember { mutableStateOf(UserRole.DEALER) }
        var dealerCode by remember { mutableStateOf("ME-DLR-${(200..999).random()}") }
        var assignedDealerId by remember(snapshot.dealers) { mutableStateOf(snapshot.dealers.firstOrNull()?.id ?: "") }
        var limit by remember { mutableStateOf("50000") }

        AlertDialog(
            onDismissRequest = { showCreateUser = false },
            title = { Text("Create Dealer or Retailer") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = role == UserRole.DEALER, onClick = { role = UserRole.DEALER }, label = { Text("Dealer") })
                        FilterChip(selected = role == UserRole.RETAILER, onClick = { role = UserRole.RETAILER }, label = { Text("Retailer") })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = shop, onValueChange = { shop = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Login Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Login Password (min 4 chars)") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle password")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (role == UserRole.DEALER) {
                        OutlinedTextField(value = dealerCode, onValueChange = { dealerCode = it }, label = { Text("Unique Dealer Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else {
                        if (snapshot.dealers.isNotEmpty()) {
                            Text("Assign to Dealer", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                snapshot.dealers.forEach { dealer ->
                                    FilterChip(
                                        selected = assignedDealerId == dealer.id,
                                        onClick = { assignedDealerId = dealer.id },
                                        label = { Text(dealer.name) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = limit,
                            onValueChange = { limit = it },
                            label = { Text("Credit Limit (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateAccount(
                            name, shop, phone, email, password, role,
                            if (role == UserRole.DEALER) dealerCode else null,
                            if (role == UserRole.RETAILER) assignedDealerId.ifBlank { snapshot.dealers.firstOrNull()?.id } else null,
                            limit.toDoubleOrNull() ?: 50000.0
                        )
                        showCreateUser = false
                    },
                    enabled = name.isNotBlank() && shop.isNotBlank() && phone.length >= 3 && email.contains("@") && password.length >= 4
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateUser = false }) { Text("Cancel") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Users, Approvals & View As",
            subtitle = "${nonAdminAccounts.size} accounts • ${snapshot.pendingApprovalCount} pending",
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
                    onClick = { showCreateUser = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_dealer_retailer_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create Dealer / Retailer (Set Email & Password)")
                }
            }

            if (snapshot.pendingRetailers.isNotEmpty()) {
                item {
                    Text(
                        "Retailer Registration Approval Queue (${snapshot.pendingRetailers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(snapshot.pendingRetailers, key = { "pending_${it.id}" }) { applicant ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = semantics.warningContainer),
                        modifier = Modifier.border(1.dp, semantics.warning.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${applicant.name} • ${applicant.shopName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                "Email: ${applicant.email} • Phone: ${applicant.phone}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                "License: ${applicant.licenseDetails ?: "N/A"} • Address: ${applicant.address ?: "N/A"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onUpdateGovernance(applicant, ApprovalStatus.REJECTED, null, null, false) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Reject", color = MaterialTheme.colorScheme.error) }
                                Button(
                                    onClick = { onUpdateGovernance(applicant, ApprovalStatus.APPROVED, null, null, false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = semantics.success),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Approve") }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Users by Name, Shop, Email or Phone") },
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
                    UserGovernanceFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }

            item {
                Text(
                    "Managed Dealers & Retailers (${filteredAccounts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(filteredAccounts, key = { it.id }) { acc ->
                val status = ApprovalStatus.fromWire(acc.approvalStatus)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${acc.name} (${UserRole.fromWire(acc.role).label})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "${acc.shopName} • ${acc.phone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Login: ${acc.email}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (!acc.dealerCode.isNullOrBlank()) {
                                    Text("Invite Code: ${acc.dealerCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                if (acc.role == UserRole.RETAILER.wire) {
                                    val dealerLabel = snapshot.dealers.firstOrNull { it.id == acc.dealerId }?.name ?: "Unassigned"
                                    Text("Dealer: $dealerLabel • Limit: ${formatInr(acc.creditLimit)} • ${status.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text("Status: ${status.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Button(
                                onClick = { onViewAs(acc) },
                                colors = ButtonDefaults.buttonColors(containerColor = semantics.warning),
                                modifier = Modifier.testTag("view_as_${acc.id}")
                            ) {
                                Icon(Icons.Filled.Visibility, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("View As")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val isSuspended = status == ApprovalStatus.SUSPENDED
                            OutlinedButton(
                                onClick = {
                                    onUpdateGovernance(
                                        acc,
                                        if (isSuspended) ApprovalStatus.APPROVED else ApprovalStatus.SUSPENDED,
                                        null, null, false
                                    )
                                }
                            ) {
                                Text(if (isSuspended) "Resume" else "Suspend")
                            }
                            OutlinedButton(
                                onClick = { onUpdateGovernance(acc, null, null, !acc.banned, false) }
                            ) {
                                Text(if (acc.banned) "Unban" else "Ban", color = MaterialTheme.colorScheme.error)
                            }
                            OutlinedButton(onClick = { accountToEdit = acc }) {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { accountToResetPassword = acc },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Set Password")
                            }
                            OutlinedButton(
                                onClick = { accountToDelete = acc },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("delete_user_${acc.id}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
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

@Composable
fun AdminFeatureFlagsScreen(
    snapshot: DashboardSnapshot,
    onSetFlag: (scope: String, targetId: String, moduleKey: String, state: FeatureState) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    var selectedScope by remember { mutableStateOf("global") }
    var selectedTargetId by remember { mutableStateOf("global") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "3-State Feature Flag Matrix",
            subtitle = "Active • Under Maintenance • Hidden",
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
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Target Scope", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedScope == "global",
                                onClick = {
                                    selectedScope = "global"
                                    selectedTargetId = "global"
                                },
                                label = { Text("Global") }
                            )
                            snapshot.dealers.forEach { d ->
                                FilterChip(
                                    selected = selectedScope == "dealer" && selectedTargetId == d.id,
                                    onClick = {
                                        selectedScope = "dealer"
                                        selectedTargetId = d.id
                                    },
                                    label = { Text("Dealer: ${d.name}") }
                                )
                            }
                            snapshot.retailers.forEach { r ->
                                FilterChip(
                                    selected = selectedScope == "retailer" && selectedTargetId == r.id,
                                    onClick = {
                                        selectedScope = "retailer"
                                        selectedTargetId = r.id
                                    },
                                    label = { Text("Retailer: ${r.shopName}") }
                                )
                            }
                        }
                    }
                }
            }

            items(PlatformModules.allModules, key = { it.first }) { (moduleKey, label) ->
                val current = snapshot.featureFlags.firstOrNull {
                    it.scope == selectedScope && it.targetId == selectedTargetId && it.moduleKey == moduleKey
                }?.let { FeatureState.fromWire(it.state) } ?: FeatureState.ACTIVE

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$label ($moduleKey)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FeatureState.entries.forEach { stateOption ->
                                FilterChip(
                                    selected = current == stateOption,
                                    onClick = { onSetFlag(selectedScope, selectedTargetId, moduleKey, stateOption) },
                                    label = { Text(stateOption.label) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class AuditFilter(val label: String) {
    ALL("All"),
    ORDERS("Orders"),
    ACCOUNTS("Accounts"),
    PAYMENTS("UPI & Cash"),
    SYSTEM("Config")
}

@Composable
fun AdminAdsAndMasterLedgerScreen(
    snapshot: DashboardSnapshot,
    onSaveAds: (bannerTitle: String, bannerImageUrl: String, textAdLine: String, minApkVersion: String) -> Unit,
    onRestoreLedger: (LedgerEntry) -> Unit,
    onOpenPromoStudio: () -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    var bannerTitle by remember(snapshot.workspace.bannerTitle) { mutableStateOf(snapshot.workspace.bannerTitle) }
    var bannerUrl by remember(snapshot.workspace.bannerImageUrl) { mutableStateOf(snapshot.workspace.bannerImageUrl) }
    var textAdLine by remember(snapshot.workspace.textAdLine) { mutableStateOf(snapshot.workspace.textAdLine) }
    var minApk by remember(snapshot.workspace.minApkVersion) { mutableStateOf(snapshot.workspace.minApkVersion) }
    var auditFilter by remember { mutableStateOf(AuditFilter.ALL) }

    val softDeletedEntries = snapshot.ledgerEntries.filter { it.deleted }
    val filteredLogs = snapshot.auditLogs.filter { log ->
        when (auditFilter) {
            AuditFilter.ALL -> true
            AuditFilter.ORDERS -> log.targetType == "order"
            AuditFilter.ACCOUNTS -> log.targetType == "account"
            AuditFilter.PAYMENTS -> log.targetType == "upi_payment" || log.targetType == "ledger_entry" || log.targetType == "retailer" || log.targetType == "bank_account"
            AuditFilter.SYSTEM -> log.targetType == "workspace" || log.targetType == "feature_flag" || log.targetType == "item"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Home Ads, Master Ledger & Audit",
            subtitle = "Live ads editor, restore deleted entries & audit trail",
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
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Admin Network Sync Status", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text("Workspace ID: ${snapshot.workspaceId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "${snapshot.accounts.size} total accounts (${snapshot.dealers.size} Dealers, ${snapshot.retailers.size} Retailers) • ${snapshot.orders.size} orders synced live.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Home Promotional Banner & Ticker", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedTextField(value = bannerTitle, onValueChange = { bannerTitle = it }, label = { Text("Banner Ad Headline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bannerUrl, onValueChange = { bannerUrl = it }, label = { Text("Banner Image URL / Local URI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = textAdLine, onValueChange = { textAdLine = it }, label = { Text("Text Ad / Broadcast Line") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = minApk, onValueChange = { minApk = it }, label = { Text("Minimum APK Version") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenPromoStudio, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AI Banner Studio")
                            }
                            Button(
                                onClick = { onSaveAds(bannerTitle, bannerUrl, textAdLine, minApk) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Publish Ads")
                            }
                        }
                    }
                }
            }

            if (softDeletedEntries.isNotEmpty()) {
                item {
                    Text(
                        "Soft-Deleted Ledger Entries (Restore)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(softDeletedEntries, key = { it.id }) { entry ->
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
                                Text("${entry.entryType} • ${formatInr(entry.amount)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(entry.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(onClick = { onRestoreLedger(entry) }) {
                                Icon(Icons.Filled.Restore, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Immutable Audit Trail (${filteredLogs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuditFilter.entries.forEach { f ->
                        FilterChip(
                            selected = auditFilter == f,
                            onClick = { auditFilter = f },
                            label = { Text(f.label) }
                        )
                    }
                }
            }
            items(filteredLogs.take(40), key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(log.action, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            if (log.byAdmin) {
                                Surface(color = semantics.warningContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text("[By Admin]", style = MaterialTheme.typography.labelSmall, color = semantics.warning, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                        Text("${log.actorName} (${log.actorRole}) -> ${log.targetType}:${log.targetId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${log.beforeSummary} -> ${log.afterSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun RuntimeSettingsScreen(
    snapshot: DashboardSnapshot,
    loggedInAccount: PlatformAccount?,
    onChangePassword: (PlatformAccount, String, String, () -> Unit) -> Unit,
    onSaveEndpoints: (apiBaseUrl: String, paymentGatewayUrl: String) -> Unit,
    onSwitchWorkspace: (workspaceId: String, joinCode: String) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    var apiBase by remember(snapshot.runtimeEndpoints.apiBaseUrl) {
        mutableStateOf(snapshot.runtimeEndpoints.apiBaseUrl)
    }
    var gatewayUrl by remember(snapshot.runtimeEndpoints.paymentGatewayUrl) {
        mutableStateOf(snapshot.runtimeEndpoints.paymentGatewayUrl)
    }
    var wsIdInput by remember(snapshot.workspaceId) { mutableStateOf(snapshot.workspaceId) }
    var joinCodeInput by remember { mutableStateOf(AppConfig.DEFAULT_WORKSPACE_JOIN_CODE) }
    var showChangePassword by remember { mutableStateOf(false) }

    val targetAccount = loggedInAccount ?: snapshot.effectiveAccount
    if (showChangePassword && targetAccount != null) {
        ChangePasswordDialog(
            account = targetAccount,
            onDismiss = { showChangePassword = false },
            onSubmit = { cur, newPwd ->
                onChangePassword(targetAccount, cur, newPwd) {
                    showChangePassword = false
                }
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
            title = "Admin Runtime & Hub Config",
            subtitle = "API Endpoints, Shared Sync Hub & Admin Password",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (targetAccount != null) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Account Password", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "Signed in as ${targetAccount.name} (${targetAccount.email})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showChangePassword = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Change Password")
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Centralized Runtime Configuration", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = apiBase,
                        onValueChange = { apiBase = it },
                        label = { Text("API_BASE_URL (REST Endpoint)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gatewayUrl,
                        onValueChange = { gatewayUrl = it },
                        label = { Text("PAYMENT_GATEWAY_URL (Self-Hosted UPI)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveEndpoints(apiBase, gatewayUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Runtime Configuration")
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Shared Cloud Sync Hub (Admin Only)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = wsIdInput,
                        onValueChange = { wsIdInput = it },
                        label = { Text("Workspace ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it },
                        label = { Text("Workspace Join Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onSwitchWorkspace(wsIdInput, joinCodeInput) },
                        enabled = wsIdInput.isNotBlank() && joinCodeInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Hub, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Switch Workspace Hub")
                    }
                }
            }
        }
    }
}
