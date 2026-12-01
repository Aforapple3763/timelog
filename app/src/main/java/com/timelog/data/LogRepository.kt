package com.timelog.data

import com.timelog.data.db.LogDao
import com.timelog.data.db.LogEntity
import com.timelog.data.db.LogType
import com.timelog.data.db.LogWithTags
import com.timelog.data.db.TagDao
import com.timelog.data.db.TagEntity
import com.timelog.domain.LogDraft
import com.timelog.domain.LogItem
import com.timelog.domain.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

interface LogRepository {
    val logs: Flow<List<LogItem>>
    val tags: Flow<List<Tag>>
    fun recentTitles(type: LogType, limit: Int = 6): Flow<List<String>>

    suspend fun save(draft: LogDraft): Long
    suspend fun stopMoment(id: Long, end: Instant)
    suspend fun delete(id: Long): LogItem?
    suspend fun restore(item: LogItem)
    suspend fun allLogs(): List<LogItem>

    /** Creates a tag, or returns the existing one with the same (case-insensitive) name. */
    suspend fun addTag(name: String, color: Int): Tag
    suspend fun updateTag(tag: Tag)
    suspend fun deleteTag(tag: Tag)
}

@Singleton
class RoomLogRepository @Inject constructor(
    private val logDao: LogDao,
    private val tagDao: TagDao,
    private val clock: Clock,
    private val surfaceRefresher: SystemSurfaceRefresher,
) : LogRepository {

    override val logs: Flow<List<LogItem>> = logDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override val tags: Flow<List<Tag>> = tagDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun recentTitles(type: LogType, limit: Int): Flow<List<String>> =
        logDao.observeRecentTitles(type, limit)

    override suspend fun save(draft: LogDraft): Long {
        val d = draft.normalized()
        require(d.validate() == null) { d.validate()!! }
        val createdAt = if (d.id != 0L) logDao.getById(d.id)?.log?.createdAt else null
        val entity = LogEntity(
            id = d.id,
            type = d.type,
            title = d.title,
            description = d.description,
            startTime = d.start.toEpochMilli(),
            endTime = d.end?.toEpochMilli(),
            createdAt = createdAt ?: clock.millis(),
        )
        return logDao.saveWithTags(entity, d.tagIds).also { surfaceRefresher.refresh() }
    }

    override suspend fun stopMoment(id: Long, end: Instant) {
        logDao.setEndTime(id, end.toEpochMilli())
        surfaceRefresher.refresh()
    }

    override suspend fun delete(id: Long): LogItem? {
        val existing = logDao.getById(id)?.toDomain() ?: return null
        logDao.delete(id)
        surfaceRefresher.refresh()
        return existing
    }

    override suspend fun restore(item: LogItem) {
        logDao.saveWithTags(
            LogEntity(
                id = item.id,
                type = item.type,
                title = item.title,
                description = item.description,
                startTime = item.start.toEpochMilli(),
                endTime = item.end?.toEpochMilli(),
                createdAt = item.createdAt.toEpochMilli(),
            ),
            item.tags.map { it.id },
        )
        surfaceRefresher.refresh()
    }

    override suspend fun allLogs(): List<LogItem> = logDao.getAll().map { it.toDomain() }

    override suspend fun addTag(name: String, color: Int): Tag {
        val clean = name.trim().take(48)
        require(clean.isNotEmpty()) { "Tag name is empty" }
        tagDao.findByName(clean)?.let { return it.toDomain() }
        val id = tagDao.insert(TagEntity(name = clean, color = color))
        return Tag(id, clean, color)
    }

    override suspend fun updateTag(tag: Tag) {
        val clean = tag.name.trim().take(48)
        require(clean.isNotEmpty()) { "Tag name is empty" }
        tagDao.update(TagEntity(tag.id, clean, tag.color))
    }

    override suspend fun deleteTag(tag: Tag) = tagDao.delete(TagEntity(tag.id, tag.name, tag.color))
}

private fun TagEntity.toDomain() = Tag(id, name, color)

private fun LogWithTags.toDomain() = LogItem(
    id = log.id,
    type = log.type,
    title = log.title,
    description = log.description,
    start = Instant.ofEpochMilli(log.startTime),
    end = log.endTime?.let(Instant::ofEpochMilli),
    tags = tags.map { it.toDomain() }.sortedBy { it.name.lowercase() },
    createdAt = Instant.ofEpochMilli(log.createdAt),
)
