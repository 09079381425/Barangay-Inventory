package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BarangayLocation
import com.example.data.model.InventoryCategory
import com.example.data.model.InventoryItem
import com.example.data.model.ItemCondition
import com.example.data.model.ItemStatus
import com.example.data.model.MemberRole
import com.example.ui.components.ConditionBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ItemThumbnail
import com.example.ui.components.QrLabelDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.util.QrCodeHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InventoryScreen(
    items: List<InventoryItem>,
    categories: List<InventoryCategory>,
    locations: List<BarangayLocation>,
    barangayName: String,
    role: MemberRole,
    selectedItemForDetail: InventoryItem?,
    showAddDialogExternal: Boolean,
    onDismissExternalAdd: () -> Unit,
    onSelectItem: (InventoryItem?) -> Unit,
    previewItemCodePattern: (categoryId: String, categoryName: String) -> String,
    onSaveItem: (
        editing: InventoryItem?,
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
        onDone: (InventoryItem) -> Unit
    ) -> Unit,
    onDeleteItem: (InventoryItem) -> Unit,
    onQuickStock: (InventoryItem) -> Unit,
    onQuickBorrow: (InventoryItem) -> Unit,
    onQuickCondition: (InventoryItem) -> Unit,
    onQuickTransfer: (InventoryItem) -> Unit,
    onFeedback: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<String>("ALL") }
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var qrPreviewItem by remember { mutableStateOf<InventoryItem?>(null) }
    var deleteConfirmItem by remember { mutableStateOf<InventoryItem?>(null) }

    val openAddForm = showFormDialog || showAddDialogExternal

    val filteredItems = remember(items, searchQuery, statusFilter) {
        items.filter { item ->
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.itemCode.lowercase().contains(q) ||
                item.qrCode.lowercase().contains(q) ||
                item.categoryName.lowercase().contains(q) ||
                item.locationName.lowercase().contains(q) ||
                item.serialNumber.lowercase().contains(q)
            val matchesStatus = when (statusFilter) {
                "ALL" -> true
                "AVAILABLE" -> item.availableQuantity > 0 && item.conditionEnum != ItemCondition.DAMAGED && item.conditionEnum != ItemCondition.MISSING
                "BORROWED" -> item.borrowedQuantity > 0
                "LOW_STOCK" -> item.lowStock
                "DAMAGED" -> item.conditionEnum == ItemCondition.DAMAGED || item.conditionEnum == ItemCondition.NEEDS_REPAIR
                "MISSING" -> item.conditionEnum == ItemCondition.MISSING
                else -> true
            }
            matchesQuery && matchesStatus
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showFormDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("add_inventory_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Register Inventory Item")
            }
        }
    ) { innerPad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPad)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, Item ID, QR, serial, location...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("inventory_search_input")
            )

            val filters = listOf(
                "ALL" to "All (${items.size})",
                "AVAILABLE" to "Available",
                "BORROWED" to "Borrowed",
                "LOW_STOCK" to "Low Stock",
                "DAMAGED" to "Damaged",
                "MISSING" to "Missing"
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    EmptyStateCard(
                        title = if (items.isEmpty()) "No Inventory Records" else "No Matching Items",
                        description = if (items.isEmpty()) {
                            "Register Barangay equipment, supplies, and assets to automatically generate unique QR labels."
                        } else {
                            "Try clearing your search or status filter."
                        },
                        actionLabel = if (items.isEmpty()) "Register Inventory Item" else null,
                        onAction = if (items.isEmpty()) {
                            { editingItem = null; showFormDialog = true }
                        } else null
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        Card(
                            onClick = { onSelectItem(item) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.testTag("inventory_item_card_${item.itemCode}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ItemThumbnail(item = item, size = 60.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.itemCode,
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        ConditionBadge(item.conditionEnum)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.categoryName} • ${item.locationName.ifBlank { "No location" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StatusPill(item.statusEnum)
                                        Text(
                                            text = "${item.availableQuantity}/${item.quantity} ${item.unit}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { qrPreviewItem = item },
                                    modifier = Modifier.testTag("qr_preview_button_${item.itemCode}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.QrCode2,
                                        contentDescription = "Show QR Label",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (openAddForm) {
        InventoryFormDialog(
            editing = editingItem,
            categories = categories,
            locations = locations,
            previewItemCodePattern = previewItemCodePattern,
            onDismiss = {
                showFormDialog = false
                onDismissExternalAdd()
            },
            onSave = { name, catId, catName, desc, brand, model, serial, qty, minLvl, unit, acqDate, cost, cond, locId, locName, pic, supplier, photo ->
                val wasCreating = editingItem == null
                onSaveItem(
                    editingItem, name, catId, catName, desc, brand, model, serial,
                    qty, minLvl, unit, acqDate, cost, cond, locId, locName, pic, supplier, photo
                ) { savedItem ->
                    showFormDialog = false
                    onDismissExternalAdd()
                    if (wasCreating) {
                        qrPreviewItem = savedItem
                    }
                }
            }
        )
    }

    selectedItemForDetail?.let { item ->
        InventoryDetailDialog(
            item = item,
            role = role,
            onDismiss = { onSelectItem(null) },
            onShowQr = { qrPreviewItem = item },
            onEdit = {
                editingItem = item
                onSelectItem(null)
                showFormDialog = true
            },
            onDelete = {
                onSelectItem(null)
                deleteConfirmItem = item
            },
            onStock = {
                onSelectItem(null)
                onQuickStock(item)
            },
            onBorrow = {
                onSelectItem(null)
                onQuickBorrow(item)
            },
            onCondition = {
                onSelectItem(null)
                onQuickCondition(item)
            },
            onTransfer = {
                onSelectItem(null)
                onQuickTransfer(item)
            }
        )
    }

    qrPreviewItem?.let { item ->
        QrLabelDialog(
            item = item,
            barangayName = barangayName,
            onDismiss = { qrPreviewItem = null },
            onFeedback = onFeedback
        )
    }

    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteConfirmItem = null },
            title = { Text("Delete Inventory Item?") },
            text = { Text("Are you sure you want to permanently remove '${item.name}' (${item.itemCode})? This action is recorded in the Audit Trail.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(item)
                        deleteConfirmItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InventoryFormDialog(
    editing: InventoryItem?,
    categories: List<InventoryCategory>,
    locations: List<BarangayLocation>,
    previewItemCodePattern: (categoryId: String, categoryName: String) -> String,
    onDismiss: () -> Unit,
    onSave: (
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
        photoBase64: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    var name by remember { mutableStateOf(editing?.name ?: "") }
    var selectedCategory by remember {
        mutableStateOf(
            categories.firstOrNull { it.id == editing?.categoryId } ?: categories.firstOrNull()
        )
    }
    var description by remember { mutableStateOf(editing?.description ?: "") }
    var brand by remember { mutableStateOf(editing?.brand ?: "") }
    var model by remember { mutableStateOf(editing?.model ?: "") }
    var serialNumber by remember { mutableStateOf(editing?.serialNumber ?: "") }
    var quantityText by remember { mutableStateOf((editing?.quantity ?: 1L).toString()) }
    var minStockText by remember { mutableStateOf((editing?.minStockLevel ?: 5L).toString()) }
    var unit by remember { mutableStateOf(editing?.unit ?: "pcs") }
    var acquisitionDate by remember { mutableStateOf(editing?.acquisitionDate?.ifBlank { today } ?: today) }
    var acquisitionCostText by remember { mutableStateOf((editing?.acquisitionCost ?: 0.0).toString()) }
    var condition by remember { mutableStateOf(editing?.conditionEnum ?: ItemCondition.GOOD) }
    var selectedLocation by remember {
        mutableStateOf(
            locations.firstOrNull { it.id == editing?.locationId } ?: locations.firstOrNull()
        )
    }
    var personInCharge by remember { mutableStateOf(editing?.personInCharge ?: "") }
    var supplier by remember { mutableStateOf(editing?.supplier ?: "") }
    var photoBase64 by remember { mutableStateOf(editing?.photoBase64) }

    var catExpanded by remember { mutableStateOf(false) }
    var locExpanded by remember { mutableStateOf(false) }
    var condExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = QrCodeHelper.compressPickedImageToBase64(context, uri)
            if (encoded != null) photoBase64 = encoded
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Register Inventory Item" else "Edit Inventory Item") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Automatic Item ID & QR Status Banner
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_item_id_preview_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (editing == null) {
                                "Automatic Item ID & QR Assignment"
                            } else {
                                "Preserved Item ID & QR Code (Locked)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (editing == null) {
                                previewItemCodePattern(
                                    selectedCategory?.id ?: "cat_other",
                                    selectedCategory?.name ?: "Other Supplies"
                                )
                            } else {
                                editing.itemCode
                            },
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (editing == null) {
                                "Unique sequential ID & QR label are generated automatically after registration."
                            } else {
                                "Existing Item ID & QR (${editing.qrCode}) remain unchanged on edit."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Item Photo Picker
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val bmp = remember(photoBase64) { QrCodeHelper.decodeBase64Bitmap(photoBase64) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Selected item photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("pick_item_photo_button")
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (photoBase64 == null) "Upload Photo" else "Change Photo")
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_name_input")
                )

                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit (e.g., pcs, sets, boxes) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_unit_input")
                )

                // Category Dropdown
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = selectedCategory?.name ?: "Other Supplies",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = {
                                    selectedCategory = cat
                                    catExpanded = false
                                }
                            )
                        }
                    }
                }

                // Location Dropdown
                ExposedDropdownMenuBox(expanded = locExpanded, onExpandedChange = { locExpanded = it }) {
                    OutlinedTextField(
                        value = selectedLocation?.name ?: "Unassigned",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Location") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = locExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = locExpanded, onDismissRequest = { locExpanded = false }) {
                        locations.forEach { loc ->
                            DropdownMenuItem(
                                text = { Text(loc.name) },
                                onClick = {
                                    selectedLocation = loc
                                    locExpanded = false
                                }
                            )
                        }
                    }
                }

                // Condition Dropdown
                ExposedDropdownMenuBox(expanded = condExpanded, onExpandedChange = { condExpanded = it }) {
                    OutlinedTextField(
                        value = condition.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Condition *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = condExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = condExpanded, onDismissRequest = { condExpanded = false }) {
                        ItemCondition.entries.forEach { cond ->
                            DropdownMenuItem(
                                text = { Text(cond.label) },
                                onClick = {
                                    condition = cond
                                    condExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it.filter { c -> c.isDigit() } },
                        label = { Text("Quantity *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("item_qty_input")
                    )
                    OutlinedTextField(
                        value = minStockText,
                        onValueChange = { minStockText = it.filter { c -> c.isDigit() } },
                        label = { Text("Min Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = acquisitionCostText,
                        onValueChange = { acquisitionCostText = it },
                        label = { Text("Acq. Cost (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = acquisitionDate,
                        onValueChange = { acquisitionDate = it },
                        label = { Text("Acq. Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Brand") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = serialNumber,
                    onValueChange = { serialNumber = it },
                    label = { Text("Serial Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = personInCharge,
                    onValueChange = { personInCharge = it },
                    label = { Text("Person in Charge") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = supplier,
                    onValueChange = { supplier = it },
                    label = { Text("Supplier") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = quantityText.toLongOrNull()
                    val minLvl = minStockText.toLongOrNull() ?: 5L
                    val cost = acquisitionCostText.toDoubleOrNull() ?: 0.0
                    when {
                        name.isBlank() -> validationError = "Item name is required."
                        qty == null -> validationError = "Enter a valid quantity."
                        else -> onSave(
                            name.trim(),
                            selectedCategory?.id ?: "cat_other",
                            selectedCategory?.name ?: "Other Supplies",
                            description.trim(),
                            brand.trim(),
                            model.trim(),
                            serialNumber.trim(),
                            qty,
                            minLvl,
                            unit.trim().ifBlank { "pcs" },
                            acquisitionDate.trim(),
                            cost,
                            condition,
                            selectedLocation?.id ?: "",
                            selectedLocation?.name ?: "",
                            personInCharge.trim(),
                            supplier.trim(),
                            photoBase64
                        )
                    }
                },
                modifier = Modifier.testTag("save_inventory_item_button")
            ) {
                Text(if (editing == null) "Register & Generate QR" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun InventoryDetailDialog(
    item: InventoryItem,
    role: MemberRole,
    onDismiss: () -> Unit,
    onShowQr: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStock: () -> Unit,
    onBorrow: () -> Unit,
    onCondition: () -> Unit,
    onTransfer: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemThumbnail(item = item, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text(item.itemCode, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(item.statusEnum)
                    ConditionBadge(item.conditionEnum)
                }
                val qrBitmap = remember(item.qrCode) { QrCodeHelper.generateQrBitmap(item.qrCode, 320) }
                if (qrBitmap != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_inline_qr_card")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "QR code for ${item.itemCode}",
                                modifier = Modifier
                                    .size(136.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.itemCode,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                DetailLine("Item ID", item.itemCode)
                DetailLine("Category", item.categoryName)
                DetailLine("Quantity", "${item.availableQuantity} available / ${item.quantity} total ${item.unit}")
                DetailLine("Location", item.locationName.ifBlank { "Unassigned" })
                DetailLine("Date Registered", item.dateRegistered.ifBlank { item.acquisitionDate.ifBlank { "-" } })
                DetailLine("Brand / Model", listOf(item.brand, item.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "-" })
                DetailLine("Serial No.", item.serialNumber.ifBlank { "-" })
                DetailLine("Acquisition", "${item.acquisitionDate.ifBlank { "-" }} • PHP ${"%,.2f".format(item.acquisitionCost)}")
                DetailLine("Custodian", item.personInCharge.ifBlank { "-" })
                DetailLine("Supplier", item.supplier.ifBlank { "-" })
                DetailLine("QR Code Value", item.qrCode)
                if (item.description.isNotBlank()) {
                    DetailLine("Description", item.description)
                }

                Spacer(Modifier.height(6.dp))
                Text("Quick Actions", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onShowQr, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("QR Label")
                    }
                    OutlinedButton(onClick = onStock, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Warehouse, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stock")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onBorrow, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Borrow")
                    }
                    OutlinedButton(onClick = onCondition, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Condition")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onTransfer, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Transfer")
                    }
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
                if (role == MemberRole.ADMIN) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete Record (Admin)")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
