package com.timelog.data

import com.timelog.data.db.PlaceDao
import com.timelog.data.db.SavedPlaceEntity
import com.timelog.domain.SavedPlace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface PlaceRepository {
    val places: Flow<List<SavedPlace>>
    suspend fun getEnabled(): List<SavedPlace>
    suspend fun getById(id: Long): SavedPlace?
    suspend fun save(place: SavedPlace): Long
    suspend fun setEnabled(id: Long, enabled: Boolean)
    suspend fun delete(id: Long)
}

@Singleton
class RoomPlaceRepository @Inject constructor(
    private val placeDao: PlaceDao,
) : PlaceRepository {
    override val places: Flow<List<SavedPlace>> =
        placeDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getEnabled(): List<SavedPlace> = placeDao.getEnabled().map { it.toDomain() }

    override suspend fun getById(id: Long): SavedPlace? = placeDao.getById(id)?.toDomain()

    override suspend fun save(place: SavedPlace): Long {
        val clean = place.copy(
            name = place.name.trim(),
            enterTitle = place.enterTitle.trim(),
            exitTitle = place.exitTitle?.trim()?.ifEmpty { null },
        )
        require(clean.validate() == null) { clean.validate()!! }
        val rowId = placeDao.upsert(clean.toEntity())
        return if (clean.id != 0L) clean.id else rowId
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) = placeDao.setEnabled(id, enabled)

    override suspend fun delete(id: Long) = placeDao.delete(id)
}

private fun SavedPlaceEntity.toDomain() = SavedPlace(
    id = id,
    name = name,
    latitude = latitude,
    longitude = longitude,
    radiusMeters = radiusMeters,
    enterTitle = enterTitle,
    exitTitle = exitTitle,
    tagId = tagId,
    enabled = enabled,
)

private fun SavedPlace.toEntity() = SavedPlaceEntity(
    id = id,
    name = name,
    latitude = latitude,
    longitude = longitude,
    radiusMeters = radiusMeters,
    enterTitle = enterTitle,
    exitTitle = exitTitle,
    tagId = tagId,
    enabled = enabled,
)
