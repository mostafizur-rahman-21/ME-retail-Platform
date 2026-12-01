package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AppConfig
import com.example.core.PasswordHasher
import com.example.core.RuntimeEndpoints
import com.example.core.UpiGatewayClient
import com.example.data.GeneratedPromoAsset
import com.example.data.MePlatformRepository
import com.example.data.PromoAspectRatio
import com.example.data.PromoImageRepository
import com.example.data.PromoImageSize
import com.example.model.ApprovalStatus
import com.example.model.AuditLog
import com.example.model.CatalogItem
import com.example.model.DealerBankAccount
import com.example.model.FeatureFlag
import com.example.model.FeatureState
import com.example.model.KhataCalculator
import com.example.model.LedgerEntry
import com.example.model.OfflineLifting
import com.example.model.OrderLineItem
import com.example.model.OrderStatus
import com.example.model.PaymentMode
import com.example.model.PlatformAccount
import com.example.model.PlatformModules
import com.example.model.PurchasedItemAggregate
import com.example.model.RetailerKhataSummary
import com.example.model.RetailerRankEntry
import com.example.model.StockStatus
import com.example.model.UpiPayment
import com.example.model.UpiPaymentStatus
import com.example.model.UserRole
import com.example.model.UserWorkspace
import com.example.model.WholesaleOrder
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "MePlatformVM"

data class DashboardSnapshot(
    val workspaceId: String,
    val workspace: UserWorkspace,
    val effectiveRole: UserRole,
    val effectiveAccount: PlatformAccount?,
    val isImpersonating: Boolean,
    val impersonatedAccount: PlatformAccount?,
    val accounts: List<PlatformAccount>,
    val dealers: List<PlatformAccount>,
    val retailers: List<PlatformAccount>,
    val pendingRetailers: List<PlatformAccount>,
    val bankAccounts: List<DealerBankAccount>,
    val activeDealerBank: DealerBankAccount?,
    val items: List<CatalogItem>,
    val orders: List<WholesaleOrder>,
    val upiPayments: List<UpiPayment>,
    val ledgerEntries: List<LedgerEntry>,
    val offlineLiftings: List<OfflineLifting>,
    val featureFlags: List<FeatureFlag>,
    val auditLogs: List<AuditLog>,
    val retailerSummary: RetailerKhataSummary,
    val networkTotalDue: Double,
    val pendingApprovalCount: Int,
    val pendingUpiCount: Int,
    val resolvedFlags: Map<String, FeatureState>,
    val purchasedItems: List<PurchasedItemAggregate>,
    val leaderboard: List<RetailerRankEntry>,
    val dealerRankingEnabled: Boolean,
    val runtimeEndpoints: RuntimeEndpoints
)

sealed interface MePlatformUiState {
    data object Loading : MePlatformUiState
    data class Success(val data: DashboardSnapshot) : MePlatformUiState
    data class Error(val message: String) : MePlatformUiState
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val asset: GeneratedPromoAsset) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

