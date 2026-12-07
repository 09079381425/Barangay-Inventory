package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BarangayWorkspace
import com.example.data.model.InventoryItem
import com.example.data.model.ItemCondition
import com.example.data.model.MemberRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ItemThumbnail
import com.example.ui.components.KpiStatCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BarangayGold
import com.example.ui.theme.CivicTeal
import com.example.ui.theme.CivicTerracotta
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCobalt
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSlate
import com.example.ui.viewmodel.DashboardSummary
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun DashboardScreen(
    workspace: BarangayWorkspace?,
    role: MemberRole,
    summary: DashboardSummary,
    isWideScreen: Boolean,
    onOpenScanner: () -> Unit,
    onOpenInventory: () -> Unit,
    onAddNewItem: () -> Unit,
    onOpenItemDetail: (InventoryItem) -> Unit,
    onOpenNotifications: () -> Unit
) {
    val timeFmt = SimpleDateFormat("MMM d, h:mm a", Locale.US)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Civic Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(CivicTeal, Color(0xFF17667A), Color(0xFF0A3642))
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text(
                                text = "${role.label.uppercase()} CONSOLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = if (summary.unreadAlertsCount > 0) BarangayGold else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier
                                .clickable(onClick = onOpenNotifications)
                                .testTag("dashboard_alerts_chip")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = "Alerts",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "${summary.unreadAlertsCount} Alerts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = workspace?.name ?: "Barangay Hall Inventory",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Total Valuation: PHP ${"%,.2f".format(summary.totalValuation)} • ${summary.totalUnits} total units tracked",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenScanner,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE3B23C),
                                contentColor = Color(0xFF152024)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_scan_qr_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan QR", fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton(
                            onClick = onAddNewItem,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.18f),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_add_item_button")
                        ) {
                            Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Register Item")
                        }
                    }
                }
            }
        }

        // KPI Metrics Grid (6 core dashboard metrics)
        item {
            val cols = if (isWideScreen) 3 else 2
            val kpis = listOf(
                KpiMeta("Total Items", summary.totalItems.toString(), Icons.Filled.Inventory2, CivicTeal, "${summary.totalUnits} units"),
                KpiMeta("Available", summary.availableItemsCount.toString(), Icons.Filled.CheckCircle, StatusEmerald),
                KpiMeta("Borrowed", summary.borrowedItemsCount.toString(), Icons.AutoMirrored.Filled.AssignmentReturn, StatusCobalt),
                KpiMeta("Damaged / Repair", summary.damagedItemsCount.toString(), Icons.Filled.ReportProblem, StatusAmber),
                KpiMeta("Missing", summary.missingItemsCount.toString(), Icons.AutoMirrored.Filled.HelpOutline, StatusCrimson),
                KpiMeta("Categories", summary.categoriesCount.toString(), Icons.Filled.Category, BarangayGold)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                kpis.chunked(cols).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { kpi ->
                            KpiStatCard(
                                label = kpi.label,
                                value = kpi.value,
                                icon = kpi.icon,
                                accentColor = kpi.color,
                                subtitle = kpi.sub,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Low-Stock & Overdue Notifications Banner
        if (summary.lowStockItems.isNotEmpty() || summary.overdueBorrows.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusAmber)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Attention Required",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        summary.lowStockItems.take(3).forEach { item ->
                            Text(
                                text = "• Low Stock: ${item.name} (${item.availableQuantity} ${item.unit} left, min ${item.minStockLevel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        summary.overdueBorrows.take(3).forEach { br ->
                            Text(
                                text = "• Overdue Return: ${br.itemName} borrowed by ${br.borrowerName} (due ${br.expectedReturnDate})",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusCrimson,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Inventory Statistics & Charts
        item {
            SectionHeader(title = "Inventory Analytics & Charts")
            Spacer(Modifier.height(8.dp))
            if (summary.totalItems == 0) {
                EmptyStateCard(
                    title = "No Inventory Registered Yet",
                    description = "Add your first barangay equipment or supply item to generate QR codes and see live analytics.",
                    actionLabel = "Register First Item",
                    onAction = onAddNewItem
                )
            } else {
                if (isWideScreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ConditionDonutCard(summary, Modifier.weight(1f))
                        CategoryBarsCard(summary, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ConditionDonutCard(summary, Modifier.fillMaxWidth())
                        CategoryBarsCard(summary, Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // Recently Scanned Items
        if (summary.recentlyScannedLogs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently Scanned Items",
                    actionLabel = "Scan QR",
                    onAction = onOpenScanner
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(summary.recentlyScannedLogs, key = { it.id }) { scan ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            modifier = Modifier.width(210.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = scan.itemName.ifBlank { scan.scannedCode },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = scan.scannedCode,
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "By ${scan.scannedByName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recently Added Items
        if (summary.recentlyAddedItems.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently Added Items",
                    actionLabel = "View All",
                    onAction = onOpenInventory
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.recentlyAddedItems.forEach { item ->
                        Card(
                            onClick = { onOpenItemDetail(item) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ItemThumbnail(item = item, size = 48.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${item.itemCode} • ${item.categoryName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusPill(item.statusEnum)
                            }
                        }
                    }
                }
            }
        }

        // Recent Activities
        if (summary.recentActivities.isNotEmpty()) {
            item {
                SectionHeader(title = "Recent Inventory Activities")
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        summary.recentActivities.take(6).forEach { log ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${log.action.replace('_', ' ')} • ${log.itemAffected.ifBlank { log.entityType }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val tsStr = log.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now"
                                    Text(
                                        text = "${log.actorName} • $tsStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class KpiMeta(
    val label: String,
    val value: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color,
    val sub: String? = null
)

@Composable
private fun ConditionDonutCard(summary: DashboardSummary, modifier: Modifier = Modifier) {
    val colors = mapOf(
        ItemCondition.GOOD to StatusEmerald,
        ItemCondition.FAIR to StatusCobalt,
        ItemCondition.NEEDS_REPAIR to StatusAmber,
        ItemCondition.DAMAGED to StatusCrimson,
        ItemCondition.MISSING to StatusSlate
    )
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Asset Condition Breakdown", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val total = summary.conditionDistribution.sumOf { it.second }.coerceAtLeast(1)
                Canvas(modifier = Modifier.size(116.dp)) {
                    val strokeWidth = 22.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    var startAngle = -90f
                    summary.conditionDistribution.forEach { (cond, count) ->
                        if (count > 0) {
                            val sweep = (count.toFloat() / total.toFloat()) * 360f
                            drawArc(
                                color = colors[cond] ?: CivicTeal,
                                startAngle = startAngle,
                                sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                            )
                            startAngle += sweep
                        }
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.conditionDistribution.forEach { (cond, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(colors[cond] ?: CivicTeal)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${cond.label}: $count",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBarsCard(summary: DashboardSummary, modifier: Modifier = Modifier) {
    val maxCount = (summary.categoryDistribution.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Items by Category", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(12.dp))
            summary.categoryDistribution.forEachIndexed { idx, (catName, count) ->
                val barColor = when (idx % 3) {
                    0 -> CivicTeal
                    1 -> BarangayGold
                    else -> CivicTerracotta
                }
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = catName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((count.toFloat() / maxCount.toFloat()).coerceIn(0.06f, 1f))
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}
