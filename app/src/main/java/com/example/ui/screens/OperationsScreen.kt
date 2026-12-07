package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BarangayLocation
import com.example.data.model.BorrowRecord
import com.example.data.model.BorrowStatus
import com.example.data.model.ConditionLog
import com.example.data.model.InventoryCategory
import com.example.data.model.InventoryItem
import com.example.data.model.ItemCondition
import com.example.data.model.MemberRole
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.data.model.TransferLog
import com.example.ui.components.ConditionBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCobalt
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusCrimsonBg
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class QuickOpType { STOCK, BORROW, CONDITION, TRANSFER }

data class QuickOpRequest(val item: InventoryItem, val type: QuickOpType)

@Composable
fun OperationsScreen(
    items: List<InventoryItem>,
    categories: List<InventoryCategory>,
    locations: List<BarangayLocation>,
    stockTransactions: List<StockTransaction>,
    borrowRecords: List<BorrowRecord>,
    conditionLogs: List<ConditionLog>,
    transferLogs: List<TransferLog>,
    role: MemberRole,
    pendingQuickOp: QuickOpRequest?,
    onClearQuickOp: () -> Unit,
    onRecordStock: (InventoryItem, StockTxType, Long, String, () -> Unit) -> Unit,
    onBorrowItem: (InventoryItem, Long, String, String, String, String, String, String, () -> Unit) -> Unit,
    onReturnItem: (BorrowRecord, String, () -> Unit) -> Unit,
    onUpdateCondition: (InventoryItem, ItemCondition, String, () -> Unit) -> Unit,
    onTransferLocation: (InventoryItem, BarangayLocation, String, () -> Unit) -> Unit,
    onSaveCategory: (InventoryCategory?, String, String, () -> Unit) -> Unit,
    onDeleteCategory: (InventoryCategory) -> Unit,
    onSaveLocation: (BarangayLocation?, String, String, String, String, () -> Unit) -> Unit,
    onDeleteLocation: (BarangayLocation) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Stock", "Borrow & Return", "Condition & Transfer", "Categories & Rooms")

    var showStockDialog by remember { mutableStateOf<InventoryItem?>(null) }
    var showBorrowDialog by remember { mutableStateOf<InventoryItem?>(null) }
    var showConditionDialog by remember { mutableStateOf<InventoryItem?>(null) }
    var showTransferDialog by remember { mutableStateOf<InventoryItem?>(null) }
    var returnTarget by remember { mutableStateOf<BorrowRecord?>(null) }

    var editingCategory by remember { mutableStateOf<InventoryCategory?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingLocation by remember { mutableStateOf<BarangayLocation?>(null) }
    var showLocationDialog by remember { mutableStateOf(false) }

    // Sync external quick-op triggers from Inventory/Scanner
    val activeStockItem = showStockDialog ?: pendingQuickOp?.takeIf { it.type == QuickOpType.STOCK }?.item
    val activeBorrowItem = showBorrowDialog ?: pendingQuickOp?.takeIf { it.type == QuickOpType.BORROW }?.item
    val activeCondItem = showConditionDialog ?: pendingQuickOp?.takeIf { it.type == QuickOpType.CONDITION }?.item
    val activeTransferItem = showTransferDialog ?: pendingQuickOp?.takeIf { it.type == QuickOpType.TRANSFER }?.item

    val timeFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }
    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) }
                )
            }
        }

        when (selectedTab) {
            // 1. STOCK MANAGEMENT
            0 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Button(
                        onClick = { showStockDialog = items.firstOrNull() },
                        enabled = items.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("record_stock_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Record Stock-In / Stock-Out")
                    }
                }
                val lowStock = items.filter { it.lowStock }
                if (lowStock.isNotEmpty()) {
                    item {
                        SectionHeader("Low Stock Alerts (${lowStock.size})")
                    }
                    items(lowStock, key = { "low_${it.id}" }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${item.availableQuantity} ${item.unit} remaining (min ${item.minStockLevel})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                FilledTonalButton(onClick = { showStockDialog = item }) {
                                    Text("Restock")
                                }
                            }
                        }
                    }
                }
                item {
                    SectionHeader("Stock Transaction History (${stockTransactions.size})")
                }
                if (stockTransactions.isEmpty()) {
                    item {
                        Text(
                            text = "No stock movements recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(stockTransactions, key = { it.id }) { tx ->
                        val isIn = tx.typeEnum == StockTxType.STOCK_IN
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isIn) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                    contentDescription = tx.type,
                                    tint = if (isIn) StatusEmerald else StatusAmber
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${tx.typeEnum.label}: ${tx.itemName}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${tx.previousQty} -> ${tx.newQty} (${if (isIn) "+" else "-"}${tx.quantityDelta}) • ${tx.reason.ifBlank { "No reason" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${tx.performedByName} • ${tx.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. BORROWING & RETURNING
            1 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    val firstAvailable = items.firstOrNull {
                        it.availableQuantity > 0 && it.conditionEnum != ItemCondition.DAMAGED && it.conditionEnum != ItemCondition.MISSING
                    }
                    Button(
                        onClick = { showBorrowDialog = firstAvailable },
                        enabled = firstAvailable != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_borrow_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Register Borrowed Item")
                    }
                }
                item {
                    SectionHeader("Borrowing & Return Ledger (${borrowRecords.size})")
                }
                if (borrowRecords.isEmpty()) {
                    item {
                        Text(
                            text = "No borrowing records yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(borrowRecords, key = { it.id }) { br ->
                        val isReturned = br.statusEnum == BorrowStatus.RETURNED
                        val isOverdue = !isReturned && br.expectedReturnDate < todayStr
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isOverdue) StatusCrimson else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${br.itemName} (x${br.quantity})",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = when {
                                            isReturned -> StatusEmeraldBg
                                            isOverdue -> StatusCrimsonBg
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        },
                                        shape = RoundedCornerShape(99.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                isReturned -> "Returned"
                                                isOverdue -> "OVERDUE"
                                                else -> "Borrowed"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                isReturned -> StatusEmerald
                                                isOverdue -> StatusCrimson
                                                else -> MaterialTheme.colorScheme.primary
                                            },
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Borrower: ${br.borrowerName}${if (br.borrowerDepartment.isNotBlank()) " (${br.borrowerDepartment})" else ""}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Borrowed: ${br.borrowDate} • Due: ${br.expectedReturnDate}${if (br.actualReturnDate != null) " • Returned: ${br.actualReturnDate}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!isReturned) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { returnTarget = br },
                                        modifier = Modifier.testTag("mark_returned_button_${br.id}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Mark Returned")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. CONDITION MONITORING & LOCATION TRANSFERS
            2 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showConditionDialog = items.firstOrNull() },
                            enabled = items.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update Condition")
                        }
                        FilledTonalButton(
                            onClick = { showTransferDialog = items.firstOrNull() },
                            enabled = items.isNotEmpty() && locations.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Transfer Room")
                        }
                    }
                }
                item {
                    SectionHeader("Condition History (${conditionLogs.size})")
                }
                if (conditionLogs.isEmpty()) {
                    item {
                        Text(
                            text = "No condition changes recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(conditionLogs, key = { it.id }) { log ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${log.itemName} (${log.itemCode})", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ConditionBadge(log.previousConditionEnum)
                                    Text("->", style = MaterialTheme.typography.labelSmall)
                                    ConditionBadge(log.newConditionEnum)
                                }
                                if (log.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(log.notes, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    text = "${log.changedByName} • ${log.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item {
                    SectionHeader("Location Transfer History (${transferLogs.size})")
                }
                if (transferLogs.isEmpty()) {
                    item {
                        Text(
                            text = "No location transfers recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(transferLogs, key = { it.id }) { tr ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${tr.itemName} (${tr.itemCode})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${tr.fromLocationName.ifBlank { "Unassigned" }} -> ${tr.toLocationName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${tr.transferredByName} • ${tr.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 4. CATEGORIES & LOCATIONS
            3 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    SectionHeader(
                        title = "Categories (${categories.size})",
                        actionLabel = "+ Add Category",
                        onAction = {
                            editingCategory = null
                            showCategoryDialog = true
                        }
                    )
                }
                items(categories, key = { it.id }) { cat ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.name, style = MaterialTheme.typography.titleSmall)
                                if (cat.description.isNotBlank()) {
                                    Text(cat.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (role == MemberRole.ADMIN) {
                                IconButton(onClick = { editingCategory = cat; showCategoryDialog = true }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit Category")
                                }
                                IconButton(onClick = { onDeleteCategory(cat) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Category", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(8.dp))
                    SectionHeader(
                        title = "Barangay Storage Rooms & Offices (${locations.size})",
                        actionLabel = "+ Add Location",
                        onAction = {
                            editingLocation = null
                            showLocationDialog = true
                        }
                    )
                }
                items(locations, key = { it.id }) { loc ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loc.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = listOf(loc.building, loc.custodian).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Barangay facility" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (role == MemberRole.ADMIN) {
                                IconButton(onClick = { editingLocation = loc; showLocationDialog = true }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit Location")
                                }
                                IconButton(onClick = { onDeleteLocation(loc) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Location", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- OPERATIONAL DIALOGS ---

    activeStockItem?.let { initialItem ->
        StockMovementDialog(
            items = items,
            initialItem = initialItem,
            onDismiss = { showStockDialog = null; onClearQuickOp() },
            onConfirm = { item, type, qty, reason ->
                onRecordStock(item, type, qty, reason) {
                    showStockDialog = null
                    onClearQuickOp()
                }
            }
        )
    }

    activeBorrowItem?.let { initialItem ->
        BorrowItemDialog(
            items = items,
            initialItem = initialItem,
            onDismiss = { showBorrowDialog = null; onClearQuickOp() },
            onConfirm = { item, qty, borrower, contact, dept, purpose, bDate, eDate ->
                onBorrowItem(item, qty, borrower, contact, dept, purpose, bDate, eDate) {
                    showBorrowDialog = null
                    onClearQuickOp()
                }
            }
        )
    }

    returnTarget?.let { record ->
        var returnNotes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { returnTarget = null },
            title = { Text("Return Borrowed Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Confirm return of ${record.quantity}x ${record.itemName} from ${record.borrowerName}.")
                    OutlinedTextField(
                        value = returnNotes,
                        onValueChange = { returnNotes = it },
                        label = { Text("Return Condition / Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onReturnItem(record, returnNotes) { returnTarget = null }
                }) {
                    Text("Confirm Return")
                }
            },
            dismissButton = {
                TextButton(onClick = { returnTarget = null }) { Text("Cancel") }
            }
        )
    }

    activeCondItem?.let { initialItem ->
        ConditionUpdateDialog(
            items = items,
            initialItem = initialItem,
            onDismiss = { showConditionDialog = null; onClearQuickOp() },
            onConfirm = { item, newCond, notes ->
                onUpdateCondition(item, newCond, notes) {
                    showConditionDialog = null
                    onClearQuickOp()
                }
            }
        )
    }

    activeTransferItem?.let { initialItem ->
        TransferLocationDialog(
            items = items,
            locations = locations,
            initialItem = initialItem,
            onDismiss = { showTransferDialog = null; onClearQuickOp() },
            onConfirm = { item, loc, notes ->
                onTransferLocation(item, loc, notes) {
                    showTransferDialog = null
                    onClearQuickOp()
                }
            }
        )
    }

    if (showCategoryDialog) {
        var name by remember { mutableStateOf(editingCategory?.name ?: "") }
        var desc by remember { mutableStateOf(editingCategory?.description ?: "") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text(if (editingCategory == null) "Add Category" else "Edit Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name *") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSaveCategory(editingCategory, name, desc) { showCategoryDialog = false } },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("Cancel") } }
        )
    }

    if (showLocationDialog) {
        var name by remember { mutableStateOf(editingLocation?.name ?: "") }
        var building by remember { mutableStateOf(editingLocation?.building ?: "") }
        var custodian by remember { mutableStateOf(editingLocation?.custodian ?: "") }
        var notes by remember { mutableStateOf(editingLocation?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            title = { Text(if (editingLocation == null) "Add Barangay Location" else "Edit Location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Room / Office Name *") }, singleLine = true)
                    OutlinedTextField(value = building, onValueChange = { building = it }, label = { Text("Building / Floor") }, singleLine = true)
                    OutlinedTextField(value = custodian, onValueChange = { custodian = it }, label = { Text("Custodian") }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, maxLines = 2)
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSaveLocation(editingLocation, name, building, custodian, notes) { showLocationDialog = false } },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showLocationDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockMovementDialog(
    items: List<InventoryItem>,
    initialItem: InventoryItem,
    onDismiss: () -> Unit,
    onConfirm: (InventoryItem, StockTxType, Long, String) -> Unit
) {
    var selectedItem by remember { mutableStateOf(initialItem) }
    var itemExpanded by remember { mutableStateOf(false) }
    var txType by remember { mutableStateOf(StockTxType.STOCK_IN) }
    var deltaText by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stock In / Stock Out") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = itemExpanded, onExpandedChange = { itemExpanded = it }) {
                    OutlinedTextField(
                        value = "${selectedItem.name} (${selectedItem.availableQuantity} ${selectedItem.unit})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Inventory Item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(itemExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = itemExpanded, onDismissRequest = { itemExpanded = false }) {
                        items.forEach { itItem ->
                            DropdownMenuItem(
                                text = { Text("${itItem.name} (${itItem.availableQuantity}/${itItem.quantity})") },
                                onClick = { selectedItem = itItem; itemExpanded = false }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StockTxType.entries.forEach { t ->
                        FilledTonalButton(
                            onClick = { txType = t },
                            modifier = Modifier.weight(1f),
                            enabled = txType != t
                        ) { Text(t.label) }
                    }
                }
                OutlinedTextField(
                    value = deltaText,
                    onValueChange = { deltaText = it.filter { c -> c.isDigit() } },
                    label = { Text("Quantity (${txType.label}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Reference") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val qty = deltaText.toLongOrNull() ?: 0L
            Button(
                onClick = { onConfirm(selectedItem, txType, qty, reason) },
                enabled = qty > 0
            ) { Text("Confirm ${txType.label}") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BorrowItemDialog(
    items: List<InventoryItem>,
    initialItem: InventoryItem,
    onDismiss: () -> Unit,
    onConfirm: (InventoryItem, Long, String, String, String, String, String, String) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val nextWeek = remember {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7) }
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    var selectedItem by remember { mutableStateOf(initialItem) }
    var itemExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    var borrowerName by remember { mutableStateOf("") }
    var borrowerContact by remember { mutableStateOf("") }
    var borrowerDept by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var borrowDate by remember { mutableStateOf(today) }
    var expectedReturnDate by remember { mutableStateOf(nextWeek) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Borrow Barangay Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = itemExpanded, onExpandedChange = { itemExpanded = it }) {
                    OutlinedTextField(
                        value = "${selectedItem.name} (${selectedItem.availableQuantity} avail)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(itemExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = itemExpanded, onDismissRequest = { itemExpanded = false }) {
                        items.filter { it.availableQuantity > 0 }.forEach { itItem ->
                            DropdownMenuItem(
                                text = { Text("${itItem.name} (${itItem.availableQuantity} ${itItem.unit})") },
                                onClick = { selectedItem = itItem; itemExpanded = false }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { c -> c.isDigit() } },
                        label = { Text("Qty *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.5f)
                    )
                    OutlinedTextField(
                        value = borrowerName,
                        onValueChange = { borrowerName = it },
                        label = { Text("Borrower Name *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = borrowerContact, onValueChange = { borrowerContact = it }, label = { Text("Contact") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = borrowerDept, onValueChange = { borrowerDept = it }, label = { Text("Purok / Dept") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = borrowDate, onValueChange = { borrowDate = it }, label = { Text("Borrow Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = expectedReturnDate, onValueChange = { expectedReturnDate = it }, label = { Text("Due Date") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = purpose, onValueChange = { purpose = it }, label = { Text("Purpose") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val qty = qtyText.toLongOrNull() ?: 0L
            Button(
                onClick = { onConfirm(selectedItem, qty, borrowerName, borrowerContact, borrowerDept, purpose, borrowDate, expectedReturnDate) },
                enabled = qty > 0 && borrowerName.isNotBlank()
            ) { Text("Register Borrow") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConditionUpdateDialog(
    items: List<InventoryItem>,
    initialItem: InventoryItem,
    onDismiss: () -> Unit,
    onConfirm: (InventoryItem, ItemCondition, String) -> Unit
) {
    var selectedItem by remember { mutableStateOf(initialItem) }
    var itemExpanded by remember { mutableStateOf(false) }
    var newCond by remember { mutableStateOf(initialItem.conditionEnum) }
    var condExpanded by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Item Condition") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = itemExpanded, onExpandedChange = { itemExpanded = it }) {
                    OutlinedTextField(
                        value = selectedItem.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(itemExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = itemExpanded, onDismissRequest = { itemExpanded = false }) {
                        items.forEach {
                            DropdownMenuItem(text = { Text(it.name) }, onClick = { selectedItem = it; newCond = it.conditionEnum; itemExpanded = false })
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = condExpanded, onExpandedChange = { condExpanded = it }) {
                    OutlinedTextField(
                        value = newCond.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("New Condition") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(condExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = condExpanded, onDismissRequest = { condExpanded = false }) {
                        ItemCondition.entries.forEach {
                            DropdownMenuItem(text = { Text(it.label) }, onClick = { newCond = it; condExpanded = false })
                        }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Inspection Notes") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedItem, newCond, notes) }) { Text("Save Condition") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferLocationDialog(
    items: List<InventoryItem>,
    locations: List<BarangayLocation>,
    initialItem: InventoryItem,
    onDismiss: () -> Unit,
    onConfirm: (InventoryItem, BarangayLocation, String) -> Unit
) {
    var selectedItem by remember { mutableStateOf(initialItem) }
    var itemExpanded by remember { mutableStateOf(false) }
    var targetLoc by remember { mutableStateOf(locations.firstOrNull { it.id != initialItem.locationId } ?: locations.firstOrNull()) }
    var locExpanded by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transfer Item Location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = itemExpanded, onExpandedChange = { itemExpanded = it }) {
                    OutlinedTextField(
                        value = "${selectedItem.name} (${selectedItem.locationName.ifBlank { "None" }})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(itemExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = itemExpanded, onDismissRequest = { itemExpanded = false }) {
                        items.forEach {
                            DropdownMenuItem(text = { Text(it.name) }, onClick = { selectedItem = it; itemExpanded = false })
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = locExpanded, onExpandedChange = { locExpanded = it }) {
                    OutlinedTextField(
                        value = targetLoc?.name ?: "Select destination",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Destination Location") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(locExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = locExpanded, onDismissRequest = { locExpanded = false }) {
                        locations.forEach {
                            DropdownMenuItem(text = { Text(it.name) }, onClick = { targetLoc = it; locExpanded = false })
                        }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Transfer Reason") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { targetLoc?.let { onConfirm(selectedItem, it, notes) } },
                enabled = targetLoc != null
            ) { Text("Transfer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
