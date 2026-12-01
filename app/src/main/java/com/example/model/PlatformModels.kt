package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val wire: String, val label: String) {
    ADMIN("admin", "ME Admin (Owner)"),
    DEALER("dealer", "ME Dealer (Manager)"),
    RETAILER("retailer", "ME Retailer (Store)");

    companion object {
        fun fromWire(raw: String?): UserRole =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: RETAILER
    }
}

enum class ApprovalStatus(val wire: String, val label: String) {
    PENDING("pending", "Pending"),
    APPROVED("approved", "Approved"),
    SUSPENDED("suspended", "Suspended"),
    REJECTED("rejected", "Rejected");

    companion object {
        fun fromWire(raw: String?): ApprovalStatus =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class StockStatus(val wire: String, val label: String) {
    IN_STOCK("in_stock", "In Stock"),
    LOW_STOCK("low_stock", "Low Stock"),
    OUT_OF_STOCK("out_of_stock", "Out of Stock");

    companion object {
        fun fromWire(raw: String?): StockStatus =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: IN_STOCK
    }
}

enum class OrderStatus(val wire: String, val label: String) {
    REQUESTED("requested", "Requested"),
    ACCEPTED("accepted", "Accepted"),
    REJECTED("rejected", "Rejected"),
    DELIVERED("delivered", "Delivered");

    companion object {
        fun fromWire(raw: String?): OrderStatus =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: REQUESTED
    }
}

enum class PaymentMode(val wire: String, val label: String) {
    UNASSIGNED("unassigned", "Unassigned"),
    CREDIT("credit", "Credit"),
    CASH("cash", "Cash");

    companion object {
        fun fromWire(raw: String?): PaymentMode =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: UNASSIGNED
    }
}

enum class UpiPaymentStatus(val wire: String, val label: String) {
    INITIATED("initiated", "Initiated"),
    PENDING_DEALER_CONFIRM("pending_dealer_confirm", "Pending Verification"),
    CONFIRMED("confirmed", "Credited / Paid"),
    REJECTED("rejected", "Rejected");

    companion object {
        fun fromWire(raw: String?): UpiPaymentStatus =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: INITIATED
    }
}

enum class LedgerEntryType(val wire: String, val label: String) {
    CREDIT_ORDER("credit_order", "Credit Order"),
    CASH_ORDER("cash_order", "Cash Order"),
    UPI_PAYMENT("upi_payment", "UPI Payment"),
    CASH_PAYMENT("cash_payment", "Cash Payment");

    companion object {
        fun fromWire(raw: String?): LedgerEntryType =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: CREDIT_ORDER
    }
}

enum class FeatureState(val wire: String, val label: String) {
    ACTIVE("active", "Active"),
    MAINTENANCE("maintenance", "Under Maintenance"),
    HIDDEN("hidden", "Hidden");

    companion object {
        fun fromWire(raw: String?): FeatureState =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

object PlatformModules {
    const val LIVE_CATALOG = "live_catalog"
    const val ORDER_REQUEST = "order_request"
    const val UPI_PAY = "upi_pay"
    const val KHATA_LEDGER = "khata_ledger"
    const val CASH_ENTRY = "cash_entry"
    const val CASH_CREDIT_SWITCH = "cash_credit_switch"
    const val TRANSACTION_DELETE = "transaction_delete"
    const val RANKING = "ranking"
    const val PURCHASED_ITEMS = "purchased_items"
    const val OFFLINE_LIFTING = "offline_lifting"

    val allModules: List<Pair<String, String>> = listOf(
        LIVE_CATALOG to "Live Catalog",
        ORDER_REQUEST to "Place / Review Orders",
        UPI_PAY to "UPI Gateway Pay",
        KHATA_LEDGER to "Khata Ledger",
        CASH_ENTRY to "Manual Cash In",
        CASH_CREDIT_SWITCH to "Cash <-> Credit Switch",
        TRANSACTION_DELETE to "Soft-Delete Ledger",
        RANKING to "Retailer Leaderboard",
        PURCHASED_ITEMS to "Purchased Items",
        OFFLINE_LIFTING to "Offline Liftings"
    )
}

@Keep
@IgnoreExtraProperties
data class UserWorkspace(
    @DocumentId val id: String = "",
    val workspaceId: String = "me_central_hub",
    val userId: String = "",
    val displayName: String = "ME Central Hub",
    val shopName: String = "ME Central Distribution",
    val apiBaseUrl: String = "https://api.mostafizur-rahman.online/api",
    val paymentGatewayUrl: String = "https://pay.mostafizur-rahman.online",
    val emergencyUpiPause: Boolean = false,
    val bannerTitle: String = "Monsoon Wholesale Restock Deals — Live Rates",
    val bannerImageUrl: String = "",
    val textAdLine: String = "TEXT AD: Same-day dispatch on confirmed orders before 4 PM.",
    val minApkVersion: String = "1.0.0",
    val joinCodeHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val shopName: String = "",
    val phone: String = "",
    val email: String = "",
    val role: String = UserRole.RETAILER.wire,
    val dealerCode: String? = null,
    val dealerId: String? = null,
    val approvalStatus: String = ApprovalStatus.APPROVED.wire,
    val creditLimit: Double = 0.0,
    val rankingEnabled: Boolean = true,
    val banned: Boolean = false,
    val licenseDetails: String? = null,
    val address: String? = null,
    val lockedDeviceId: String? = null,
    val passwordHash: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DealerBankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dealerId: String = "",
    val label: String = "",
    val upiId: String = "",
    val gatewayAccountId: Long? = null,
    val dailyLimit: Double = 100000.0,
    val selected: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CatalogItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dealerId: String = "",
    val name: String = "",
    val unit: String = "",
    val livePrice: Double = 0.0,
    val stockQty: Long = 0L,
    val stockStatus: String = StockStatus.IN_STOCK.wire,
    val active: Boolean = true,
    val imageUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val itemId: String = "",
    val itemName: String = "",
    val unit: String = "",
    val requestedQty: Long = 0L,
    val approvedQty: Long = 0L,
    val requestedPrice: Double = 0.0,
    val approvedPrice: Double = 0.0,
    val lineTotal: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "itemId" to itemId,
        "itemName" to itemName,
        "unit" to unit,
        "requestedQty" to requestedQty,
        "approvedQty" to approvedQty,
        "requestedPrice" to requestedPrice,
        "approvedPrice" to approvedPrice,
        "lineTotal" to lineTotal
    )
}

@Keep
@IgnoreExtraProperties
data class WholesaleOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNumber: String = "",
    val dealerId: String = "",
    val retailerId: String = "",
    val retailerName: String = "",
    val status: String = OrderStatus.REQUESTED.wire,
    val paymentMode: String = PaymentMode.UNASSIGNED.wire,
    val subtotal: Double = 0.0,
    val finalTotal: Double = 0.0,
    val dealerNote: String = "",
    val lineItems: List<OrderLineItem> = emptyList(),
    val acceptedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UpiPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dealerId: String = "",
    val retailerId: String = "",
    val retailerName: String = "",
    val shopName: String = "",
    val phone: String = "",
    val bankAccountId: String = "",
    val targetUpiId: String = "",
    val gatewayOrderId: String = "",
    val checkoutUrl: String = "",
    val amount: Double = 0.0,
    val status: String = UpiPaymentStatus.INITIATED.wire,
    val confirmedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dealerId: String = "",
    val retailerId: String = "",
    val orderId: String? = null,
    val upiPaymentId: String? = null,
    val entryType: String = LedgerEntryType.CREDIT_ORDER.wire,
    val amount: Double = 0.0,
    val balanceEffect: Double = 0.0,
    val note: String = "",
    val byAdmin: Boolean = false,
    val deleted: Boolean = false,
    val deletedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OfflineLifting(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dealerId: String = "",
    val retailerId: String = "",
    val retailerName: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val unit: String = "",
    val quantity: Long = 0L,
    val unitPrice: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paymentMode: String = PaymentMode.CREDIT.wire,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeatureFlag(
    @DocumentId val id: String = "",
    val userId: String = "",
    val scope: String = "global",
    val targetId: String = "global",
    val moduleKey: String = "",
    val state: String = FeatureState.ACTIVE.wire,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val beforeSummary: String = "",
    val afterSummary: String = "",
    val byAdmin: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class RetailerKhataSummary(
    val balanceDue: Double,
    val creditLimit: Double,
    val availableCredit: Double,
    val isOverLimit: Boolean,
    val excessAmount: Double,
    val totalCreditedPaid: Double,
    val pendingUpiAmount: Double
)

data class PurchasedItemAggregate(
    val itemId: String,
    val itemName: String,
    val unit: String,
    val totalQty: Long,
    val totalValue: Double
)

data class RetailerRankEntry(
    val retailerId: String,
    val retailerName: String,
    val shopName: String,
    val totalVolume: Double,
    val orderCount: Int,
    val rank: Int
)

/**
 * Pure accounting engine implementing PRD Section 5.2 exact Khata Balance Rules.
 */
object KhataCalculator {

    fun calculateBalanceDue(
        entries: List<LedgerEntry>,
        retailerId: String? = null
    ): Double {
        return entries
            .asSequence()
            .filter { !it.deleted }
            .filter { retailerId == null || it.retailerId == retailerId }
            .sumOf { it.balanceEffect }
    }

    fun calculateRetailerSummary(
        retailer: PlatformAccount?,
        entries: List<LedgerEntry>,
        upiPayments: List<UpiPayment>
    ): RetailerKhataSummary {
        val retailerId = retailer?.id
        val activeEntries = entries.filter { !it.deleted && (retailerId == null || it.retailerId == retailerId) }
        val balanceDue = activeEntries.sumOf { it.balanceEffect }
        val totalPaid = activeEntries
            .filter { it.entryType == LedgerEntryType.UPI_PAYMENT.wire || it.entryType == LedgerEntryType.CASH_PAYMENT.wire }
            .sumOf { it.amount }
        val pendingUpi = upiPayments
            .filter {
                (retailerId == null || it.retailerId == retailerId) &&
                    (it.status == UpiPaymentStatus.INITIATED.wire || it.status == UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire)
            }
            .sumOf { it.amount }
        val creditLimit = retailer?.creditLimit ?: 0.0
        val overLimit = creditLimit > 0.0 && balanceDue > creditLimit
        val excess = if (overLimit) (balanceDue - creditLimit) else 0.0
        val available = if (creditLimit > 0.0) (creditLimit - balanceDue).coerceAtLeast(0.0) else 0.0
        return RetailerKhataSummary(
            balanceDue = balanceDue,
            creditLimit = creditLimit,
            availableCredit = available,
            isOverLimit = overLimit,
            excessAmount = excess,
            totalCreditedPaid = totalPaid,
            pendingUpiAmount = pendingUpi
        )
    }

    fun aggregatePurchasedItems(
        orders: List<WholesaleOrder>,
        liftings: List<OfflineLifting>,
        retailerId: String? = null
    ): List<PurchasedItemAggregate> {
        val map = linkedMapOf<String, PurchasedItemAggregate>()

        orders
            .filter {
                (retailerId == null || it.retailerId == retailerId) &&
                    (it.status == OrderStatus.ACCEPTED.wire || it.status == OrderStatus.DELIVERED.wire)
            }
            .forEach { order ->
                order.lineItems.forEach { line ->
                    val qty = if (line.approvedQty > 0L) line.approvedQty else line.requestedQty
                    val existing = map[line.itemId]
                    if (existing == null) {
                        map[line.itemId] = PurchasedItemAggregate(
                            itemId = line.itemId,
                            itemName = line.itemName,
                            unit = line.unit,
                            totalQty = qty,
                            totalValue = line.lineTotal
                        )
                    } else {
                        map[line.itemId] = existing.copy(
                            totalQty = existing.totalQty + qty,
                            totalValue = existing.totalValue + line.lineTotal
                        )
                    }
                }
            }

        liftings
            .filter { retailerId == null || it.retailerId == retailerId }
            .forEach { lift ->
                val existing = map[lift.itemId]
                if (existing == null) {
                    map[lift.itemId] = PurchasedItemAggregate(
                        itemId = lift.itemId,
                        itemName = lift.itemName,
                        unit = lift.unit,
                        totalQty = lift.quantity,
                        totalValue = lift.totalAmount
                    )
                } else {
                    map[lift.itemId] = existing.copy(
                        totalQty = existing.totalQty + lift.quantity,
                        totalValue = existing.totalValue + lift.totalAmount
                    )
                }
            }

        return map.values.sortedByDescending { it.totalValue }
    }

    fun calculateLeaderboard(
        accounts: List<PlatformAccount>,
        orders: List<WholesaleOrder>,
        liftings: List<OfflineLifting>
    ): List<RetailerRankEntry> {
        val retailers = accounts.filter {
            it.role == UserRole.RETAILER.wire && it.approvalStatus == ApprovalStatus.APPROVED.wire
        }
        val ranked = retailers.map { ret ->
            val acceptedOrders = orders.filter {
                it.retailerId == ret.id &&
                    (it.status == OrderStatus.ACCEPTED.wire || it.status == OrderStatus.DELIVERED.wire)
            }
            val retLiftings = liftings.filter { it.retailerId == ret.id }
            val volume = acceptedOrders.sumOf { it.finalTotal } + retLiftings.sumOf { it.totalAmount }
            Triple(ret, volume, acceptedOrders.size + retLiftings.size)
        }.sortedByDescending { it.second }

        return ranked.mapIndexed { idx, (ret, volume, count) ->
            RetailerRankEntry(
                retailerId = ret.id,
                retailerName = ret.name,
                shopName = ret.shopName,
                totalVolume = volume,
                orderCount = count,
                rank = idx + 1
            )
        }
    }

    /**
     * Precedence: Retailer-scoped > Dealer-scoped > Global-scoped > ACTIVE
     */
    fun resolveFeatureState(
        moduleKey: String,
        flags: List<FeatureFlag>,
        dealerId: String?,
        retailerId: String?
    ): FeatureState {
        if (!retailerId.isNullOrBlank()) {
            flags.firstOrNull {
                it.scope == "retailer" && it.targetId == retailerId && it.moduleKey == moduleKey
            }?.let { return FeatureState.fromWire(it.state) }
        }
        if (!dealerId.isNullOrBlank()) {
            flags.firstOrNull {
                it.scope == "dealer" && it.targetId == dealerId && it.moduleKey == moduleKey
            }?.let { return FeatureState.fromWire(it.state) }
        }
        flags.firstOrNull {
            it.scope == "global" && it.moduleKey == moduleKey
        }?.let { return FeatureState.fromWire(it.state) }

        return FeatureState.ACTIVE
    }
}
