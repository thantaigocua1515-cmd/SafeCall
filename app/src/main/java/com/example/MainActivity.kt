package com.example

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.DeviceHistoryScanner
import com.example.data.local.ProtectionPreferencesStore
import com.example.data.local.ScamShieldDatabase
import com.example.data.remote.ScamShieldRepository
import com.example.domain.AlertEventType
import com.example.service.ScamNotificationHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShieldDashboardScreen
import com.example.ui.theme.KhienSoTheme
import com.example.ui.viewmodel.ScamShieldViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ScamNotificationHelper.ensureChannels(this)
        setContent {
            KhienSoTheme {
                AppNavigation()
            }
        }
    }
}

private enum class ShieldTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    SHIELD(R.string.nav_shield, Icons.Filled.GppGood, Icons.Outlined.GppGood, "nav_tab_shield"),
    HISTORY(R.string.nav_history, Icons.Filled.History, Icons.Outlined.History, "nav_tab_history"),
    REPORT(R.string.nav_report, Icons.Filled.Flag, Icons.Outlined.Flag, "nav_tab_report"),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_settings")
}

@Composable
private fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow reacts automatically */ })
    } else {
        key(user.uid) {
            AuthenticatedShieldApp(
                currentUserId = user.uid,
                userEmail = user.email,
                userDisplayName = user.displayName
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShieldApp(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ScamShieldViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val localDb = ScamShieldDatabase.getInstance(app)
                val prefsStore = ProtectionPreferencesStore(app)
                val repository = ScamShieldRepository(
                    db = db,
                    blacklistCacheDao = localDb.blacklistCacheDao(),
                    pendingAlertDao = localDb.pendingAlertDao(),
                    preferencesStore = prefsStore
                )
                ScamShieldViewModel(repository = repository, currentUserId = currentUserId)
            }
        }
    )

    val communityReportsState by viewModel.communityReportsState.collectAsStateWithLifecycle()
    val alertHistoryState by viewModel.alertHistoryState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val localConfig by viewModel.localConfig.collectAsStateWithLifecycle()
    val latestScanResult by viewModel.latestScanResult.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val deviceScanSummary by viewModel.deviceScanSummary.collectAsStateWithLifecycle()
    val isDeviceScanning by viewModel.isDeviceScanning.collectAsStateWithLifecycle()
    val isSubmittingReport by viewModel.isSubmittingReport.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(ShieldTab.SHIELD) }
    var prefilledReportPhone by rememberSaveable { mutableStateOf<String?>(null) }

    var isCallRoleActive by remember { mutableStateOf(checkCallScreeningRole(context)) }
    var isSmsPermGranted by remember { mutableStateOf(checkSmsPermission(context)) }
    var isNotifPermGranted by remember { mutableStateOf(ScamNotificationHelper.canPostNotifications(context)) }
    var isCallLogPermGranted by remember { mutableStateOf(DeviceHistoryScanner.hasCallLogPermission(context)) }
    var isPhoneStatePermGranted by remember { mutableStateOf(DeviceHistoryScanner.hasPhoneStatePermission(context)) }
    var isReadSmsPermGranted by remember { mutableStateOf(DeviceHistoryScanner.hasReadSmsPermission(context)) }

    val snackbarHostState = remember { SnackbarHostState() }

    val refreshPermissionState = remember(context) {
        {
            isCallRoleActive = checkCallScreeningRole(context)
            isSmsPermGranted = checkSmsPermission(context)
            isNotifPermGranted = ScamNotificationHelper.canPostNotifications(context)
            isCallLogPermGranted = DeviceHistoryScanner.hasCallLogPermission(context)
            isPhoneStatePermGranted = DeviceHistoryScanner.hasPhoneStatePermission(context)
            isReadSmsPermGranted = DeviceHistoryScanner.hasReadSmsPermission(context)
        }
    }

    val triggerDeviceAutoScan: (Boolean) -> Unit = remember(context, viewModel, scope) {
        { silentIfEmpty ->
            scope.launch {
                val calls = DeviceHistoryScanner.readRecentCallLogs(context)
                val smsList = DeviceHistoryScanner.readRecentSmsInbox(context)
                viewModel.scanDeviceCallsAndSms(
                    calls = calls,
                    smsList = smsList,
                    silentIfEmpty = silentIfEmpty
                )
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentUserId, isCallLogPermGranted, isReadSmsPermGranted) {
        if ((isCallLogPermGranted || isReadSmsPermGranted) && deviceScanSummary == null) {
            triggerDeviceAutoScan(true)
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshPermissionState()
    }

    val runtimePermsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissionState()
    }

    val deviceScanPermsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissionState()
        if (DeviceHistoryScanner.hasCallLogPermission(context) ||
            DeviceHistoryScanner.hasReadSmsPermission(context)
        ) {
            triggerDeviceAutoScan(false)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Bạn chưa cấp quyền đọc cuộc gọi hoặc SMS nên chưa thể quét tự động."
                )
            }
        }
    }

    val requestCallRole: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            }
        }
    }

    val requestRuntimePermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        runtimePermsLauncher.launch(perms)
    }

    val requestDeviceScanPermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        deviceScanPermsLauncher.launch(perms)
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.newCommunityDangerEvent.collect { report ->
            ScamNotificationHelper.postCommunityBlacklistAlert(
                context = context,
                phoneDisplay = report.displayPhone,
                category = report.categoryEnum,
                reportCount = report.reportCount
            )
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.instantScanAlertEvent.collect { scanResult ->
            val eventType = if (scanResult.isSmsScan) {
                AlertEventType.SMS_ALERT
            } else {
                AlertEventType.CALL_ALERT
            }
            ScamNotificationHelper.postScamAlertNotification(
                context = context,
                phoneDisplay = scanResult.displayPhone,
                eventType = eventType,
                riskLevel = scanResult.riskLevel,
                category = scanResult.category,
                reasonSummary = scanResult.reasons.firstOrNull() ?: "Phát hiện nguy cơ lừa đảo"
            )
        }
    }

    BackHandler(enabled = selectedTab != ShieldTab.SHIELD) {
        selectedTab = ShieldTab.SHIELD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        ShieldTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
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
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        ShieldTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                when (selectedTab) {
                    ShieldTab.SHIELD -> ShieldDashboardScreen(
                        communityReportsState = communityReportsState,
                        alertHistoryState = alertHistoryState,
                        localConfig = localConfig,
                        latestScanResult = latestScanResult,
                        isScanning = isScanning,
                        deviceScanSummary = deviceScanSummary,
                        isDeviceScanning = isDeviceScanning,
                        isCallRoleActive = isCallRoleActive,
                        isSmsPermGranted = isSmsPermGranted,
                        isNotifPermGranted = isNotifPermGranted,
                        isCallLogPermGranted = isCallLogPermGranted,
                        isPhoneStatePermGranted = isPhoneStatePermGranted,
                        isReadSmsPermGranted = isReadSmsPermGranted,
                        onRequestCallRole = requestCallRole,
                        onRequestRuntimePermissions = requestRuntimePermissions,
                        onRequestDeviceScanPermissions = requestDeviceScanPermissions,
                        onRunDeviceAutoScan = { triggerDeviceAutoScan(false) },
                        onScanPhone = { viewModel.scanPhoneNumber(it) },
                        onScanSms = { sender, body -> viewModel.scanSmsMessage(sender, body) },
                        onClearScanResult = { viewModel.clearScanResult() },
                        onReportPhone = { phone ->
                            prefilledReportPhone = phone
                            selectedTab = ShieldTab.REPORT
                        },
                        onOpenHistory = { selectedTab = ShieldTab.HISTORY },
                        modifier = Modifier.weight(1f)
                    )

                    ShieldTab.HISTORY -> HistoryScreen(
                        alertHistoryState = alertHistoryState,
                        onAcknowledge = { viewModel.acknowledgeAlert(it) },
                        onDelete = { viewModel.deleteAlert(it) },
                        onReportNumber = { phone ->
                            prefilledReportPhone = phone
                            selectedTab = ShieldTab.REPORT
                        },
                        modifier = Modifier.weight(1f)
                    )

                    ShieldTab.REPORT -> ReportScreen(
                        prefilledPhone = prefilledReportPhone,
                        onClearPrefill = { prefilledReportPhone = null },
                        currentUserId = currentUserId,
                        communityReportsState = communityReportsState,
                        isSubmitting = isSubmittingReport,
                        onSubmitReport = { phone, category, risk, desc, sample, onSuccess ->
                            viewModel.submitCommunityReport(
                                rawPhone = phone,
                                category = category,
                                riskLevel = risk,
                                description = desc,
                                sampleMessage = sample,
                                onSuccess = onSuccess
                            )
                        },
                        onConfirmReport = { viewModel.confirmCommunityReport(it) },
                        onDeleteMyReport = { viewModel.deleteCommunityReport(it) },
                        modifier = Modifier.weight(1f)
                    )

                    ShieldTab.SETTINGS -> SettingsScreen(
                        userEmail = userEmail,
                        userDisplayName = userDisplayName,
                        profileState = profileState,
                        isCallRoleActive = isCallRoleActive,
                        isSmsPermGranted = isSmsPermGranted,
                        isNotifPermGranted = isNotifPermGranted,
                        isCallLogPermGranted = isCallLogPermGranted,
                        isPhoneStatePermGranted = isPhoneStatePermGranted,
                        isReadSmsPermGranted = isReadSmsPermGranted,
                        onUpdateSettings = { autoBlock, smsScan, communityAlerts, threshold ->
                            viewModel.updateProtectionSettings(
                                autoBlockCalls = autoBlock,
                                smsScanEnabled = smsScan,
                                communityAlertsEnabled = communityAlerts,
                                blockThreshold = threshold
                            )
                        },
                        onRequestCallRole = requestCallRole,
                        onRequestRuntimePermissions = requestRuntimePermissions,
                        onRequestDeviceScanPermissions = requestDeviceScanPermissions,
                        onSignOut = {
                            signOutWithCleanup(
                                credentialManager = credentialManager,
                                scope = scope
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun checkCallScreeningRole(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
    } else {
        true
    }
}

private fun checkSmsPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECEIVE_SMS
    ) == PackageManager.PERMISSION_GRANTED
}
