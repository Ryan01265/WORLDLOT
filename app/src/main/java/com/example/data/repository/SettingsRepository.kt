package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.worldlotDataStore: DataStore<Preferences> by preferencesDataStore(name = "worldlot_prefs")

data class LocalAppPreferences(
    val language: AppLanguage = AppLanguage.DEFAULT,
    val localOnboardingSeen: Boolean = false
)

class SettingsRepository(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("language_code")
    private val keyLocalOnboarding = booleanPreferencesKey("local_onboarding_seen")

    val preferencesFlow: Flow<LocalAppPreferences> = context.worldlotDataStore.data.map { prefs ->
        LocalAppPreferences(
            language = AppLanguage.fromCode(prefs[keyLanguage]),
            localOnboardingSeen = prefs[keyLocalOnboarding] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.worldlotDataStore.edit { it[keyLanguage] = language.code }
    }

    suspend fun setLocalOnboardingSeen(seen: Boolean) {
        context.worldlotDataStore.edit { it[keyLocalOnboarding] = seen }
    }

    suspend fun resetForCleanStart() {
        context.worldlotDataStore.edit { it.clear() }
    }
}
