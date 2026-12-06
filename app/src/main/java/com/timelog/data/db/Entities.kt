package com.timelog.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class LogType { THING, MOMENT }

/**
 * A single log row.
 *  - THING: one point in time ([startTime]); [endTime] is always null.
 *  - MOMENT: time A ([startTime]) to time B ([endTime]); null end = still running.
 * Times are epoch milliseconds.
 */
@Entity(tableName = "logs", indices = [Index("startTime")])
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: LogType,
    val title: String,
    val description: String?,
    val startTime: Long,
    val endTime: Long?,
    val createdAt: Long,
)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
)

@Entity(
    tableName = "log_tags",
    primaryKeys = ["logId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(entity = LogEntity::class, parentColumns = ["id"], childColumns = ["logId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class LogTagCrossRef(val logId: Long, val tagId: Long)

data class LogWithTags(
    @Embedded val log: LogEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(LogTagCrossRef::class, parentColumn = "logId", entityColumn = "tagId"),
    )
    val tags: List<TagEntity>,
)

/** A saved place monitored by on-device geofencing to suggest logging Things on arrival/departure. */
@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 150f,
    val enterTitle: String,
    val exitTitle: String?,
    val tagId: Long? = null,
    val enabled: Boolean = true,
)