data class PendingCheckoutPrompt(
    val paymentId: String,
    val amount: Double,
    val targetUpiId: String,
    val merchantName: String,
    val checkoutUrl: String,
    val upiIntentUri: String,
    val statusNote: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class MePlatformViewModel(
    private val repository: MePlatformRepository,
    private val promoImageRepository: PromoImageRepository,
    private val appContext: Context,
    private val currentUserId: String
) : ViewModel() {

    private val _readyWorkspaceId = MutableStateFlow<String?>(null)
    private val _initError = MutableStateFlow<String?>(null)
    private val _retryTrigger = MutableStateFlow(0)

    private val _loggedInPlatformAccountId = MutableStateFlow<String?>(null)
    val loggedInPlatformAccountId: StateFlow<String?> = _loggedInPlatformAccountId.asStateFlow()

    private val _impersonatingAccountId = MutableStateFlow<String?>(null)

    private val _platformLoginError = MutableStateFlow<String?>(null)
    val platformLoginError: StateFlow<String?> = _platformLoginError.asStateFlow()

    private val _creditPopupDismissedForSession = MutableStateFlow(false)
    val creditPopupDismissedForSession: StateFlow<Boolean> = _creditPopupDismissedForSession.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingCheckoutPrompt = MutableStateFlow<PendingCheckoutPrompt?>(null)
    val pendingCheckoutPrompt: StateFlow<PendingCheckoutPrompt?> = _pendingCheckoutPrompt.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                AppConfig.observeWorkspaceConfig(appContext),
                _retryTrigger
            ) { config, _ -> config }
                .collectLatest { (wsId, joinCode) ->
                    _readyWorkspaceId.value = null
                    _initError.value = null
                    val user = Firebase.auth.currentUser
                    repository.ensureWorkspaceInitialized(
                        workspaceId = wsId,
                        joinCode = joinCode,
                        displayName = user?.displayName ?: "ME Owner"
                    ).onSuccess {
                        _readyWorkspaceId.value = wsId
                    }.onFailure { err ->
                        val msg = err.localizedMessage ?: "Failed to connect shared workspace '$wsId'"
                        _initError.value = msg
                        _snackbarMessage.value = msg
                    }
                }
        }
    }

    private val firestoreStream = _readyWorkspaceId.flatMapLatest { wsId ->
        if (wsId.isNullOrBlank()) {
            flowOf(null)
        } else {
            val coreFlow = combine(
                repository.observeWorkspace(wsId),
                repository.observeAccounts(wsId),
                repository.observeBankAccounts(wsId),
                repository.observeItems(wsId),
                repository.observeOrders(wsId)
            ) { ws, accounts, banks, items, orders ->
                CoreBundle(wsId, ws, accounts, banks, items, orders)
            }
            val ledgerFlow = combine(
                repository.observeUpiPayments(wsId),
                repository.observeLedgerEntries(wsId),
                repository.observeOfflineLiftings(wsId),
                repository.observeFeatureFlags(wsId),
                repository.observeAuditLogs(wsId)
            ) { payments, ledger, liftings, flags, logs ->
                LedgerBundle(payments, ledger, liftings, flags, logs)
            }
            combine(coreFlow, ledgerFlow) { core, led -> core to led }
        }
    }

    val uiState: StateFlow<MePlatformUiState> = combine(
        firestoreStream,
        _initError,
        _loggedInPlatformAccountId,
        _impersonatingAccountId,
        AppConfig.observeEndpoints(appContext)
    ) { streamPair, initErr, loggedInId, impersonateId, endpoints ->
        if (initErr != null) {
            return@combine MePlatformUiState.Error(initErr)
        }
        if (streamPair == null) {
            return@combine MePlatformUiState.Loading
        }
        val (core, led) = streamPair
        val workspace = core.workspace ?: return@combine MePlatformUiState.Loading

        val accounts = core.accounts.sortedBy { it.name }
        val dealers = accounts.filter { it.role == UserRole.DEALER.wire }
        val retailers = accounts.filter { it.role == UserRole.RETAILER.wire }
        val pendingRetailers = retailers.filter { it.approvalStatus == ApprovalStatus.PENDING.wire }

        val loggedInAccount = loggedInId?.let { id -> accounts.firstOrNull { it.id == id } }
        val impersonated = if (loggedInAccount?.role == UserRole.ADMIN.wire && !impersonateId.isNullOrBlank()) {
            accounts.firstOrNull { it.id == impersonateId }
        } else {
            null
        }
        val isImpersonating = impersonated != null
        val effectiveAccount = impersonated ?: loggedInAccount
        val effectiveRole = effectiveAccount?.let { UserRole.fromWire(it.role) } ?: UserRole.RETAILER

        val activeDealerId = when (effectiveRole) {
            UserRole.DEALER -> effectiveAccount?.id ?: dealers.firstOrNull()?.id ?: "dealer_1"
            UserRole.RETAILER -> effectiveAccount?.dealerId ?: dealers.firstOrNull()?.id ?: "dealer_1"
            UserRole.ADMIN -> dealers.firstOrNull()?.id ?: "dealer_1"
        }

        val activeDealerAccount = dealers.firstOrNull { it.id == activeDealerId }
        val dealerBanks = core.banks.filter { it.dealerId == activeDealerId && it.active }
        val activeDealerBank = dealerBanks.firstOrNull { it.selected }
            ?: dealerBanks.firstOrNull()
            ?: core.banks.firstOrNull { it.selected && it.active }
            ?: core.banks.firstOrNull { it.active }

        val targetRetailerForSummary = if (effectiveRole == UserRole.RETAILER) effectiveAccount else null
        val retailerSummary = KhataCalculator.calculateRetailerSummary(
            retailer = targetRetailerForSummary,
            entries = led.ledger,
            upiPayments = led.payments
        )

        val networkTotalDue = KhataCalculator.calculateBalanceDue(led.ledger, retailerId = null).coerceAtLeast(0.0)
        val pendingUpiCount = led.payments.count {
            it.status == UpiPaymentStatus.PENDING_DEALER_CONFIRM.wire || it.status == UpiPaymentStatus.INITIATED.wire
        }

        val targetRetailerId = if (effectiveRole == UserRole.RETAILER) effectiveAccount?.id else null
        val resolvedFlags = PlatformModules.allModules.associate { (moduleKey, _) ->
            moduleKey to KhataCalculator.resolveFeatureState(
                moduleKey = moduleKey,
                flags = led.flags,
                dealerId = activeDealerId,
                retailerId = targetRetailerId
            )
        }

        val purchasedItems = KhataCalculator.aggregatePurchasedItems(
            orders = core.orders,
            liftings = led.liftings,
            retailerId = targetRetailerId
        )
        val leaderboard = KhataCalculator.calculateLeaderboard(
            accounts = accounts,
            orders = core.orders,
            liftings = led.liftings
        )

        MePlatformUiState.Success(
            DashboardSnapshot(
                workspaceId = core.workspaceId,
                workspace = workspace,
                effectiveRole = effectiveRole,
                effectiveAccount = effectiveAccount,
                isImpersonating = isImpersonating,
                impersonatedAccount = impersonated,
                accounts = accounts,
                dealers = dealers,
                retailers = retailers,
                pendingRetailers = pendingRetailers,
                bankAccounts = core.banks,
                activeDealerBank = activeDealerBank,
                items = core.items.sortedBy { it.name },
                orders = core.orders.sortedByDescending { it.createdAt?.seconds ?: 0L },
                upiPayments = led.payments.sortedByDescending { it.createdAt?.seconds ?: 0L },
                ledgerEntries = led.ledger.sortedByDescending { it.createdAt?.seconds ?: 0L },
                offlineLiftings = led.liftings.sortedByDescending { it.createdAt?.seconds ?: 0L },
                featureFlags = led.flags,
                auditLogs = led.logs.sortedByDescending { it.createdAt?.seconds ?: 0L },
                retailerSummary = retailerSummary,
                networkTotalDue = networkTotalDue,
                pendingApprovalCount = pendingRetailers.size,
                pendingUpiCount = pendingUpiCount,
                resolvedFlags = resolvedFlags,
                purchasedItems = purchasedItems,
                leaderboard = leaderboard,
                dealerRankingEnabled = activeDealerAccount?.rankingEnabled ?: true,
                runtimeEndpoints = endpoints
            )
        )
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing workspace state", rootError)
            emit(MePlatformUiState.Error(rootError.localizedMessage ?: "Failed to load ME Platform data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = MePlatformUiState.Loading
        )

    private fun activeWorkspaceId(): String =
        _readyWorkspaceId.value ?: AppConfig.DEFAULT_WORKSPACE_ID

    fun switchWorkspace(workspaceId: String, joinCode: String) {
        viewModelScope.launch {
            _loggedInPlatformAccountId.value = null
            _impersonatingAccountId.value = null
            _platformLoginError.value = null
            AppConfig.saveWorkspaceConfig(appContext, workspaceId, joinCode)
            _snackbarMessage.value = "Connecting to workspace '$workspaceId'..."
        }
    }

    fun retryWorkspaceConnection() {
        _retryTrigger.value += 1
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissCreditLimitPopup() {
        _creditPopupDismissedForSession.value = true
    }

    fun resetCreditPopupCheck() {
        _creditPopupDismissedForSession.value = false
    }

    fun clearPlatformLoginError() {
        _platformLoginError.value = null
    }

    fun loginPlatformAccount(email: String, password: String) {
        val currentState = uiState.value as? MePlatformUiState.Success ?: return
        val accounts = currentState.data.accounts
        val cleanEmail = email.trim().lowercase(Locale.US)

        if (cleanEmail.isBlank() || password.isBlank()) {
            _platformLoginError.value = "Please enter both email and password."
            return
        }

        if (cleanEmail == AppConfig.ADMIN_EMAIL) {
            val adminAcc = accounts.firstOrNull {
                it.role == UserRole.ADMIN.wire && it.email.equals(AppConfig.ADMIN_EMAIL, ignoreCase = true)
            }
            val validAdminPassword = if (adminAcc != null) {
                PasswordHasher.matches(password, adminAcc.passwordHash)
            } else {
                false
            }
            if (!validAdminPassword || adminAcc == null) {
                _platformLoginError.value = "Invalid Admin password for ${AppConfig.ADMIN_EMAIL}."
                return
            }
            _platformLoginError.value = null
            _impersonatingAccountId.value = null
            _loggedInPlatformAccountId.value = adminAcc.id
            _creditPopupDismissedForSession.value = false
            return
        }

        val matched = accounts.firstOrNull {
            it.role != UserRole.ADMIN.wire && it.email.equals(cleanEmail, ignoreCase = true)
        }
        if (matched == null) {
            _platformLoginError.value = "No Retailer or Dealer account found for $cleanEmail."
            return
        }
        if (matched.banned) {
            _platformLoginError.value = "This account is banned. Contact Admin."
            return
        }
        val status = ApprovalStatus.fromWire(matched.approvalStatus)
        if (status != ApprovalStatus.APPROVED) {
            _platformLoginError.value = "Account status is ${status.label}. Admin approval is required."
            return
        }
        if (!PasswordHasher.matches(password, matched.passwordHash)) {
            _platformLoginError.value = "Incorrect password for ${matched.email}."
            return
        }

        _platformLoginError.value = null
        _impersonatingAccountId.value = null
        _loggedInPlatformAccountId.value = matched.id
        _creditPopupDismissedForSession.value = false
    }

    fun logoutPlatformAccount() {
        _impersonatingAccountId.value = null
        _loggedInPlatformAccountId.value = null
        _platformLoginError.value = null
        _creditPopupDismissedForSession.value = false
    }

    fun forceLockOutAccount(reason: String) {
        if (_loggedInPlatformAccountId.value != null) {
            _impersonatingAccountId.value = null
            _loggedInPlatformAccountId.value = null
            _creditPopupDismissedForSession.value = false
            _platformLoginError.value = reason
            _snackbarMessage.value = reason
        }
    }

    fun changeOwnPassword(
        account: PlatformAccount,
        currentPassword: String,
        newPassword: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            repository.changeAccountPassword(
                workspaceId = activeWorkspaceId(),
                account = account,
                currentPassword = currentPassword,
                newPassword = newPassword,
                adminOverride = false
            ).onSuccess {
                _snackbarMessage.value = "Password updated successfully for ${account.email}"
                onSuccess()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update password"
            }
        }
    }

    fun adminResetPassword(account: PlatformAccount, newPassword: String) {
        viewModelScope.launch {
            repository.changeAccountPassword(
                workspaceId = activeWorkspaceId(),
                account = account,
                currentPassword = null,
                newPassword = newPassword,
                adminOverride = true
            ).onSuccess {
                _snackbarMessage.value = "Password reset for ${account.name} (${account.email})"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to reset password"
            }
        }
    }

    fun deletePlatformAccount(account: PlatformAccount) {
        viewModelScope.launch {
            if (_loggedInPlatformAccountId.value == account.id) {
                _loggedInPlatformAccountId.value = null
            }
            if (_impersonatingAccountId.value == account.id) {
                _impersonatingAccountId.value = null
            }
            repository.deleteAccount(activeWorkspaceId(), account)
                .onSuccess {
                    _snackbarMessage.value = "Deleted ${account.name} (${UserRole.fromWire(account.role).label})"
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Failed to delete user"
                }
        }
    }

    fun startViewAs(account: PlatformAccount) {
        _creditPopupDismissedForSession.value = false
        _impersonatingAccountId.value = account.id
        _snackbarMessage.value = "ADMIN MODE: Viewing as ${account.name}"
        viewModelScope.launch {
            repository.logViewAsAction(activeWorkspaceId(), account)
        }
    }

    fun stopViewAs() {
        _impersonatingAccountId.value = null
        _creditPopupDismissedForSession.value = false
        _snackbarMessage.value = "Restored ME Admin Owner session"
    }

    fun submitRetailerOrder(
        dealerId: String,
        retailer: PlatformAccount,
        cartLines: List<OrderLineItem>,
        currentBalanceDue: Double,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitRetailerOrder(activeWorkspaceId(), dealerId, retailer, cartLines, currentBalanceDue)
                .onSuccess { orderNumber ->
                    _snackbarMessage.value = "Order $orderNumber submitted to Dealer"
                    onSuccess(orderNumber)
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Order failed" }
            _isBusy.value = false
        }
    }

    fun initiateUpiGatewayCheckout(
        snapshot: DashboardSnapshot,
        amount: Double,
        onCheckoutReady: (String) -> Unit
    ) {
        val retailer = snapshot.effectiveAccount ?: return
        val bank = snapshot.activeDealerBank
        if (snapshot.workspace.emergencyUpiPause) {
            _snackbarMessage.value = "Emergency Global UPI Pause is active. Contact Admin."
            return
        }
        if (bank == null) {
            _snackbarMessage.value = "No active receiving UPI bank account configured."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val orderRef = "GW-${System.currentTimeMillis().toString().takeLast(6)}"
            val dealerAcc = snapshot.dealers.firstOrNull { it.id == bank.dealerId }
            val merchantName = dealerAcc?.shopName?.ifBlank { bank.label } ?: bank.label
            val gatewayResp = UpiGatewayClient.createCheckoutOrder(
                gatewayBaseUrl = snapshot.runtimeEndpoints.paymentGatewayUrl,
                targetUpiId = bank.upiId,
                merchantName = merchantName,
                amount = amount,
                retailerName = retailer.name,
                phone = retailer.phone,
                orderRef = orderRef
            )
            repository.createUpiPayment(
                workspaceId = snapshot.workspaceId,
                dealerId = bank.dealerId,
                retailer = retailer,
                bankAccount = bank,
                gatewayOrderId = gatewayResp.gatewayOrderId,
                checkoutUrl = gatewayResp.checkoutUrl,
                amount = amount
            ).onSuccess { paymentId ->
                _pendingCheckoutPrompt.value = PendingCheckoutPrompt(
                    paymentId = paymentId,
                    amount = amount,
                    targetUpiId = bank.upiId,
                    merchantName = merchantName,
                    checkoutUrl = gatewayResp.checkoutUrl,
                    upiIntentUri = gatewayResp.upiIntentUri,
                    statusNote = gatewayResp.statusNote
                )
                onCheckoutReady(gatewayResp.checkoutUrl)
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to initiate UPI checkout"
            }
            _isBusy.value = false
        }
    }

    fun resolvePendingCheckout(paid: Boolean) {
        val prompt = _pendingCheckoutPrompt.value ?: return
        viewModelScope.launch {
            repository.markUpiPaymentSubmitted(activeWorkspaceId(), prompt.paymentId, paid)
                .onSuccess {
                    _snackbarMessage.value = if (paid) {
                        "Payment marked Pending Verification by Dealer"
                    } else {
                        "UPI payment cancelled"
                    }
                    _pendingCheckoutPrompt.value = null
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun confirmOrRejectUpiPayment(payment: UpiPayment, confirm: Boolean, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.confirmOrRejectUpiPayment(activeWorkspaceId(), payment, confirm, byAdmin)
                .onSuccess {
                    _snackbarMessage.value = if (confirm) {
                        "UPI payment credited to retailer Khata"
                    } else {
                        "UPI payment marked rejected"
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun postManualCashIn(dealerId: String, retailerId: String, amount: Double, note: String, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.postManualCashIn(activeWorkspaceId(), dealerId, retailerId, amount, note, byAdmin)
                .onSuccess { _snackbarMessage.value = "Cash In recorded in Khata ledger" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun acceptOrderWithNegotiation(
        order: WholesaleOrder,
        negotiatedLines: List<OrderLineItem>,
        paymentMode: PaymentMode,
        dealerNote: String,
        byAdmin: Boolean
    ) {
        viewModelScope.launch {
            repository.acceptOrderWithNegotiation(activeWorkspaceId(), order, negotiatedLines, paymentMode, dealerNote, byAdmin)
                .onSuccess { _snackbarMessage.value = "Order ${order.orderNumber} accepted as ${paymentMode.label}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun updateOrderStatus(order: WholesaleOrder, status: OrderStatus, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.updateOrderStatus(activeWorkspaceId(), order, status, byAdmin)
                .onSuccess { _snackbarMessage.value = "Order ${order.orderNumber} updated to ${status.label}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteOrder(order: WholesaleOrder, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.deleteOrderWithLedgerReversal(
                workspaceId = activeWorkspaceId(),
                order = order,
                byAdmin = byAdmin,
                actorRole = if (byAdmin) "admin" else "dealer"
            )
                .onSuccess {
                    _snackbarMessage.value = "Deleted order ${order.orderNumber} & reversed any linked Khata entry"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete order" }
        }
    }

    fun cancelOwnPendingOrder(order: WholesaleOrder) {
        if (order.status != OrderStatus.REQUESTED.wire) {
            _snackbarMessage.value = "Only pending orders can be cancelled. Contact your dealer."
            return
        }
        viewModelScope.launch {
            repository.deleteOrderWithLedgerReversal(
                workspaceId = activeWorkspaceId(),
                order = order,
                byAdmin = false,
                actorRole = "retailer"
            )
                .onSuccess { _snackbarMessage.value = "Cancelled pending order ${order.orderNumber}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to cancel order" }
        }
    }

    fun switchLedgerMode(entry: LedgerEntry, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.switchOrderLedgerMode(activeWorkspaceId(), entry, byAdmin)
                .onSuccess { _snackbarMessage.value = "Ledger billing mode switched & balance recalculated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun softDeleteOrRestoreLedger(entry: LedgerEntry, restore: Boolean, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.softDeleteOrRestoreLedgerEntry(activeWorkspaceId(), entry, restore, byAdmin)
                .onSuccess {
                    _snackbarMessage.value = if (restore) "Ledger entry restored" else "Ledger entry soft-deleted"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun saveCatalogItem(
        existingId: String?,
        dealerId: String,
        name: String,
        unit: String,
        livePrice: Double,
        stockQty: Long,
        stockStatus: StockStatus,
        active: Boolean,
        imageUrl: String?
    ) {
        viewModelScope.launch {
            repository.saveCatalogItem(activeWorkspaceId(), existingId, dealerId, name, unit, livePrice, stockQty, stockStatus, active, imageUrl)
                .onSuccess { _snackbarMessage.value = "Catalog item saved" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteCatalogItem(item: CatalogItem, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.deleteCatalogItem(activeWorkspaceId(), item, byAdmin)
                .onSuccess { _snackbarMessage.value = "Removed '${item.name}' from catalog" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete item" }
        }
    }

    fun recordOfflineLifting(
        dealerId: String,
        retailer: PlatformAccount,
        item: CatalogItem,
        quantity: Long,
        unitPrice: Double,
        paymentMode: PaymentMode,
        note: String,
        byAdmin: Boolean
    ) {
        viewModelScope.launch {
            repository.recordOfflineLifting(activeWorkspaceId(), dealerId, retailer, item, quantity, unitPrice, paymentMode, note, byAdmin)
                .onSuccess { _snackbarMessage.value = "Offline lifting recorded to Khata" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun selectActiveBankAccount(dealerId: String, bankId: String, allBanks: List<DealerBankAccount>, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.selectActiveBankAccount(activeWorkspaceId(), dealerId, bankId, allBanks, byAdmin)
                .onSuccess { _snackbarMessage.value = "Active receiving UPI bank switched" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun saveBankAccount(
        existingId: String?,
        dealerId: String,
        label: String,
        upiId: String,
        dailyLimit: Double,
        active: Boolean,
        selected: Boolean
    ) {
        viewModelScope.launch {
            repository.saveBankAccount(activeWorkspaceId(), existingId, dealerId, label, upiId, dailyLimit, active, selected)
                .onSuccess { _snackbarMessage.value = "UPI bank account saved" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteBankAccount(bank: DealerBankAccount, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.deleteBankAccount(activeWorkspaceId(), bank, byAdmin)
                .onSuccess { _snackbarMessage.value = "Removed UPI bank '${bank.label}'" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete bank" }
        }
    }

    fun toggleDealerRanking(dealerAccountId: String, enabled: Boolean, byAdmin: Boolean) {
        viewModelScope.launch {
            repository.toggleDealerRanking(activeWorkspaceId(), dealerAccountId, enabled, byAdmin)
                .onSuccess {
                    _snackbarMessage.value = if (enabled) "Retailer leaderboard enabled" else "Retailer leaderboard hidden"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun createOrRegisterAccount(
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
    ) {
        viewModelScope.launch {
            repository.createOrRegisterAccount(
                activeWorkspaceId(), name, shopName, phone, email, password, role, dealerCode, dealerId,
                creditLimit, licenseDetails, address, approvalStatus
            )
                .onSuccess {
                    _snackbarMessage.value = if (approvalStatus == ApprovalStatus.PENDING) {
                        "Registration submitted for $shopName. Waiting for Admin approval."
                    } else {
                        "${role.label} account created & synced across devices"
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Account creation failed" }
        }
    }

    fun updateAccountGovernance(
        account: PlatformAccount,
        approvalStatus: ApprovalStatus? = null,
        creditLimit: Double? = null,
        banned: Boolean? = null,
        clearDeviceLock: Boolean = false
    ) {
        viewModelScope.launch {
            repository.updateAccountGovernance(activeWorkspaceId(), account, approvalStatus, creditLimit, banned, clearDeviceLock)
                .onSuccess { _snackbarMessage.value = "Updated governance for ${account.name}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun updateAccountProfile(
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
    ) {
        viewModelScope.launch {
            repository.updateAccountProfile(
                activeWorkspaceId(), account, name, shopName, phone, email,
                role, dealerCode, dealerId, creditLimit, licenseDetails, address
            )
                .onSuccess { _snackbarMessage.value = "Saved profile updates for $name" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Profile update failed" }
        }
    }

    fun setFeatureFlag(scope: String, targetId: String, moduleKey: String, state: FeatureState) {
        viewModelScope.launch {
            repository.setFeatureFlag(activeWorkspaceId(), scope, targetId, moduleKey, state)
                .onSuccess { _snackbarMessage.value = "Feature flag updated: $moduleKey -> ${state.label}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun saveAdsAndSystemControls(
        bannerTitle: String,
        bannerImageUrl: String,
        textAdLine: String,
        minApkVersion: String,
        emergencyUpiPause: Boolean,
        apiBaseUrl: String,
        paymentGatewayUrl: String
    ) {
        viewModelScope.launch {
            AppConfig.saveEndpoints(appContext, apiBaseUrl, paymentGatewayUrl)
            repository.updateSystemAndAdsControls(
                activeWorkspaceId(), bannerTitle, bannerImageUrl, textAdLine, minApkVersion,
                emergencyUpiPause, apiBaseUrl, paymentGatewayUrl
            )
                .onSuccess { _snackbarMessage.value = "Platform settings & banners saved" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun generatePromoImage(
        prompt: String,
        size: PromoImageSize,
        aspectRatio: PromoAspectRatio
    ) {
        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            promoImageRepository.generatePromoImage(prompt, size, aspectRatio)
                .onSuccess { asset -> _imageGenState.value = ImageGenUiState.Success(asset) }
                .onFailure { err ->
                    _imageGenState.value = ImageGenUiState.Error(err.localizedMessage ?: "Generation failed")
                }
        }
    }

    fun applyGeneratedBannerToHome(snapshot: DashboardSnapshot, headline: String, localFileUri: String) {
        viewModelScope.launch {
            val ws = snapshot.workspace
            repository.updateSystemAndAdsControls(
                workspaceId = snapshot.workspaceId,
                bannerTitle = headline.ifBlank { ws.bannerTitle },
                bannerImageUrl = localFileUri,
                textAdLine = ws.textAdLine,
                minApkVersion = ws.minApkVersion,
                emergencyUpiPause = ws.emergencyUpiPause,
                apiBaseUrl = snapshot.runtimeEndpoints.apiBaseUrl,
                paymentGatewayUrl = snapshot.runtimeEndpoints.paymentGatewayUrl
            )
                .onSuccess { _snackbarMessage.value = "Generated banner applied to Home Dashboard" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun refreshWorkspace() {
        val wsId = activeWorkspaceId()
        viewModelScope.launch {
            val latest = runCatching { repository.observeWorkspace(wsId).first() }.getOrNull()
            if (latest != null) {
                _snackbarMessage.value = "Synced live with Firestore ($wsId)"
            }
        }
    }

    private data class CoreBundle(
        val workspaceId: String,
        val workspace: UserWorkspace?,
        val accounts: List<PlatformAccount>,
        val banks: List<DealerBankAccount>,
        val items: List<CatalogItem>,
        val orders: List<WholesaleOrder>
    )

    private data class LedgerBundle(
        val payments: List<UpiPayment>,
        val ledger: List<LedgerEntry>,
        val liftings: List<OfflineLifting>,
        val flags: List<FeatureFlag>,
        val logs: List<AuditLog>
    )

    companion object {
        fun provideFactory(
            context: Context,
            currentUserId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val databaseId = appContext.getString(com.example.R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MePlatformViewModel(
                    repository = MePlatformRepository(db),
                    promoImageRepository = PromoImageRepository(appContext),
                    appContext = appContext,
                    currentUserId = currentUserId
                )
            }
        }
    }
}
