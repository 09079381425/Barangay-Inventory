package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MemberRole(val label: String) {
    ADMIN("Admin"),
    STAFF("Staff");

    companion object {
        fun fromRaw(raw: String?): MemberRole =
            entries.firstOrNull { it.name == raw } ?: STAFF
    }
}

enum class MemberStatus(val label: String) {
    ACTIVE("Active"),
    SUSPENDED("Suspended");

    companion object {
        fun fromRaw(raw: String?): MemberStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class ItemCondition(val label: String) {
    GOOD("Good"),
    FAIR("Fair"),
    NEEDS_REPAIR("Needs Repair"),
    DAMAGED("Damaged"),
    MISSING("Missing");

    companion object {
        fun fromRaw(raw: String?): ItemCondition =
            entries.firstOrNull { it.name == raw } ?: GOOD
    }
}

enum class ItemStatus(val label: String) {
    AVAILABLE("Available"),
    BORROWED("Borrowed"),
    PARTIALLY_BORROWED("Partially Borrowed"),
    MAINTENANCE("Needs Repair"),
    DAMAGED("Damaged"),
    MISSING("Missing"),
    LOW_STOCK("Low Stock");

    companion object {
        fun fromRaw(raw: String?): ItemStatus =
            entries.firstOrNull { it.name == raw } ?: AVAILABLE
    }
}

enum class StockTxType(val label: String) {
    STOCK_IN("Stock In"),
    STOCK_OUT("Stock Out");

    companion object {
        fun fromRaw(raw: String?): StockTxType =
            entries.firstOrNull { it.name == raw } ?: STOCK_IN
    }
}

enum class BorrowStatus(val label: String) {
    BORROWED("Borrowed"),
    RETURNED("Returned");

    companion object {
        fun fromRaw(raw: String?): BorrowStatus =
            entries.firstOrNull { it.name == raw } ?: BORROWED
    }
}

enum class ScanResultStatus {
    FOUND,
    INVALID_UNREGISTERED;

    companion object {
        fun fromRaw(raw: String?): ScanResultStatus =
            entries.firstOrNull { it.name == raw } ?: INVALID_UNREGISTERED
    }
}

enum class NotificationType(val label: String) {
    LOW_STOCK("Low Stock"),
    OVERDUE("Overdue Borrowed"),
    DAMAGED("Damaged Item"),
    MISSING("Missing Item"),
    INVENTORY_UPDATE("Inventory Update");

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: INVENTORY_UPDATE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val activeBarangayId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarangayWorkspace(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val municipality: String = "",
    val lowStockThresholdDefault: Long = 5L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarangayMember(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val memberUid: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val displayName: String = "",
    val email: String = "",
    val role: String = MemberRole.STAFF.name,
    val status: String = MemberStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: MemberRole get() = MemberRole.fromRaw(role)
    val statusEnum: MemberStatus get() = MemberStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class InventoryCategory(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val description: String = "",
    val iconKey: String = "category",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarangayLocation(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val building: String = "",
    val custodian: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val itemCode: String = "",
    val qrCode: String = "",
    val name: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val description: String = "",
    val brand: String = "",
    val model: String = "",
    val serialNumber: String = "",
    val quantity: Long = 0L,
    val availableQuantity: Long = 0L,
    val minStockLevel: Long = 5L,
    val unit: String = "pcs",
    val acquisitionDate: String = "",
    val dateRegistered: String = "",
    val acquisitionCost: Double = 0.0,
    val condition: String = ItemCondition.GOOD.name,
    val locationId: String = "",
    val locationName: String = "",
    val personInCharge: String = "",
    val supplier: String = "",
    val photoBase64: String? = null,
    val status: String = ItemStatus.AVAILABLE.name,
    @ServerTimestamp val lastScannedAt: Timestamp? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val conditionEnum: ItemCondition get() = ItemCondition.fromRaw(condition)
    val statusEnum: ItemStatus get() = ItemStatus.fromRaw(status)
    val borrowedQuantity: Long get() = (quantity - availableQuantity).coerceAtLeast(0L)
    val lowStock: Boolean get() = quantity > 0L && availableQuantity <= minStockLevel
    val totalValue: Double get() = acquisitionCost * quantity.toDouble()
}

@Keep
@IgnoreExtraProperties
data class StockTransaction(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val itemId: String = "",
    val itemCode: String = "",
    val itemName: String = "",
    val type: String = StockTxType.STOCK_IN.name,
    val quantityDelta: Long = 0L,
    val previousQty: Long = 0L,
    val newQty: Long = 0L,
    val reason: String = "",
    val performedByUid: String = "",
    val performedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val typeEnum: StockTxType get() = StockTxType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class BorrowRecord(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val itemId: String = "",
    val itemCode: String = "",
    val itemName: String = "",
    val quantity: Long = 1L,
    val borrowerName: String = "",
    val borrowerContact: String = "",
    val borrowerDepartment: String = "",
    val purpose: String = "",
    val borrowDate: String = "",
    val expectedReturnDate: String = "",
    val actualReturnDate: String? = null,
    val status: String = BorrowStatus.BORROWED.name,
    val handledByUid: String = "",
    val handledByName: String = "",
    val returnedToName: String? = null,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: BorrowStatus get() = BorrowStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ConditionLog(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val itemId: String = "",
    val itemCode: String = "",
    val itemName: String = "",
    val previousCondition: String = ItemCondition.GOOD.name,
    val newCondition: String = ItemCondition.GOOD.name,
    val notes: String = "",
    val changedByUid: String = "",
    val changedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val previousConditionEnum: ItemCondition get() = ItemCondition.fromRaw(previousCondition)
    val newConditionEnum: ItemCondition get() = ItemCondition.fromRaw(newCondition)
}

@Keep
@IgnoreExtraProperties
data class TransferLog(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val itemId: String = "",
    val itemCode: String = "",
    val itemName: String = "",
    val fromLocationId: String = "",
    val fromLocationName: String = "",
    val toLocationId: String = "",
    val toLocationName: String = "",
    val notes: String = "",
    val transferredByUid: String = "",
    val transferredByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScanLog(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val scannedCode: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val resultStatus: String = ScanResultStatus.INVALID_UNREGISTERED.name,
    val scannedByUid: String = "",
    val scannedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resultEnum: ScanResultStatus get() = ScanResultStatus.fromRaw(resultStatus)
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val entityType: String = "",
    val itemAffected: String = "",
    val previousInfo: String = "",
    val updatedInfo: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemNotification(
    @DocumentId val id: String = "",
    val barangayId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = NotificationType.INVENTORY_UPDATE.name,
    val title: String = "",
    val message: String = "",
    val itemId: String = "",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: NotificationType get() = NotificationType.fromRaw(type)
}

object CategoryCodeResolver {
    fun resolve(categoryId: String, categoryName: String): String {
        return when (categoryId) {
            "cat_office" -> "OFF"
            "cat_furniture" -> "FURN"
            "cat_electronics" -> "ELEC"
            "cat_disaster" -> "DRRM"
            "cat_medical" -> "MED"
            "cat_cleaning" -> "CLN"
            "cat_sports" -> "SPRT"
            "cat_other" -> "OTH"
            else -> {
                val lower = categoryName.lowercase()
                when {
                    "office" in lower -> "OFF"
                    "furniture" in lower -> "FURN"
                    "electron" in lower -> "ELEC"
                    "disaster" in lower || "drrm" in lower -> "DRRM"
                    "medic" in lower -> "MED"
                    "clean" in lower -> "CLN"
                    "sport" in lower -> "SPRT"
                    else -> {
                        val cleaned = categoryName.uppercase().replace(Regex("[^A-Z0-9]"), "")
                        cleaned.take(4).ifBlank { "GEN" }
                    }
                }
            }
        }
    }
}
