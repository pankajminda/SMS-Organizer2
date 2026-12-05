package com.opensmsorganizer.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

class SiftConverters {
    @TypeConverter
    fun fromCategory(value: SmsCategory?): String? = value?.name

    @TypeConverter
    fun toCategory(value: String?): SmsCategory? = value?.let { SmsCategory.valueOf(it) }

    @TypeConverter
    fun fromReminderType(value: ReminderType?): String? = value?.name

    @TypeConverter
    fun toReminderType(value: String?): ReminderType? = value?.let { ReminderType.valueOf(it) }
}

@Dao
interface ThreadMetaDao {
    @Query("SELECT * FROM thread_meta")
    fun observeAll(): Flow<List<ThreadMetaEntity>>

    @Query("SELECT * FROM thread_meta")
    suspend fun getAll(): List<ThreadMetaEntity>

    @Query("SELECT * FROM thread_meta WHERE normalizedAddress = :normalized LIMIT 1")
    suspend fun getByAddress(normalized: String): ThreadMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: ThreadMetaEntity)

    @Query("UPDATE thread_meta SET draftText = :draftText WHERE normalizedAddress = :normalized")
    suspend fun updateDraft(normalized: String, draftText: String): Int

    @Query("UPDATE thread_meta SET preferredSimId = :simId WHERE normalizedAddress = :normalized")
    suspend fun updatePreferredSim(normalized: String, simId: Int): Int
}

@Dao
interface ParsedSmsMetaDao {
    @Query("SELECT * FROM parsed_sms_meta")
    suspend fun getAll(): List<ParsedSmsMetaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: ParsedSmsMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ParsedSmsMetaEntity>)

    @Query("UPDATE parsed_sms_meta SET starred = :starred WHERE smsId = :smsId")
    suspend fun setStarred(smsId: Long, starred: Boolean)

    @Query("UPDATE parsed_sms_meta SET reminderCompleted = :completed WHERE smsId = :smsId")
    suspend fun setReminderCompleted(smsId: Long, completed: Boolean)

    @Query("UPDATE parsed_sms_meta SET offerDismissed = 1 WHERE smsId = :smsId")
    suspend fun dismissOffer(smsId: Long)

    @Query("DELETE FROM parsed_sms_meta WHERE smsId IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface CustomRuleDao {
    @Query("SELECT * FROM custom_rules ORDER BY id DESC")
    fun observeRules(): Flow<List<CustomRuleEntity>>

    @Query("SELECT * FROM custom_rules WHERE enabled = 1 ORDER BY id DESC")
    suspend fun getEnabledRules(): List<CustomRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: CustomRuleEntity): Long

    @Query("UPDATE custom_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM custom_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ScheduledSmsDao {
    @Query("SELECT * FROM scheduled_sms ORDER BY scheduledAtMillis ASC")
    fun observeAll(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_sms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledSmsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ScheduledSmsEntity): Long

    @Query("DELETE FROM scheduled_sms WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(
    entities = [
        ThreadMetaEntity::class,
        CustomRuleEntity::class,
        ParsedSmsMetaEntity::class,
        ScheduledSmsEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(SiftConverters::class)
abstract class SiftDatabase : RoomDatabase() {
    abstract fun threadMetaDao(): ThreadMetaDao
    abstract fun parsedSmsMetaDao(): ParsedSmsMetaDao
    abstract fun customRuleDao(): CustomRuleDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE thread_meta ADD COLUMN draftText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE thread_meta ADD COLUMN preferredSimId INTEGER NOT NULL DEFAULT -1")
            }
        }

        @Volatile
        private var instance: SiftDatabase? = null

        fun getInstance(context: Context): SiftDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SiftDatabase::class.java,
                    "sift_sms.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
