package com.timelog.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface LogDao {
    @Transaction
    @Query("SELECT * FROM logs ORDER BY startTime DESC, id DESC")
    fun observeAll(): Flow<List<LogWithTags>>

    @Transaction
    @Query("SELECT * FROM logs ORDER BY startTime ASC, id ASC")
    suspend fun getAll(): List<LogWithTags>

    @Transaction
    @Query("SELECT * FROM logs WHERE id = :id")
    suspend fun getById(id: Long): LogWithTags?

    /** Returns the new row id on insert, or -1 when an existing row was updated. */
    @Upsert
    suspend fun upsert(log: LogEntity): Long

    @Query("UPDATE logs SET endTime = :endTime WHERE id = :id")
    suspend fun setEndTime(id: Long, endTime: Long)

    @Query("UPDATE logs SET endTime = NULL WHERE id = :id")
    suspend fun clearEndTime(id: Long)

    @Query("DELETE FROM logs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM log_tags WHERE logId = :logId")
    suspend fun clearTags(logId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(refs: List<LogTagCrossRef>)

    @Query(
        "SELECT title FROM logs WHERE type = :type GROUP BY title " +
            "ORDER BY MAX(createdAt) DESC LIMIT :limit"
    )
    fun observeRecentTitles(type: LogType, limit: Int): Flow<List<String>>

    @Query("SELECT * FROM logs WHERE type = 'MOMENT' AND endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun getLatestRunningMoment(): LogEntity?

    @Query("SELECT * FROM logs ORDER BY startTime DESC, id DESC LIMIT 1")
    suspend fun getLatestLog(): LogEntity?

    @Query("SELECT * FROM logs ORDER BY startTime DESC, id DESC LIMIT :limit")
    suspend fun getRecentLogs(limit: Int): List<LogEntity>

    @Query("SELECT title FROM logs WHERE type = 'THING' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getMostRecentThingTitle(): String?

    @Query("SELECT * FROM logs WHERE startTime >= :sinceMillis ORDER BY startTime DESC")
    suspend fun getSince(sinceMillis: Long): List<LogEntity>

    /** Insert/replace a log and its tag links atomically. Returns the log id. */
    @Transaction
    suspend fun saveWithTags(log: LogEntity, tagIds: Collection<Long>): Long {
        val id = upsert(log).let { if (log.id != 0L) log.id else it }
        clearTags(id)
        if (tagIds.isNotEmpty()) insertCrossRefs(tagIds.map { LogTagCrossRef(id, it) })
        return id
    }
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tag: TagEntity): Long

    @Update
    suspend fun update(tag: TagEntity)

    @Delete
    suspend fun delete(tag: TagEntity)

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): TagEntity?
}

@Dao
interface PlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT * FROM saved_places WHERE enabled = 1")
    suspend fun getEnabled(): List<SavedPlaceEntity>

    @Query("SELECT * FROM saved_places WHERE id = :id")
    suspend fun getById(id: Long): SavedPlaceEntity?

    @Upsert
    suspend fun upsert(place: SavedPlaceEntity): Long

    @Query("UPDATE saved_places SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun delete(id: Long)
}

class Converters {
    @androidx.room.TypeConverter
    fun fromType(type: LogType): String = type.name

    @androidx.room.TypeConverter
    fun toType(value: String): LogType = LogType.valueOf(value)
}

@Database(
    entities = [LogEntity::class, TagEntity::class, LogTagCrossRef::class, SavedPlaceEntity::class],
    version = 2,
    exportSchema = true,
)
@androidx.room.TypeConverters(Converters::class)
abstract class TimeLogDatabase : RoomDatabase() {
    abstract fun logDao(): LogDao
    abstract fun tagDao(): TagDao
    abstract fun placeDao(): PlaceDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_places` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `radiusMeters` REAL NOT NULL,
                        `enterTitle` TEXT NOT NULL,
                        `exitTitle` TEXT,
                        `tagId` INTEGER,
                        `enabled` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
