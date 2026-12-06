package mx.ixtlan.tv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.ixtlanDataStore: DataStore<Preferences> by preferencesDataStore(name = "ixtlan_prefs")

/** Guarda el access_token del portal en DataStore. */
class TokenStore(context: Context) {

    private val dataStore = context.applicationContext.ixtlanDataStore
    private val keyToken = stringPreferencesKey("access_token")

    val token: Flow<String?> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> prefs[keyToken]?.takeIf { it.isNotBlank() } }

    suspend fun current(): String? = token.first()

    suspend fun save(token: String) {
        dataStore.edit { it[keyToken] = token }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(keyToken) }
    }
}
