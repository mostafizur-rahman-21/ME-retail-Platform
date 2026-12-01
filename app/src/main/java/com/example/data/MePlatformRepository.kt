package com.example.data

import android.content.Context
import com.example.R
import com.example.core.AppConfig
import com.example.core.OperationType
import com.example.core.PasswordHasher
import com.example.core.handleFirestoreError
import com.example.model.ApprovalStatus
import com.example.model.AuditLog
import com.example.model.CatalogItem
import com.example.model.DealerBankAccount
import com.example.model.FeatureFlag
import com.example.model.FeatureState
import com.example.model.LedgerEntry
import com.example.model.LedgerEntryType
import com.example.model.OfflineLifting
import com.example.model.OrderLineItem
import com.example.model.OrderStatus
import com.example.model.PaymentMode
import com.example.model.PlatformAccount
import com.example.model.PlatformModules
import com.example.model.StockStatus
import com.example.model.UpiPayment
import com.example.model.UpiPaymentStatus
import com.example.model.UserRole
import com.example.model.UserWorkspace
import com.example.model.WholesaleOrder
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class MePlatformRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun workspaceDoc(workspaceId: String) = db.collection("workspaces").document(workspaceId)
    private fun legacyUserDoc(uid: String) = db.collection("users").document(uid)

    fun observeWorkspace(workspaceId: String): Flow<UserWorkspace?> = flow {
        val path = "workspaces/$workspaceId"
        val uid = auth.currentUser?.uid.orEmpty()
        emitAll(
            workspaceDoc(workspaceId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserWorkspace::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeAccounts(workspaceId: String): Flow<List<PlatformAccount>> = observeCollection(workspaceId, "accounts")
    fun observeBankAccounts(workspaceId: String): Flow<List<DealerBankAccount>> = observeCollection(workspaceId, "bank_accounts")
    fun observeItems(workspaceId: String): Flow<List<CatalogItem>> = observeCollection(workspaceId, "items")
    fun observeOrders(workspaceId: String): Flow<List<WholesaleOrder>> = observeCollection(workspaceId, "orders")
    fun observeUpiPayments(workspaceId: String): Flow<List<UpiPayment>> = observeCollection(workspaceId, "upi_payments")
    fun observeLedgerEntries(workspaceId: String): Flow<List<LedgerEntry>> = observeCollection(workspaceId, "ledger_entries")
    fun observeOfflineLiftings(workspaceId: String): Flow<List<OfflineLifting>> = observeCollection(workspaceId, "offline_liftings")
    fun observeFeatureFlags(workspaceId: String): Flow<List<FeatureFlag>> = observeCollection(workspaceId, "feature_flags")
    fun observeAuditLogs(workspaceId: String): Flow<List<AuditLog>> = observeCollection(workspaceId, "audit_logs")

    private inline fun <reified T> observeCollection(workspaceId: String, subcollection: String): Flow<List<T>> = flow {
        val path = "workspaces/$workspaceId/$subcollection"
        val uid = auth.currentUser?.uid.orEmpty()
        emitAll(
            workspaceDoc(workspaceId).collection(subcollection)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        T::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfAuthenticated(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    /**
     * Connects the authenticated Google device to the shared ME Platform workspace.
     * Creates the shared workspace + starter seed (or migrates legacy /users/{uid}) on first run,
     * and enrolls any additional phone's UID under /workspaces/{workspaceId}/members/{uid}
     * so all devices sync accounts, approvals, orders, UPI & Khata in real time.
     */
    suspend fun ensureWorkspaceInitialized(
        workspaceId: String,
        joinCode: String,
        displayName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanWorkspaceId = workspaceId.trim().ifBlank { AppConfig.DEFAULT_WORKSPACE_ID }
        val cleanJoinCode = joinCode.trim().ifBlank { AppConfig.DEFAULT_WORKSPACE_JOIN_CODE }
        val joinHash = PasswordHasher.hash(cleanJoinCode)
        val rootPath = "workspaces/$cleanWorkspaceId"

        return try {
            var wsSnap = workspaceDoc(cleanWorkspaceId).get().await()
            val safeName = displayName.trim().ifBlank { "ME Owner" }.take(80)

            var createdFreshWorkspace = false
            if (!wsSnap.exists()) {
                val legacyRootSnap = runCatching { legacyUserDoc(uid).get().await() }.getOrNull()
                val wsPayload = mapOf(
                    "workspaceId" to cleanWorkspaceId,
                    "userId" to uid,
                    "displayName" to "ME Central Hub",
                    "shopName" to (legacyRootSnap?.getString("shopName")?.takeIf { it.isNotBlank() } ?: "ME Central Distribution"),
                    "apiBaseUrl" to (legacyRootSnap?.getString("apiBaseUrl")?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_API_BASE_URL),
                    "paymentGatewayUrl" to (legacyRootSnap?.getString("paymentGatewayUrl")?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_PAYMENT_GATEWAY_URL),
                    "emergencyUpiPause" to (legacyRootSnap?.getBoolean("emergencyUpiPause") ?: false),
                    "bannerTitle" to (legacyRootSnap?.getString("bannerTitle") ?: "Monsoon Wholesale Offer — Live Mill Rates"),
                    "bannerImageUrl" to (legacyRootSnap?.getString("bannerImageUrl") ?: ""),
                    "textAdLine" to (legacyRootSnap?.getString("textAdLine") ?: "TEXT AD: Same-day dispatch on confirmed orders before 4:00 PM."),
                    "minApkVersion" to (legacyRootSnap?.getString("minApkVersion")?.takeIf { it.isNotBlank() } ?: AppConfig.APP_VERSION),
                    "joinCodeHash" to joinHash,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    workspaceDoc(cleanWorkspaceId).set(wsPayload).await()
                    createdFreshWorkspace = true
                } catch (e: Exception) {
                    // Handle race if another device created the shared workspace milliseconds earlier
                    wsSnap = workspaceDoc(cleanWorkspaceId).get().await()
                    if (!wsSnap.exists()) throw e
                }
                if (createdFreshWorkspace) {
                    wsSnap = workspaceDoc(cleanWorkspaceId).get().await()
                }
            }

            // Validate join code against the workspace document
            val remoteJoinHash = wsSnap.getString("joinCodeHash").orEmpty()
            if (remoteJoinHash.isNotBlank() && remoteJoinHash != joinHash) {
                return Result.failure(
                    IllegalArgumentException("Invalid Workspace Join Code for '$cleanWorkspaceId'.")
                )
            }

            // Step 2: Ensure this device's UID is enrolled in /workspaces/{workspaceId}/members/{uid}
            // MUST commit BEFORE any subcollection read/write because Firestore rules check exists(members/{uid}).
            val memberRef = workspaceDoc(cleanWorkspaceId).collection("members").document(uid)
            val memberSnap = memberRef.get().await()
            if (!memberSnap.exists()) {
                memberRef.set(
                    mapOf(
                        "userId" to uid,
                        "workspaceId" to cleanWorkspaceId,
                        "joinCodeHash" to (remoteJoinHash.ifBlank { joinHash }),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Step 3: Seed initial data OR migrate legacy /users/{uid} data into shared workspace
            val accountsCol = workspaceDoc(cleanWorkspaceId).collection("accounts")
            val existingAccountsSnap = accountsCol.get().await()

            if (existingAccountsSnap.isEmpty) {
                val migratedFromLegacy = migrateLegacyUserDataIfPresent(uid, cleanWorkspaceId)
                if (!migratedFromLegacy) {
                    seedStarterNetwork(uid, cleanWorkspaceId, safeName)
                }
            } else {
                // If this device had legacy accounts in /users/{uid}/accounts that aren't in the shared workspace yet, merge them
                mergeLegacyAccountsIntoShared(uid, cleanWorkspaceId, existingAccountsSnap.documents)
            }

            // Step 4: Ensure admin_owner enforces Admin email & all accounts have passwordHash
            val refreshedAccounts = accountsCol.get().await()
            val adminSnap = refreshedAccounts.documents.firstOrNull { it.id == "admin_owner" }
            if (adminSnap == null) {
                accountsCol.document("admin_owner").set(
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "shopName" to "ME Central Distribution HQ",
                        "phone" to "+91 98000 00001",
                        "email" to AppConfig.ADMIN_EMAIL,
                        "role" to UserRole.ADMIN.wire,
                        "approvalStatus" to ApprovalStatus.APPROVED.wire,
                        "creditLimit" to 0.0,
                        "rankingEnabled" to true,
                        "banned" to false,
                        "passwordHash" to PasswordHasher.hash(AppConfig.DEFAULT_ADMIN_PASSWORD),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val curEmail = adminSnap.getString("email").orEmpty()
                val curHash = adminSnap.getString("passwordHash").orEmpty()
                val adminPatch = mutableMapOf<String, Any>()
                if (!curEmail.equals(AppConfig.ADMIN_EMAIL, ignoreCase = true)) {
                    adminPatch["email"] = AppConfig.ADMIN_EMAIL
                }
                if (curHash.isBlank()) {
                    adminPatch["passwordHash"] = PasswordHasher.hash(AppConfig.DEFAULT_ADMIN_PASSWORD)
                }
                if (adminPatch.isNotEmpty()) {
                    adminPatch["updatedAt"] = FieldValue.serverTimestamp()
                    adminSnap.reference.update(adminPatch).await()
                }
            }

            val patchBatch = db.batch()
            var hasPatches = false
            refreshedAccounts.documents.forEach { doc ->
                if (doc.getString("passwordHash").isNullOrBlank()) {
                    val role = doc.getString("role") ?: UserRole.RETAILER.wire
                    val defaultPwd = when (role) {
                        UserRole.ADMIN.wire -> AppConfig.DEFAULT_ADMIN_PASSWORD
                        UserRole.DEALER.wire -> "Dealer@123"
                        else -> "Retailer@123"
                    }
                    patchBatch.update(
                        doc.reference,
                        mapOf(
                            "passwordHash" to PasswordHasher.hash(defaultPwd),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasPatches = true
                }
            }
            if (hasPatches) {
                patchBatch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, rootPath)
            Result.failure(e)
        }
    }

    private suspend fun migrateLegacyUserDataIfPresent(uid: String, workspaceId: String): Boolean {
        val legacyAccounts = runCatching {
            legacyUserDoc(uid).collection("accounts").get().await()
        }.getOrNull() ?: return false
        if (legacyAccounts.isEmpty) return false

        val subcollections = listOf(
            "accounts",
            "bank_accounts",
            "items",
            "orders",
            "upi_payments",
            "ledger_entries",
            "offline_liftings",
            "feature_flags",
            "audit_logs"
        )
        val targetWs = workspaceDoc(workspaceId)
        val batch = db.batch()
        var opCount = 0

        for (sub in subcollections) {
            val snap = runCatching { legacyUserDoc(uid).collection(sub).get().await() }.getOrNull() ?: continue
            for (doc in snap.documents) {
                val data = doc.data?.toMutableMap() ?: continue
                data.remove("id")
                data["userId"] = uid
                if (data["createdAt"] == null) data["createdAt"] = FieldValue.serverTimestamp()
                if (sub != "audit_logs" && data["updatedAt"] == null) {
                    data["updatedAt"] = FieldValue.serverTimestamp()
                }
                batch.set(targetWs.collection(sub).document(doc.id), data)
                opCount++
                if (opCount >= 400) {
                    batch.commit().await()
                    return true
                }
            }
        }
        if (opCount > 0) {
            batch.commit().await()
            return true
        }
        return false
    }

    private suspend fun mergeLegacyAccountsIntoShared(
        uid: String,
        workspaceId: String,
        existingSharedAccounts: List<DocumentSnapshot>
    ) {
        val legacyAccounts = runCatching {
            legacyUserDoc(uid).collection("accounts").get().await()
        }.getOrNull() ?: return
        if (legacyAccounts.isEmpty) return

        val existingIds = existingSharedAccounts.map { it.id }.toSet()
        val existingEmails = existingSharedAccounts.mapNotNull { it.getString("email")?.lowercase(Locale.US) }.toSet()
        val targetAccountsCol = workspaceDoc(workspaceId).collection("accounts")
        val batch = db.batch()
        var count = 0

        legacyAccounts.documents.forEach { doc ->
            val email = doc.getString("email")?.trim()?.lowercase(Locale.US).orEmpty()
            if (doc.id !in existingIds && email.isNotBlank() && email !in existingEmails) {
                val data = doc.data?.toMutableMap() ?: return@forEach
                data.remove("id")
                data["userId"] = uid
                data["createdAt"] = data["createdAt"] ?: FieldValue.serverTimestamp()
                data["updatedAt"] = FieldValue.serverTimestamp()
                batch.set(targetAccountsCol.document(doc.id), data)
                count++
            }
        }
        if (count > 0) {
            runCatching { batch.commit().await() }
        }
    }

    private suspend fun seedStarterNetwork(uid: String, workspaceId: String, safeName: String) {
        val wsRef = workspaceDoc(workspaceId)
        val batch = db.batch()

        val accountsRef = wsRef.collection("accounts")
        batch.set(
            accountsRef.document("admin_owner"),
            mapOf(
                "userId" to uid,
                "name" to safeName,
                "shopName" to "ME Central Distribution HQ",
                "phone" to "+91 98000 00001",
                "email" to AppConfig.ADMIN_EMAIL,
                "role" to UserRole.ADMIN.wire,
                "approvalStatus" to ApprovalStatus.APPROVED.wire,
                "creditLimit" to 0.0,
                "rankingEnabled" to true,
                "banned" to false,
                "passwordHash" to PasswordHasher.hash(AppConfig.DEFAULT_ADMIN_PASSWORD),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            accountsRef.document("dealer_1"),
            mapOf(
                "userId" to uid,
                "name" to "Arjun Verma",
                "shopName" to "ME North Wholesale Desk",
                "phone" to "+91 98201 44510",
                "email" to "arjun.dealer@meretail.in",
                "role" to UserRole.DEALER.wire,
                "dealerCode" to "ME-DLR-101",
                "approvalStatus" to ApprovalStatus.APPROVED.wire,
                "creditLimit" to 500000.0,
                "rankingEnabled" to true,
                "banned" to false,
                "address" to "APMC Wholesale Yard, Sector 19",
                "passwordHash" to PasswordHasher.hash("Dealer@123"),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            accountsRef.document("retailer_1"),
            mapOf(
                "userId" to uid,
                "name" to "Ramesh Gupta",
                "shopName" to "Gupta Kirana & Mart",
                "phone" to "+91 98111 22334",
                "email" to "ramesh.mart@meretail.in",
                "role" to UserRole.RETAILER.wire,
                "dealerId" to "dealer_1",
                "approvalStatus" to ApprovalStatus.APPROVED.wire,
                "creditLimit" to 50000.0,
                "rankingEnabled" to true,
                "banned" to false,
                "licenseDetails" to "GSTIN-27AABCG1234F1Z5",
                "address" to "MG Road Market, Shop 14",
                "passwordHash" to PasswordHasher.hash("Retailer@123"),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            accountsRef.document("retailer_2"),
            mapOf(
                "userId" to uid,
                "name" to "Suresh Patel",
                "shopName" to "Patel Super Bazaar",
                "phone" to "+91 98222 33445",
                "email" to "suresh.bazaar@meretail.in",
                "role" to UserRole.RETAILER.wire,
                "dealerId" to "dealer_1",
                "approvalStatus" to ApprovalStatus.APPROVED.wire,
                "creditLimit" to 75000.0,
                "rankingEnabled" to true,
                "banned" to false,
                "licenseDetails" to "GSTIN-24AACCP9988K1Z2",
                "address" to "Station Chowk, Lane 3",
                "passwordHash" to PasswordHasher.hash("Retailer@123"),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            accountsRef.document("retailer_pending_1"),
            mapOf(
                "userId" to uid,
                "name" to "Imran Khan",
                "shopName" to "City Fresh Provision",
                "phone" to "+91 98333 55667",
                "email" to "imran.fresh@meretail.in",
                "role" to UserRole.RETAILER.wire,
                "dealerId" to "dealer_1",
                "approvalStatus" to ApprovalStatus.PENDING.wire,
                "creditLimit" to 30000.0,
                "rankingEnabled" to true,
                "banned" to false,
                "licenseDetails" to "FSSAI-11524009001122",
                "address" to "Bandra East Cross Rd, Shop 8",
                "passwordHash" to PasswordHasher.hash("Retailer@123"),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val banksRef = wsRef.collection("bank_accounts")
        batch.set(
            banksRef.document("bank_hdfc"),
            mapOf(
                "userId" to uid,
                "dealerId" to "dealer_1",
                "label" to "HDFC Wholesale Current",
                "upiId" to "mewholesale.hdfc@okaxis",
                "gatewayAccountId" to 101L,
                "dailyLimit" to 250000.0,
                "selected" to true,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            banksRef.document("bank_icici"),
            mapOf(
                "userId" to uid,
                "dealerId" to "dealer_1",
                "label" to "ICICI Nodal Settlement",
                "upiId" to "menodal.icici@icici",
                "gatewayAccountId" to 102L,
                "dailyLimit" to 500000.0,
                "selected" to false,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val itemsRef = wsRef.collection("items")
        val starterItems = listOf(
            Triple("item_rice", "Premium Basmati Rice 25kg", "Bag") to Triple(2150.0, 140L, StockStatus.IN_STOCK.wire),
            Triple("item_oil", "Refined Sunflower Oil 15L", "Tin") to Triple(1890.0, 48L, StockStatus.IN_STOCK.wire),
            Triple("item_atta", "Chakki Fresh Atta 50kg", "Sack") to Triple(1620.0, 18L, StockStatus.LOW_STOCK.wire),
            Triple("item_dal", "Toor Dal Unpolished 30kg", "Bag") to Triple(3450.0, 26L, StockStatus.IN_STOCK.wire),
            Triple("item_sugar", "M-30 Crystal Sugar 50kg", "Sack") to Triple(2050.0, 90L, StockStatus.IN_STOCK.wire),
            Triple("item_tea", "Assam CTC Leaf Tea 10kg", "Carton") to Triple(2780.0, 0L, StockStatus.OUT_OF_STOCK.wire)
        )
        starterItems.forEach { (meta, pricing) ->
            batch.set(
                itemsRef.document(meta.first),
                mapOf(
                    "userId" to uid,
                    "dealerId" to "dealer_1",
                    "name" to meta.second,
                    "unit" to meta.third,
                    "livePrice" to pricing.first,
                    "stockQty" to pricing.second,
                    "stockStatus" to pricing.third,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        val ordersRef = wsRef.collection("orders")
        batch.set(
            ordersRef.document("ord_1001"),
            mapOf(
                "userId" to uid,
                "orderNumber" to "ME-1001",
                "dealerId" to "dealer_1",
                "retailerId" to "retailer_1",
                "retailerName" to "Gupta Kirana & Mart",
                "status" to OrderStatus.ACCEPTED.wire,
                "paymentMode" to PaymentMode.CREDIT.wire,
                "subtotal" to 21500.0,
                "finalTotal" to 21500.0,
                "dealerNote" to "Approved on 15-day credit terms",
                "lineItems" to listOf(
                    OrderLineItem("item_rice", "Premium Basmati Rice 25kg", "Bag", 10L, 10L, 2150.0, 2150.0, 21500.0).toMap()
                ),
                "acceptedAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            ordersRef.document("ord_1002"),
            mapOf(
                "userId" to uid,
                "orderNumber" to "ME-1002",
                "dealerId" to "dealer_1",
                "retailerId" to "retailer_2",
                "retailerName" to "Patel Super Bazaar",
                "status" to OrderStatus.REQUESTED.wire,
                "paymentMode" to PaymentMode.UNASSIGNED.wire,
                "subtotal" to 18900.0,
                "finalTotal" to 18900.0,
                "dealerNote" to "",
                "lineItems" to listOf(
                    OrderLineItem("item_oil", "Refined Sunflower Oil 15L", "Tin", 10L, 10L, 1890.0, 1890.0, 18900.0).toMap()
                ),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val ledgerRef = wsRef.collection("ledger_entries")
        batch.set(
            ledgerRef.document("led_1001"),
            mapOf(
                "userId" to uid,
                "dealerId" to "dealer_1",
                "retailerId" to "retailer_1",
                "orderId" to "ord_1001",
                "entryType" to LedgerEntryType.CREDIT_ORDER.wire,
                "amount" to 21500.0,
                "balanceEffect" to 21500.0,
                "note" to "Order #ME-1001 accepted as Credit",
                "byAdmin" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            ledgerRef.document("led_1002"),
            mapOf(
                "userId" to uid,
                "dealerId" to "dealer_1",
                "retailerId" to "retailer_1",
                "entryType" to LedgerEntryType.CASH_PAYMENT.wire,
                "amount" to 5000.0,
                "balanceEffect" to -5000.0,
                "note" to "Opening cash collection",
                "byAdmin" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val paymentsRef = wsRef.collection("upi_payments")
        batch.set(
            paymentsRef.document("upi_1001"),
            mapOf(
                "userId" to uid,
                "dealerId" to "dealer_1",
                "retailerId" to "retailer_1",
                "retailerName" to "Ramesh Gupta",
                "shopName" to "Gupta Kirana & Mart",
                "phone" to "+91 98111 22334",
                "bankAccountId" to "bank_hdfc",
                "targetUpiId" to "mewholesale.hdfc@okaxis",
                "gatewayOrderId" to "GW-ME-9001",
                "checkoutUrl" to "${AppConfig.DEFAULT_PAYMENT_GATEWAY_URL}/?order_id=GW-ME-9001",
                "amount" to 4500.0,
                "status" to UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val flagsRef = wsRef.collection("feature_flags")
        PlatformModules.allModules.forEach { (moduleKey, _) ->
            batch.set(
                flagsRef.document("global_$moduleKey"),
                mapOf(
                    "userId" to uid,
                    "scope" to "global",
                    "targetId" to "global",
                    "moduleKey" to moduleKey,
                    "state" to FeatureState.ACTIVE.wire,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        val auditRef = wsRef.collection("audit_logs")
        batch.set(
            auditRef.document("audit_init"),
            mapOf(
                "userId" to uid,
                "actorName" to safeName,
                "actorRole" to UserRole.ADMIN.wire,
                "action" to "WORKSPACE_INITIALIZED",
                "targetType" to "workspace",
                "targetId" to workspaceId,
                "beforeSummary" to "new",
                "afterSummary" to "Seeded shared ME Retail, Dealer & Admin workspace",
                "byAdmin" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        batch.commit().await()
    }

    suspend fun logViewAsAction(workspaceId: String, targetAccount: PlatformAccount): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        return try {
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = "admin",
                action = "START_VIEW_AS",
                targetType = "account",
                targetId = targetAccount.id,
                beforeSummary = "admin_session",
                afterSummary = "viewing_as=${targetAccount.name}(${targetAccount.role})",
                byAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitRetailerOrder(
        workspaceId: String,
        dealerId: String,
        retailer: PlatformAccount,
        cartLines: List<OrderLineItem>,
        currentBalanceDue: Double
    ): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "workspaces/$workspaceId/orders"
        return try {
            if (retailer.creditLimit > 0.0 && currentBalanceDue > retailer.creditLimit) {
                return Result.failure(
                    IllegalStateException(
                        "HTTP 403: Credit Limit Exceeded. Settle dues before placing new orders."
                    )
                )
            }
            require(cartLines.isNotEmpty()) { "Cart cannot be empty" }
            val subtotal = cartLines.sumOf { it.lineTotal }
            val orderNum = "ME-${(1000..9999).random()}"
            val docRef = workspaceDoc(workspaceId).collection("orders").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "orderNumber" to orderNum,
                    "dealerId" to dealerId,
                    "retailerId" to retailer.id,
                    "retailerName" to retailer.shopName.ifBlank { retailer.name },
                    "status" to OrderStatus.REQUESTED.wire,
                    "paymentMode" to PaymentMode.UNASSIGNED.wire,
                    "subtotal" to subtotal,
                    "finalTotal" to subtotal,
                    "dealerNote" to "",
                    "lineItems" to cartLines.take(30).map { it.toMap() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(orderNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptOrderWithNegotiation(
        workspaceId: String,
        order: WholesaleOrder,
        negotiatedLines: List<OrderLineItem>,
        paymentMode: PaymentMode,
        dealerNote: String,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val orderRef = wsRef.collection("orders").document(order.id)
        return try {
            require(paymentMode == PaymentMode.CREDIT || paymentMode == PaymentMode.CASH) {
                "Payment mode must be Credit or Cash"
            }
            val finalTotal = negotiatedLines.sumOf { it.approvedQty * it.approvedPrice }
            val recalculatedLines = negotiatedLines.map { line ->
                line.copy(lineTotal = line.approvedQty * line.approvedPrice).toMap()
            }
            val adminTag = if (byAdmin) " [By Admin]" else ""
            val fullNote = (dealerNote.ifBlank { "Order #${order.orderNumber} accepted as ${paymentMode.label}" } + adminTag).take(300)

            val batch = db.batch()
            batch.update(
                orderRef,
                mapOf(
                    "status" to OrderStatus.ACCEPTED.wire,
                    "paymentMode" to paymentMode.wire,
                    "finalTotal" to finalTotal,
                    "dealerNote" to fullNote,
                    "lineItems" to recalculatedLines,
                    "acceptedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val entryType = if (paymentMode == PaymentMode.CREDIT) {
                LedgerEntryType.CREDIT_ORDER
            } else {
                LedgerEntryType.CASH_ORDER
            }
            val balanceEffect = if (paymentMode == PaymentMode.CREDIT) finalTotal else 0.0
            val ledgerRef = wsRef.collection("ledger_entries").document()
            batch.set(
                ledgerRef,
                mapOf(
                    "userId" to uid,
                    "dealerId" to order.dealerId,
                    "retailerId" to order.retailerId,
                    "orderId" to order.id,
                    "entryType" to entryType.wire,
                    "amount" to finalTotal,
                    "balanceEffect" to balanceEffect,
                    "note" to fullNote,
                    "byAdmin" to byAdmin,
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: "Dealer").take(80),
                    "actorRole" to if (byAdmin) "admin" else "dealer",
                    "action" to "ACCEPT_ORDER_${paymentMode.wire.uppercase(Locale.US)}",
                    "targetType" to "order",
                    "targetId" to order.id,
                    "beforeSummary" to "status=${order.status},subtotal=${order.subtotal}",
                    "afterSummary" to "status=accepted,mode=${paymentMode.wire},finalTotal=$finalTotal$adminTag",
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(
        workspaceId: String,
        order: WholesaleOrder,
        newStatus: OrderStatus,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val orderRef = workspaceDoc(workspaceId).collection("orders").document(order.id)
        return try {
            orderRef.update(
                mapOf(
                    "status" to newStatus.wire,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Dealer",
                actorRole = if (byAdmin) "admin" else "dealer",
                action = "ORDER_STATUS_${newStatus.wire.uppercase(Locale.US)}",
                targetType = "order",
                targetId = order.id,
                beforeSummary = "status=${order.status}",
                afterSummary = "status=${newStatus.wire}",
                byAdmin = byAdmin
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrderWithLedgerReversal(
        workspaceId: String,
        order: WholesaleOrder,
        byAdmin: Boolean,
        actorRole: String = if (byAdmin) "admin" else "dealer"
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val orderRef = wsRef.collection("orders").document(order.id)
        return try {
            val linkedLedgerSnap = wsRef.collection("ledger_entries")
                .whereEqualTo("orderId", order.id)
                .get()
                .await()

            val batch = db.batch()
            batch.delete(orderRef)
            var reversedCount = 0
            linkedLedgerSnap.documents.forEach { doc ->
                if (doc.getBoolean("deleted") != true) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "deleted" to true,
                            "deletedAt" to FieldValue.serverTimestamp(),
                            "note" to "Reversed: Order #${order.orderNumber} deleted".take(300),
                            "byAdmin" to byAdmin,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    reversedCount++
                }
            }

            val adminTag = if (byAdmin) " [By Admin]" else ""
            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: actorRole.replaceFirstChar { it.uppercase() }).take(80),
                    "actorRole" to actorRole.take(30),
                    "action" to if (actorRole == "retailer") "CANCEL_PENDING_ORDER" else "DELETE_ORDER",
                    "targetType" to "order",
                    "targetId" to order.id,
                    "beforeSummary" to "order=${order.orderNumber},status=${order.status},total=${order.finalTotal}",
                    "afterSummary" to "deleted,reversedLedgerEntries=$reversedCount$adminTag".take(500),
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun createUpiPayment(
        workspaceId: String,
        dealerId: String,
        retailer: PlatformAccount,
        bankAccount: DealerBankAccount,
        gatewayOrderId: String,
        checkoutUrl: String,
        amount: Double
    ): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "workspaces/$workspaceId/upi_payments"
        return try {
            require(amount > 0.0) { "Amount must be greater than zero" }
            val docRef = workspaceDoc(workspaceId).collection("upi_payments").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "dealerId" to dealerId,
                    "retailerId" to retailer.id,
                    "retailerName" to retailer.name.ifBlank { "Retailer" },
                    "shopName" to retailer.shopName.ifBlank { retailer.name },
                    "phone" to retailer.phone,
                    "bankAccountId" to bankAccount.id,
                    "targetUpiId" to bankAccount.upiId,
                    "gatewayOrderId" to gatewayOrderId,
                    "checkoutUrl" to checkoutUrl.take(500),
                    "amount" to amount,
                    "status" to UpiPaymentStatus.INITIATED.wire,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markUpiPaymentSubmitted(workspaceId: String, paymentId: String, paid: Boolean): Result<Unit> {
        runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val payRef = workspaceDoc(workspaceId).collection("upi_payments").document(paymentId)
        return try {
            val nextStatus = if (paid) UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire else UpiPaymentStatus.REJECTED.wire
            payRef.update(
                mapOf(
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, payRef.path)
            Result.failure(e)
        }
    }

    suspend fun confirmOrRejectUpiPayment(
        workspaceId: String,
        payment: UpiPayment,
        confirm: Boolean,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val payRef = wsRef.collection("upi_payments").document(payment.id)
        return try {
            val batch = db.batch()
            if (confirm) {
                batch.update(
                    payRef,
                    mapOf(
                        "status" to UpiPaymentStatus.CONFIRMED.wire,
                        "confirmedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val adminTag = if (byAdmin) " [By Admin]" else ""
                val ledgerRef = wsRef.collection("ledger_entries").document()
                batch.set(
                    ledgerRef,
                    mapOf(
                        "userId" to uid,
                        "dealerId" to payment.dealerId,
                        "retailerId" to payment.retailerId,
                        "upiPaymentId" to payment.id,
                        "entryType" to LedgerEntryType.UPI_PAYMENT.wire,
                        "amount" to payment.amount,
                        "balanceEffect" to -payment.amount,
                        "note" to "UPI confirmed (${payment.targetUpiId})$adminTag".take(300),
                        "byAdmin" to byAdmin,
                        "deleted" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    payRef,
                    mapOf(
                        "status" to UpiPaymentStatus.REJECTED.wire,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: "Dealer").take(80),
                    "actorRole" to if (byAdmin) "admin" else "dealer",
                    "action" to if (confirm) "CONFIRM_UPI_PAYMENT" else "REJECT_UPI_PAYMENT",
                    "targetType" to "upi_payment",
                    "targetId" to payment.id,
                    "beforeSummary" to "status=${payment.status}",
                    "afterSummary" to "status=${if (confirm) "confirmed" else "rejected"},amount=${payment.amount}",
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, payRef.path)
            Result.failure(e)
        }
    }

    suspend fun postManualCashIn(
        workspaceId: String,
        dealerId: String,
        retailerId: String,
        amount: Double,
        note: String,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val ledgerRef = wsRef.collection("ledger_entries").document()
        return try {
            require(amount > 0.0) { "Cash In amount must be greater than zero" }
            val adminTag = if (byAdmin) " [By Admin]" else ""
            val cleanNote = (note.trim().ifBlank { "Manual cash collection" } + adminTag).take(300)
            val batch = db.batch()
            batch.set(
                ledgerRef,
                mapOf(
                    "userId" to uid,
                    "dealerId" to dealerId,
                    "retailerId" to retailerId,
                    "entryType" to LedgerEntryType.CASH_PAYMENT.wire,
                    "amount" to amount,
                    "balanceEffect" to -amount,
                    "note" to cleanNote,
                    "byAdmin" to byAdmin,
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: "Dealer").take(80),
                    "actorRole" to if (byAdmin) "admin" else "dealer",
                    "action" to "MANUAL_CASH_IN",
                    "targetType" to "retailer",
                    "targetId" to retailerId,
                    "beforeSummary" to "cash_payment",
                    "afterSummary" to "amount=$amount,note=$cleanNote".take(500),
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ledgerRef.path)
            Result.failure(e)
        }
    }

    suspend fun switchOrderLedgerMode(
        workspaceId: String,
        entry: LedgerEntry,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val ledgerRef = wsRef.collection("ledger_entries").document(entry.id)
        return try {
            val isCurrentlyCredit = entry.entryType == LedgerEntryType.CREDIT_ORDER.wire
            val nextType = if (isCurrentlyCredit) LedgerEntryType.CASH_ORDER else LedgerEntryType.CREDIT_ORDER
            val nextEffect = if (nextType == LedgerEntryType.CREDIT_ORDER) entry.amount else 0.0
            val nextMode = if (nextType == LedgerEntryType.CREDIT_ORDER) PaymentMode.CREDIT else PaymentMode.CASH
            val adminTag = if (byAdmin) " [By Admin]" else ""
            val updatedNote = ("Switched to ${nextMode.label}$adminTag").take(300)

            val batch = db.batch()
            batch.update(
                ledgerRef,
                mapOf(
                    "entryType" to nextType.wire,
                    "balanceEffect" to nextEffect,
                    "note" to updatedNote,
                    "byAdmin" to byAdmin,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!entry.orderId.isNullOrBlank()) {
                val orderRef = wsRef.collection("orders").document(entry.orderId)
                batch.update(
                    orderRef,
                    mapOf(
                        "paymentMode" to nextMode.wire,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: "Dealer").take(80),
                    "actorRole" to if (byAdmin) "admin" else "dealer",
                    "action" to "SWITCH_CASH_CREDIT",
                    "targetType" to "ledger_entry",
                    "targetId" to entry.id,
                    "beforeSummary" to "type=${entry.entryType},effect=${entry.balanceEffect}",
                    "afterSummary" to "type=${nextType.wire},effect=$nextEffect$adminTag",
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ledgerRef.path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteOrRestoreLedgerEntry(
        workspaceId: String,
        entry: LedgerEntry,
        restore: Boolean,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val ledgerRef = wsRef.collection("ledger_entries").document(entry.id)
        return try {
            val batch = db.batch()
            val updateMap = mutableMapOf<String, Any>(
                "deleted" to !restore,
                "byAdmin" to byAdmin,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!restore) {
                updateMap["deletedAt"] = FieldValue.serverTimestamp()
            } else {
                updateMap["deletedAt"] = FieldValue.delete()
            }
            batch.update(ledgerRef, updateMap)

            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: "Dealer").take(80),
                    "actorRole" to if (byAdmin) "admin" else "dealer",
                    "action" to if (restore) "RESTORE_LEDGER_ENTRY" else "SOFT_DELETE_LEDGER_ENTRY",
                    "targetType" to "ledger_entry",
                    "targetId" to entry.id,
                    "beforeSummary" to "deleted=${entry.deleted},effect=${entry.balanceEffect}",
                    "afterSummary" to "deleted=${!restore}",
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ledgerRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveCatalogItem(
        workspaceId: String,
        existingId: String?,
        dealerId: String,
        name: String,
        unit: String,
        livePrice: Double,
        stockQty: Long,
        stockStatus: StockStatus,
        active: Boolean,
        imageUrl: String?
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val col = workspaceDoc(workspaceId).collection("items")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            require(name.isNotBlank()) { "Item name required" }
            require(unit.isNotBlank()) { "Unit required" }
            require(livePrice >= 0.0) { "Price cannot be negative" }
            if (existingId.isNullOrBlank()) {
                val payload = mapOf(
                    "userId" to uid,
                    "dealerId" to dealerId,
                    "name" to name.trim().take(100),
                    "unit" to unit.trim().take(30),
                    "livePrice" to livePrice,
                    "stockQty" to stockQty.coerceAtLeast(0L),
                    "stockStatus" to stockStatus.wire,
                    "active" to active,
                    "imageUrl" to imageUrl?.takeIf { it.isNotBlank() }?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "dealerId" to dealerId,
                    "name" to name.trim().take(100),
                    "unit" to unit.trim().take(30),
                    "livePrice" to livePrice,
                    "stockQty" to stockQty.coerceAtLeast(0L),
                    "stockStatus" to stockStatus.wire,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!imageUrl.isNullOrBlank()) {
                    updateMap["imageUrl"] = imageUrl.take(500)
                }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCatalogItem(
        workspaceId: String,
        item: CatalogItem,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docRef = workspaceDoc(workspaceId).collection("items").document(item.id)
        return try {
            docRef.delete().await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Dealer",
                actorRole = if (byAdmin) "admin" else "dealer",
                action = "DELETE_CATALOG_ITEM",
                targetType = "item",
                targetId = item.id,
                beforeSummary = "name=${item.name},price=${item.livePrice}",
                afterSummary = "deleted",
                byAdmin = byAdmin
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordOfflineLifting(
        workspaceId: String,
        dealerId: String,
        retailer: PlatformAccount,
        item: CatalogItem,
        quantity: Long,
        unitPrice: Double,
        paymentMode: PaymentMode,
        note: String,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val liftRef = wsRef.collection("offline_liftings").document()
        return try {
            require(quantity > 0L) { "Quantity must be positive" }
            val total = quantity * unitPrice
            val adminTag = if (byAdmin) " [By Admin]" else ""
            val cleanNote = (note.trim().ifBlank { "Offline lifting: ${item.name} x $quantity" } + adminTag).take(240)
            val batch = db.batch()
            batch.set(
                liftRef,
                mapOf(
                    "userId" to uid,
                    "dealerId" to dealerId,
                    "retailerId" to retailer.id,
                    "retailerName" to retailer.shopName.ifBlank { retailer.name },
                    "itemId" to item.id,
                    "itemName" to item.name,
                    "unit" to item.unit,
                    "quantity" to quantity,
                    "unitPrice" to unitPrice,
                    "totalAmount" to total,
                    "paymentMode" to paymentMode.wire,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val entryType = if (paymentMode == PaymentMode.CREDIT) LedgerEntryType.CREDIT_ORDER else LedgerEntryType.CASH_ORDER
            val balanceEffect = if (paymentMode == PaymentMode.CREDIT) total else 0.0
            val ledgerRef = wsRef.collection("ledger_entries").document()
            batch.set(
                ledgerRef,
                mapOf(
                    "userId" to uid,
                    "dealerId" to dealerId,
                    "retailerId" to retailer.id,
                    "entryType" to entryType.wire,
                    "amount" to total,
                    "balanceEffect" to balanceEffect,
                    "note" to cleanNote,
                    "byAdmin" to byAdmin,
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, liftRef.path)
            Result.failure(e)
        }
    }

    suspend fun selectActiveBankAccount(
        workspaceId: String,
        dealerId: String,
        targetBankId: String,
        allDealerBanks: List<DealerBankAccount>,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val wsRef = workspaceDoc(workspaceId)
        val path = "workspaces/$workspaceId/bank_accounts/$targetBankId"
        return try {
            val batch = db.batch()
            allDealerBanks.filter { it.dealerId == dealerId }.forEach { bank ->
                val ref = wsRef.collection("bank_accounts").document(bank.id)
                batch.update(
                    ref,
                    mapOf(
                        "selected" to (bank.id == targetBankId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val auditRef = wsRef.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorName" to (auth.currentUser?.displayName ?: "Dealer").take(80),
                    "actorRole" to if (byAdmin) "admin" else "dealer",
                    "action" to "SWITCH_ACTIVE_UPI_BANK",
                    "targetType" to "bank_account",
                    "targetId" to targetBankId,
                    "beforeSummary" to "active_bank_changed",
                    "afterSummary" to "selected=$targetBankId",
                    "byAdmin" to byAdmin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBankAccount(
        workspaceId: String,
        existingId: String?,
        dealerId: String,
        label: String,
        upiId: String,
        dailyLimit: Double,
        active: Boolean,
        selected: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val col = workspaceDoc(workspaceId).collection("bank_accounts")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            require(label.isNotBlank()) { "Bank label required" }
            require(upiId.contains("@")) { "Valid UPI ID required (e.g. name@bank)" }
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "dealerId" to dealerId,
                        "label" to label.trim().take(80),
                        "upiId" to upiId.trim().take(100),
                        "dailyLimit" to dailyLimit.coerceAtLeast(0.0),
                        "selected" to selected,
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "dealerId" to dealerId,
                        "label" to label.trim().take(80),
                        "upiId" to upiId.trim().take(100),
                        "dailyLimit" to dailyLimit.coerceAtLeast(0.0),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteBankAccount(
        workspaceId: String,
        bank: DealerBankAccount,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docRef = workspaceDoc(workspaceId).collection("bank_accounts").document(bank.id)
        return try {
            docRef.delete().await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = if (byAdmin) "admin" else "dealer",
                action = "DELETE_UPI_BANK",
                targetType = "bank_account",
                targetId = bank.id,
                beforeSummary = "label=${bank.label},upi=${bank.upiId}",
                afterSummary = "deleted",
                byAdmin = byAdmin
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleDealerRanking(
        workspaceId: String,
        dealerAccountId: String,
        enabled: Boolean,
        byAdmin: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docRef = workspaceDoc(workspaceId).collection("accounts").document(dealerAccountId)
        return try {
            docRef.update(
                mapOf(
                    "rankingEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Dealer",
                actorRole = if (byAdmin) "admin" else "dealer",
                action = "TOGGLE_RANKING",
                targetType = "account",
                targetId = dealerAccountId,
                beforeSummary = "ranking=${!enabled}",
                afterSummary = "ranking=$enabled",
                byAdmin = byAdmin
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createOrRegisterAccount(
        workspaceId: String,
        name: String,
        shopName: String,
        phone: String,
        email: String,
        password: String,
        role: UserRole,
        dealerCode: String?,
        dealerId: String?,
        creditLimit: Double,
        licenseDetails: String?,
        address: String?,
        approvalStatus: ApprovalStatus
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val accountsCol = workspaceDoc(workspaceId).collection("accounts")
        val docRef = accountsCol.document()
        return try {
            val cleanEmail = email.trim().lowercase(Locale.US)
            require(name.isNotBlank()) { "Name required" }
            require(shopName.isNotBlank()) { "Shop name required" }
            require(phone.length >= 3) { "Valid phone required" }
            require(cleanEmail.contains("@")) { "Valid email address required" }
            require(password.length >= 4) { "Password must be at least 4 characters" }
            require(role != UserRole.ADMIN && !cleanEmail.equals(AppConfig.ADMIN_EMAIL, ignoreCase = true)) {
                "Only the primary Admin account can use ${AppConfig.ADMIN_EMAIL}"
            }

            val dupSnap = accountsCol.whereEqualTo("email", cleanEmail).get().await()
            require(dupSnap.isEmpty) { "An account with email $cleanEmail already exists." }

            val payload = mapOf(
                "userId" to uid,
                "name" to name.trim().take(80),
                "shopName" to shopName.trim().take(100),
                "phone" to phone.trim().take(25),
                "email" to cleanEmail.take(120),
                "role" to role.wire,
                "dealerCode" to dealerCode?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "dealerId" to dealerId?.trim()?.takeIf { it.isNotEmpty() }?.take(128),
                "approvalStatus" to approvalStatus.wire,
                "creditLimit" to creditLimit.coerceAtLeast(0.0),
                "rankingEnabled" to true,
                "banned" to false,
                "licenseDetails" to licenseDetails?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "address" to address?.trim()?.takeIf { it.isNotEmpty() }?.take(240),
                "passwordHash" to PasswordHasher.hash(password),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Platform User",
                actorRole = if (approvalStatus == ApprovalStatus.APPROVED) "admin" else "retailer",
                action = "CREATE_ACCOUNT_${role.wire.uppercase(Locale.US)}",
                targetType = "account",
                targetId = docRef.id,
                beforeSummary = "new",
                afterSummary = "email=$cleanEmail,shop=${shopName.trim()},status=${approvalStatus.wire}",
                byAdmin = approvalStatus == ApprovalStatus.APPROVED
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(workspaceId: String, account: PlatformAccount): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docRef = workspaceDoc(workspaceId).collection("accounts").document(account.id)
        return try {
            require(account.role != UserRole.ADMIN.wire && account.id != "admin_owner") {
                "Primary Admin account cannot be deleted"
            }
            docRef.delete().await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = "admin",
                action = "DELETE_ACCOUNT",
                targetType = "account",
                targetId = account.id,
                beforeSummary = "name=${account.name},role=${account.role},email=${account.email}",
                afterSummary = "deleted",
                byAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun changeAccountPassword(
        workspaceId: String,
        account: PlatformAccount,
        currentPassword: String?,
        newPassword: String,
        adminOverride: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docRef = workspaceDoc(workspaceId).collection("accounts").document(account.id)
        return try {
            require(newPassword.length >= 4) { "New password must be at least 4 characters" }
            if (!adminOverride) {
                require(PasswordHasher.matches(currentPassword.orEmpty(), account.passwordHash)) {
                    "Current password does not match"
                }
            }
            docRef.update(
                mapOf(
                    "passwordHash" to PasswordHasher.hash(newPassword),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = account.name,
                actorRole = account.role,
                action = if (adminOverride) "ADMIN_RESET_PASSWORD" else "CHANGE_PASSWORD",
                targetType = "account",
                targetId = account.id,
                beforeSummary = "email=${account.email}",
                afterSummary = "password_updated",
                byAdmin = adminOverride
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateAccountGovernance(
        workspaceId: String,
        account: PlatformAccount,
        approvalStatus: ApprovalStatus? = null,
        creditLimit: Double? = null,
        banned: Boolean? = null,
        clearDeviceLock: Boolean = false
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docRef = workspaceDoc(workspaceId).collection("accounts").document(account.id)
        return try {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            approvalStatus?.let { updates["approvalStatus"] = it.wire }
            creditLimit?.let { updates["creditLimit"] = it.coerceAtLeast(0.0) }
            banned?.let { updates["banned"] = it }
            if (clearDeviceLock) {
                updates["lockedDeviceId"] = FieldValue.delete()
            }
            docRef.update(updates).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = "admin",
                action = "UPDATE_ACCOUNT_GOVERNANCE",
                targetType = "account",
                targetId = account.id,
                beforeSummary = "status=${account.approvalStatus},limit=${account.creditLimit},banned=${account.banned}",
                afterSummary = "status=${approvalStatus?.wire ?: account.approvalStatus},limit=${creditLimit ?: account.creditLimit},banned=${banned ?: account.banned}",
                byAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateAccountProfile(
        workspaceId: String,
        account: PlatformAccount,
        name: String,
        shopName: String,
        phone: String,
        email: String,
        role: UserRole,
        dealerCode: String?,
        dealerId: String?,
        creditLimit: Double,
        licenseDetails: String?,
        address: String?
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val accountsCol = workspaceDoc(workspaceId).collection("accounts")
        val docRef = accountsCol.document(account.id)
        return try {
            val cleanEmail = email.trim().lowercase(Locale.US)
            require(name.isNotBlank()) { "Name required" }
            require(shopName.isNotBlank()) { "Shop name required" }
            require(phone.length >= 3) { "Valid phone required" }
            require(cleanEmail.contains("@")) { "Valid email address required" }
            require(account.role != UserRole.ADMIN.wire && role != UserRole.ADMIN && !cleanEmail.equals(AppConfig.ADMIN_EMAIL, ignoreCase = true)) {
                "Primary Admin account email and role cannot be reassigned."
            }
            if (!cleanEmail.equals(account.email, ignoreCase = true)) {
                val dupSnap = accountsCol.whereEqualTo("email", cleanEmail).get().await()
                require(dupSnap.documents.none { it.id != account.id }) {
                    "Another account already uses email $cleanEmail."
                }
            }

            val updates = mutableMapOf<String, Any>(
                "name" to name.trim().take(80),
                "shopName" to shopName.trim().take(100),
                "phone" to phone.trim().take(25),
                "email" to cleanEmail.take(120),
                "role" to role.wire,
                "creditLimit" to creditLimit.coerceAtLeast(0.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanDealerCode = dealerCode?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            if (cleanDealerCode != null && role == UserRole.DEALER) {
                updates["dealerCode"] = cleanDealerCode
            } else {
                updates["dealerCode"] = FieldValue.delete()
            }
            val cleanDealerId = dealerId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
            if (cleanDealerId != null && role == UserRole.RETAILER) {
                updates["dealerId"] = cleanDealerId
            } else {
                updates["dealerId"] = FieldValue.delete()
            }
            val cleanLicense = licenseDetails?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
            if (cleanLicense != null) updates["licenseDetails"] = cleanLicense else updates["licenseDetails"] = FieldValue.delete()
            val cleanAddress = address?.trim()?.takeIf { it.isNotEmpty() }?.take(240)
            if (cleanAddress != null) updates["address"] = cleanAddress else updates["address"] = FieldValue.delete()

            docRef.update(updates).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = "admin",
                action = "UPDATE_ACCOUNT_PROFILE",
                targetType = "account",
                targetId = account.id,
                beforeSummary = "name=${account.name},email=${account.email},role=${account.role},limit=${account.creditLimit}",
                afterSummary = "name=${name.trim()},email=$cleanEmail,role=${role.wire},limit=$creditLimit",
                byAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun setFeatureFlag(
        workspaceId: String,
        scope: String,
        targetId: String,
        moduleKey: String,
        state: FeatureState
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val safeTarget = targetId.ifBlank { "global" }
        val flagId = "${scope}_${safeTarget}_${moduleKey}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val docRef = workspaceDoc(workspaceId).collection("feature_flags").document(flagId)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "state" to state.wire,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "scope" to scope,
                        "targetId" to safeTarget,
                        "moduleKey" to moduleKey,
                        "state" to state.wire,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = "admin",
                action = "SET_FEATURE_FLAG",
                targetType = "feature_flag",
                targetId = flagId,
                beforeSummary = "module=$moduleKey",
                afterSummary = "scope=$scope,target=$safeTarget,state=${state.wire}",
                byAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSystemAndAdsControls(
        workspaceId: String,
        bannerTitle: String,
        bannerImageUrl: String,
        textAdLine: String,
        minApkVersion: String,
        emergencyUpiPause: Boolean,
        apiBaseUrl: String,
        paymentGatewayUrl: String
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "workspaces/$workspaceId"
        return try {
            workspaceDoc(workspaceId).update(
                mapOf(
                    "bannerTitle" to bannerTitle.trim().take(140),
                    "bannerImageUrl" to bannerImageUrl.trim().take(500),
                    "textAdLine" to textAdLine.trim().take(240),
                    "minApkVersion" to minApkVersion.trim().ifBlank { "1.0.0" }.take(30),
                    "emergencyUpiPause" to emergencyUpiPause,
                    "apiBaseUrl" to apiBaseUrl.trim().ifBlank { AppConfig.DEFAULT_API_BASE_URL }.take(300),
                    "paymentGatewayUrl" to paymentGatewayUrl.trim().ifBlank { AppConfig.DEFAULT_PAYMENT_GATEWAY_URL }.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(
                workspaceId = workspaceId,
                uid = uid,
                actorName = auth.currentUser?.displayName ?: "Admin",
                actorRole = "admin",
                action = "UPDATE_SYSTEM_CONTROLS",
                targetType = "workspace",
                targetId = workspaceId,
                beforeSummary = "system_controls_updated",
                afterSummary = "emergencyUpiPause=$emergencyUpiPause,banner=${bannerTitle.take(40)}",
                byAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun appendAuditLog(
        workspaceId: String,
        uid: String,
        actorName: String,
        actorRole: String,
        action: String,
        targetType: String,
        targetId: String,
        beforeSummary: String,
        afterSummary: String,
        byAdmin: Boolean
    ) {
        workspaceDoc(workspaceId).collection("audit_logs").document().set(
            mapOf(
                "userId" to uid,
                "actorName" to actorName.take(80),
                "actorRole" to actorRole.take(30),
                "action" to action.take(80),
                "targetType" to targetType.take(60),
                "targetId" to targetId.take(128),
                "beforeSummary" to beforeSummary.take(500),
                "afterSummary" to afterSummary.take(500),
                "byAdmin" to byAdmin,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }
}
