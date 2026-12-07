package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.firestore.BarangayRepository
import com.example.data.local.ConnectivityChecker
import com.example.data.local.LocalInventoryDatabase
import com.example.data.model.InventoryItem
import com.example.data.model.MemberRole
import com.example.data.model.UiState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.screens.AdminReportsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.OperationsScreen
import com.example.ui.screens.QuickOpRequest
import com.example.ui.screens.QuickOpType
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.BarangayTrackTheme
import com.example.ui.viewmodel.BarangayViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    INVENTORY("inventory", "Inventory", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    SCANNER("scanner", "Scanner", Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner),
    OPERATIONS("operations", "Operations", Icons.Filled.SwapHoriz, Icons.Outlined.SwapHoriz),
    ADMIN("admin_reports", "Admin", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isWideScreen = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            BarangayTrackTheme {
                BarangayAppRoot(isWideScreen = isWideScreen)
            }
        }
    }
}

@Composable
private fun BarangayAppRoot(isWideScreen: Boolean) {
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
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val vm: BarangayViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        val localDao = LocalInventoryDatabase.getInstance(app).inventoryDao()
                        val repo = BarangayRepository(db, localDao)
                        BarangayViewModel(
                            repository = repo,
                            currentUserId = uid,
                            userEmail = user.email.orEmpty(),
                            userDisplayName = user.displayName.orEmpty()
                        )
                    }
                }
            )
            AuthenticatedBarangayShell(
                viewModel = vm,
                isWideScreen = isWideScreen
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedBarangayShell(
    viewModel: BarangayViewModel,
    isWideScreen: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val initError by viewModel.initError.collectAsStateWithLifecycle()
    val workspaceUi by viewModel.workspaceState.collectAsStateWithLifecycle()
    val itemsUi by viewModel.itemsState.collectAsStateWithLifecycle()
    val categoriesUi by viewModel.categoriesState.collectAsStateWithLifecycle()
    val locationsUi by viewModel.locationsState.collectAsStateWithLifecycle()
    val stockTxUi by viewModel.stockTxState.collectAsStateWithLifecycle()
    val borrowsUi by viewModel.borrowRecordsState.collectAsStateWithLifecycle()
    val conditionLogsUi by viewModel.conditionLogsState.collectAsStateWithLifecycle()
    val transferLogsUi by viewModel.transferLogsState.collectAsStateWithLifecycle()
    val scanLogsUi by viewModel.scanLogsState.collectAsStateWithLifecycle()
    val auditLogsUi by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val notificationsUi by viewModel.notificationsState.collectAsStateWithLifecycle()
    val membersUi by viewModel.membersState.collectAsStateWithLifecycle()
    val role by viewModel.currentMemberRole.collectAsStateWithLifecycle()
    val summary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val scanOutcome by viewModel.lastScanOutcome.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var adminInitialTab by remember { mutableIntStateOf(0) }
    var selectedItemDetail by remember { mutableStateOf<InventoryItem?>(null) }
    var showExternalAddItem by remember { mutableStateOf(false) }
    var pendingQuickOp by remember { mutableStateOf<QuickOpRequest?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (currentDest != AppDestination.DASHBOARD) {
        BackHandler {
            currentDest = AppDestination.DASHBOARD
        }
    }

    val workspace = (workspaceUi as? UiState.Success)?.data
    val items = (itemsUi as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesUi as? UiState.Success)?.data.orEmpty()
    val locations = (locationsUi as? UiState.Success)?.data.orEmpty()
    val stockTx = (stockTxUi as? UiState.Success)?.data.orEmpty()
    val borrows = (borrowsUi as? UiState.Success)?.data.orEmpty()
    val conditionLogs = (conditionLogsUi as? UiState.Success)?.data.orEmpty()
    val transferLogs = (transferLogsUi as? UiState.Success)?.data.orEmpty()
    val scanLogs = (scanLogsUi as? UiState.Success)?.data.orEmpty()
    val audits = (auditLogsUi as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsUi as? UiState.Success)?.data.orEmpty()
    val members = (membersUi as? UiState.Success)?.data.orEmpty()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (currentDest) {
                            AppDestination.DASHBOARD -> workspace?.name ?: "BarangayTrack"
                            AppDestination.INVENTORY -> "Inventory Registry"
                            AppDestination.SCANNER -> "QR Code Scanner"
                            AppDestination.OPERATIONS -> "Stock, Borrow & Rooms"
                            AppDestination.ADMIN -> "Reports, Audit & Admin"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (!isWideScreen) {
                NavigationBar {
                    AppDestination.entries.forEach { dest ->
                        val selected = currentDest == dest
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (dest == AppDestination.ADMIN) adminInitialTab = 0
                                currentDest = dest
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${dest.route}")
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
            if (isWideScreen) {
                NavigationRail {
                    AppDestination.entries.forEach { dest ->
                        val selected = currentDest == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (dest == AppDestination.ADMIN) adminInitialTab = 0
                                currentDest = dest
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag("rail_${dest.route}")
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize()) {
                    when {
                        initError != null -> {
                            Box(modifier = Modifier.padding(16.dp)) {
                                ErrorRetryCard(
                                    message = initError!!,
                                    onRetry = { viewModel.initializeWorkspace() }
                                )
                            }
                        }

                        workspaceUi is UiState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }

                        workspaceUi is UiState.Error -> {
                            Box(modifier = Modifier.padding(16.dp)) {
                                ErrorRetryCard(
                                    message = (workspaceUi as UiState.Error).message,
                                    onRetry = { viewModel.initializeWorkspace() }
                                )
                            }
                        }

                        else -> {
                            when (currentDest) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    workspace = workspace,
                                    role = role,
                                    summary = summary,
                                    isWideScreen = isWideScreen,
                                    onOpenScanner = { currentDest = AppDestination.SCANNER },
                                    onOpenInventory = { currentDest = AppDestination.INVENTORY },
                                    onAddNewItem = {
                                        showExternalAddItem = true
                                        currentDest = AppDestination.INVENTORY
                                    },
                                    onOpenItemDetail = { item ->
                                        selectedItemDetail = item
                                        currentDest = AppDestination.INVENTORY
                                    },
                                    onOpenNotifications = {
                                        adminInitialTab = 1
                                        currentDest = AppDestination.ADMIN
                                    }
                                )

                                AppDestination.INVENTORY -> InventoryScreen(
                                    items = items,
                                    categories = categories,
                                    locations = locations,
                                    barangayName = workspace?.name ?: "Barangay Hall",
                                    role = role,
                                    selectedItemForDetail = selectedItemDetail,
                                    showAddDialogExternal = showExternalAddItem,
                                    onDismissExternalAdd = { showExternalAddItem = false },
                                    onSelectItem = { selectedItemDetail = it },
                                    previewItemCodePattern = viewModel::previewItemCodePattern,
                                    onSaveItem = { editing, name, catId, catName, desc, brand, model, serial, qty, minLvl, unit, acqDate, cost, cond, locId, locName, pic, supplier, photo, onDone ->
                                        viewModel.saveInventoryItem(
                                            editing, name, catId, catName, desc, brand, model, serial,
                                            qty, minLvl, unit, acqDate, cost, cond, locId, locName, pic, supplier, photo, onDone
                                        )
                                    },
                                    onDeleteItem = { viewModel.deleteInventoryItem(it) },
                                    onQuickStock = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.STOCK)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onQuickBorrow = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.BORROW)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onQuickCondition = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.CONDITION)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onQuickTransfer = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.TRANSFER)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onFeedback = { msg ->
                                        // Surface export/print errors cleanly
                                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )

                                AppDestination.SCANNER -> ScannerScreen(
                                    scanOutcome = scanOutcome,
                                    scanLogs = scanLogs,
                                    onCodeScanned = { code ->
                                        viewModel.processScannedQrCode(
                                            code,
                                            ConnectivityChecker.isInternetAvailable(context)
                                        )
                                    },
                                    onClearOutcome = viewModel::clearScanOutcome,
                                    onOpenItemDetail = { item ->
                                        selectedItemDetail = item
                                        currentDest = AppDestination.INVENTORY
                                    },
                                    onQuickStock = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.STOCK)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onQuickBorrow = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.BORROW)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onQuickCondition = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.CONDITION)
                                        currentDest = AppDestination.OPERATIONS
                                    },
                                    onQuickTransfer = {
                                        pendingQuickOp = QuickOpRequest(it, QuickOpType.TRANSFER)
                                        currentDest = AppDestination.OPERATIONS
                                    }
                                )

                                AppDestination.OPERATIONS -> OperationsScreen(
                                    items = items,
                                    categories = categories,
                                    locations = locations,
                                    stockTransactions = stockTx,
                                    borrowRecords = borrows,
                                    conditionLogs = conditionLogs,
                                    transferLogs = transferLogs,
                                    role = role,
                                    pendingQuickOp = pendingQuickOp,
                                    onClearQuickOp = { pendingQuickOp = null },
                                    onRecordStock = viewModel::recordStockMovement,
                                    onBorrowItem = viewModel::borrowItem,
                                    onReturnItem = viewModel::returnBorrowedItem,
                                    onUpdateCondition = viewModel::updateItemCondition,
                                    onTransferLocation = viewModel::transferItemLocation,
                                    onSaveCategory = viewModel::saveCategory,
                                    onDeleteCategory = viewModel::deleteCategory,
                                    onSaveLocation = viewModel::saveLocation,
                                    onDeleteLocation = viewModel::deleteLocation
                                )

                                AppDestination.ADMIN -> AdminReportsScreen(
                                    workspace = workspace,
                                    currentUserId = viewModel.currentUserId,
                                    userEmail = viewModel.userEmail,
                                    userDisplayName = viewModel.userDisplayName,
                                    role = role,
                                    items = items,
                                    borrows = borrows,
                                    stockTx = stockTx,
                                    audits = audits,
                                    notifications = notifications,
                                    members = members,
                                    summary = summary,
                                    initialTab = adminInitialTab,
                                    onMarkNotificationRead = viewModel::markNotificationRead,
                                    onSaveMember = viewModel::saveMember,
                                    onUpdateSettings = viewModel::updateWorkspaceSettings,
                                    onSwitchWorkspace = viewModel::switchWorkspace,
                                    onSignOut = {
                                        signOut(credentialManager, scope)
                                    },
                                    onFeedback = { msg ->
                                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
