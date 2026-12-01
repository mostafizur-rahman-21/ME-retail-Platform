package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.core.formatInr
import com.example.model.FeatureState
import com.example.model.KhataCalculator
import com.example.model.PlatformAccount
import com.example.model.UserRole
import com.example.ui.theme.LocalMeSemanticColors
import com.example.ui.theme.MeAccentBlue
import com.example.ui.theme.MeAmberBanner
import com.example.ui.theme.MeCyanGlow
import com.example.ui.theme.MeDeepNavy
import com.example.ui.theme.MeObsidian
import com.example.ui.theme.MePrimaryBlue

@Composable
fun MeTopIdentityHeader(
    snapshot: DashboardSnapshot,
    onRefresh: () -> Unit,
    onOpenRoleSwitcher: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    val activeName = snapshot.effectiveAccount?.name ?: snapshot.workspace.displayName
    val shopTitle = snapshot.effectiveAccount?.shopName ?: snapshot.workspace.shopName
    val roleLabel = when (snapshot.effectiveRole) {
        UserRole.ADMIN -> "ME ADMIN"
        UserRole.DEALER -> "ME DEALER"
        UserRole.RETAILER -> "ME RETAILER"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(listOf(MeObsidian, MeDeepNavy, MePrimaryBlue))
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MeCyanGlow.copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.border(1.dp, MeCyanGlow.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            ) {
                Icon(
                    imageVector = Icons.Filled.Storefront,
                    contentDescription = "Shop Identity",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shopTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = activeName,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = MeCyanGlow.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .clickable(onClick = onOpenRoleSwitcher)
                            .testTag("role_badge_switcher")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = roleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = "Switch Account",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onOpenChangePassword,
                modifier = Modifier.testTag("change_password_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = "Change Password",
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Sync Live Data",
                    tint = Color.White
                )
            }
            if (snapshot.effectiveRole == UserRole.ADMIN) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Runtime Config & Settings",
                        tint = Color.White
                    )
                }
            }
            IconButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Lock / Sign Out",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun ChangePasswordDialog(
    account: PlatformAccount,
    onDismiss: () -> Unit,
    onSubmit: (currentPassword: String, newPassword: String) -> Unit
) {
    var currentPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }

    val mismatch = confirmPwd.isNotEmpty() && newPwd != confirmPwd
    val canSubmit = currentPwd.isNotBlank() && newPwd.length >= 4 && newPwd == confirmPwd

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Change Password")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Updating password for ${account.name} (${account.email})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = currentPwd,
                    onValueChange = { currentPwd = it },
                    label = { Text("Current Password") },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("current_password_input")
                )
                OutlinedTextField(
                    value = newPwd,
                    onValueChange = { newPwd = it },
                    label = { Text("New Password (min 4 chars)") },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_password_input")
                )
                OutlinedTextField(
                    value = confirmPwd,
                    onValueChange = { confirmPwd = it },
                    label = { Text("Confirm New Password") },
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text("Passwords do not match") }
                    } else null,
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(currentPwd, newPwd) },
                enabled = canSubmit,
                modifier = Modifier.testTag("confirm_change_password_button")
            ) {
                Text("Update Password")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AdminImpersonationStickyBar(
    userName: String,
    roleName: String,
    onBackToAdmin: () -> Unit
) {
    Surface(
        color = MeAmberBanner,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_impersonation_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ADMIN MODE • Viewing as $userName ($roleName) • [By Admin]",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF1C1917),
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onBackToAdmin,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeObsidian,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("back_to_admin_button")
            ) {
                Text("Back to Admin", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun SummaryMetricsRectangleCard(
    snapshot: DashboardSnapshot,
    onActionClick: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, semantics.cardBorder, RoundedCornerShape(20.dp))
    ) {
        if (snapshot.effectiveRole == UserRole.ADMIN) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Master Gateway & Network Status",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (snapshot.workspace.emergencyUpiPause) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "UPI PAUSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        Surface(color = semantics.successContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "GATEWAY LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.success,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Active UPI: ${snapshot.activeDealerBank?.upiId ?: "Not configured"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricPill(
                        label = "Network Due",
                        value = formatInr(snapshot.networkTotalDue),
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Approvals",
                        value = "${snapshot.pendingApprovalCount}",
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Pending UPI",
                        value = "${snapshot.pendingUpiCount}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            val summary = if (snapshot.effectiveRole == UserRole.RETAILER) {
                snapshot.retailerSummary
            } else {
                val dealerDue = KhataCalculator.calculateBalanceDue(
                    snapshot.ledgerEntries.filter { it.dealerId == (snapshot.effectiveAccount?.id ?: "dealer_1") }
                )
                val totalCreditLimit = snapshot.retailers
                    .filter { it.dealerId == (snapshot.effectiveAccount?.id ?: "dealer_1") }
                    .sumOf { it.creditLimit }
                snapshot.retailerSummary.copy(
                    balanceDue = dealerDue,
                    creditLimit = totalCreditLimit,
                    availableCredit = (totalCreditLimit - dealerDue).coerceAtLeast(0.0),
                    isOverLimit = totalCreditLimit > 0 && dealerDue > totalCreditLimit,
                    excessAmount = if (totalCreditLimit > 0 && dealerDue > totalCreditLimit) dealerDue - totalCreditLimit else 0.0
                )
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (snapshot.effectiveRole == UserRole.RETAILER) "Balance Due" else "Receivable Khata Due",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatInr(summary.balanceDue),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (summary.isOverLimit) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable(onClick = onActionClick)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "Over Limit",
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "OVER LIMIT!",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onError
                                )
                            }
                        }
                    } else {
                        Surface(color = semantics.tileSurfaceTint, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "Within Limit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricPill(
                        label = "Credit Limit",
                        value = formatInr(summary.creditLimit),
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Available",
                        value = formatInr(summary.availableCredit),
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Pending UPI",
                        value = formatInr(summary.pendingUpiAmount),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (summary.creditLimit > 0.0) {
                    val ratio = (summary.balanceDue / summary.creditLimit).toFloat().coerceIn(0f, 1f)
                    val pct = ((summary.balanceDue / summary.creditLimit) * 100.0).toInt().coerceAtLeast(0)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (snapshot.effectiveRole == UserRole.RETAILER) "Credit Utilization" else "Network Credit Utilization",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (summary.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (summary.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        trackColor = semantics.tileSurfaceTint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val semantics = LocalMeSemanticColors.current
    Surface(
        color = semantics.metricPillBg,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, semantics.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun RectangleBannerAdCard(
    title: String,
    imageUrl: String,
    showStudioBadge: Boolean,
    onBannerClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onBannerClick)
            .testTag("banner_ad_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .background(Brush.linearGradient(listOf(MeObsidian, MeDeepNavy, MePrimaryBlue)))
        ) {
            if (imageUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = { BannerFallbackArt() },
                    loading = { BannerFallbackArt() }
                )
            } else {
                BannerFallbackArt()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xCC060D1A))
                        )
                    )
                    .padding(14.dp)
            ) {
                if (showStudioBadge) {
                    Surface(
                        color = MeCyanGlow.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .border(1.dp, MeCyanGlow.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    ) {
                        Text(
                            text = "AI Banner Studio",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = title.ifBlank { "ME Wholesale Promotional Showcase" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }
        }
    }
}

@Composable
private fun BannerFallbackArt() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(MeObsidian, MePrimaryBlue, MeAccentBlue))),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Storefront,
            contentDescription = "Storefront Fallback Banner",
            tint = Color.White.copy(alpha = 0.24f),
            modifier = Modifier.size(64.dp)
        )
    }
}

