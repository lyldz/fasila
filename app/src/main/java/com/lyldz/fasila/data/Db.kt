package com.lyldz.fasila.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "fasting_sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val startEpochMs: Long,
    val endEpochMs: Long? = null,
    val targetMinutes: Int,
    val protocolId: String,
    val phaseType: String,
    val mood: String? = null,
    val note: String? = null,
    val completedTarget: Boolean = false,
    val source: Int = SOURCE_APP
) {
    companion object {
        const val SOURCE_APP = 0
        const val SOURCE_NOTIFICATION = 1
        const val SOURCE_ALERT = 2
        const val SOURCE_TILE = 3
        const val SOURCE_WIDGET = 4
        const val SOURCE_MANUAL = 5
        const val SOURCE_BACKUP = 6
    }
}

@Entity(tableName = "rest_days")
data class RestDayEntity(
    @PrimaryKey
    val epochDay: Long,
    val note: String? = null,
    val createdAtMs: Long
)

@Dao
interface FasilaDao {

    @Query("SELECT * FROM fasting_sessions WHERE endEpochMs IS NULL ORDER BY startEpochMs DESC LIMIT 1")
    fun observeActiveSession(): Flow<SessionEntity?>

    @Query("SELECT * FROM fasting_sessions WHERE endEpochMs IS NULL ORDER BY startEpochMs DESC LIMIT 1")
    suspend fun getActiveSession(): SessionEntity?

    @Query("SELECT * FROM fasting_sessions WHERE endEpochMs IS NOT NULL AND phaseType = 'FASTING' ORDER BY endEpochMs DESC")
    fun observeCompletedFasts(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM fasting_sessions ORDER BY startEpochMs DESC")
    suspend fun getAllSessions(): List<SessionEntity>

    @Query("SELECT * FROM fasting_sessions WHERE id = :id")
    suspend fun getSessionById(id: Long): SessionEntity?

    /** Verilen pencereyle kesişen bitmiş oturumların en geç bitiş anı. */
    @Query(
        "SELECT MAX(endEpochMs) FROM fasting_sessions WHERE endEpochMs IS NOT NULL " +
            "AND startEpochMs < :windowEndMs AND endEpochMs > :windowStartMs"
    )
    suspend fun latestEndedAtMsInWindow(windowStartMs: Long, windowEndMs: Long): Long?

    /** Aynı [startEpochMs, endEpochMs] aralığında tamamlanmış oruç kaydı var mı (idempotent sync). */
    @Query(
        "SELECT COUNT(*) FROM fasting_sessions WHERE phaseType = 'FASTING' " +
            "AND startEpochMs = :startEpochMs AND endEpochMs = :endEpochMs"
    )
    suspend fun countCompletedFast(startEpochMs: Long, endEpochMs: Long): Int

    @Query("SELECT * FROM rest_days ORDER BY epochDay DESC")
    fun observeRestDays(): Flow<List<RestDayEntity>>

    @Query("SELECT * FROM rest_days ORDER BY epochDay DESC")
    suspend fun getAllRestDays(): List<RestDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(entity: SessionEntity): Long

    @Query("DELETE FROM fasting_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRestDay(entity: RestDayEntity)

    @Query("DELETE FROM rest_days WHERE epochDay = :epochDay")
    suspend fun deleteRestDay(epochDay: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM rest_days WHERE epochDay = :epochDay)")
    suspend fun isRestDay(epochDay: Long): Boolean

    @Query("DELETE FROM fasting_sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM rest_days")
    suspend fun clearRestDays()

    @Transaction
    suspend fun replaceAll(
        sessions: List<SessionEntity>,
        restDays: List<RestDayEntity>,
        saveSettings: suspend () -> Unit
    ) {
        clearSessions()
        clearRestDays()
        for (session in sessions) {
            upsertSession(session)
        }
        for (restDay in restDays) {
            upsertRestDay(restDay)
        }
        saveSettings()
    }

    @Transaction
    suspend fun transitionSession(finished: SessionEntity?, next: SessionEntity?): Long? {
        if (finished != null) upsertSession(finished)
        return next?.let { upsertSession(it) }
    }

    @Transaction
    suspend fun restoreFast(unfinished: SessionEntity, autoEatingId: Long?) {
        if (autoEatingId != null) deleteSession(autoEatingId)
        upsertSession(unfinished)
    }
}

@Database(
    entities = [SessionEntity::class, RestDayEntity::class],
    version = 1,
    exportSchema = true
)
abstract class FasilaDatabase : RoomDatabase() {
    abstract fun dao(): FasilaDao

    companion object {
        @Volatile
        private var instance: FasilaDatabase? = null

        fun get(context: Context): FasilaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FasilaDatabase::class.java,
                    "fasila.db"
                ).build().also { instance = it }
            }
        }
    }
}
