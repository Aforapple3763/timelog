package com.timelog.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppAccent(val label: String) {
    PURPLE("Purple"),
    BLUE("Blue"),
    GREEN("Forest"),
    RED("Crimson"),
    AMBER("Amber"),
    MONO("Mono"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AppAccent = AppAccent.PURPLE,
    val use24h: Boolean = true,
    val onboardingSeen: Boolean = false,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAccent(accent: AppAccent)
    suspend fun setUse24h(value: Boolean)
    suspend fun setOnboardingSeen(seen: Boolean)
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val surfaceRefresher: SystemSurfaceRefresher,
) : SettingsRepository {
    private val store = context.dataStore

    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val accent = stringPreferencesKey("app_accent")
        val use24h = booleanPreferencesKey("use_24h")
        val onboardingSeen = booleanPreferencesKey("onboarding_seen")
    }

    override val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            themeMode = p[Keys.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            accent = p[Keys.accent]?.let { runCatching { AppAccent.valueOf(it) }.getOrNull() }
                ?: AppAccent.PURPLE,
            use24h = p[Keys.use24h] ?: true,
            onboardingSeen = p[Keys.onboardingSeen] ?: false,
        )
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { p -> p[Keys.themeMode] = mode.name }
        surfaceRefresher.refresh()
    }

    override suspend fun setAccent(accent: AppAccent) {
        store.edit { p -> p[Keys.accent] = accent.name }
        surfaceRefresher.refresh()
    }

    override suspend fun setUse24h(value: Boolean) {
        store.edit { p -> p[Keys.use24h] = value }
        surfaceRefresher.refresh()
    }

    override suspend fun setOnboardingSeen(seen: Boolean) {
        store.edit { p -> p[Keys.onboardingSeen] = seen }
    }
}