@Composable
fun BroadcastTickerCard(textAdLine: String) {
    val semantics = LocalMeSemanticColors.current
    Surface(
        color = semantics.tileSurfaceTint,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Campaign,
                contentDescription = "Broadcast Notice",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = textAdLine.ifBlank { "TEXT AD: Welcome to ME Retail & Distribution Platform." },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SquareFeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    featureState: FeatureState,
    lockedOverLimit: Boolean = false,
    badgeCount: Int = 0,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantics = LocalMeSemanticColors.current
    val isLocked = lockedOverLimit
    val isMaintenance = featureState == FeatureState.MAINTENANCE

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLocked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isLocked) 0.dp else 2.dp),
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .border(
                1.dp,
                if (isLocked) MaterialTheme.colorScheme.outline else semantics.cardBorder,
                RoundedCornerShape(20.dp)
            )
            .clickable(enabled = !isLocked, onClick = onClick)
            .alpha(if (isLocked) 0.72f else 1f)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = when {
                        isLocked -> MaterialTheme.colorScheme.surfaceVariant
                        isMaintenance -> semantics.warningContainer
                        else -> semantics.tileSurfaceTint
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isLocked -> Icons.Filled.Lock
                            isMaintenance -> Icons.Filled.Build
                            else -> icon
                        },
                        contentDescription = title,
                        tint = when {
                            isLocked -> MaterialTheme.colorScheme.onSurfaceVariant
                            isMaintenance -> semantics.warning
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier
                            .padding(10.dp)
                            .size(24.dp)
                    )
                }

                when {
                    isLocked -> {
                        Surface(color = MaterialTheme.colorScheme.error, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "LIMIT EXCEEDED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    isMaintenance -> {
                        Surface(color = semantics.warningContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "MAINT.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.warning,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    badgeCount > 0 -> {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isLocked) "Blocked until dues settled" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun CreditLimitExceededModal(
    balanceDue: Double,
    creditLimit: Double,
    excessAmount: Double,
    onCloseAndContinue: () -> Unit,
    onPayNow: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCloseAndContinue,
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Credit Limit Exceeded",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = "Credit Limit Exceeded",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.error
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Your Khata Balance Due (${formatInr(balanceDue)}) exceeds your approved Credit Limit (${formatInr(creditLimit)}) by ${formatInr(excessAmount)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "New orders are temporarily locked. You can still inspect your Khata Ledger, Purchased Items, Ranking, or settle dues now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onPayNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("credit_popup_pay_now")
            ) {
                Text("Pay Now")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCloseAndContinue,
                modifier = Modifier.testTag("credit_popup_close")
            ) {
                Text("Close & Continue")
            }
        }
    )
}

@Composable
fun ScreenSubHeader(
    title: String,
    subtitle: String? = null,
    featureState: FeatureState = FeatureState.ACTIVE,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(MeObsidian, MeDeepNavy)))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
        if (featureState == FeatureState.MAINTENANCE) {
            Surface(
                color = semantics.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = "Under Maintenance",
                        tint = semantics.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Under Maintenance / Review — Write actions are locked by Admin.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}
