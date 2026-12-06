package mx.ixtlan.tv.data.repository

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import mx.ixtlan.tv.data.local.DeviceSession
import mx.ixtlan.tv.data.local.SessionStore
import mx.ixtlan.tv.data.model.AuthSessionResponse
import mx.ixtlan.tv.data.model.DeviceStatus
import mx.ixtlan.tv.data.model.DeviceUnlink
import mx.ixtlan.tv.data.model.DeviceUpsert
import mx.ixtlan.tv.data.model.PortalPlaylist
import mx.ixtlan.tv.data.model.RefreshRequest
import mx.ixtlan.tv.data.network.AppConfig
import mx.ixtlan.tv.data.network.SupabaseApi
import java.io.IOException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class PairingCode(val code: String, val expiresAtMs: Long)

/**
 * Vinculación con el mismo esquema que el canal de Roku:
 *  1. La TV entra como usuario anónimo de Supabase (su auth.uid() = devices.id).
 *  2. Escribe en su fila de `devices` un pairing_code de 6 caracteres con code_expires_at = ahora + 10 min.
 *  3. El usuario lo captura en el portal → rpc claim_device(p_code) le pone owner_id.
 *  4. La TV consulta rpc device_status hasta ver linked = true.
 *  5. Con su JWT, la RLS de `playlists` devuelve las listas del dueño si tiene acceso activo.
 */
class DeviceRepository(
    private val api: SupabaseApi,
    private val store: SessionStore,
) {
    private val mutex = Mutex()
    private var cached: DeviceSession? = null
    private val random = SecureRandom()

    private val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android TV" }

    // ---------------- Sesión ----------------

    /** Devuelve una sesión válida: la guardada, refrescada o una nueva anónima. */
    suspend fun session(): DeviceSession = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = cached ?: store.load()
            val s = when {
                current == null -> signUp()
                current.expiresAt - System.currentTimeMillis() > 60_000 -> current
                else -> refresh(current) ?: signUp()
            }
            cached = s
            s
        }
    }

    /** Fuerza refresco tras un 401. */
    private suspend fun invalidate() = mutex.withLock { cached = cached?.copy(expiresAt = 0) }

    private suspend fun signUp(): DeviceSession {
        val resp = api.signUpAnonymous(JsonObject(emptyMap()))
        val body = resp.body()
        if (!resp.isSuccessful || body == null) {
            val err = resp.errorBody()?.string().orEmpty()
            if ("anonymous" in err.lowercase()) {
                throw IOException("Supabase tiene desactivado el inicio de sesión anónimo (Authentication → Sign In / Providers → Anonymous).")
            }
            throw IOException("No se pudo registrar la TV (HTTP ${resp.code()})")
        }
        return body.toSession().also { store.save(it) }
    }

    private suspend fun refresh(s: DeviceSession): DeviceSession? {
        val resp = runCatching { api.refresh("refresh_token", RefreshRequest(s.refreshToken)) }.getOrElse { throw it }
        if (resp.code() in 400..499) return null // refresh token inválido → nueva identidad
        val body = resp.body() ?: throw IOException("No se pudo renovar la sesión (HTTP ${resp.code()})")
        return body.toSession(fallbackUser = s.userId).also { store.save(it) }
    }

    private fun AuthSessionResponse.toSession(fallbackUser: String? = null): DeviceSession {
        val expMs = expiresAt?.let { it * 1000 } ?: (System.currentTimeMillis() + expiresIn * 1000)
        return DeviceSession(
            userId = user?.id ?: fallbackUser ?: throw IOException("Respuesta de sesión sin usuario"),
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAt = expMs,
        )
    }

    /** Ejecuta una llamada autenticada; si responde 401 refresca la sesión y reintenta una vez. */
    private suspend fun <T> authed(block: suspend (bearer: String, s: DeviceSession) -> retrofit2.Response<T>): retrofit2.Response<T> {
        val s1 = session()
        val first = block("Bearer ${s1.accessToken}", s1)
        if (first.code() != 401) return first
        invalidate()
        val s2 = session()
        return block("Bearer ${s2.accessToken}", s2)
    }

    // ---------------- Vinculación ----------------

    suspend fun status(): DeviceStatus = withContext(Dispatchers.IO) {
        val resp = authed { bearer, _ -> api.deviceStatus(bearer, JsonObject(emptyMap())) }
        resp.body()?.takeIf { resp.isSuccessful } ?: throw IOException("device_status respondió HTTP ${resp.code()}")
    }

    /** Genera un código nuevo y lo guarda en la fila de esta TV. */
    suspend fun newPairingCode(): PairingCode = withContext(Dispatchers.IO) {
        var lastCode = -1
        repeat(4) {
            val code = randomCode()
            val expiresAt = System.currentTimeMillis() + AppConfig.PAIRING_CODE_TTL_MS
            val resp = authed { bearer, s ->
                api.upsertDevice(
                    bearer = bearer,
                    onConflict = "id",
                    rows = listOf(DeviceUpsert(s.userId, deviceName, code, isoUtc(expiresAt))),
                )
            }
            if (resp.isSuccessful) return@withContext PairingCode(code, expiresAt)
            lastCode = resp.code()
            if (resp.code() != 409) return@repeat // otro error: reintenta igual, por si fue transitorio
        }
        throw IOException("No se pudo registrar el código en Supabase (HTTP $lastCode)")
    }

    suspend fun unlink() = withContext(Dispatchers.IO) {
        runCatching {
            authed { bearer, s -> api.unlinkDevice(bearer, "eq.${s.userId}", DeviceUnlink()) }
        }
        Unit
    }

    // ---------------- Listas ----------------

    suspend fun playlists(): List<PortalPlaylist> = withContext(Dispatchers.IO) {
        val resp = authed { bearer, _ -> api.playlists(bearer) }
        if (!resp.isSuccessful) throw IOException("Supabase respondió HTTP ${resp.code()} al pedir las listas")
        resp.body().orEmpty().map { it.toPortalPlaylist() }.filter { it.isUsable() }
    }

    // ---------------- Utilidades ----------------

    /** 6 caracteres sin O/0/I/1 para que no se confundan; claim_device ya lo pasa a mayúsculas. */
    private fun randomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString { repeat(6) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }

    private fun isoUtc(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(ms))
}
