package com.newsflow.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.newsflow.app.domain.model.ThemeMode
import com.newsflow.app.domain.repository.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.flow.*

private val Context.dataStore by preferencesDataStore("settings")

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {
    private val key = stringPreferencesKey("theme_mode")

    override val themeMode: Flow<ThemeMode> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs -> ThemeMode.entries.firstOrNull { it.name == prefs[key] } ?: ThemeMode.SYSTEM }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[key] = mode.name }
    }
}
