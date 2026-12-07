package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.BarangayRepository
import com.example.data.firestore.ScanLookupSource
import com.example.data.model.AuditLog
import com.example.data.model.BarangayLocation
import com.example.data.model.BarangayMember
import com.example.data.model.BarangayWorkspace
import com.example.data.model.BorrowRecord
import com.example.data.model.BorrowStatus
import com.example.data.model.CategoryCodeResolver
import com.example.data.model.ConditionLog
import com.example.data.model.InventoryCategory
import com.example.data.model.InventoryItem
import com.example.data.model.ItemCondition
import com.example.data.model.ItemStatus
import com.example.data.model.MemberRole
import com.example.data.model.MemberStatus
import com.example.data.model.ScanLog
import com.example.data.model.ScanResultStatus
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.data.model.SystemNotification
import com.example.data.model.TransferLog
import com.example.data.model.UiState
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScanOutcome(
    val scannedCode: String,
    val matchedItem: InventoryItem?,
    val lookupSource: ScanLookupSource = ScanLookupSource.NOT_FOUND,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class DashboardSummary(
    val totalItems: Int = 0,
    val totalUnits: Long = 0L,
    val availableItemsCount: Int = 0,
    val borrowedItemsCount: Int = 0,
    val damagedItemsCount: Int = 0,
    val missingItemsCount: Int = 0,
    val categoriesCount: Int = 0,
    val totalValuation: Double = 0.0,
    val lowStockItems: List<InventoryItem> = emptyList(),
    val overdueBorrows: List<BorrowRecord> = emptyList(),
    val recentlyAddedItems: List<InventoryItem> = emptyList(),
    val recentlyScannedLogs: List<ScanLog> = emptyList(),
    val recentActivities: List<AuditLog> = emptyList(),
    val categoryDistribution: List<Pair<String, Int>> = emptyList(),
    val conditionDistribution: List<Pair<ItemCondition, Int>> = emptyList(),
    val unreadAlertsCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class BarangayViewModel(
    private val repository: BarangayRepository,
    val currentUserId: String,
    val userEmail: String,
    val userDisplayName: String
) : ViewModel() {

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _lastScanOutcome = MutableStateFlow<ScanOutcome?>(null)
    val lastScanOutcome: StateFlow<ScanOutcome?> = _lastScanOutcome.asStateFlow()

    private val activeBarangayIdFlow = MutableStateFlow<String?>(null)

    init {
        initializeWorkspace()
    }

    fun initializeWorkspace() {
        viewModelScope.launch {
            _initError.value = null
            val res = repository.ensureWorkspaceInitialized(currentUserId, userEmail, userDisplayName)
            res.onSuccess { brgyId ->
                activeBarangayIdFlow.value = brgyId
            }.onFailure { err ->
                _initError.value = err.localizedMessage ?: "Failed to initialize Barangay workspace."
            }
        }
    }

    private fun <T> Flow<List<T>>.toUiStateFlow(label: String): StateFlow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val syncedBarangayId: Flow<String> = repository.observeUserProfile(currentUserId)
        .map { profile -> profile?.activeBarangayId?.takeIf { it.isNotBlank() } ?: activeBarangayIdFlow.value }
        .filterNotNull()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing user profile", firestoreError ?: error)
            activeBarangayIdFlow.value?.let { emit(it) }
        }

    val workspaceState: StateFlow<UiState<BarangayWorkspace?>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeWorkspace(brgyId, currentUserId) }
        .map<BarangayWorkspace?, UiState<BarangayWorkspace?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load workspace"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val membersState: StateFlow<UiState<List<BarangayMember>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeMembers(brgyId, currentUserId) }
        .toUiStateFlow("members")

    val categoriesState: StateFlow<UiState<List<InventoryCategory>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeCategories(brgyId, currentUserId) }
        .map { list -> list.sortedBy { it.name.lowercase(Locale.US) } }
        .toUiStateFlow("categories")

    val locationsState: StateFlow<UiState<List<BarangayLocation>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeLocations(brgyId, currentUserId) }
        .map { list -> list.sortedBy { it.name.lowercase(Locale.US) } }
        .toUiStateFlow("locations")

    val itemsState: StateFlow<UiState<List<InventoryItem>>> = syncedBarangayId
        .flatMapLatest { brgyId ->
            repository.observeItems(brgyId, currentUserId)
                .onEach { list -> repository.syncItemsToLocalSqlite(brgyId, list) }
        }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("inventory items")

    val stockTxState: StateFlow<UiState<List<StockTransaction>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeStockTransactions(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("stock transactions")

    val borrowRecordsState: StateFlow<UiState<List<BorrowRecord>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeBorrowRecords(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("borrow records")

    val conditionLogsState: StateFlow<UiState<List<ConditionLog>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeConditionLogs(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("condition logs")

    val transferLogsState: StateFlow<UiState<List<TransferLog>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeTransferLogs(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("transfer logs")

    val scanLogsState: StateFlow<UiState<List<ScanLog>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeScanLogs(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("scan logs")

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeAuditLogs(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("audit logs")

    val notificationsState: StateFlow<UiState<List<SystemNotification>>> = syncedBarangayId
        .flatMapLatest { brgyId -> repository.observeNotifications(brgyId, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .toUiStateFlow("notifications")

    val currentMemberRole: StateFlow<MemberRole> = combine(workspaceState, membersState) { wsState, memState ->
        val ws = (wsState as? UiState.Success)?.data
        if (ws?.ownerId == currentUserId) {
            MemberRole.ADMIN
        } else {
            val members = (memState as? UiState.Success)?.data.orEmpty()
            members.firstOrNull { it.memberUid == currentUserId }?.roleEnum ?: MemberRole.STAFF
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MemberRole.ADMIN)

    val dashboardSummary: StateFlow<DashboardSummary> = combine(
        itemsState,
        categoriesState,
        borrowRecordsState,
        scanLogsState,
        auditLogsState
    ) { itemsUi, catsUi, borrowsUi, scansUi, auditsUi ->
        val items = (itemsUi as? UiState.Success)?.data.orEmpty()
        val categories = (catsUi as? UiState.Success)?.data.orEmpty()
        val borrows = (borrowsUi as? UiState.Success)?.data.orEmpty()
        val scans = (scansUi as? UiState.Success)?.data.orEmpty()
        val audits = (auditsUi as? UiState.Success)?.data.orEmpty()

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val overdue = borrows.filter {
            it.statusEnum == BorrowStatus.BORROWED &&
                it.expectedReturnDate.isNotBlank() &&
                it.expectedReturnDate < todayStr
        }
        val lowStock = items.filter { it.lowStock }
        val damaged = items.filter {
            it.conditionEnum == ItemCondition.DAMAGED || it.conditionEnum == ItemCondition.NEEDS_REPAIR
        }
        val missing = items.filter { it.conditionEnum == ItemCondition.MISSING }
        val available = items.filter {
            it.availableQuantity > 0 && it.conditionEnum != ItemCondition.DAMAGED && it.conditionEnum != ItemCondition.MISSING
        }
        val borrowed = items.filter {
            it.borrowedQuantity > 0 || it.statusEnum == ItemStatus.BORROWED || it.statusEnum == ItemStatus.PARTIALLY_BORROWED
        }

        val catDist = items.groupBy { it.categoryName.ifBlank { "Uncategorized" } }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
            .take(6)

        val condDist = ItemCondition.entries.map { cond ->
            cond to items.count { it.conditionEnum == cond }
        }

        DashboardSummary(
            totalItems = items.size,
            totalUnits = items.sumOf { it.quantity },
            availableItemsCount = available.size,
            borrowedItemsCount = borrowed.size,
            damagedItemsCount = damaged.size,
            missingItemsCount = missing.size,
            categoriesCount = categories.size,
            totalValuation = items.sumOf { it.totalValue },
            lowStockItems = lowStock,
            overdueBorrows = overdue,
            recentlyAddedItems = items.take(5),
            recentlyScannedLogs = scans.filter { it.resultEnum == ScanResultStatus.FOUND }.take(5),
            recentActivities = audits.take(8),
            categoryDistribution = catDist,
            conditionDistribution = condDist,
            unreadAlertsCount = lowStock.size + overdue.size + damaged.size + missing.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardSummary())

    private fun currentWorkspaceOrNotify(): BarangayWorkspace? {
        val ws = (workspaceState.value as? UiState.Success)?.data
        if (ws == null) {
            emitToast("Workspace still syncing. Please wait a moment.")
        }
        return ws
    }

    private fun currentItems(): List<InventoryItem> =
        (itemsState.value as? UiState.Success)?.data.orEmpty()

    private fun actorLabel(): String =
        userDisplayName.ifBlank { userEmail.substringBefore("@").ifBlank { "Barangay Officer" } }

    private fun emitToast(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun previewItemCodePattern(categoryId: String, categoryName: String): String {
        val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
        val catCode = CategoryCodeResolver.resolve(categoryId, categoryName)
        return "BRGY-$year-$catCode-######"
    }

    fun saveInventoryItem(
        editingItem: InventoryItem?,
        name: String,
        categoryId: String,
        categoryName: String,
        description: String,
        brand: String,
        model: String,
        serialNumber: String,
        quantity: Long,
        minStockLevel: Long,
        unit: String,
        acquisitionDate: String,
        acquisitionCost: Double,
        condition: ItemCondition,
        locationId: String,
        locationName: String,
        personInCharge: String,
        supplier: String,
        photoBase64: String?,
        onSuccess: (InventoryItem) -> Unit = {}
    ) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveInventoryItem(
                workspace = ws,
                existingItems = currentItems(),
                editingItem = editingItem,
                name = name,
                categoryId = categoryId,
                categoryName = categoryName,
                description = description,
                brand = brand,
                model = model,
                serialNumber = serialNumber,
                quantity = quantity,
                minStockLevel = minStockLevel,
                unit = unit,
                acquisitionDate = acquisitionDate,
                acquisitionCost = acquisitionCost,
                condition = condition,
                locationId = locationId,
                locationName = locationName,
                personInCharge = personInCharge,
                supplier = supplier,
                photoBase64 = photoBase64,
                actorName = actorLabel()
            )
            _isBusy.value = false
            res.onSuccess { saved ->
                emitToast(
                    if (editingItem == null) {
                        "Registered ${saved.itemCode} & generated QR code."
                    } else {
                        "Inventory item updated."
                    }
                )
                onSuccess(saved)
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to save item.")
            }
        }
    }

    fun deleteInventoryItem(item: InventoryItem, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteInventoryItem(ws, item, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("Deleted ${item.name}.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Delete failed (Admin access required).")
            }
        }
    }

    fun recordStockMovement(item: InventoryItem, type: StockTxType, delta: Long, reason: String, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordStockMovement(ws, item, type, delta, reason, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("${type.label} recorded for ${item.name}.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to record stock movement.")
            }
        }
    }

    fun borrowItem(
        item: InventoryItem,
        qty: Long,
        borrowerName: String,
        borrowerContact: String,
        borrowerDepartment: String,
        purpose: String,
        borrowDate: String,
        expectedReturnDate: String,
        onSuccess: () -> Unit = {}
    ) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.borrowItem(
                ws, item, qty, borrowerName, borrowerContact, borrowerDepartment,
                purpose, borrowDate, expectedReturnDate, actorLabel()
            )
            _isBusy.value = false
            res.onSuccess {
                emitToast("Borrowed $qty ${item.unit} of ${item.name} to $borrowerName.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to register borrow.")
            }
        }
    }

    fun returnBorrowedItem(record: BorrowRecord, notes: String, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        val matchedItem = currentItems().firstOrNull { it.id == record.itemId }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.returnBorrowedItem(ws, record, matchedItem, notes, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("Marked ${record.itemName} as returned.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to process return.")
            }
        }
    }

    fun updateItemCondition(item: InventoryItem, newCondition: ItemCondition, notes: String, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateItemCondition(ws, item, newCondition, notes, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("Condition updated to ${newCondition.label}.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to update condition.")
            }
        }
    }

    fun transferItemLocation(item: InventoryItem, toLocation: BarangayLocation, notes: String, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.transferItemLocation(ws, item, toLocation, notes, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("Transferred ${item.name} to ${toLocation.name}.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to transfer item.")
            }
        }
    }

    fun processScannedQrCode(rawCode: String, isOnline: Boolean) {
        val clean = rawCode.trim()
        if (clean.isEmpty()) return
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            val (matched, source) = repository.lookupItemForScan(ws, clean, isOnline)
            _lastScanOutcome.value = ScanOutcome(
                scannedCode = clean,
                matchedItem = matched,
                lookupSource = source
            )
            repository.recordQrScan(ws, clean, matched, actorLabel())
        }
    }

    fun clearScanOutcome() {
        _lastScanOutcome.value = null
    }

    fun saveCategory(editing: InventoryCategory?, name: String, description: String, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveCategory(ws, editing, name, description, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast(if (editing == null) "Category added." else "Category updated.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to save category.")
            }
        }
    }

    fun deleteCategory(category: InventoryCategory) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            val res = repository.deleteCategory(ws, category, actorLabel())
            res.onSuccess { emitToast("Category deleted.") }
                .onFailure { emitToast(it.localizedMessage ?: "Admin access required to delete categories.") }
        }
    }

    fun saveLocation(editing: BarangayLocation?, name: String, building: String, custodian: String, notes: String, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveLocation(ws, editing, name, building, custodian, notes, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast(if (editing == null) "Location added." else "Location updated.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to save location.")
            }
        }
    }

    fun deleteLocation(location: BarangayLocation) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            val res = repository.deleteLocation(ws, location, actorLabel())
            res.onSuccess { emitToast("Location deleted.") }
                .onFailure { emitToast(it.localizedMessage ?: "Admin access required to delete locations.") }
        }
    }

    fun saveMember(memberUid: String, displayName: String, email: String, role: MemberRole, status: MemberStatus, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addOrUpdateMember(ws, memberUid, displayName, email, role, status, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("Member $displayName saved as ${role.label}.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to update user role.")
            }
        }
    }

    fun updateWorkspaceSettings(name: String, municipality: String, lowStockDefault: Long, onSuccess: () -> Unit = {}) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateWorkspaceSettings(ws, name, municipality, lowStockDefault, actorLabel())
            _isBusy.value = false
            res.onSuccess {
                emitToast("Barangay office settings saved.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to update settings.")
            }
        }
    }

    fun switchWorkspace(targetBarangayId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.switchWorkspace(currentUserId, targetBarangayId)
            _isBusy.value = false
            res.onSuccess {
                emitToast("Switched to workspace $it.")
                onSuccess()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Could not switch workspace.")
            }
        }
    }

    fun markNotificationRead(notifId: String) {
        val ws = currentWorkspaceOrNotify() ?: return
        viewModelScope.launch {
            repository.markNotificationRead(ws, notifId)
        }
    }

    private companion object {
        const val TAG = "BarangayVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
