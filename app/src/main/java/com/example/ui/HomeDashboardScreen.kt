package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.model.FeatureState
import com.example.model.PlatformAccount
import com.example.model.PlatformModules
import com.example.model.UpiPaymentStatus
import com.example.model.UserRole
import com.example.ui.theme.LocalMeSemanticColors

object AppRoutes {
    const val HOME = "home"
    const val RETAILER_CATALOG = "retailer_catalog"
    const val RETAILER_PAY_UPI = "retailer_pay_upi"
    const val RETAILER_LEDGER = "retailer_ledger"
    const val RETAILER_PURCHASED = "retailer_purchased"
    const val RETAILER_RANKING = "retailer_ranking"

    const val DEALER_CASH_IN = "dealer_cash_in"
    const val DEALER_CONFIRM_UPI = "dealer_confirm_upi"
    const val DEALER_ORDERS = "dealer_orders"
    const val DEALER_LEDGER = "dealer_ledger"
    const val DEALER_RETAILER_LEDGERS = "dealer_retailer_ledgers"
    const val DEALER_CATALOG = "dealer_catalog"
    const val DEALER_OFFLINE_LIFTING = "dealer_offline_lifting"
    const val DEALER_BANK_SWITCHER = "dealer_bank_switcher"

    const val ADMIN_GATEWAY = "admin_gateway"
    const val ADMIN_USERS = "admin_users"
    const val ADMIN_FLAGS = "admin_flags"
    const val ADMIN_ADS_LEDGER = "admin_ads_ledger"
    const val PROMO_STUDIO = "promo_studio"
    const val SETTINGS = "settings"
}

private data class HomeTileSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val moduleKey: String?,
    val route: String,
    val badgeCount: Int = 0,
    val lockedOverLimit: Boolean = false
)

