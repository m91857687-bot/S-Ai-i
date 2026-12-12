package com.sai.app.feature.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "sai_settings")

data class UserSettings(
    val theme: String = "system",
    val language: String = "system"
)

class SettingsStore(context: Context) {
    private val store = context.applicationContext.settingsDataStore
    val settings = store.data.map { p ->
        UserSettings(
            theme = p[stringPreferencesKey("theme")] ?: "system",
            language = p[stringPreferencesKey("language")] ?: "system"
        )
    }

    suspend fun setTheme(value: String) = store.edit { it[stringPreferencesKey("theme")] = value }
    suspend fun setLanguage(value: String) = store.edit { it[stringPreferencesKey("language")] = value }
}
