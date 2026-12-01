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

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tag: TagEntity): Long

    @Update
    suspend fun update(tag: TagEntity)

    @Delete
    suspend fun delete(tag: TagEntity)

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): TagEntity?
}

class Converters {
    @androidx.room.TypeConverter
    fun fromType(type: LogType): String = type.name

    @androidx.room.TypeConverter
    fun toType(value: String): LogType = LogType.valueOf(value)
}

@Database(
    entities = [LogEntity::class, TagEntity::class, LogTagCrossRef::class],
    version = 1,
    exportSchema = true,
)
@androidx.room.TypeConverters(Converters::class)
abstract class TimeLogDatabase : RoomDatabase() {
    abstract fun logDao(): LogDao
    abstract fun tagDao(): TagDao
}
