package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Pool
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.LivePoolSummary
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.SuperDayRepository
import com.example.data.util.FormatUtils
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.MobileLoginScreen
import com.example.ui.auth.signOutFromSuperDay
import com.example.ui.components.DepositBottomSheet
import com.example.ui.components.LiveCreditTicker
import com.example.ui.components.OtpVerificationDialog
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.BalanceScreen
import com.example.ui.screens.LivePoolScreen
import com.example.ui.screens.MenuScreen
import com.example.ui.screens.ProfileHistoryScreen
import com.example.ui.screens.ReferralScreen
import com.example.ui.screens.WithdrawScreen
import com.example.ui.theme.SuperDayTheme
import com.example.ui.viewmodel.SuperDayViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

const val ROUTE_BALANCE = "balance"
const val ROUTE_LIVE_POOL = "live_pool"
const val ROUTE_WITHDRAW = "withdraw"
const val ROUTE_MENU = "menu"
const val ROUTE_PROFILE_HISTORY = "profile_history"
const val ROUTE_REFERRAL = "referral"
const val ROUTE_ADMIN = "admin_panel"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    NavTab(ROUTE_BALANCE, "Balance", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_balance"),
    NavTab(ROUTE_LIVE_POOL, "Live Pool", Icons.Filled.Pool, Icons.Outlined.Pool, "nav_live_pool"),
    NavTab(ROUTE_WITHDRAW, "Withdraw", Icons.Filled.Payments, Icons.Outlined.Payments, "nav_withdraw"),
    NavTab(ROUTE_MENU, "Menu", Icons.Filled.Menu, Icons.Outlined.Menu, "nav_menu")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SuperDayTheme(darkTheme = true) {
                AppContent()
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedSuperDayRoot(
                currentUserId = user.uid,
                googleDisplayName = user.displayName ?: "",
                googleEmail = user.email ?: ""
            )
        }
    }
}

@Composable
private fun AuthenticatedSuperDayRoot(
    currentUserId: String,
    googleDisplayName: String,
    googleEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: SuperDayViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SuperDayViewModel(SuperDayRepository(db), currentUserId)
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val isMobileUnlocked by viewModel.isMobileUnlocked.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val otpChallenge by viewModel.otpChallenge.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    // Auto-show Deposit option immediately upon entering the unlocked app
    var showDepositSheet by rememberSaveable(currentUserId) { mutableStateOf(true) }

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        is UiState.Success -> {
            val profile = state.data
            if (profile == null || !isMobileUnlocked) {
                MobileLoginScreen(
                    existingProfile = profile,
                    googleDisplayName = googleDisplayName,
                    googleEmail = googleEmail,
                    isSubmitting = isSubmitting,
                    errorMessage = authError,
                    onLogin = { mobile, pass ->
                        if (profile != null) viewModel.loginWithMobileAndPassword(profile, mobile, pass)
                    },
                    onRegister = { name, mobile, pass, ref ->
                        viewModel.registerMobileAccount(name, mobile, pass, ref)
                    },
                    onRequestPasswordResetOtp = { newMob, newPass ->
                        if (profile != null) viewModel.startPasswordResetOtp(profile, newMob, newPass)
                    },
                    onSwitchGoogleAccount = {
                        signOutFromSuperDay(credentialManager, scope)
                    }
                )
            } else {
                SuperDayMainScaffold(
                    viewModel = viewModel,
                    profile = profile,
                    isAdmin = isAdmin,
                    isSubmitting = isSubmitting,
                    bannerMessage = bannerMessage,
                    showDepositSheet = showDepositSheet,
                    onShowDepositChange = { showDepositSheet = it },
                    onSignOutGoogle = { signOutFromSuperDay(credentialManager, scope) }
                )
            }
        }
    }

    otpChallenge?.let { challenge ->
        val currentProfile = (profileState as? UiState.Success<UserProfile?>)?.data
        OtpVerificationDialog(
            challenge = challenge,
            onVerify = { code ->
                viewModel.verifyOtpAndExecute(
                    enteredCode = code,
                    profile = currentProfile,
                    onCompleted = { showDepositSheet = false }
                )
            },
            onResend = { viewModel.resendOtp() },
            onDismiss = { viewModel.cancelOtp() }
        )
    }
}

