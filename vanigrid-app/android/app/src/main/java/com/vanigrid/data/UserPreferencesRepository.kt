package com.vanigrid.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vanigrid.domain.VoiceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vanigridDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vanigrid_preferences"
)

interface PreferencesRepository {
    val selectedLanguage: Flow<VoiceLanguage>
    suspend fun setLanguage(language: VoiceLanguage)
}

class UserPreferencesRepository(private val context: Context) : PreferencesRepository {
    private val languageKey = stringPreferencesKey("selected_language_bcp47")

    override val selectedLanguage: Flow<VoiceLanguage> =
        context.vanigridDataStore.data.map { prefs ->
            VoiceLanguage.fromBcp47(prefs[languageKey])
        }

    override suspend fun setLanguage(language: VoiceLanguage) {
        context.vanigridDataStore.edit { prefs ->
            prefs[languageKey] = language.bcp47
        }
    }
}
