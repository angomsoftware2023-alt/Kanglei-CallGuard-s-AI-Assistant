package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedNumberDao {
    @Query("SELECT * FROM blocked_numbers ORDER BY lastAttemptAt DESC")
    fun observeAll(): Flow<List<BlockedNumberEntity>>

    @Query("SELECT * FROM blocked_numbers WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<BlockedNumberEntity?>

    @Query("SELECT * FROM blocked_numbers WHERE normalizedNumber = :normalized LIMIT 1")
    suspend fun findByNormalizedNumber(normalized: String): BlockedNumberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: BlockedNumberEntity): Long

    @Query("UPDATE blocked_numbers SET attemptCount = attemptCount + 1, lastAttemptAt = :now WHERE id = :id")
    suspend fun incrementAttempt(id: Long, now: Long)

    @Query("DELETE FROM blocked_numbers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blocked_numbers WHERE normalizedNumber = :normalized")
    suspend fun deleteByNormalizedNumber(normalized: String)

    @Query("SELECT COUNT(*) FROM blocked_numbers")
    fun observeCount(): Flow<Int>
}

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecent(): Flow<List<CallLogEntity>>

    @Query("SELECT * FROM call_logs WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CallLogEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: CallLogEntity): Long

    @Query("UPDATE call_logs SET outcome = :outcome, durationSeconds = :durationSeconds WHERE id = :id")
    suspend fun updateOutcome(id: Long, outcome: String, durationSeconds: Int)

    @Query("UPDATE call_logs SET aiSummary = :summary WHERE id = :id")
    suspend fun updateSummary(id: Long, summary: String)

    @Query("DELETE FROM call_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_logs")
    suspend fun clearAll()
}

@Database(
    entities = [BlockedNumberEntity::class, CallLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CallGuardDatabase : RoomDatabase() {
    abstract fun blockedNumberDao(): BlockedNumberDao
    abstract fun callLogDao(): CallLogDao

    companion object {
        @Volatile
        private var INSTANCE: CallGuardDatabase? = null

        fun getInstance(context: Context): CallGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CallGuardDatabase::class.java,
                    "callguard.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
