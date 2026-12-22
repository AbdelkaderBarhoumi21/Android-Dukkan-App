package com.example.dukkanapp.features.auth.data.datasources.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.example.dukkanapp.core.error.guard.guardLocalException
import com.example.dukkanapp.core.utils.constants.AppPreferencesKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** The "Keep me logged in" flag. Missing key = false: the safe default (decision D7). */
class SessionLocalDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    suspend fun isRememberMeEnabled(): Boolean = guardLocalException {
        dataStore.data.map { prefs ->
            prefs[AppPreferencesKeys.REMEMBER_ME] ?: false
        }.first()
    }

    suspend fun setRememberMe(enabled: Boolean) {
        guardLocalException {
            dataStore.edit { prefs ->
                prefs[AppPreferencesKeys.REMEMBER_ME] = enabled
            }
        }
    }

    suspend fun clear() {
        guardLocalException {
            dataStore.edit { prefs ->
                prefs.remove(AppPreferencesKeys.REMEMBER_ME)
            }
        }
    }
}