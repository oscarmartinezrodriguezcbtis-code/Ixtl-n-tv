package mx.ixtlan.tv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.ixtlanDataStore: DataStore<Preferences> by preferencesDataStore(name = "ixtlan_prefs")

/** Sesión anónima de Supabase de esta TV. user_id = devices.id */
data class DeviceSession(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    /** epoch millis */
    val expiresAt: Long,
)

class SessionStore(context: Context) {

    private val dataStore = context.applicationContext.ixtlanDataStore
    private val kUser = stringPreferencesKey("sb_user_id")
    private val kAccess = stringPreferencesKey("sb_access_token")
    private val kRefresh = stringPreferencesKey("sb_refresh_token")
    private val kExpires = longPreferencesKey("sb_expires_at")

    suspend fun load(): DeviceSession? {
        val p = dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        val user = p[kUser] ?: return null
        val access = p[kAccess] ?: return null
        val refresh = p[kRefresh] ?: return null
        return DeviceSession(user, access, refresh, p[kExpires] ?: 0L)
    }

    suspend fun save(s: DeviceSession) {
        dataStore.edit {
            it[kUser] = s.userId
            it[kAccess] = s.accessToken
            it[kRefresh] = s.refreshToken
            it[kExpires] = s.expiresAt
        }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