@Composable
private fun SuperDayMainScaffold(
    viewModel: SuperDayViewModel,
    profile: UserProfile,
    isAdmin: Boolean,
    isSubmitting: Boolean,
    bannerMessage: String?,
    showDepositSheet: Boolean,
    onShowDepositChange: (Boolean) -> Unit,
    onSignOutGoogle: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_BALANCE
    val snackbarHostState = remember { SnackbarHostState() }

    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val depositsState by viewModel.userDepositsState.collectAsStateWithLifecycle()
    val withdrawalsState by viewModel.userWithdrawalsState.collectAsStateWithLifecycle()
    val livePoolState by viewModel.livePoolState.collectAsStateWithLifecycle()
    val liveFeedState by viewModel.liveFeedState.collectAsStateWithLifecycle()
    val adminDepositsState by viewModel.adminDepositsState.collectAsStateWithLifecycle()
    val adminWithdrawalsState by viewModel.adminWithdrawalsState.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()

    val transactions = (transactionsState as? UiState.Success)?.data ?: emptyList()
    val userDeposits = (depositsState as? UiState.Success)?.data ?: emptyList()
    val userWithdrawals = (withdrawalsState as? UiState.Success)?.data ?: emptyList()
    val livePool = (livePoolState as? UiState.Success)?.data ?: LivePoolSummary()
    val liveFeed = (liveFeedState as? UiState.Success)?.data ?: emptyList()
    val adminDeposits = (adminDepositsState as? UiState.Success)?.data ?: emptyList()
    val adminWithdrawals = (adminWithdrawalsState as? UiState.Success)?.data ?: emptyList()
    val adminUsers = (adminUsersState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(bannerMessage) {
        if (bannerMessage != null) {
            snackbarHostState.showSnackbar(bannerMessage)
            viewModel.clearBanner()
        }
    }

    val isTopLevelTab = mainTabs.any { it.route == currentRoute }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (isTopLevelTab) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_superday_logo),
                                    contentDescription = "SuperDay",
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Text(
                                    text = "SuperDay",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { onShowDepositChange(true) },
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("header_balance_deposit_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = FormatUtils.formatInr(profile.balance),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Deposit",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { navController.navigate(ROUTE_PROFILE_HISTORY) },
                                    modifier = Modifier.testTag("header_profile_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = "Profile & History",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }

                        // Live Deposit & Credit Scrolling Marquee
                        LiveCreditTicker(items = liveFeed)
                    }
                }
            },
            bottomBar = {
                if (isTopLevelTab && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (isTopLevelTab) {
                    FloatingActionButton(
                        onClick = { onShowDepositChange(true) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_deposit")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Deposit")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Deposit", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelTab && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_BALANCE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_BALANCE) {
                        BalanceScreen(
                            profile = profile,
                            transactions = transactions,
                            deposits = userDeposits,
                            isAdmin = isAdmin,
                            onOpenDeposit = { onShowDepositChange(true) },
                            onGoToWithdraw = { navigateToTab(ROUTE_WITHDRAW) },
                            onGoToReferral = { navController.navigate(ROUTE_REFERRAL) },
                            onGoToProfileHistory = { navController.navigate(ROUTE_PROFILE_HISTORY) },
                            onGoToAdminPanel = { navController.navigate(ROUTE_ADMIN) }
                        )
                    }
                    composable(ROUTE_LIVE_POOL) {
                        LivePoolScreen(
                            pool = livePool,
                            liveFeed = liveFeed,
                            onJoinPoolDeposit = { onShowDepositChange(true) }
                        )
                    }
                    composable(ROUTE_WITHDRAW) {
                        WithdrawScreen(
                            profile = profile,
                            withdrawals = userWithdrawals,
                            isSubmitting = isSubmitting,
                            onRequestWithdrawalOtp = { amount, dest ->
                                viewModel.startWithdrawalOtp(profile, amount, dest)
                            }
                        )
                    }
                    composable(ROUTE_MENU) {
                        MenuScreen(
                            profile = profile,
                            isAdmin = isAdmin,
                            onOpenDeposit = { onShowDepositChange(true) },
                            onOpenWithdraw = { navigateToTab(ROUTE_WITHDRAW) },
                            onOpenProfileHistory = { navController.navigate(ROUTE_PROFILE_HISTORY) },
                            onOpenReferral = { navController.navigate(ROUTE_REFERRAL) },
                            onOpenAdminPanel = { navController.navigate(ROUTE_ADMIN) },
                            onLockMobileSession = { viewModel.lockMobileSession() },
                            onSignOutGoogle = onSignOutGoogle
                        )
                    }
                    composable(ROUTE_PROFILE_HISTORY) {
                        ProfileHistoryScreen(
                            profile = profile,
                            transactions = transactions,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_REFERRAL) {
                        ReferralScreen(
                            profile = profile,
                            transactions = transactions,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_ADMIN) {
                        AdminPanelScreen(
                            deposits = adminDeposits,
                            withdrawals = adminWithdrawals,
                            users = adminUsers,
                            pool = livePool,
                            isSubmitting = isSubmitting,
                            onApproveDeposit = { viewModel.adminApproveDeposit(it) },
                            onRejectDeposit = { viewModel.adminRejectDeposit(it) },
                            onApproveWithdrawal = { viewModel.adminApproveWithdrawal(it) },
                            onRejectWithdrawal = { viewModel.adminRejectWithdrawal(it) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showDepositSheet) {
        DepositBottomSheet(
            profile = profile,
            isSubmitting = isSubmitting,
            onDismiss = { onShowDepositChange(false) },
            onSubmitDeposit = { amount, utr ->
                viewModel.startDepositOtp(profile, amount, utr)
            }
        )
    }
}
