package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.configureAppCheck
import com.example.model.ApprovalStatus
import com.example.model.UserRole
import com.example.ui.AdminAdsAndMasterLedgerScreen
import com.example.ui.AdminFeatureFlagsScreen
import com.example.ui.AdminGatewayCommandScreen
import com.example.ui.AdminUsersGovernanceScreen
import com.example.ui.AppRoutes
import com.example.ui.AuthScreen
import com.example.ui.DealerBankSwitcherScreen
import com.example.ui.DealerCashInScreen
import com.example.ui.DealerCatalogManagementScreen
import com.example.ui.DealerConfirmUpiScreen
import com.example.ui.DealerIndividualLedgersScreen
import com.example.ui.DealerLedgerCorrectionsScreen
import com.example.ui.DealerOfflineLiftingScreen
import com.example.ui.DealerOrdersScreen
import com.example.ui.HomeDashboardScreen
import com.example.ui.MePlatformUiState
import com.example.ui.MePlatformViewModel
import com.example.ui.PlatformLoginScreen
import com.example.ui.PromoStudioScreen
import com.example.ui.RankingLeaderboardScreen
import com.example.ui.RetailerCatalogScreen
import com.example.ui.RetailerLedgerScreen
import com.example.ui.RetailerPayUpiScreen
import com.example.ui.RetailerPurchasedItemsScreen
import com.example.ui.RuntimeSettingsScreen
import com.example.ui.signOutUser
import com.example.ui.theme.MePlatformTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before setContent or ViewModels
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            MePlatformTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedPlatformShell(currentUserId = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedPlatformShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: MePlatformViewModel = viewModel(
        key = currentUserId,
        factory = MePlatformViewModel.provideFactory(context, currentUserId)
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val loggedInAccountId by viewModel.loggedInPlatformAccountId.collectAsStateWithLifecycle()
    val platformLoginError by viewModel.platformLoginError.collectAsStateWithLifecycle()
    val creditPopupDismissed by viewModel.creditPopupDismissedForSession.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingCheckoutPrompt by viewModel.pendingCheckoutPrompt.collectAsStateWithLifecycle()
    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is MePlatformUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "Loading ME Platform workspace...",
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                is MePlatformUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.retryWorkspaceConnection() }) {
                            Text("Retry")
                        }
                    }
                }

                is MePlatformUiState.Success -> {
                    val snapshot = state.data
                    val loggedInAccount = snapshot.accounts.firstOrNull { it.id == loggedInAccountId }

                    if (loggedInAccount == null) {
                        PlatformLoginScreen(
                            snapshot = snapshot,
                            loginError = platformLoginError,
                            onLogin = viewModel::loginPlatformAccount,
                            onClearError = viewModel::clearPlatformLoginError,
                            onRegisterRetailer = { name, shop, phone, email, password, dealerCode, license, address ->
                                val matchedDealer = snapshot.dealers.firstOrNull {
                                    it.dealerCode.equals(dealerCode, ignoreCase = true)
                                }
                                viewModel.createOrRegisterAccount(
                                    name = name,
                                    shopName = shop,
                                    phone = phone,
                                    email = email,
                                    password = password,
                                    role = UserRole.RETAILER,
                                    dealerCode = null,
                                    dealerId = matchedDealer?.id ?: snapshot.dealers.firstOrNull()?.id,
                                    creditLimit = 30000.0,
                                    licenseDetails = license,
                                    address = address,
                                    approvalStatus = ApprovalStatus.PENDING
                                )
                            },
                            onRefreshSync = viewModel::refreshWorkspace,
                            onSwitchWorkspace = viewModel::switchWorkspace,
                            onSignOutGoogle = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    } else {
                        val navController = rememberNavController()
                        val byAdmin = snapshot.isImpersonating || snapshot.effectiveRole == UserRole.ADMIN

                        NavHost(
                            navController = navController,
                            startDestination = AppRoutes.HOME
                        ) {
                            composable(AppRoutes.HOME) {
                                HomeDashboardScreen(
                                    snapshot = snapshot,
                                    loggedInAccount = loggedInAccount,
                                    creditPopupDismissed = creditPopupDismissed,
                                    onDismissCreditPopup = viewModel::dismissCreditLimitPopup,
                                    onNavigate = { route -> navController.navigate(route) },
                                    onRefresh = viewModel::refreshWorkspace,
                                    onStopViewAs = {
                                        viewModel.stopViewAs()
                                        navController.popBackStack(AppRoutes.HOME, inclusive = false)
                                    },
                                    onChangePassword = viewModel::changeOwnPassword,
                                    onSwitchAccountLogin = viewModel::logoutPlatformAccount,
                                    onSignOut = viewModel::logoutPlatformAccount
                                )
                            }

                            composable(AppRoutes.RETAILER_CATALOG) {
                                RetailerCatalogScreen(
                                    snapshot = snapshot,
                                    onSubmitOrder = { dealerId, lines ->
                                        val retailer = snapshot.effectiveAccount ?: return@RetailerCatalogScreen
                                        viewModel.submitRetailerOrder(
                                            dealerId = dealerId,
                                            retailer = retailer,
                                            cartLines = lines,
                                            currentBalanceDue = snapshot.retailerSummary.balanceDue,
                                            onSuccess = { navController.popBackStack() }
                                        )
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.RETAILER_PAY_UPI) {
                                RetailerPayUpiScreen(
                                    snapshot = snapshot,
                                    pendingPrompt = pendingCheckoutPrompt,
                                    onPayViaGateway = { amt, onLaunch ->
                                        viewModel.initiateUpiGatewayCheckout(snapshot, amt, onLaunch)
                                    },
                                    onResolvePendingCheckout = viewModel::resolvePendingCheckout,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.RETAILER_LEDGER) {
                                RetailerLedgerScreen(
                                    snapshot = snapshot,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.RETAILER_PURCHASED) {
                                RetailerPurchasedItemsScreen(
                                    snapshot = snapshot,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.RETAILER_RANKING) {
                                val dealerAccId = snapshot.dealers.firstOrNull()?.id
                                RankingLeaderboardScreen(
                                    snapshot = snapshot,
                                    onToggleDealerRanking = if (snapshot.effectiveRole != UserRole.RETAILER && dealerAccId != null) {
                                        { enabled -> viewModel.toggleDealerRanking(dealerAccId, enabled, byAdmin) }
                                    } else null,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_CASH_IN) {
                                DealerCashInScreen(
                                    snapshot = snapshot,
                                    onPostCashIn = { dealerId, retailerId, amount, note ->
                                        viewModel.postManualCashIn(dealerId, retailerId, amount, note, byAdmin)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_CONFIRM_UPI) {
                                DealerConfirmUpiScreen(
                                    snapshot = snapshot,
                                    onConfirmOrReject = { payment, confirm ->
                                        viewModel.confirmOrRejectUpiPayment(payment, confirm, byAdmin)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_ORDERS) {
                                DealerOrdersScreen(
                                    snapshot = snapshot,
                                    onAcceptOrder = { order, lines, mode, note ->
                                        viewModel.acceptOrderWithNegotiation(order, lines, mode, note, byAdmin)
                                    },
                                    onUpdateOrderStatus = { order, status ->
                                        viewModel.updateOrderStatus(order, status, byAdmin)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_LEDGER) {
                                DealerLedgerCorrectionsScreen(
                                    snapshot = snapshot,
                                    onSwitchMode = { entry -> viewModel.switchLedgerMode(entry, byAdmin) },
                                    onSoftDelete = { entry -> viewModel.softDeleteOrRestoreLedger(entry, restore = false, byAdmin = byAdmin) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_RETAILER_LEDGERS) {
                                DealerIndividualLedgersScreen(
                                    snapshot = snapshot,
                                    onSwitchMode = { entry -> viewModel.switchLedgerMode(entry, byAdmin) },
                                    onSoftDelete = { entry -> viewModel.softDeleteOrRestoreLedger(entry, restore = false, byAdmin = byAdmin) },
                                    onExportFeedback = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_CATALOG) {
                                DealerCatalogManagementScreen(
                                    snapshot = snapshot,
                                    onSaveItem = { id, dealerId, name, unit, price, qty, status, active ->
                                        viewModel.saveCatalogItem(id, dealerId, name, unit, price, qty, status, active, null)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_OFFLINE_LIFTING) {
                                DealerOfflineLiftingScreen(
                                    snapshot = snapshot,
                                    onRecordLifting = { dealerId, retailer, item, qty, price, mode, note ->
                                        viewModel.recordOfflineLifting(dealerId, retailer, item, qty, price, mode, note, byAdmin)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.DEALER_BANK_SWITCHER) {
                                DealerBankSwitcherScreen(
                                    snapshot = snapshot,
                                    onSelectBank = { dealerId, bankId ->
                                        viewModel.selectActiveBankAccount(dealerId, bankId, snapshot.bankAccounts, byAdmin)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.ADMIN_GATEWAY) {
                                AdminGatewayCommandScreen(
                                    snapshot = snapshot,
                                    onToggleEmergencyPause = { paused ->
                                        val ws = snapshot.workspace
                                        viewModel.saveAdsAndSystemControls(
                                            ws.bannerTitle, ws.bannerImageUrl, ws.textAdLine,
                                            ws.minApkVersion, paused,
                                            snapshot.runtimeEndpoints.apiBaseUrl,
                                            snapshot.runtimeEndpoints.paymentGatewayUrl
                                        )
                                    },
                                    onSelectBank = { dealerId, bankId ->
                                        viewModel.selectActiveBankAccount(dealerId, bankId, snapshot.bankAccounts, byAdmin = true)
                                    },
                                    onSaveBank = viewModel::saveBankAccount,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.ADMIN_USERS) {
                                AdminUsersGovernanceScreen(
                                    snapshot = snapshot,
                                    onViewAs = { target ->
                                        viewModel.startViewAs(target)
                                        navController.popBackStack(AppRoutes.HOME, inclusive = false)
                                    },
                                    onUpdateGovernance = viewModel::updateAccountGovernance,
                                    onCreateAccount = { name, shop, phone, email, password, role, code, dealerId, limit ->
                                        viewModel.createOrRegisterAccount(
                                            name, shop, phone, email, password, role, code, dealerId, limit,
                                            null, null, ApprovalStatus.APPROVED
                                        )
                                    },
                                    onDeleteAccount = viewModel::deletePlatformAccount,
                                    onAdminResetPassword = viewModel::adminResetPassword,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.ADMIN_FLAGS) {
                                AdminFeatureFlagsScreen(
                                    snapshot = snapshot,
                                    onSetFlag = viewModel::setFeatureFlag,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.ADMIN_ADS_LEDGER) {
                                AdminAdsAndMasterLedgerScreen(
                                    snapshot = snapshot,
                                    onSaveAds = { title, url, ticker, minApk ->
                                        viewModel.saveAdsAndSystemControls(
                                            title, url, ticker, minApk,
                                            snapshot.workspace.emergencyUpiPause,
                                            snapshot.runtimeEndpoints.apiBaseUrl,
                                            snapshot.runtimeEndpoints.paymentGatewayUrl
                                        )
                                    },
                                    onRestoreLedger = { entry ->
                                        viewModel.softDeleteOrRestoreLedger(entry, restore = true, byAdmin = true)
                                    },
                                    onOpenPromoStudio = { navController.navigate(AppRoutes.PROMO_STUDIO) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.PROMO_STUDIO) {
                                PromoStudioScreen(
                                    snapshot = snapshot,
                                    imageGenState = imageGenState,
                                    onGenerateImage = viewModel::generatePromoImage,
                                    onApplyToHomeBanner = { headline, localUri ->
                                        viewModel.applyGeneratedBannerToHome(snapshot, headline, localUri)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.SETTINGS) {
                                RuntimeSettingsScreen(
                                    snapshot = snapshot,
                                    loggedInAccount = loggedInAccount,
                                    onChangePassword = viewModel::changeOwnPassword,
                                    onSaveEndpoints = { apiBase, gwUrl ->
                                        val ws = snapshot.workspace
                                        viewModel.saveAdsAndSystemControls(
                                            ws.bannerTitle, ws.bannerImageUrl, ws.textAdLine,
                                            ws.minApkVersion, ws.emergencyUpiPause,
                                            apiBase, gwUrl
                                        )
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
