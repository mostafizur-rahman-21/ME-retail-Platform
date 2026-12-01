package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.Smartphone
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.LedgerExportFormatter
import com.example.core.formatInr
import com.example.model.FeatureState
import com.example.model.LedgerEntryType
import com.example.model.OrderLineItem
import com.example.model.OrderStatus
import com.example.model.PlatformModules
import com.example.model.StockStatus
import com.example.model.UpiPaymentStatus
import com.example.model.WholesaleOrder
import com.example.ui.theme.LocalMeSemanticColors

@Composable
fun RetailerCatalogScreen(
    snapshot: DashboardSnapshot,
    onSubmitOrder: (dealerId: String, lines: List<OrderLineItem>) -> Unit,
    onCancelPendingOrder: (WholesaleOrder) -> Unit,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    val featureState = snapshot.resolvedFlags[PlatformModules.ORDER_REQUEST] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE && !snapshot.retailerSummary.isOverLimit
    val retailer = snapshot.effectiveAccount
    val dealerId = retailer?.dealerId ?: snapshot.dealers.firstOrNull()?.id ?: "dealer_1"
    val dealerItems = snapshot.items.filter { it.dealerId == dealerId && it.active }
    val qtyMap = remember { mutableStateMapOf<String, Long>() }
    var searchQuery by remember { mutableStateOf("") }
    var orderToCancel by remember { mutableStateOf<WholesaleOrder?>(null) }

    val filteredItems = dealerItems.filter {
        searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) || it.unit.contains(searchQuery, ignoreCase = true)
    }

    if (orderToCancel != null) {
        val target = orderToCancel!!
        AlertDialog(
            onDismissRequest = { orderToCancel = null },
            title = { Text("Cancel Order ${target.orderNumber}?") },
            text = { Text("Withdraw this pending restock request (${formatInr(target.finalTotal)}) before dealer approval?") },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelPendingOrder(target)
                        orderToCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Withdraw Order") }
            },
            dismissButton = {
                TextButton(onClick = { orderToCancel = null }) { Text("Keep") }
            }
        )
    }

    val cartLines = dealerItems.mapNotNull { item ->
        val q = qtyMap[item.id] ?: 0L
        if (q > 0L) {
            OrderLineItem(
                itemId = item.id,
                itemName = item.name,
                unit = item.unit,
                requestedQty = q,
                approvedQty = q,
                requestedPrice = item.livePrice,
                approvedPrice = item.livePrice,
                lineTotal = q * item.livePrice
            )
        } else null
    }
    val cartTotal = cartLines.sumOf { it.lineTotal }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Live Wholesale Catalog",
            subtitle = "Read-only dealer rates • Request restock",
            featureState = featureState,
            onBack = onBack
        )

        if (snapshot.retailerSummary.isOverLimit) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "LIMIT EXCEEDED: Settle dues (${formatInr(snapshot.retailerSummary.excessAmount)} over) before placing new orders.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Wholesale Items") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(filteredItems, key = { it.id }) { item ->
                val stock = StockStatus.fromWire(item.stockStatus)
                val qty = qtyMap[item.id] ?: 0L
                val canOrderItem = stock != StockStatus.OUT_OF_STOCK && writeAllowed

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${formatInr(item.livePrice)} / ${item.unit} • Qty: ${item.stockQty}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = when (stock) {
                                    StockStatus.IN_STOCK -> semantics.successContainer
                                    StockStatus.LOW_STOCK -> semantics.warningContainer
                                    StockStatus.OUT_OF_STOCK -> MaterialTheme.colorScheme.errorContainer
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = stock.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (stock) {
                                        StockStatus.IN_STOCK -> semantics.success
                                        StockStatus.LOW_STOCK -> semantics.warning
                                        StockStatus.OUT_OF_STOCK -> MaterialTheme.colorScheme.error
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (qty > 0L) qtyMap[item.id] = qty - 1L },
                                enabled = qty > 0L && canOrderItem
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity")
                            }
                            Text(
                                text = qty.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = { qtyMap[item.id] = qty + 1L },
                                enabled = canOrderItem
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Increase quantity")
                            }
                        }
                    }
                }
            }

            if (snapshot.orders.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Recent Orders",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(snapshot.orders.filter { retailer == null || it.retailerId == retailer.id }, key = { it.id }) { ord ->
                    val status = OrderStatus.fromWire(ord.status)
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
                                Text(
                                    "${ord.orderNumber} • ${formatInr(ord.finalTotal)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Mode: ${ord.paymentMode.uppercase()} • ${ord.lineItems.size} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(color = semantics.tileSurfaceTint, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (status == OrderStatus.REQUESTED && featureState == FeatureState.ACTIVE) {
                                    IconButton(onClick = { orderToCancel = ord }) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Cancel Pending Order",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (cartLines.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "${cartLines.sumOf { it.requestedQty }} units selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatInr(cartTotal),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        onClick = {
                            onSubmitOrder(dealerId, cartLines)
                            qtyMap.clear()
                        },
                        enabled = writeAllowed,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("submit_order_button")
                    ) {
                        Icon(Icons.Filled.ShoppingCartCheckout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Submit Order")
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RetailerPayUpiScreen(
    snapshot: DashboardSnapshot,
    pendingPrompt: PendingCheckoutPrompt?,
    onPayViaGateway: (amount: Double, onLaunchUrl: (String) -> Unit) -> Unit,
    onResolvePendingCheckout: (paid: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val semantics = LocalMeSemanticColors.current
    val featureState = snapshot.resolvedFlags[PlatformModules.UPI_PAY] ?: FeatureState.ACTIVE
    val writeAllowed = featureState == FeatureState.ACTIVE && !snapshot.workspace.emergencyUpiPause
    var amountText by remember {
        mutableStateOf(
            snapshot.retailerSummary.balanceDue.takeIf { it > 0 }?.toInt()?.toString() ?: "1000"
        )
    }
    var launchNotice by remember(pendingPrompt?.paymentId) { mutableStateOf<String?>(null) }
    var showInAppGatewayWebView by remember(pendingPrompt?.paymentId) { mutableStateOf(false) }

    if (pendingPrompt != null && showInAppGatewayWebView) {
        Dialog(
            onDismissRequest = { showInAppGatewayWebView = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .height(540.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Gateway Checkout",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${formatInr(pendingPrompt.amount)} -> ${pendingPrompt.targetUpiId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showInAppGatewayWebView = false }) {
                            Text("Close")
                        }
                    }
                    HorizontalDivider()
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: android.webkit.WebResourceRequest?
                                    ): Boolean {
                                        val url = request?.url?.toString() ?: return false
                                        if (url.startsWith("upi://") || url.startsWith("intent://")) {
                                            runCatching {
                                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }.onFailure {
                                                launchNotice = "No UPI app installed on this device; use Copy UPI ID or Done (I Paid)."
                                            }
                                            return true
                                        }
                                        return false
                                    }
                                }
                                loadUrl(pendingPrompt.checkoutUrl)
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showInAppGatewayWebView = false
                                onResolvePendingCheckout(false)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                showInAppGatewayWebView = false
                                onResolvePendingCheckout(true)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = semantics.success),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Done (I Paid)")
                        }
                    }
                }
            }
        }
    }

    if (pendingPrompt != null && !showInAppGatewayWebView) {
        AlertDialog(
            onDismissRequest = {},
            icon = {
                Icon(
                    Icons.Filled.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("UPI Payment Checkout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = semantics.tileSurfaceTint,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Amount: ${formatInr(pendingPrompt.amount)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "To: ${pendingPrompt.merchantName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pendingPrompt.targetUpiId,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(pendingPrompt.targetUpiId))
                                        launchNotice = "Copied UPI ID: ${pendingPrompt.targetUpiId}"
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.ContentCopy,
                                        contentDescription = "Copy UPI ID",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = pendingPrompt.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!launchNotice.isNullOrBlank()) {
                        Surface(
                            color = semantics.warningContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = launchNotice!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val upiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(pendingPrompt.upiIntentUri))
                            runCatching {
                                context.startActivity(upiIntent)
                            }.onFailure {
                                launchNotice = "No UPI app installed on this device. Use Web Checkout or Copy UPI ID, then tap Done (I Paid)."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Smartphone, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Installed UPI App")
                    }

                    OutlinedButton(
                        onClick = { showInAppGatewayWebView = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open In-App Web Gateway")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onResolvePendingCheckout(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = semantics.success),
                    modifier = Modifier.testTag("upi_done_paid_button")
                ) {
                    Text("Done (I Paid)")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { onResolvePendingCheckout(false) },
                    modifier = Modifier.testTag("upi_reject_cancel_button")
                ) {
                    Text("Reject / Cancel")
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
            title = "Pay UPI Due",
            subtitle = "Self-hosted gateway & NPCI UPI deep link",
            featureState = featureState,
            onBack = onBack
        )

        if (snapshot.workspace.emergencyUpiPause) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Emergency Global UPI Pause is enabled by Admin. UPI checkouts are temporarily disabled.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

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
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "UPI Gateway Checkout",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Target Dealer UPI: ${snapshot.activeDealerBank?.label ?: "None"} (${snapshot.activeDealerBank?.upiId ?: "—"})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Verified Merchant Settlement • Instant Khata Verification",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val due = snapshot.retailerSummary.balanceDue
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (due > 0.0) {
                                FilterChip(
                                    selected = false,
                                    onClick = { amountText = due.toInt().toString() },
                                    label = { Text("Full Due (${formatInr(due)})") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { amountText = (due / 2.0).toInt().coerceAtLeast(1).toString() },
                                    label = { Text("50% Due") }
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { amountText = "5000" },
                                label = { Text("₹5,000") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { amountText = "10000" },
                                label = { Text("₹10,000") }
                            )
                        }
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Payment Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upi_amount_input")
                        )
                        Button(
                            onClick = {
                                val amt = amountText.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    onPayViaGateway(amt) {}
                                }
                            },
                            enabled = writeAllowed && (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("pay_via_gateway_button")
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pay via Gateway")
                        }
                    }
                }
            }

            item {
                Text(
                    "UPI Payment History",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            val retailerId = snapshot.effectiveAccount?.id
            val payments = snapshot.upiPayments.filter { retailerId == null || it.retailerId == retailerId }
            items(payments, key = { it.id }) { pay ->
                val status = UpiPaymentStatus.fromWire(pay.status)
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
                            Text(
                                formatInr(pay.amount),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "To: ${pay.targetUpiId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Ref: ${pay.gatewayOrderId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = when (status) {
                                UpiPaymentStatus.CONFIRMED -> semantics.successContainer
                                UpiPaymentStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
                                else -> semantics.warningContainer
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (status) {
                                    UpiPaymentStatus.CONFIRMED -> semantics.success
                                    UpiPaymentStatus.REJECTED -> MaterialTheme.colorScheme.error
                                    else -> semantics.warning
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RetailerLedgerScreen(
    snapshot: DashboardSnapshot,
    onExportFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantics = LocalMeSemanticColors.current
    val retailer = snapshot.effectiveAccount
    val retailerId = retailer?.id
    val summary = snapshot.retailerSummary
    val entries = snapshot.ledgerEntries.filter { !it.deleted && (retailerId == null || it.retailerId == retailerId) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && retailer != null) {
            runCatching {
                val csv = LedgerExportFormatter.buildCsvStatement(retailer, summary, entries)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onExportFeedback("Exported Khata statement CSV")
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
        ScreenSubHeader(
            title = "Khata Ledger & Credit",
            subtitle = "Read-only chronological accounting statement",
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
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Account Summary",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        HorizontalDivider()
                        LedgerStatRow("Remaining Balance Due", formatInr(summary.balanceDue))
                        LedgerStatRow("Total Credited / Paid", formatInr(summary.totalCreditedPaid))
                        LedgerStatRow("Pending UPI Approvals", formatInr(summary.pendingUpiAmount))
                        LedgerStatRow("Approved Credit Limit", formatInr(summary.creditLimit))
                        LedgerStatRow("Available Credit", formatInr(summary.availableCredit))
                        if (retailer != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val textStatement = LedgerExportFormatter.buildTextStatement(retailer, summary, entries)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "${retailer.shopName} Khata Statement")
                                            putExtra(Intent.EXTRA_TEXT, textStatement)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share My Khata Statement"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                                Button(
                                    onClick = {
                                        val safeName = retailer.shopName.replace(Regex("[^a-zA-Z0-9_-]"), "_").lowercase()
                                        csvLauncher.launch("my_khata_${safeName}.csv")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export CSV")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Ledger Entries (${entries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(entries, key = { it.id }) { entry ->
                val type = LedgerEntryType.fromWire(entry.entryType)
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
                            Text(
                                type.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                entry.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val effectColor = when {
                            entry.balanceEffect < 0 -> semantics.success
                            entry.balanceEffect > 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatInr(entry.amount),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (entry.balanceEffect == 0.0) "Paid (0)" else "${if (entry.balanceEffect > 0) "+" else ""}${formatInr(entry.balanceEffect)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = effectColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun RetailerPurchasedItemsScreen(
    snapshot: DashboardSnapshot,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Purchased Items Summary",
            subtitle = "Accepted orders + offline liftings",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (snapshot.purchasedItems.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Text(
                            text = "No accepted orders or offline liftings recorded yet.",
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                items(snapshot.purchasedItems, key = { it.itemId }) { item ->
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
                                Text(
                                    item.itemName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Total lifted: ${item.totalQty} ${item.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                formatInr(item.totalValue),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RankingLeaderboardScreen(
    snapshot: DashboardSnapshot,
    onToggleDealerRanking: ((Boolean) -> Unit)?,
    onBack: () -> Unit
) {
    val semantics = LocalMeSemanticColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenSubHeader(
            title = "Retailer Leaderboard",
            subtitle = "Purchase volume & order rankings",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (onToggleDealerRanking != null) {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Retailer Leaderboard Visibility",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Toggle peer rankings ON or OFF for your retailers",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = snapshot.dealerRankingEnabled,
                                onCheckedChange = onToggleDealerRanking
                            )
                        }
                    }
                }
            }

            items(snapshot.leaderboard, key = { it.retailerId }) { row ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.border(1.dp, semantics.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = if (row.rank == 1) semantics.warningContainer else semantics.tileSurfaceTint,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (row.rank == 1) {
                                    Icon(
                                        Icons.Filled.EmojiEvents,
                                        contentDescription = null,
                                        tint = semantics.warning,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    "#${row.rank}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                row.shopName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${row.retailerName} • ${row.orderCount} orders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            formatInr(row.totalVolume),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
