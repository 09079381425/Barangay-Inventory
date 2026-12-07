package com.example.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.model.InventoryItem
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "inventory_items",
    indices = [
        Index(value = ["item_id"], unique = true),
        Index(value = ["qr_code_value"]),
        Index(value = ["remote_doc_id"]),
        Index(value = ["barangay_id"])
    ]
)
data class LocalInventoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "local_pk")
    val localPk: Long = 0L,

    @ColumnInfo(name = "remote_doc_id")
    val remoteDocId: String,

    @ColumnInfo(name = "barangay_id")
    val barangayId: String,

    @ColumnInfo(name = "owner_id")
    val ownerId: String,

    @ColumnInfo(name = "member_uids_csv")
    val memberUidsCsv: String,

    @ColumnInfo(name = "item_id")
    val itemId: String,

    @ColumnInfo(name = "qr_code_value")
    val qrCodeValue: String,

    @ColumnInfo(name = "item_name")
    val itemName: String,

    @ColumnInfo(name = "category_id")
    val categoryId: String,

    @ColumnInfo(name = "category_name")
    val categoryName: String,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "brand")
    val brand: String,

    @ColumnInfo(name = "model")
    val model: String,

    @ColumnInfo(name = "serial_number")
    val serialNumber: String,

    @ColumnInfo(name = "quantity")
    val quantity: Long,

    @ColumnInfo(name = "available_quantity")
    val availableQuantity: Long,

    @ColumnInfo(name = "min_stock_level")
    val minStockLevel: Long,

    @ColumnInfo(name = "unit")
    val unit: String,

    @ColumnInfo(name = "acquisition_date")
    val acquisitionDate: String,

    @ColumnInfo(name = "date_registered")
    val dateRegistered: String,

    @ColumnInfo(name = "acquisition_cost")
    val acquisitionCost: Double,

    @ColumnInfo(name = "condition")
    val condition: String,

    @ColumnInfo(name = "location_id")
    val locationId: String,

    @ColumnInfo(name = "location_name")
    val locationName: String,

    @ColumnInfo(name = "person_in_charge")
    val personInCharge: String,

    @ColumnInfo(name = "supplier")
    val supplier: String,

    @ColumnInfo(name = "photo_base64")
    val photoBase64: String?,

    @ColumnInfo(name = "status")
    val status: String,

    @ColumnInfo(name = "created_by_uid")
    val createdByUid: String
) {
    fun toDomainModel(): InventoryItem = InventoryItem(
        id = remoteDocId,
        barangayId = barangayId,
        ownerId = ownerId,
        memberUids = memberUidsCsv.split(",").filter { it.isNotBlank() },
        itemCode = itemId,
        qrCode = qrCodeValue,
        name = itemName,
        categoryId = categoryId,
        categoryName = categoryName,
        description = description,
        brand = brand,
        model = model,
        serialNumber = serialNumber,
        quantity = quantity,
        availableQuantity = availableQuantity,
        minStockLevel = minStockLevel,
        unit = unit,
        acquisitionDate = acquisitionDate,
        dateRegistered = dateRegistered,
        acquisitionCost = acquisitionCost,
        condition = condition,
        locationId = locationId,
        locationName = locationName,
        personInCharge = personInCharge,
        supplier = supplier,
        photoBase64 = photoBase64,
        status = status,
        createdByUid = createdByUid
    )

    companion object {
        fun fromDomainModel(item: InventoryItem): LocalInventoryEntity = LocalInventoryEntity(
            remoteDocId = item.id,
            barangayId = item.barangayId,
            ownerId = item.ownerId,
            memberUidsCsv = item.memberUids.joinToString(","),
            itemId = item.itemCode,
            qrCodeValue = item.qrCode,
            itemName = item.name,
            categoryId = item.categoryId,
            categoryName = item.categoryName,
            description = item.description,
            brand = item.brand,
            model = item.model,
            serialNumber = item.serialNumber,
            quantity = item.quantity,
            availableQuantity = item.availableQuantity,
            minStockLevel = item.minStockLevel,
            unit = item.unit,
            acquisitionDate = item.acquisitionDate,
            dateRegistered = item.dateRegistered.ifBlank { item.acquisitionDate },
            acquisitionCost = item.acquisitionCost,
            condition = item.condition,
            locationId = item.locationId,
            locationName = item.locationName,
            personInCharge = item.personInCharge,
            supplier = item.supplier,
            photoBase64 = item.photoBase64,
            status = item.status,
            createdByUid = item.createdByUid
        )
    }
}

@Dao
interface LocalInventoryDao {
    @Query("SELECT * FROM inventory_items WHERE barangay_id = :barangayId ORDER BY local_pk DESC")
    fun observeByBarangay(barangayId: String): Flow<List<LocalInventoryEntity>>

    @Query(
        """
        SELECT * FROM inventory_items
        WHERE barangay_id = :barangayId
          AND (UPPER(qr_code_value) = UPPER(:code) OR UPPER(item_id) = UPPER(:code))
        LIMIT 1
        """
    )
    suspend fun findByCodeOrQr(barangayId: String, code: String): LocalInventoryEntity?

    @Query("SELECT * FROM inventory_items WHERE item_id = :itemId LIMIT 1")
    suspend fun findByItemId(itemId: String): LocalInventoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(entity: LocalInventoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalInventoryEntity>)

    @Query("DELETE FROM inventory_items WHERE barangay_id = :barangayId")
    suspend fun deleteAllForBarangay(barangayId: String)

    @Query("DELETE FROM inventory_items WHERE remote_doc_id = :remoteDocId")
    suspend fun deleteByRemoteDocId(remoteDocId: String)

    @Transaction
    suspend fun replaceForBarangay(barangayId: String, entities: List<LocalInventoryEntity>) {
        deleteAllForBarangay(barangayId)
        if (entities.isNotEmpty()) {
            upsertAll(entities)
        }
    }
}

@Database(entities = [LocalInventoryEntity::class], version = 1, exportSchema = false)
abstract class LocalInventoryDatabase : RoomDatabase() {
    abstract fun inventoryDao(): LocalInventoryDao

    companion object {
        @Volatile
        private var INSTANCE: LocalInventoryDatabase? = null

        fun getInstance(context: Context): LocalInventoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalInventoryDatabase::class.java,
                    "barangay_inventory_cache.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object ConnectivityChecker {
    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
