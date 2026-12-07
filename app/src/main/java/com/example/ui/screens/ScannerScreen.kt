package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.firestore.ScanLookupSource
import com.example.data.model.InventoryItem
import com.example.data.model.ScanLog
import com.example.data.model.ScanResultStatus
import com.example.ui.components.ConditionBadge
import com.example.ui.components.ItemThumbnail
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusCrimsonBg
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import com.example.ui.viewmodel.ScanOutcome
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ScannerScreen(
    scanOutcome: ScanOutcome?,
    scanLogs: List<ScanLog>,
    onCodeScanned: (String) -> Unit,
    onClearOutcome: () -> Unit,
    onOpenItemDetail: (InventoryItem) -> Unit,
    onQuickStock: (InventoryItem) -> Unit,
    onQuickBorrow: (InventoryItem) -> Unit,
    onQuickCondition: (InventoryItem) -> Unit,
    onQuickTransfer: (InventoryItem) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val timeFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }

    var lastCode by remember { mutableStateOf("") }
    var lastTimeMs by remember { mutableLongStateOf(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Camera Scanner Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Barangay QR Scanner", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Point camera at a printed QR property label",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasCameraPermission) {
                            IconButton(
                                onClick = { torchEnabled = !torchEnabled },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("scanner_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                    contentDescription = "Toggle Flashlight",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (hasCameraPermission) {
                        val cameraController = remember(context) {
                            LifecycleCameraController(context).apply {
                                cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                                setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                            }
                        }
                        val barcodeScanner = remember {
                            val options = BarcodeScannerOptions.Builder()
                                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                .build()
                            BarcodeScanning.getClient(options)
                        }

                        DisposableEffect(lifecycleOwner, cameraController, barcodeScanner) {
                            val mainExecutor = ContextCompat.getMainExecutor(context)
                            cameraController.bindToLifecycle(lifecycleOwner)
                            cameraController.setImageAnalysisAnalyzer(
                                mainExecutor,
                                MlKitAnalyzer(
                                    listOf(barcodeScanner),
                                    CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                                    mainExecutor
                                ) { result ->
                                    val codes = result?.getValue(barcodeScanner)
                                    val firstRaw = codes?.firstOrNull()?.rawValue?.trim()
                                    if (!firstRaw.isNullOrEmpty()) {
                                        val now = System.currentTimeMillis()
                                        if (firstRaw != lastCode || now - lastTimeMs > 2800L) {
                                            lastCode = firstRaw
                                            lastTimeMs = now
                                            onCodeScanned(firstRaw)
                                        }
                                    }
                                }
                            )
                            onDispose {
                                cameraController.clearImageAnalysisAnalyzer()
                                cameraController.unbind()
                                barcodeScanner.close()
                            }
                        }

                        DisposableEffect(torchEnabled, cameraController) {
                            try {
                                cameraController.enableTorch(torchEnabled)
                            } catch (_: Exception) {
                            }
                            onDispose { }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PreviewView(ctx).apply {
                                        controller = cameraController
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val boxSize = size.minDimension * 0.62f
                                val left = (size.width - boxSize) / 2f
                                val top = (size.height - boxSize) / 2f
                                drawRoundRect(
                                    color = Color(0xFFE3B23C),
                                    topLeft = Offset(left, top),
                                    size = Size(boxSize, boxSize),
                                    cornerRadius = CornerRadius(24f, 24f),
                                    style = Stroke(width = 6f)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = "Camera Required",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(42.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (permissionDeniedOnce) {
                                        "Camera permission was denied. Enable camera access or use manual QR lookup below."
                                    } else {
                                        "Camera access is needed to scan printed Barangay QR labels."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.testTag("grant_camera_permission_button")
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Enable Camera Scanner")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            label = { Text("Enter QR Payload or Item ID") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_qr_lookup_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                if (manualCode.isNotBlank()) {
                                    onCodeScanned(manualCode.trim())
                                }
                            },
                            modifier = Modifier.testTag("manual_qr_lookup_button")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = "Lookup")
                        }
                    }
                }
            }
        }

        // Scan Outcome Card (Found vs Invalid/Unregistered)
        if (scanOutcome != null) {
            item {
                val matched = scanOutcome.matchedItem
                if (matched != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(2.dp, StatusEmerald),
                        modifier = Modifier.testTag("scan_result_found_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Surface(color = StatusEmeraldBg, shape = RoundedCornerShape(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Item Identified • ${scanOutcome.lookupSource.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = StatusEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ItemThumbnail(item = matched, size = 68.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(matched.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${matched.itemCode} • ${matched.categoryName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(matched.statusEnum)
                                        ConditionBadge(matched.conditionEnum)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Qty: ${matched.availableQuantity} available / ${matched.quantity} ${matched.unit}  •  Location: ${matched.locationName.ifBlank { "Unassigned" }}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Registered: ${matched.dateRegistered.ifBlank { matched.acquisitionDate.ifBlank { "-" } }}  •  QR: ${matched.qrCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { onQuickStock(matched) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Warehouse, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stock")
                                }
                                OutlinedButton(onClick = { onQuickBorrow(matched) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Borrow")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { onQuickCondition(matched) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Condition")
                                }
                                OutlinedButton(onClick = { onQuickTransfer(matched) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Transfer")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = { onOpenItemDetail(matched) }) {
                                    Text("Full Details")
                                }
                                TextButton(onClick = onClearOutcome) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StatusCrimsonBg),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, StatusCrimson),
                        modifier = Modifier.testTag("scan_result_error_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            val isOfflineMiss = scanOutcome.lookupSource == ScanLookupSource.OFFLINE_NOT_FOUND
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Error, contentDescription = null, tint = StatusCrimson)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isOfflineMiss) {
                                        "Not Cached Locally (Offline)"
                                    } else {
                                        "Invalid or Unregistered QR Code"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StatusCrimson,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (isOfflineMiss) {
                                    "Code '${scanOutcome.scannedCode}' is not in the local SQLite database while offline. Connect to the internet to query the central database."
                                } else {
                                    "Scanned code '${scanOutcome.scannedCode}' is not registered in this Barangay's local or cloud database."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusCrimson
                            )
                            TextButton(onClick = onClearOutcome) {
                                Text("Dismiss", color = StatusCrimson)
                            }
                        }
                    }
                }
            }
        }

        // Scan History
        item {
            SectionHeader(title = "QR Scan History (${scanLogs.size})")
        }
        if (scanLogs.isEmpty()) {
            item {
                Text(
                    text = "No QR scans recorded yet. Scan a label or enter an Item ID above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(scanLogs.take(20), key = { it.id }) { log ->
                val isFound = log.resultEnum == ScanResultStatus.FOUND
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
                            imageVector = if (isFound) Icons.Filled.CheckCircle else Icons.Filled.Error,
                            contentDescription = log.resultStatus,
                            tint = if (isFound) StatusEmerald else StatusCrimson,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFound) log.itemName else "Unregistered QR",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = log.scannedCode,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = log.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Just now",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
