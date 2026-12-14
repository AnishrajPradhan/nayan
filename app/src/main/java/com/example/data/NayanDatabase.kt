package com.example.data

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
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Entity(tableName = "saved_items")
data class SavedItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val note: String,
    val iconType: String = "medication", // medication, kitchen, key, custom
    val colorSlot: Int = 0,              // 0=peach, 1=pink, 2=offline, 3=warning
    val takenDaysMask: Int = 0,          // bit 0 = Mon ... bit 6 = Sun
    val voiceNotePath: String? = null,   // Local .m4a file path recorded by caregiver
    val voiceNoteDurationMs: Long = 0L,  // Duration of recorded caregiver voice note
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,          // 0..23
    val reminderMinute: Int = 0,         // 0..59
    val reminderDaysMask: Int = 0b1111111, // bit 0 = Mon ... bit 6 = Sun
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val subtitle: String,
    val category: String, // memory, vision, face, caregiver, sos
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface SavedItemDao {
    @Query("SELECT * FROM saved_items ORDER BY id ASC")
    fun observeAllItems(): Flow<List<SavedItemEntity>>

    @Query("SELECT * FROM saved_items ORDER BY id ASC")
    suspend fun getAllItemsSync(): List<SavedItemEntity>

    @Query("SELECT * FROM saved_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): SavedItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: SavedItemEntity): Long

    @Update
    suspend fun updateItem(item: SavedItemEntity)

    @Query("DELETE FROM saved_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("SELECT COUNT(*) FROM saved_items")
    suspend fun count(): Int
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 50")
    fun observeRecentLogs(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ActivityLogEntity)
}

@Database(
    entities = [SavedItemEntity::class, ActivityLogEntity::class],
    version = 2,
    exportSchema = false
)
abstract class NayanDatabase : RoomDatabase() {
    abstract fun savedItemDao(): SavedItemDao
    abstract fun activityLogDao(): ActivityLogDao

    companion object {
        @Volatile
        private var INSTANCE: NayanDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_items ADD COLUMN voiceNotePath TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE saved_items ADD COLUMN voiceNoteDurationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_items ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_items ADD COLUMN reminderHour INTEGER NOT NULL DEFAULT 20")
                db.execSQL("ALTER TABLE saved_items ADD COLUMN reminderMinute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_items ADD COLUMN reminderDaysMask INTEGER NOT NULL DEFAULT 127")
            }
        }

        fun getInstance(context: Context): NayanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): NayanDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                NayanDatabase::class.java,
                "nayan_offline.db"
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            getInstance(context).seedInitialDataIfEmpty()
                        }
                    }
                })
                .build()
        }
    }

    suspend fun seedInitialDataIfEmpty() {
        val itemDao = savedItemDao()
        if (itemDao.count() == 0) {
            val now = System.currentTimeMillis()
            // Bitmask: Mon (bit 0 = 1) + Tue (bit 1 = 2) = 3
            itemDao.insertItem(
                SavedItemEntity(
                    name = "Blue Pill Organizer",
                    note = "Evening dose: 1 white tablet after dinner at 8:00 PM.",
                    iconType = "medication",
                    colorSlot = 0,
                    takenDaysMask = 0b0000011,
                    reminderEnabled = true,
                    reminderHour = 20,
                    reminderMinute = 0,
                    reminderDaysMask = 0b1111111,
                    updatedAt = now
                )
            )
            itemDao.insertItem(
                SavedItemEntity(
                    name = "Kitchen Cabinet",
                    note = "Top shelf: morning tea and kettle.",
                    iconType = "kitchen",
                    colorSlot = 1,
                    takenDaysMask = 0b0000011,
                    reminderEnabled = true,
                    reminderHour = 8,
                    reminderMinute = 0,
                    reminderDaysMask = 0b1111111,
                    updatedAt = now - 3_600_000L
                )
            )
            itemDao.insertItem(
                SavedItemEntity(
                    name = "Front Door Keys",
                    note = "Hang on the brass hook beside the mirror.",
                    iconType = "key",
                    colorSlot = 2,
                    takenDaysMask = 0b0000001,
                    reminderEnabled = false,
                    reminderHour = 9,
                    reminderMinute = 0,
                    reminderDaysMask = 0b0011111,
                    updatedAt = now - 7_200_000L
                )
            )

            val logDao = activityLogDao()
            logDao.insertLog(
                ActivityLogEntity(
                    title = "Blue Pill Organizer recognised",
                    subtitle = "Evening reminder spoken aloud (8:00 PM dose)",
                    category = "memory",
                    timestamp = now - 1_200_000L
                )
            )
            logDao.insertLog(
                ActivityLogEntity(
                    title = "Medicine label read",
                    subtitle = "Paracetamol 650 mg — 1 tablet after meals",
                    category = "vision",
                    timestamp = now - 5_400_000L
                )
            )
            logDao.insertLog(
                ActivityLogEntity(
                    title = "Caregiver notes synced on-device",
                    subtitle = "3 household items stored offline for instant recall",
                    category = "caregiver",
                    timestamp = now - 14_400_000L
                )
            )
        }
    }
}