@Composable
fun HomeDashboardScreen(
    snapshot: DashboardSnapshot,
    loggedInAccount: PlatformAccount?,
    creditPopupDismissed: Boolean,
    onDismissCreditPopup: () -> Unit,
    onNavigate: (String) -> Unit,
    onRefresh: () -> Unit,
    onStopViewAs: () -> Unit,
    onChangePassword: (account: PlatformAccount, currentPassword: String, newPassword: String, onSuccess: () -> Unit) -> Unit,
    onSwitchAccountLogin: () -> Unit,
    onSignOut: () -> Unit
) {
    var showAccountDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }

    val passwordTargetAccount = if (snapshot.isImpersonating) {
        snapshot.impersonatedAccount
    } else {
        loggedInAccount ?: snapshot.effectiveAccount
    }

    val shouldShowOverLimitModal =
        snapshot.effectiveRole == UserRole.RETAILER &&
            snapshot.retailerSummary.isOverLimit &&
            !creditPopupDismissed

    if (shouldShowOverLimitModal) {
        CreditLimitExceededModal(
            balanceDue = snapshot.retailerSummary.balanceDue,
            creditLimit = snapshot.retailerSummary.creditLimit,
            excessAmount = snapshot.retailerSummary.excessAmount,
            onCloseAndContinue = onDismissCreditPopup,
            onPayNow = {
                onDismissCreditPopup()
                onNavigate(AppRoutes.RETAILER_PAY_UPI)
            }
        )
    }

    if (showAccountDialog) {
        AccountSessionDialog(
            snapshot = snapshot,
            loggedInAccount = loggedInAccount,
            onDismiss = { showAccountDialog = false },
            onOpenChangePassword = {
                showAccountDialog = false
                showChangePasswordDialog = true
            },
            onSwitchLogin = {
                showAccountDialog = false
                onSwitchAccountLogin()
            }
        )
    }

    if (showChangePasswordDialog && passwordTargetAccount != null) {
        ChangePasswordDialog(
            account = passwordTargetAccount,
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { currentPwd, newPwd ->
                onChangePassword(passwordTargetAccount, currentPwd, newPwd) {
                    showChangePasswordDialog = false
                }
            }
        )
    }

    val tiles = remember(snapshot) { buildRoleTiles(snapshot) }
    val rows = remember(tiles) { tiles.chunked(2) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MeTopIdentityHeader(
                    snapshot = snapshot,
                    onRefresh = onRefresh,
                    onOpenRoleSwitcher = { showAccountDialog = true },
                    onOpenChangePassword = { showChangePasswordDialog = true },
                    onOpenSettings = { onNavigate(AppRoutes.SETTINGS) },
                    onSignOut = onSignOut
                )
            }

            if (snapshot.isImpersonating && snapshot.impersonatedAccount != null) {
                item {
                    AdminImpersonationStickyBar(
                        userName = snapshot.impersonatedAccount.name,
                        roleName = UserRole.fromWire(snapshot.impersonatedAccount.role).label,
                        onBackToAdmin = onStopViewAs
                    )
                }
            }

            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SummaryMetricsRectangleCard(
                        snapshot = snapshot,
                        onActionClick = {
                            if (snapshot.effectiveRole == UserRole.RETAILER) {
                                onNavigate(AppRoutes.RETAILER_PAY_UPI)
                            }
                        }
                    )
                }
            }

            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    RectangleBannerAdCard(
                        title = snapshot.workspace.bannerTitle,
                        imageUrl = snapshot.workspace.bannerImageUrl,
                        showStudioBadge = snapshot.effectiveRole != UserRole.RETAILER,
                        onBannerClick = {
                            if (snapshot.effectiveRole != UserRole.RETAILER) {
                                onNavigate(AppRoutes.PROMO_STUDIO)
                            } else {
                                onNavigate(AppRoutes.RETAILER_CATALOG)
                            }
                        }
                    )
                }
            }

            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    BroadcastTickerCard(textAdLine = snapshot.workspace.textAdLine)
                }
            }

            items(rows.size) { rowIndex ->
                val pair = rows[rowIndex]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { tile ->
                        val state = tile.moduleKey?.let { snapshot.resolvedFlags[it] } ?: FeatureState.ACTIVE
                        SquareFeatureTile(
                            title = tile.title,
                            subtitle = tile.subtitle,
                            icon = tile.icon,
                            featureState = state,
                            lockedOverLimit = tile.lockedOverLimit,
                            badgeCount = tile.badgeCount,
                            testTag = "tile_${tile.route}",
                            onClick = { onNavigate(tile.route) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun buildRoleTiles(snapshot: DashboardSnapshot): List<HomeTileSpec> {
    val flags = snapshot.resolvedFlags
    fun isVisible(key: String?): Boolean {
        if (key == null) return true
        return (flags[key] ?: FeatureState.ACTIVE) != FeatureState.HIDDEN
    }

    val myDealerId = if (snapshot.effectiveRole == UserRole.DEALER) {
        snapshot.effectiveAccount?.id ?: "dealer_1"
    } else null

    val pendingOrderCount = snapshot.orders.count {
        it.status == "requested" && (myDealerId == null || it.dealerId == myDealerId)
    }
    val pendingUpiCount = snapshot.upiPayments.count {
        (it.status == UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire || it.status == UpiPaymentStatus.INITIATED.wire) &&
            (myDealerId == null || it.dealerId == myDealerId)
    }
    val dealerRetailerCount = snapshot.retailers.count {
        myDealerId == null || it.dealerId == myDealerId
    }

    val candidates = when (snapshot.effectiveRole) {
        UserRole.RETAILER -> listOf(
            HomeTileSpec(
                title = "Place Order",
                subtitle = "Browse live catalog & order",
                icon = Icons.Filled.ShoppingCart,
                moduleKey = PlatformModules.ORDER_REQUEST,
                route = AppRoutes.RETAILER_CATALOG,
                lockedOverLimit = snapshot.retailerSummary.isOverLimit
            ),
            HomeTileSpec(
                title = "Pay UPI Due",
                subtitle = "Settle via UPI checkout",
                icon = Icons.Filled.QrCode2,
                moduleKey = PlatformModules.UPI_PAY,
                route = AppRoutes.RETAILER_PAY_UPI
            ),
            HomeTileSpec(
                title = "Khata Ledger",
                subtitle = "Dues, credits & export",
                icon = Icons.Filled.ReceiptLong,
                moduleKey = PlatformModules.KHATA_LEDGER,
                route = AppRoutes.RETAILER_LEDGER
            ),
            HomeTileSpec(
                title = "Credit Limit",
                subtitle = "Limit status & utilization",
                icon = Icons.Filled.CreditScore,
                moduleKey = PlatformModules.KHATA_LEDGER,
                route = AppRoutes.RETAILER_LEDGER
            ),
            HomeTileSpec(
                title = "Purchased Items",
                subtitle = "Orders + offline liftings",
                icon = Icons.Filled.Inventory2,
                moduleKey = PlatformModules.PURCHASED_ITEMS,
                route = AppRoutes.RETAILER_PURCHASED
            ),
            HomeTileSpec(
                title = "Ranking",
                subtitle = "Wholesale peer leaderboard",
                icon = Icons.Filled.Leaderboard,
                moduleKey = PlatformModules.RANKING,
                route = AppRoutes.RETAILER_RANKING
            )
        ).filter { tile ->
            if (tile.moduleKey == PlatformModules.RANKING && !snapshot.dealerRankingEnabled) {
                false
            } else {
                isVisible(tile.moduleKey)
            }
        }

        UserRole.DEALER -> listOf(
            // Paired side-by-side in top row per PRD Section 3
            HomeTileSpec(
                title = "Cash In",
                subtitle = "Record cash collection",
                icon = Icons.Filled.Payments,
                moduleKey = PlatformModules.CASH_ENTRY,
                route = AppRoutes.DEALER_CASH_IN
            ),
            HomeTileSpec(
                title = "Confirm Payment",
                subtitle = "Verify retailer UPI slips",
                icon = Icons.Filled.CheckCircle,
                moduleKey = PlatformModules.UPI_PAY,
                route = AppRoutes.DEALER_CONFIRM_UPI,
                badgeCount = pendingUpiCount
            ),
            HomeTileSpec(
                title = "Retailer Ledgers",
                subtitle = "Individual khata & CSV export",
                icon = Icons.Filled.MenuBook,
                moduleKey = PlatformModules.KHATA_LEDGER,
                route = AppRoutes.DEALER_RETAILER_LEDGERS,
                badgeCount = dealerRetailerCount
            ),
            HomeTileSpec(
                title = "Master Ledger",
                subtitle = "Cash/Credit switch & corrections",
                icon = Icons.Filled.ReceiptLong,
                moduleKey = PlatformModules.KHATA_LEDGER,
                route = AppRoutes.DEALER_LEDGER
            ),
            HomeTileSpec(
                title = "Order Requests",
                subtitle = "Negotiate, deliver or delete",
                icon = Icons.Filled.LocalShipping,
                moduleKey = PlatformModules.ORDER_REQUEST,
                route = AppRoutes.DEALER_ORDERS,
                badgeCount = pendingOrderCount
            ),
            HomeTileSpec(
                title = "Pay Account",
                subtitle = "Manage & switch active UPI",
                icon = Icons.Filled.AccountBalance,
                moduleKey = null,
                route = AppRoutes.DEALER_BANK_SWITCHER
            ),
            HomeTileSpec(
                title = "Live Catalog",
                subtitle = "Add, edit, delete & stock",
                icon = Icons.Filled.Inventory2,
                moduleKey = PlatformModules.LIVE_CATALOG,
                route = AppRoutes.DEALER_CATALOG
            ),
            HomeTileSpec(
                title = "Offline Lifting",
                subtitle = "Walk-in & phone purchases",
                icon = Icons.Filled.PointOfSale,
                moduleKey = PlatformModules.OFFLINE_LIFTING,
                route = AppRoutes.DEALER_OFFLINE_LIFTING
            ),
            HomeTileSpec(
                title = "Ranking & Promo",
                subtitle = "Leaderboard & AI banner",
                icon = Icons.Filled.Leaderboard,
                moduleKey = PlatformModules.RANKING,
                route = AppRoutes.RETAILER_RANKING
            )
        ).filter { isVisible(it.moduleKey) }

        UserRole.ADMIN -> listOf(
            // Paired side-by-side in top row per PRD Section 3
            HomeTileSpec(
                title = "Cash In",
                subtitle = "Post master cash collection",
                icon = Icons.Filled.Payments,
                moduleKey = null,
                route = AppRoutes.DEALER_CASH_IN
            ),
            HomeTileSpec(
                title = "Confirm Payment",
                subtitle = "Verify pending UPI gateway",
                icon = Icons.Filled.CheckCircle,
                moduleKey = null,
                route = AppRoutes.DEALER_CONFIRM_UPI,
                badgeCount = pendingUpiCount
            ),
            HomeTileSpec(
                title = "Retailer Ledgers",
                subtitle = "Individual retailer khata & export",
                icon = Icons.Filled.MenuBook,
                moduleKey = null,
                route = AppRoutes.DEALER_RETAILER_LEDGERS,
                badgeCount = snapshot.retailers.size
            ),
            HomeTileSpec(
                title = "Pay Accounts",
                subtitle = "UPI gateway & emergency pause",
                icon = Icons.Filled.AccountBalanceWallet,
                moduleKey = null,
                route = AppRoutes.ADMIN_GATEWAY
            ),
            HomeTileSpec(
                title = "Users & View As",
                subtitle = "Create, edit, delete & View As",
                icon = Icons.Filled.ManageAccounts,
                moduleKey = null,
                route = AppRoutes.ADMIN_USERS,
                badgeCount = snapshot.pendingApprovalCount
            ),
            HomeTileSpec(
                title = "Order Desk",
                subtitle = "Negotiate, switch & delete orders",
                icon = Icons.Filled.Assessment,
                moduleKey = null,
                route = AppRoutes.DEALER_ORDERS,
                badgeCount = pendingOrderCount
            ),
            HomeTileSpec(
                title = "Live Catalog",
                subtitle = "Manage wholesale items & rates",
                icon = Icons.Filled.Inventory2,
                moduleKey = null,
                route = AppRoutes.DEALER_CATALOG
            ),
            HomeTileSpec(
                title = "Offline Lifting",
                subtitle = "Walk-in & phone billing",
                icon = Icons.Filled.PointOfSale,
                moduleKey = null,
                route = AppRoutes.DEALER_OFFLINE_LIFTING
            ),
            HomeTileSpec(
                title = "Master Ledger",
                subtitle = "Cash/Credit switch & corrections",
                icon = Icons.Filled.ReceiptLong,
                moduleKey = null,
                route = AppRoutes.DEALER_LEDGER
            ),
            HomeTileSpec(
                title = "Audit & Toggles",
                subtitle = "3-state remote feature matrix",
                icon = Icons.Filled.ToggleOn,
                moduleKey = null,
                route = AppRoutes.ADMIN_FLAGS
            ),
            HomeTileSpec(
                title = "Home Ads & Audit",
                subtitle = "Broadcasts, restore & audit logs",
                icon = Icons.Filled.Campaign,
                moduleKey = null,
                route = AppRoutes.ADMIN_ADS_LEDGER
            ),
            HomeTileSpec(
                title = "AI Promo Studio",
                subtitle = "Gemini 3 Pro 1K/2K/4K banners",
                icon = Icons.Filled.AutoAwesome,
                moduleKey = null,
                route = AppRoutes.PROMO_STUDIO
            )
        )
    }

    return candidates
}

@Composable
private fun AccountSessionDialog(
    snapshot: DashboardSnapshot,
    loggedInAccount: PlatformAccount?,
    onDismiss: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onSwitchLogin: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val active = snapshot.effectiveAccount ?: loggedInAccount
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Account & Security", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = semantics.tileSurfaceTint,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantics.cardBorder, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = active?.name ?: "Active User",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = active?.shopName ?: snapshot.workspace.shopName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Email: ${active?.email ?: "—"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Role: ${snapshot.effectiveRole.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onOpenChangePassword,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Change Password")
                }

                OutlinedButton(
                    onClick = onSwitchLogin,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Switch Account (Email & Password)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
