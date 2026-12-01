package com.timelog.di

import android.content.ContentResolver
import android.content.Context
import androidx.room.Room
import com.timelog.data.ContentResolverDocumentWriter
import com.timelog.data.DataStoreSettingsRepository
import com.timelog.data.DocumentWriter
import com.timelog.data.LogRepository
import com.timelog.data.PlaceRepository
import com.timelog.data.RoomLogRepository
import com.timelog.data.RoomPlaceRepository
import com.timelog.data.SettingsRepository
import com.timelog.data.SystemSurfaceRefresher
import com.timelog.data.db.LogDao
import com.timelog.data.db.PlaceDao
import com.timelog.data.db.TagDao
import com.timelog.data.db.TimeLogDatabase
import com.timelog.system.AndroidSurfaceRefresher
import com.timelog.system.GeofenceController
import com.timelog.system.GeofenceManager
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): TimeLogDatabase =
        Room.databaseBuilder(context, TimeLogDatabase::class.java, "timelog.db")
            .addMigrations(TimeLogDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun logDao(db: TimeLogDatabase): LogDao = db.logDao()

    @Provides
    fun tagDao(db: TimeLogDatabase): TagDao = db.tagDao()

    @Provides
    fun placeDao(db: TimeLogDatabase): PlaceDao = db.placeDao()

    @Provides
    @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    fun contentResolver(@ApplicationContext context: Context): ContentResolver = context.contentResolver
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun logRepository(impl: RoomLogRepository): LogRepository

    @Binds
    abstract fun placeRepository(impl: RoomPlaceRepository): PlaceRepository

    @Binds
    abstract fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun documentWriter(impl: ContentResolverDocumentWriter): DocumentWriter

    @Binds
    abstract fun surfaceRefresher(impl: AndroidSurfaceRefresher): SystemSurfaceRefresher

    @Binds
    abstract fun geofenceController(impl: GeofenceManager): GeofenceController
}
