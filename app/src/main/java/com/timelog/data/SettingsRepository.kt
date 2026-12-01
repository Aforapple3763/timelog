package com.timelog.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val avatarSeed: Long? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val use24h: Boolean = true,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>

    /** Generates the avatar seed on first launch; no-op afterwards. */
    suspend fun ensureAvatarSeed()
    suspend fun regenerateAvatar()
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setUse24h(value: Boolean)
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
) : SettingsRepository {
    private val store = context.dataStore

    private object Keys {
        val avatarSeed = longPreferencesKey("avatar_seed")
        val themeMode = stringPreferencesKey("theme_mode")
        val use24h = booleanPreferencesKey("use_24h")
    }

    override val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            avatarSeed = p[Keys.avatarSeed],
            themeMode = p[Keys.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            use24h = p[Keys.use24h] ?: true,
        )
    }

    override suspend fun ensureAvatarSeed() {
        store.edit { p -> if (p[Keys.avatarSeed] == null) p[Keys.avatarSeed] = Random.nextLong() }
    }

    override suspend fun regenerateAvatar() {
        store.edit { p -> p[Keys.avatarSeed] = Random.nextLong() }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { p -> p[Keys.themeMode] = mode.name }
    }

    override suspend fun setUse24h(value: Boolean) {
        store.edit { p -> p[Keys.use24h] = value }
    }
}
