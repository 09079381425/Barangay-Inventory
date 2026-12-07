package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.local.LocalInventoryDao
import com.example.data.local.LocalInventoryEntity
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
import com.example.data.model.NotificationType
import com.example.data.model.ScanLog
import com.example.data.model.ScanResultStatus
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.data.model.SystemNotification
import com.example.data.model.TransferLog
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ScanLookupSource(val label: String) {
    LOCAL_SQLITE("Local SQLite Cache"),
    CLOUD_DATABASE("Cloud Database"),
    OFFLINE_NOT_FOUND("Offline • Not Cached Locally"),
    NOT_FOUND("Not Registered")
}

class BarangayRepository(
    private val db: FirebaseFirestore,
    private val localDao: LocalInventoryDao? = null,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)

    private fun cleanMap(map: Map<String, Any?>): Map<String, Any> {
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }

    private fun computeItemStatus(
        quantity: Long,
        availableQuantity: Long,
        minStockLevel: Long,
        condition: ItemCondition
    ): ItemStatus = when {
        condition == ItemCondition.MISSING -> ItemStatus.MISSING
        condition == ItemCondition.DAMAGED -> ItemStatus.DAMAGED
        condition == ItemCondition.NEEDS_REPAIR -> ItemStatus.MAINTENANCE
        quantity > 0L && availableQuantity == 0L -> ItemStatus.BORROWED
        availableQuantity < quantity -> ItemStatus.PARTIALLY_BORROWED
        quantity > 0L && availableQuantity <= minStockLevel -> ItemStatus.LOW_STOCK
        else -> ItemStatus.AVAILABLE
    }

    suspend fun ensureWorkspaceInitialized(
        uid: String,
        email: String,
        displayName: String
    ): Result<String> {
        val safeName = displayName.ifBlank { email.substringBefore("@").ifBlank { "Barangay Officer" } }.take(100)
        val defaultBrgyId = sanitizeId("brgy_$uid")
        val userRef = db.collection("users").document(uid)
        var currentPath = "users/$uid"
        var currentOp = OperationType.GET
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Authenticated user mismatch." }
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                val existingBrgyId = userSnap.getString("activeBarangayId").orEmpty()
                if (existingBrgyId.isNotBlank()) {
                    val existingExists = try {
                        currentPath = "barangays/$existingBrgyId"
                        currentOp = OperationType.GET
                        db.collection("barangays").document(existingBrgyId).get().await().exists()
                    } catch (_: Exception) {
                        false
                    }
                    if (existingExists) {
                        return Result.success(existingBrgyId)
                    }
                }
            }

            // Step 1: Ensure default Barangay workspace exists before creating subcollections
            val brgyRef = db.collection("barangays").document(defaultBrgyId)
            currentPath = "barangays/$defaultBrgyId"
            currentOp = OperationType.GET
            val brgySnap = brgyRef.get().await()
            val needsStarterSeed = !brgySnap.exists()
            if (needsStarterSeed) {
                currentOp = OperationType.CREATE
                brgyRef.set(
                    cleanMap(
                        mapOf(
                            "ownerId" to uid,
                            "name" to "Barangay Hall Inventory",
                            "municipality" to "City / Municipality",
                            "lowStockThresholdDefault" to 5L,
                            "memberUids" to listOf(uid),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                ).await()
            }

            // Step 2: Ensure owner ADMIN member document exists before writing categories/locations
            val memberRef = brgyRef.collection("members").document(uid)
            currentPath = "barangays/$defaultBrgyId/members/$uid"
            currentOp = OperationType.GET
            val memberSnap = memberRef.get().await()
            if (!memberSnap.exists()) {
                currentOp = OperationType.CREATE
                memberRef.set(
                    cleanMap(
                        mapOf(
                            "barangayId" to defaultBrgyId,
                            "memberUid" to uid,
                            "ownerId" to uid,
                            "memberUids" to listOf(uid),
                            "displayName" to safeName,
                            "email" to email.take(160),
                            "role" to MemberRole.ADMIN.name,
                            "status" to MemberStatus.ACTIVE.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                ).await()
            }

            // Step 3: Seed starter categories/locations (if new workspace) & save User Profile
            currentPath = "users/$uid"
            currentOp = OperationType.WRITE
            val batch = db.batch()
            if (needsStarterSeed) {
                val starterCategories = listOf(
                    Triple("cat_office", "Office Equipment", "Printers, scanners, typewriters, and filing tools"),
                    Triple("cat_furniture", "Furniture", "Desks, monoblock chairs, tables, and cabinets"),
                    Triple("cat_electronics", "Electronic Devices", "Laptops, radios, PA sound systems, and CCTV"),
                    Triple("cat_disaster", "Disaster Response Equipment", "Generators, rescue boats, flashlights, and megaphones"),
                    Triple("cat_medical", "Medical Supplies", "First aid kits, BP monitors, stretchers, and PPE"),
                    Triple("cat_cleaning", "Cleaning Materials", "Brooms, disinfectants, mops, and trash bins"),
                    Triple("cat_sports", "Sports Equipment", "Basketballs, volleyball nets, and scoreboards"),
                    Triple("cat_other", "Other Supplies", "General barangay supplies and miscellaneous assets")
                )
                starterCategories.forEach { (catId, catName, catDesc) ->
                    batch.set(
                        brgyRef.collection("categories").document(catId),
                        cleanMap(
                            mapOf(
                                "barangayId" to defaultBrgyId,
                                "ownerId" to uid,
                                "memberUids" to listOf(uid),
                                "name" to catName,
                                "description" to catDesc,
                                "iconKey" to catId,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )
                }
                val starterLocations = listOf(
                    Triple("loc_main_hall", "Main Barangay Hall", "Ground Floor"),
                    Triple("loc_drrmo", "DRRMO Storage Room", "Emergency Annex"),
                    Triple("loc_health", "Barangay Health Station", "Clinic Wing")
                )
                starterLocations.forEach { (locId, locName, bldg) ->
                    batch.set(
                        brgyRef.collection("locations").document(locId),
                        cleanMap(
                            mapOf(
                                "barangayId" to defaultBrgyId,
                                "ownerId" to uid,
                                "memberUids" to listOf(uid),
                                "name" to locName,
                                "building" to bldg,
                                "custodian" to safeName,
                                "notes" to "Standard barangay office storage",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )
                }
            }

            if (userSnap.exists()) {
                batch.update(
                    userRef,
                    mapOf(
                        "activeBarangayId" to defaultBrgyId,
                        "email" to email.take(160),
                        "displayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    cleanMap(
                        mapOf(
                            "userId" to uid,
                            "email" to email.take(160),
                            "displayName" to safeName,
                            "activeBarangayId" to defaultBrgyId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }
            batch.commit().await()
            Result.success(defaultBrgyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(e)
        }
    }

    suspend fun switchWorkspace(uid: String, targetBarangayId: String): Result<String> {
        val cleanTarget = targetBarangayId.trim()
        return try {
            requireUserId()
            require(cleanTarget.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid Barangay Workspace ID format." }
            val brgySnap = db.collection("barangays").document(cleanTarget).get().await()
            if (!brgySnap.exists()) {
                return Result.failure(IllegalArgumentException("Barangay workspace '$cleanTarget' not found or you do not have access."))
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "activeBarangayId" to cleanTarget,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(cleanTarget)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- REALTIME OBSERVATION STREAMS ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error -> logAndRethrowIfNeeded(error, OperationType.GET, "users/$uid", uid); throw error }

    fun observeWorkspace(barangayId: String, uid: String): Flow<BarangayWorkspace?> =
        db.collection("barangays").document(barangayId)
            .snapshots()
            .map { it.toObject(BarangayWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error -> logAndRethrowIfNeeded(error, OperationType.GET, "barangays/$barangayId", uid); throw error }

    private inline fun <reified T> observeSubcollection(
        barangayId: String,
        collectionName: String,
        uid: String
    ): Flow<List<T>> = flow {
        val path = "barangays/$barangayId/$collectionName"
        db.collection("barangays").document(barangayId).collection(collectionName)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap -> snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                logAndRethrowIfNeeded(error, OperationType.LIST, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMembers(barangayId: String, uid: String): Flow<List<BarangayMember>> =
        observeSubcollection(barangayId, "members", uid)

    fun observeCategories(barangayId: String, uid: String): Flow<List<InventoryCategory>> =
        observeSubcollection(barangayId, "categories", uid)

    fun observeLocations(barangayId: String, uid: String): Flow<List<BarangayLocation>> =
        observeSubcollection(barangayId, "locations", uid)

    fun observeItems(barangayId: String, uid: String): Flow<List<InventoryItem>> =
        observeSubcollection(barangayId, "items", uid)

    fun observeStockTransactions(barangayId: String, uid: String): Flow<List<StockTransaction>> =
        observeSubcollection(barangayId, "stock_transactions", uid)

    fun observeBorrowRecords(barangayId: String, uid: String): Flow<List<BorrowRecord>> =
        observeSubcollection(barangayId, "borrow_records", uid)

    fun observeConditionLogs(barangayId: String, uid: String): Flow<List<ConditionLog>> =
        observeSubcollection(barangayId, "condition_logs", uid)

    fun observeTransferLogs(barangayId: String, uid: String): Flow<List<TransferLog>> =
        observeSubcollection(barangayId, "transfer_logs", uid)

    fun observeScanLogs(barangayId: String, uid: String): Flow<List<ScanLog>> =
        observeSubcollection(barangayId, "scan_logs", uid)

    fun observeAuditLogs(barangayId: String, uid: String): Flow<List<AuditLog>> =
        observeSubcollection(barangayId, "audit_logs", uid)

    fun observeNotifications(barangayId: String, uid: String): Flow<List<SystemNotification>> =
        observeSubcollection(barangayId, "notifications", uid)

    private fun logAndRethrowIfNeeded(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- LOCAL SQLITE SYNC & QR LOOKUP ---

    suspend fun syncItemsToLocalSqlite(barangayId: String, items: List<InventoryItem>) {
        if (localDao == null) return
        try {
            val entities = items.map { LocalInventoryEntity.fromDomainModel(it) }
            localDao.replaceForBarangay(barangayId, entities)
        } catch (_: Exception) {
            // Best-effort local SQLite mirror sync
        }
    }

    suspend fun lookupItemForScan(
        workspace: BarangayWorkspace,
        rawCode: String,
        isOnline: Boolean
    ): Pair<InventoryItem?, ScanLookupSource> {
        val cleanCode = rawCode.trim()
        if (cleanCode.isEmpty()) return null to ScanLookupSource.NOT_FOUND

        // 1. Search local SQLite database first
        val localHit = try {
            localDao?.findByCodeOrQr(workspace.id, cleanCode)?.toDomainModel()
        } catch (_: Exception) {
            null
        }
        if (localHit != null) {
            return localHit to ScanLookupSource.LOCAL_SQLITE
        }

        // 2. If not found locally and internet is available, query centralized Cloud Firestore
        if (!isOnline) {
            return null to ScanLookupSource.OFFLINE_NOT_FOUND
        }

        val brgyId = workspace.id
        return try {
            val uid = requireUserId()
            val itemsCol = db.collection("barangays").document(brgyId).collection("items")
            val byQr = itemsCol
                .whereArrayContains("memberUids", uid)
                .whereEqualTo("qrCode", cleanCode)
                .limit(1)
                .get()
                .await()
            val doc = byQr.documents.firstOrNull() ?: itemsCol
                .whereArrayContains("memberUids", uid)
                .whereEqualTo("itemCode", cleanCode)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()

            val cloudItem = doc?.toObject(InventoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (cloudItem != null) {
                try {
                    localDao?.upsertItem(LocalInventoryEntity.fromDomainModel(cloudItem))
                } catch (_: Exception) {
                }
                cloudItem to ScanLookupSource.CLOUD_DATABASE
            } else {
                null to ScanLookupSource.NOT_FOUND
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "barangays/$brgyId/items")
            null to ScanLookupSource.NOT_FOUND
        }
    }

    // --- INVENTORY CRUD ---

    suspend fun saveInventoryItem(
        workspace: BarangayWorkspace,
        existingItems: List<InventoryItem>,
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
        actorName: String
    ): Result<InventoryItem> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/items"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 120) { "Item name is required (max 120 chars)." }
            require(quantity in 0..1_000_000) { "Quantity must be between 0 and 1,000,000." }
            require(acquisitionCost >= 0.0) { "Acquisition cost cannot be negative." }

            val brgyRef = db.collection("barangays").document(brgyId)
            val safeMembers = workspace.memberUids.ifEmpty { listOf(workspace.ownerId, uid).distinct() }
            val safeUnit = unit.ifBlank { "pcs" }.take(30)
            val safeMinStock = minStockLevel.coerceIn(0, 100_000)
            val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

            if (editingItem == null) {
                val year = todayDate.take(4)
                val catCode = CategoryCodeResolver.resolve(categoryId, categoryName)
                val maxExistingSeq = existingItems.mapNotNull {
                    it.itemCode.substringAfterLast('-').toLongOrNull()
                }.maxOrNull() ?: 0L
                val seedSeq = (maxExistingSeq + 1L).coerceAtLeast(1L)
                val status = computeItemStatus(quantity, quantity, safeMinStock, condition)

                val createdItem = db.runTransaction { tx ->
                    val counterRef = brgyRef.collection("counters").document("inventory_seq")
                    val counterSnap = tx.get(counterRef)
                    var seq = if (counterSnap.exists()) {
                        (counterSnap.getLong("nextNumber") ?: seedSeq).coerceAtLeast(1L)
                    } else {
                        seedSeq
                    }

                    var candidateCode = ""
                    var registryRef = brgyRef.collection("item_id_registry").document("pending")
                    for (attempt in 0 until 50) {
                        val formatted = "BRGY-$year-$catCode-${seq.toString().padStart(6, '0')}"
                        val candidateRef = brgyRef.collection("item_id_registry").document(formatted)
                        val regSnap = tx.get(candidateRef)
                        val locallyTaken = existingItems.any {
                            it.itemCode.equals(formatted, ignoreCase = true) ||
                                it.qrCode.equals(formatted, ignoreCase = true)
                        }
                        if (!regSnap.exists() && !locallyTaken) {
                            candidateCode = formatted
                            registryRef = candidateRef
                            break
                        }
                        seq++
                    }
                    check(candidateCode.isNotEmpty()) { "Unable to allocate a unique sequential Item ID." }

                    val generatedQr = candidateCode
                    val docRef = brgyRef.collection("items").document()

                    if (counterSnap.exists()) {
                        tx.update(
                            counterRef,
                            mapOf(
                                "nextNumber" to (seq + 1L),
                                "memberUids" to safeMembers,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            counterRef,
                            cleanMap(
                                mapOf(
                                    "barangayId" to brgyId,
                                    "ownerId" to workspace.ownerId,
                                    "memberUids" to safeMembers,
                                    "nextNumber" to (seq + 1L),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }

                    tx.set(
                        registryRef,
                        cleanMap(
                            mapOf(
                                "barangayId" to brgyId,
                                "ownerId" to workspace.ownerId,
                                "memberUids" to safeMembers,
                                "itemCode" to candidateCode,
                                "qrCodeValue" to generatedQr,
                                "itemDocId" to docRef.id,
                                "createdByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )

                    val payload = cleanMap(
                        mapOf(
                            "barangayId" to brgyId,
                            "ownerId" to workspace.ownerId,
                            "memberUids" to safeMembers,
                            "itemCode" to candidateCode,
                            "qrCode" to generatedQr,
                            "name" to cleanName,
                            "categoryId" to categoryId,
                            "categoryName" to categoryName.take(80),
                            "description" to description.take(1000),
                            "brand" to brand.take(80),
                            "model" to model.take(80),
                            "serialNumber" to serialNumber.take(80),
                            "quantity" to quantity,
                            "availableQuantity" to quantity,
                            "minStockLevel" to safeMinStock,
                            "unit" to safeUnit,
                            "acquisitionDate" to acquisitionDate.ifBlank { todayDate }.take(30),
                            "dateRegistered" to todayDate,
                            "acquisitionCost" to acquisitionCost,
                            "condition" to condition.name,
                            "locationId" to locationId,
                            "locationName" to locationName.take(100),
                            "personInCharge" to personInCharge.take(100),
                            "supplier" to supplier.take(120),
                            "photoBase64" to photoBase64?.take(250_000),
                            "status" to status.name,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(docRef, payload)

                    val auditRef = brgyRef.collection("audit_logs").document()
                    tx.set(
                        auditRef,
                        buildAuditMap(
                            brgyId, workspace.ownerId, safeMembers, uid, actorName,
                            "ITEM_CREATED", "INVENTORY_ITEM", "$cleanName ($candidateCode)",
                            "", "Qty: $quantity $safeUnit, QR: $generatedQr"
                        )
                    )

                    val notifRef = brgyRef.collection("notifications").document()
                    if (quantity <= safeMinStock && quantity > 0L) {
                        tx.set(
                            notifRef,
                            buildNotificationMap(
                                brgyId, workspace.ownerId, safeMembers, NotificationType.LOW_STOCK,
                                "Low Stock: $cleanName",
                                "Registered ($candidateCode) with $quantity $safeUnit (min threshold: $safeMinStock).",
                                docRef.id
                            )
                        )
                    } else {
                        tx.set(
                            notifRef,
                            buildNotificationMap(
                                brgyId, workspace.ownerId, safeMembers, NotificationType.INVENTORY_UPDATE,
                                "New Item Registered",
                                "$cleanName ($candidateCode) added to ${locationName.ifBlank { "Barangay Hall" }}.",
                                docRef.id
                            )
                        )
                    }

                    InventoryItem(
                        id = docRef.id,
                        barangayId = brgyId,
                        ownerId = workspace.ownerId,
                        memberUids = safeMembers,
                        itemCode = candidateCode,
                        qrCode = generatedQr,
                        name = cleanName,
                        categoryId = categoryId,
                        categoryName = categoryName.take(80),
                        description = description.take(1000),
                        brand = brand.take(80),
                        model = model.take(80),
                        serialNumber = serialNumber.take(80),
                        quantity = quantity,
                        availableQuantity = quantity,
                        minStockLevel = safeMinStock,
                        unit = safeUnit,
                        acquisitionDate = acquisitionDate.ifBlank { todayDate }.take(30),
                        dateRegistered = todayDate,
                        acquisitionCost = acquisitionCost,
                        condition = condition.name,
                        locationId = locationId,
                        locationName = locationName.take(100),
                        personInCharge = personInCharge.take(100),
                        supplier = supplier.take(120),
                        photoBase64 = photoBase64?.take(250_000),
                        status = status.name,
                        createdByUid = uid
                    )
                }.await()

                try {
                    localDao?.upsertItem(LocalInventoryEntity.fromDomainModel(createdItem))
                } catch (_: Exception) {
                }
                Result.success(createdItem)
            } else {
                // Preserve existing itemCode and qrCode strictly on edit
                val docRef = brgyRef.collection("items").document(editingItem.id)
                val borrowedCount = editingItem.borrowedQuantity
                val newAvailable = (quantity - borrowedCount).coerceIn(0L, quantity)
                val status = computeItemStatus(quantity, newAvailable, safeMinStock, condition)
                val preservedRegDate = editingItem.dateRegistered.ifBlank { editingItem.acquisitionDate }
                val updateMap = cleanMap(
                    mapOf(
                        "name" to cleanName,
                        "categoryId" to categoryId,
                        "categoryName" to categoryName.take(80),
                        "description" to description.take(1000),
                        "brand" to brand.take(80),
                        "model" to model.take(80),
                        "serialNumber" to serialNumber.take(80),
                        "quantity" to quantity,
                        "availableQuantity" to newAvailable,
                        "minStockLevel" to safeMinStock,
                        "unit" to safeUnit,
                        "acquisitionDate" to acquisitionDate.take(30),
                        "dateRegistered" to preservedRegDate.take(30),
                        "acquisitionCost" to acquisitionCost,
                        "condition" to condition.name,
                        "locationId" to locationId,
                        "locationName" to locationName.take(100),
                        "personInCharge" to personInCharge.take(100),
                        "supplier" to supplier.take(120),
                        "photoBase64" to photoBase64?.take(250_000),
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val batch = db.batch()
                batch.update(docRef, updateMap)
                appendAudit(
                    batch, brgyId, workspace.ownerId, safeMembers, uid, actorName,
                    "ITEM_UPDATED", "INVENTORY_ITEM", "$cleanName (${editingItem.itemCode})",
                    "Qty: ${editingItem.quantity}, Cond: ${editingItem.condition}, Loc: ${editingItem.locationName}",
                    "Qty: $quantity, Cond: ${condition.name}, Loc: $locationName"
                )
                batch.commit().await()

                val updatedItem = editingItem.copy(
                    name = cleanName,
                    categoryId = categoryId,
                    categoryName = categoryName.take(80),
                    description = description.take(1000),
                    brand = brand.take(80),
                    model = model.take(80),
                    serialNumber = serialNumber.take(80),
                    quantity = quantity,
                    availableQuantity = newAvailable,
                    minStockLevel = safeMinStock,
                    unit = safeUnit,
                    acquisitionDate = acquisitionDate.take(30),
                    dateRegistered = preservedRegDate.take(30),
                    acquisitionCost = acquisitionCost,
                    condition = condition.name,
                    locationId = locationId,
                    locationName = locationName.take(100),
                    personInCharge = personInCharge.take(100),
                    supplier = supplier.take(120),
                    photoBase64 = photoBase64?.take(250_000),
                    status = status.name
                )
                try {
                    localDao?.upsertItem(LocalInventoryEntity.fromDomainModel(updatedItem))
                } catch (_: Exception) {
                }
                Result.success(updatedItem)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInventoryItem(
        workspace: BarangayWorkspace,
        item: InventoryItem,
        actorName: String
    ): Result<Unit> {
        val path = "barangays/${workspace.id}/items/${item.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("barangays").document(workspace.id).collection("items").document(item.id))
            appendAudit(
                batch, workspace.id, workspace.ownerId, workspace.memberUids, uid, actorName,
                "ITEM_DELETED", "INVENTORY_ITEM", "${item.name} (${item.itemCode})",
                "Qty: ${item.quantity}, Loc: ${item.locationName}", "Deleted (Item ID retired permanently)"
            )
            batch.commit().await()
            try {
                localDao?.deleteByRemoteDocId(item.id)
            } catch (_: Exception) {
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- STOCK IN / STOCK OUT ---

    suspend fun recordStockMovement(
        workspace: BarangayWorkspace,
        item: InventoryItem,
        type: StockTxType,
        delta: Long,
        reason: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/items/${item.id}"
        return try {
            val uid = requireUserId()
            require(delta in 1..100_000) { "Stock change must be between 1 and 100,000." }
            val newQty = if (type == StockTxType.STOCK_IN) item.quantity + delta else item.quantity - delta
            val newAvail = if (type == StockTxType.STOCK_IN) item.availableQuantity + delta else item.availableQuantity - delta
            if (newQty < 0 || newAvail < 0) {
                return Result.failure(IllegalArgumentException("Insufficient available stock (${item.availableQuantity} ${item.unit}) for Stock Out."))
            }
            val newStatus = computeItemStatus(newQty, newAvail, item.minStockLevel, item.conditionEnum)
            val brgyRef = db.collection("barangays").document(brgyId)
            val batch = db.batch()
            batch.update(
                brgyRef.collection("items").document(item.id),
                mapOf(
                    "quantity" to newQty,
                    "availableQuantity" to newAvail,
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val txRef = brgyRef.collection("stock_transactions").document()
            batch.set(
                txRef,
                cleanMap(
                    mapOf(
                        "barangayId" to brgyId,
                        "ownerId" to workspace.ownerId,
                        "memberUids" to workspace.memberUids,
                        "itemId" to item.id,
                        "itemCode" to item.itemCode,
                        "itemName" to item.name,
                        "type" to type.name,
                        "quantityDelta" to delta,
                        "previousQty" to item.quantity,
                        "newQty" to newQty,
                        "reason" to reason.take(300),
                        "performedByUid" to uid,
                        "performedByName" to actorName.ifBlank { "Officer" }.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            appendAudit(
                batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName,
                type.name, "STOCK", "${item.name} (${item.itemCode})",
                "Qty ${item.quantity} (Avail ${item.availableQuantity})",
                "Qty $newQty (Avail $newAvail) • ${reason.ifBlank { type.label }}"
            )
            if (newAvail <= item.minStockLevel) {
                appendNotification(
                    batch, brgyId, workspace.ownerId, workspace.memberUids,
                    NotificationType.LOW_STOCK, "Low Stock Alert: ${item.name}",
                    "Available quantity is now $newAvail ${item.unit} (minimum: ${item.minStockLevel}).", item.id
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- BORROWING & RETURNING ---

    suspend fun borrowItem(
        workspace: BarangayWorkspace,
        item: InventoryItem,
        qty: Long,
        borrowerName: String,
        borrowerContact: String,
        borrowerDepartment: String,
        purpose: String,
        borrowDate: String,
        expectedReturnDate: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/borrow_records"
        return try {
            val uid = requireUserId()
            val cleanBorrower = borrowerName.trim()
            require(cleanBorrower.isNotEmpty() && cleanBorrower.length <= 100) { "Borrower name is required." }
            require(qty in 1..100_000) { "Borrow quantity must be at least 1." }
            if (item.conditionEnum == ItemCondition.DAMAGED || item.conditionEnum == ItemCondition.MISSING) {
                return Result.failure(IllegalArgumentException("Cannot borrow an item marked as ${item.conditionEnum.label}."))
            }
            if (qty > item.availableQuantity) {
                return Result.failure(IllegalArgumentException("Only ${item.availableQuantity} ${item.unit} available to borrow."))
            }
            val newAvail = item.availableQuantity - qty
            val newStatus = computeItemStatus(item.quantity, newAvail, item.minStockLevel, item.conditionEnum)
            val brgyRef = db.collection("barangays").document(brgyId)
            val batch = db.batch()
            batch.update(
                brgyRef.collection("items").document(item.id),
                mapOf(
                    "availableQuantity" to newAvail,
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val borrowRef = brgyRef.collection("borrow_records").document()
            batch.set(
                borrowRef,
                cleanMap(
                    mapOf(
                        "barangayId" to brgyId,
                        "ownerId" to workspace.ownerId,
                        "memberUids" to workspace.memberUids,
                        "itemId" to item.id,
                        "itemCode" to item.itemCode,
                        "itemName" to item.name,
                        "quantity" to qty,
                        "borrowerName" to cleanBorrower,
                        "borrowerContact" to borrowerContact.take(80),
                        "borrowerDepartment" to borrowerDepartment.take(100),
                        "purpose" to purpose.take(300),
                        "borrowDate" to borrowDate.take(30),
                        "expectedReturnDate" to expectedReturnDate.take(30),
                        "status" to BorrowStatus.BORROWED.name,
                        "handledByUid" to uid,
                        "handledByName" to actorName.ifBlank { "Officer" }.take(100),
                        "notes" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            appendAudit(
                batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName,
                "ITEM_BORROWED", "BORROW_RECORD", "${item.name} ($qty ${item.unit})",
                "Available: ${item.availableQuantity}", "Borrowed by $cleanBorrower until $expectedReturnDate"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun returnBorrowedItem(
        workspace: BarangayWorkspace,
        record: BorrowRecord,
        item: InventoryItem?,
        notes: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/borrow_records/${record.id}"
        return try {
            val uid = requireUserId()
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val brgyRef = db.collection("barangays").document(brgyId)
            val batch = db.batch()
            batch.update(
                brgyRef.collection("borrow_records").document(record.id),
                cleanMap(
                    mapOf(
                        "status" to BorrowStatus.RETURNED.name,
                        "actualReturnDate" to today,
                        "returnedToName" to actorName.ifBlank { "Officer" }.take(100),
                        "notes" to notes.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            if (item != null) {
                val newAvail = (item.availableQuantity + record.quantity).coerceAtMost(item.quantity)
                val newStatus = computeItemStatus(item.quantity, newAvail, item.minStockLevel, item.conditionEnum)
                batch.update(
                    brgyRef.collection("items").document(item.id),
                    mapOf(
                        "availableQuantity" to newAvail,
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            appendAudit(
                batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName,
                "ITEM_RETURNED", "BORROW_RECORD", "${record.itemName} (${record.quantity})",
                "Borrowed by ${record.borrowerName}", "Returned on $today"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CONDITION & LOCATION TRANSFER ---

    suspend fun updateItemCondition(
        workspace: BarangayWorkspace,
        item: InventoryItem,
        newCondition: ItemCondition,
        notes: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/items/${item.id}"
        return try {
            val uid = requireUserId()
            val newStatus = computeItemStatus(item.quantity, item.availableQuantity, item.minStockLevel, newCondition)
            val brgyRef = db.collection("barangays").document(brgyId)
            val batch = db.batch()
            batch.update(
                brgyRef.collection("items").document(item.id),
                mapOf(
                    "condition" to newCondition.name,
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logRef = brgyRef.collection("condition_logs").document()
            batch.set(
                logRef,
                cleanMap(
                    mapOf(
                        "barangayId" to brgyId,
                        "ownerId" to workspace.ownerId,
                        "memberUids" to workspace.memberUids,
                        "itemId" to item.id,
                        "itemCode" to item.itemCode,
                        "itemName" to item.name,
                        "previousCondition" to item.condition,
                        "newCondition" to newCondition.name,
                        "notes" to notes.take(300),
                        "changedByUid" to uid,
                        "changedByName" to actorName.ifBlank { "Officer" }.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            appendAudit(
                batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName,
                "CONDITION_UPDATED", "INVENTORY_ITEM", "${item.name} (${item.itemCode})",
                item.conditionEnum.label, newCondition.label
            )
            if (newCondition == ItemCondition.DAMAGED) {
                appendNotification(batch, brgyId, workspace.ownerId, workspace.memberUids, NotificationType.DAMAGED, "Damaged Item Reported", "${item.name} (${item.itemCode}) was marked as Damaged.", item.id)
            } else if (newCondition == ItemCondition.MISSING) {
                appendNotification(batch, brgyId, workspace.ownerId, workspace.memberUids, NotificationType.MISSING, "Missing Item Reported", "${item.name} (${item.itemCode}) was marked as Missing.", item.id)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun transferItemLocation(
        workspace: BarangayWorkspace,
        item: InventoryItem,
        toLocation: BarangayLocation,
        notes: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/items/${item.id}"
        return try {
            val uid = requireUserId()
            val brgyRef = db.collection("barangays").document(brgyId)
            val batch = db.batch()
            batch.update(
                brgyRef.collection("items").document(item.id),
                mapOf(
                    "locationId" to toLocation.id,
                    "locationName" to toLocation.name.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val transferRef = brgyRef.collection("transfer_logs").document()
            batch.set(
                transferRef,
                cleanMap(
                    mapOf(
                        "barangayId" to brgyId,
                        "ownerId" to workspace.ownerId,
                        "memberUids" to workspace.memberUids,
                        "itemId" to item.id,
                        "itemCode" to item.itemCode,
                        "itemName" to item.name,
                        "fromLocationId" to item.locationId,
                        "fromLocationName" to item.locationName.take(100),
                        "toLocationId" to toLocation.id,
                        "toLocationName" to toLocation.name.take(100),
                        "notes" to notes.take(300),
                        "transferredByUid" to uid,
                        "transferredByName" to actorName.ifBlank { "Officer" }.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            appendAudit(
                batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName,
                "LOCATION_TRANSFERRED", "INVENTORY_ITEM", "${item.name} (${item.itemCode})",
                item.locationName.ifBlank { "Unassigned" }, toLocation.name
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- QR SCANNING LOGS ---

    suspend fun recordQrScan(
        workspace: BarangayWorkspace,
        scannedCode: String,
        matchedItem: InventoryItem?,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/scan_logs"
        return try {
            val uid = requireUserId()
            val cleanCode = scannedCode.trim().take(128)
            if (cleanCode.isEmpty()) return Result.success(Unit)
            val brgyRef = db.collection("barangays").document(brgyId)
            val batch = db.batch()
            if (matchedItem != null) {
                batch.update(
                    brgyRef.collection("items").document(matchedItem.id),
                    mapOf(
                        "lastScannedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val scanRef = brgyRef.collection("scan_logs").document()
            batch.set(
                scanRef,
                cleanMap(
                    mapOf(
                        "barangayId" to brgyId,
                        "ownerId" to workspace.ownerId,
                        "memberUids" to workspace.memberUids,
                        "scannedCode" to cleanCode,
                        "itemId" to (matchedItem?.id ?: ""),
                        "itemName" to (matchedItem?.name ?: ""),
                        "resultStatus" to if (matchedItem != null) ScanResultStatus.FOUND.name else ScanResultStatus.INVALID_UNREGISTERED.name,
                        "scannedByUid" to uid,
                        "scannedByName" to actorName.ifBlank { "Officer" }.take(100),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- CATEGORIES & LOCATIONS CRUD ---

    suspend fun saveCategory(
        workspace: BarangayWorkspace,
        editing: InventoryCategory?,
        name: String,
        description: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/categories"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "Category name is required (max 80 chars)." }
            val col = db.collection("barangays").document(brgyId).collection("categories")
            val batch = db.batch()
            if (editing == null) {
                batch.set(
                    col.document(),
                    cleanMap(
                        mapOf(
                            "barangayId" to brgyId,
                            "ownerId" to workspace.ownerId,
                            "memberUids" to workspace.memberUids,
                            "name" to cleanName,
                            "description" to description.take(300),
                            "iconKey" to "category",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
                appendAudit(batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName, "CATEGORY_CREATED", "CATEGORY", cleanName, "", cleanName)
            } else {
                batch.update(
                    col.document(editing.id),
                    mapOf(
                        "name" to cleanName,
                        "description" to description.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                appendAudit(batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName, "CATEGORY_UPDATED", "CATEGORY", cleanName, editing.name, cleanName)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(workspace: BarangayWorkspace, category: InventoryCategory, actorName: String): Result<Unit> {
        val path = "barangays/${workspace.id}/categories/${category.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("barangays").document(workspace.id).collection("categories").document(category.id))
            appendAudit(batch, workspace.id, workspace.ownerId, workspace.memberUids, uid, actorName, "CATEGORY_DELETED", "CATEGORY", category.name, category.name, "Deleted")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveLocation(
        workspace: BarangayWorkspace,
        editing: BarangayLocation?,
        name: String,
        building: String,
        custodian: String,
        notes: String,
        actorName: String
    ): Result<Unit> {
        val brgyId = workspace.id
        val path = "barangays/$brgyId/locations"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 100) { "Location name is required." }
            val col = db.collection("barangays").document(brgyId).collection("locations")
            val batch = db.batch()
            if (editing == null) {
                batch.set(
                    col.document(),
                    cleanMap(
                        mapOf(
                            "barangayId" to brgyId,
                            "ownerId" to workspace.ownerId,
                            "memberUids" to workspace.memberUids,
                            "name" to cleanName,
                            "building" to building.take(100),
                            "custodian" to custodian.take(100),
                            "notes" to notes.take(300),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
                appendAudit(batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName, "LOCATION_CREATED", "LOCATION", cleanName, "", cleanName)
            } else {
                batch.update(
                    col.document(editing.id),
                    mapOf(
                        "name" to cleanName,
                        "building" to building.take(100),
                        "custodian" to custodian.take(100),
                        "notes" to notes.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                appendAudit(batch, brgyId, workspace.ownerId, workspace.memberUids, uid, actorName, "LOCATION_UPDATED", "LOCATION", cleanName, editing.name, cleanName)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLocation(workspace: BarangayWorkspace, location: BarangayLocation, actorName: String): Result<Unit> {
        val path = "barangays/${workspace.id}/locations/${location.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("barangays").document(workspace.id).collection("locations").document(location.id))
            appendAudit(batch, workspace.id, workspace.ownerId, workspace.memberUids, uid, actorName, "LOCATION_DELETED", "LOCATION", location.name, location.name, "Deleted")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- USER MANAGEMENT & SETTINGS ---

    suspend fun addOrUpdateMember(
        workspace: BarangayWorkspace,
        memberUid: String,
        displayName: String,
        email: String,
        role: MemberRole,
        status: MemberStatus,
        actorName: String
    ): Result<Unit> {
        val cleanUid = memberUid.trim()
        val path = "barangays/${workspace.id}/members/$cleanUid"
        return try {
            val uid = requireUserId()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "User UID must contain only letters, digits, _ or -." }
            val cleanName = displayName.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 100) { "Member display name is required." }
            val brgyRef = db.collection("barangays").document(workspace.id)
            val updatedMembers = (workspace.memberUids + cleanUid).distinct().take(25)
            val batch = db.batch()
            batch.update(
                brgyRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val memberRef = brgyRef.collection("members").document(cleanUid)
            val existingSnap = memberRef.get().await()
            if (existingSnap.exists()) {
                batch.update(
                    memberRef,
                    mapOf(
                        "displayName" to cleanName,
                        "email" to email.trim().take(160),
                        "role" to role.name,
                        "status" to status.name,
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    memberRef,
                    cleanMap(
                        mapOf(
                            "barangayId" to workspace.id,
                            "memberUid" to cleanUid,
                            "ownerId" to workspace.ownerId,
                            "memberUids" to updatedMembers,
                            "displayName" to cleanName,
                            "email" to email.trim().take(160),
                            "role" to role.name,
                            "status" to status.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }
            appendAudit(
                batch, workspace.id, workspace.ownerId, updatedMembers, uid, actorName,
                "MEMBER_SAVED", "USER_ROLE", cleanName, "", "${role.name} (${status.name})"
            )
            batch.commit().await()

            if (updatedMembers != workspace.memberUids) {
                val syncCollections = listOf("categories", "locations", "items", "borrow_records", "notifications", "counters")
                for (colName in syncCollections) {
                    val snaps = brgyRef.collection(colName)
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                    if (!snaps.isEmpty) {
                        val syncBatch = db.batch()
                        snaps.documents.forEach { doc ->
                            syncBatch.update(
                                doc.reference,
                                mapOf(
                                    "memberUids" to updatedMembers,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        syncBatch.commit().await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceSettings(
        workspace: BarangayWorkspace,
        name: String,
        municipality: String,
        lowStockDefault: Long,
        actorName: String
    ): Result<Unit> {
        val path = "barangays/${workspace.id}"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 120) { "Barangay name is required." }
            require(lowStockDefault in 1..1000) { "Default low stock threshold must be 1 to 1000." }
            val batch = db.batch()
            batch.update(
                db.collection("barangays").document(workspace.id),
                mapOf(
                    "name" to cleanName,
                    "municipality" to municipality.trim().take(120),
                    "lowStockThresholdDefault" to lowStockDefault,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            appendAudit(
                batch, workspace.id, workspace.ownerId, workspace.memberUids, uid, actorName,
                "SETTINGS_UPDATED", "WORKSPACE", cleanName, workspace.name, "$cleanName ($municipality)"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(workspace: BarangayWorkspace, notifId: String): Result<Unit> {
        val path = "barangays/${workspace.id}/notifications/$notifId"
        return try {
            requireUserId()
            db.collection("barangays").document(workspace.id)
                .collection("notifications").document(notifId)
                .update(mapOf("readFlag" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun buildAuditMap(
        barangayId: String,
        ownerId: String,
        memberUids: List<String>,
        actorUid: String,
        actorName: String,
        action: String,
        entityType: String,
        itemAffected: String,
        previousInfo: String,
        updatedInfo: String
    ): Map<String, Any> = cleanMap(
        mapOf(
            "barangayId" to barangayId,
            "ownerId" to ownerId,
            "memberUids" to memberUids,
            "actorUid" to actorUid,
            "actorName" to actorName.ifBlank { "Officer" }.take(100),
            "action" to action.take(80),
            "entityType" to entityType.take(40),
            "itemAffected" to itemAffected.take(120),
            "previousInfo" to previousInfo.take(500),
            "updatedInfo" to updatedInfo.take(500),
            "createdAt" to FieldValue.serverTimestamp()
        )
    )

    private fun buildNotificationMap(
        barangayId: String,
        ownerId: String,
        memberUids: List<String>,
        type: NotificationType,
        title: String,
        message: String,
        itemId: String
    ): Map<String, Any> = cleanMap(
        mapOf(
            "barangayId" to barangayId,
            "ownerId" to ownerId,
            "memberUids" to memberUids,
            "type" to type.name,
            "title" to title.take(120),
            "message" to message.take(400),
            "itemId" to itemId.take(128),
            "readFlag" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    )

    private fun appendAudit(
        batch: com.google.firebase.firestore.WriteBatch,
        barangayId: String,
        ownerId: String,
        memberUids: List<String>,
        actorUid: String,
        actorName: String,
        action: String,
        entityType: String,
        itemAffected: String,
        previousInfo: String,
        updatedInfo: String
    ) {
        val ref = db.collection("barangays").document(barangayId).collection("audit_logs").document()
        batch.set(
            ref,
            buildAuditMap(barangayId, ownerId, memberUids, actorUid, actorName, action, entityType, itemAffected, previousInfo, updatedInfo)
        )
    }

    private fun appendNotification(
        batch: com.google.firebase.firestore.WriteBatch,
        barangayId: String,
        ownerId: String,
        memberUids: List<String>,
        type: NotificationType,
        title: String,
        message: String,
        itemId: String
    ) {
        val ref = db.collection("barangays").document(barangayId).collection("notifications").document()
        batch.set(
            ref,
            buildNotificationMap(barangayId, ownerId, memberUids, type, title, message, itemId)
        )
    }
}
