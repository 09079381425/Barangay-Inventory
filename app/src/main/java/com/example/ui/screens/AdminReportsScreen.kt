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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditLog
import com.example.data.model.BarangayMember
import com.example.data.model.BarangayWorkspace
import com.example.data.model.BorrowRecord
import com.example.data.model.InventoryItem
import com.example.data.model.MemberRole
import com.example.data.model.MemberStatus
import com.example.data.model.StockTransaction
import com.example.data.model.SystemNotification
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.DashboardSummary
import com.example.util.BarangayReportType
import com.example.util.ReportExporter
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminReportsScreen(
    workspace: BarangayWorkspace?,
    currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    role: MemberRole,
    items: List<InventoryItem>,
    borrows: List<BorrowRecord>,
    stockTx: List<StockTransaction>,
    audits: List<AuditLog>,
    notifications: List<SystemNotification>,
    members: List<BarangayMember>,
    summary: DashboardSummary,
    initialTab: Int = 0,
    onMarkNotificationRead: (String) -> Unit,
    onSaveMember: (String, String, String, MemberRole, MemberStatus, () -> Unit) -> Unit,
    onUpdateSettings: (String, String, Long, () -> Unit) -> Unit,
    onSwitchWorkspace: (String, () -> Unit) -> Unit,
    onSignOut: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val timeFmt = remember { SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US) }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = listOf("Reports", "Notifications", "Audit Trail", "Users & Settings")

    var selectedReport by remember { mutableStateOf(BarangayReportType.COMPLETE_INVENTORY) }
    var reportMenuExpanded by remember { mutableStateOf(false) }

    var showMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<BarangayMember?>(null) }
    var showSwitchDialog by remember { mutableStateOf(false) }

    val barangayName = workspace?.name ?: "Barangay Hall Inventory"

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
            // 1. REPORTS & ANALYTICS (12 Reports + PDF / Excel CSV / Print)
            0 -> {
                val reportTable = remember(selectedReport, items, borrows, stockTx, audits) {
                    ReportExporter.buildReportTable(selectedReport, items, borrows, stockTx, audits)
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Generate & Export Reports", style = MaterialTheme.typography.titleMedium)
                                ExposedDropdownMenuBox(
                                    expanded = reportMenuExpanded,
                                    onExpandedChange = { reportMenuExpanded = it }
                                ) {
                                    OutlinedTextField(
                                        value = selectedReport.title,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Select Report Type") },
                                        supportingText = { Text(selectedReport.subtitle) },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(reportMenuExpanded) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .testTag("report_selector_dropdown")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = reportMenuExpanded,
                                        onDismissRequest = { reportMenuExpanded = false }
                                    ) {
                                        BarangayReportType.entries.forEach { rType ->
                                            DropdownMenuItem(
                                                text = {
                                                    Column {
                                                        Text(rType.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                        Text(rType.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                },
                                                onClick = {
                                                    selectedReport = rType
                                                    reportMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            ReportExporter.exportPdfAndShare(context, reportTable, barangayName)
                                                .onFailure { onFeedback(it.localizedMessage ?: "PDF export failed") }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_report_pdf_button")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF")
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            ReportExporter.exportCsvAndShare(context, reportTable, barangayName)
                                                .onFailure { onFeedback(it.localizedMessage ?: "Excel CSV export failed") }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_report_excel_button")
                                    ) {
                                        Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Excel")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            ReportExporter.printReport(context, reportTable, barangayName)
                                                .onFailure { onFeedback(it.localizedMessage ?: "Print failed") }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("print_report_button")
                                    ) {
                                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Print")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = reportTable.summaryLine,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    item {
                        SectionHeader("Report Preview (${reportTable.rows.size} rows)")
                    }

                    if (reportTable.rows.isEmpty()) {
                        item {
                            Text(
                                text = "No matching records for ${selectedReport.title}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(reportTable.rows.take(40)) { row ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = row.firstOrNull().orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = row.drop(1).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. NOTIFICATIONS
            1 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (summary.lowStockItems.isNotEmpty() || summary.overdueBorrows.isNotEmpty() || summary.damagedItemsCount > 0 || summary.missingItemsCount > 0) {
                    item {
                        SectionHeader("Live Condition & Stock Alerts")
                    }
                    items(summary.lowStockItems, key = { "n_low_${it.id}" }) { item ->
                        AlertRowCard("Low Stock: ${item.name}", "${item.availableQuantity} ${item.unit} remaining (threshold ${item.minStockLevel}).", StatusAmber)
                    }
                    items(summary.overdueBorrows, key = { "n_od_${it.id}" }) { br ->
                        AlertRowCard("Overdue Borrowed Item: ${br.itemName}", "Borrowed by ${br.borrowerName}, due ${br.expectedReturnDate}.", StatusCrimson)
                    }
                }
                item {
                    SectionHeader("Activity & System Notifications (${notifications.size})")
                }
                if (notifications.isEmpty()) {
                    item {
                        Text(
                            text = "No persisted system notifications yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(notifications, key = { it.id }) { notif ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (notif.readFlag) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                    Text(notif.message, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = notif.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!notif.readFlag) {
                                    IconButton(onClick = { onMarkNotificationRead(notif.id) }) {
                                        Icon(Icons.Filled.MarkEmailRead, contentDescription = "Mark as read", tint = StatusEmerald)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. AUDIT TRAIL
            2 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    SectionHeader("Immutable System Audit Trail (${audits.size})")
                }
                if (audits.isEmpty()) {
                    item {
                        Text(
                            text = "No audit events logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(audits, key = { it.id }) { log ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = log.action.replace('_', ' '),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = log.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "User: ${log.actorName}  •  Item: ${log.itemAffected.ifBlank { log.entityType }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (log.previousInfo.isNotBlank() || log.updatedInfo.isNotBlank()) {
                                    Text(
                                        text = "${log.previousInfo.ifBlank { "New" }} -> ${log.updatedInfo}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. USER MANAGEMENT & SETTINGS
            3 -> {
                var brgyNameInput by remember(workspace?.name) { mutableStateOf(workspace?.name ?: "Barangay Hall Inventory") }
                var brgyMuniInput by remember(workspace?.municipality) { mutableStateOf(workspace?.municipality ?: "") }
                var lowStockInput by remember(workspace?.lowStockThresholdDefault) {
                    mutableStateOf((workspace?.lowStockThresholdDefault ?: 5L).toString())
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Account & Workspace Info Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(userDisplayName.ifBlank { "Barangay Officer" }, style = MaterialTheme.typography.titleMedium)
                                        Text("$userEmail • Role: ${role.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Workspace ID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(workspace?.id ?: "-", fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = {
                                        workspace?.id?.let {
                                            clipboard.setText(AnnotatedString(it))
                                            onFeedback("Workspace ID copied.")
                                        }
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Workspace ID")
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Your User UID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(currentUserId, fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString(currentUserId))
                                        onFeedback("User UID copied.")
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy User UID")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { showSwitchDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Switch Workspace")
                                    }
                                    Button(
                                        onClick = onSignOut,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("sign_out_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sign Out")
                                    }
                                }
                            }
                        }
                    }

                    // Role-Based User Accounts (Admin)
                    item {
                        SectionHeader(
                            title = "Authorized Staff & Admins (${members.size})",
                            actionLabel = if (role == MemberRole.ADMIN) "+ Add Staff" else null,
                            onAction = if (role == MemberRole.ADMIN) {
                                { editingMember = null; showMemberDialog = true }
                            } else null
                        )
                    }
                    items(members, key = { it.id }) { mem ->
                        Card(
                            onClick = {
                                if (role == MemberRole.ADMIN) {
                                    editingMember = mem
                                    showMemberDialog = true
                                }
                            },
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
                                    Text(mem.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${mem.email.ifBlank { mem.memberUid }} • ${mem.statusEnum.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = if (mem.roleEnum == MemberRole.ADMIN) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = mem.roleEnum.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // System Settings (Admin)
                    if (role == MemberRole.ADMIN) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Barangay Office Settings", style = MaterialTheme.typography.titleMedium)
                                    }
                                    OutlinedTextField(
                                        value = brgyNameInput,
                                        onValueChange = { brgyNameInput = it },
                                        label = { Text("Barangay Office Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = brgyMuniInput,
                                        onValueChange = { brgyMuniInput = it },
                                        label = { Text("City / Municipality") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = lowStockInput,
                                        onValueChange = { lowStockInput = it.filter { c -> c.isDigit() } },
                                        label = { Text("Default Low Stock Threshold") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            val thresh = (lowStockInput.toLongOrNull() ?: 5L).coerceIn(1L, 1000L)
                                            onUpdateSettings(brgyNameInput, brgyMuniInput, thresh) {}
                                        },
                                        enabled = brgyNameInput.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Save System Settings")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMemberDialog) {
        var uidInput by remember { mutableStateOf(editingMember?.memberUid ?: "") }
        var nameInput by remember { mutableStateOf(editingMember?.displayName ?: "") }
        var emailInput by remember { mutableStateOf(editingMember?.email ?: "") }
        var roleInput by remember { mutableStateOf(editingMember?.roleEnum ?: MemberRole.STAFF) }
        var statusInput by remember { mutableStateOf(editingMember?.statusEnum ?: MemberStatus.ACTIVE) }

        AlertDialog(
            onDismissRequest = { showMemberDialog = false },
            icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
            title = { Text(if (editingMember == null) "Authorize Barangay Staff / Admin" else "Update Member Role") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { uidInput = it },
                        label = { Text("User Firebase UID *") },
                        enabled = editingMember == null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Google Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MemberRole.entries.forEach { r ->
                            FilledTonalButton(
                                onClick = { roleInput = r },
                                enabled = roleInput != r,
                                modifier = Modifier.weight(1f)
                            ) { Text(r.label) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MemberStatus.entries.forEach { s ->
                            OutlinedButton(
                                onClick = { statusInput = s },
                                enabled = statusInput != s,
                                modifier = Modifier.weight(1f)
                            ) { Text(s.label) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveMember(uidInput, nameInput, emailInput, roleInput, statusInput) {
                            showMemberDialog = false
                        }
                    },
                    enabled = uidInput.isNotBlank() && nameInput.isNotBlank()
                ) { Text("Save Member") }
            },
            dismissButton = { TextButton(onClick = { showMemberDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSwitchDialog) {
        var targetId by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSwitchDialog = false },
            title = { Text("Switch Barangay Workspace") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a Barangay Workspace ID where an Admin has already authorized your User UID.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = targetId,
                        onValueChange = { targetId = it },
                        label = { Text("Workspace ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSwitchWorkspace(targetId) { showSwitchDialog = false } },
                    enabled = targetId.isNotBlank()
                ) { Text("Switch") }
            },
            dismissButton = { TextButton(onClick = { showSwitchDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AlertRowCard(title: String, message: String, accent: androidx.compose.ui.graphics.Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}
