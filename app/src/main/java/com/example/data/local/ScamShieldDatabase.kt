package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.domain.CachedBlacklistRecord
import com.example.domain.RiskLevel
import com.example.domain.ScamCategory
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "blacklist_cache")
data class BlacklistCacheEntity(
    @PrimaryKey val normalizedPhone: String,
    val displayPhone: String,
    val category: String,
    val riskLevel: String,
    val description: String,
    val reportCount: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): CachedBlacklistRecord = CachedBlacklistRecord(
        normalizedPhone = normalizedPhone,
        displayPhone = displayPhone,
        category = ScamCategory.fromRaw(category),
        riskLevel = RiskLevel.fromRaw(riskLevel),
        description = description,
        reportCount = reportCount
    )
}

@Entity(tableName = "pending_alerts")
data class PendingAlertEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val phoneNumber: String,
    val eventType: String,
    val riskLevel: String,
    val riskScore: Int,
    val category: String,
    val reasonSummary: String,
    val messageSnippet: String?,
    val capturedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface BlacklistCacheDao {
    @Query("SELECT * FROM blacklist_cache WHERE normalizedPhone = :normalizedPhone LIMIT 1")
    suspend fun findByNormalizedPhone(normalizedPhone: String): BlacklistCacheEntity?

    @Query("SELECT * FROM blacklist_cache ORDER BY reportCount DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<BlacklistCacheEntity>>

    @Query("SELECT COUNT(*) FROM blacklist_cache")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<BlacklistCacheEntity>)

    @Query("DELETE FROM blacklist_cache")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<BlacklistCacheEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}

@Dao
interface PendingAlertDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alert: PendingAlertEntity): Long

    @Query("SELECT * FROM pending_alerts ORDER BY capturedAtMillis ASC")
    suspend fun getAllPending(): List<PendingAlertEntity>

    @Query("DELETE FROM pending_alerts WHERE localId = :localId")
    suspend fun deleteById(localId: Long)
}

@Database(
    entities = [BlacklistCacheEntity::class, PendingAlertEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ScamShieldDatabase : RoomDatabase() {
    abstract fun blacklistCacheDao(): BlacklistCacheDao
    abstract fun pendingAlertDao(): PendingAlertDao

    companion object {
        @Volatile
        private var INSTANCE: ScamShieldDatabase? = null

        fun getInstance(context: Context): ScamShieldDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScamShieldDatabase::class.java,
                    "khien_so_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
