package mx.ixtlan.tv.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import mx.ixtlan.tv.data.local.TokenStore
import mx.ixtlan.tv.data.model.DeviceCodeRequest
import mx.ixtlan.tv.data.model.DeviceCodeResponse
import mx.ixtlan.tv.data.model.DeviceTokenRequest
import mx.ixtlan.tv.data.model.DeviceTokenResponse
import mx.ixtlan.tv.data.network.PortalApi

sealed interface PollResult {
    data class Authorized(val token: String) : PollResult
    data object Pending : PollResult
    data object SlowDown : PollResult
    data object Expired : PollResult
    data class Denied(val message: String) : PollResult
}

class AuthRepository(
    context: Context,
    private val api: PortalApi,
    private val json: Json,
    private val tokenStore: TokenStore,
) {
    private val appContext = context.applicationContext

    @get:SuppressLint("HardwareIds")
    val deviceId: String by lazy {
        Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() } ?: "unknown-${Build.MODEL}"
    }

    private val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    suspend fun requestCode(): DeviceCodeResponse = withContext(Dispatchers.IO) {
        api.requestDeviceCode(DeviceCodeRequest(deviceId = deviceId, deviceName = deviceName))
    }

    /** Una sola consulta al endpoint de token. Guarda el token si llegó. */
    suspend fun poll(deviceCode: String): PollResult = withContext(Dispatchers.IO) {
        val response = api.pollDeviceToken(DeviceTokenRequest(deviceCode = deviceCode, deviceId = deviceId))

        val body: JsonElement? = if (response.isSuccessful) {
            response.body()
        } else {
            response.errorBody()?.string()?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }
        }
        val parsed = body?.let {
            runCatching { json.decodeFromJsonElement(DeviceTokenResponse.serializer(), it) }.getOrNull()
        }

        val token = parsed?.accessToken?.takeIf { it.isNotBlank() }
        if (token != null) {
            tokenStore.save(token)
            return@withContext PollResult.Authorized(token)
        }

        when (parsed?.error?.lowercase()) {
            "slow_down" -> PollResult.SlowDown
            "expired_token", "expired" -> PollResult.Expired
            "access_denied", "denied" -> PollResult.Denied(parsed.errorDescription ?: "Vinculación rechazada")
            "authorization_pending", "pending" -> PollResult.Pending
            else -> when (response.code()) {
                404, 410 -> PollResult.Expired   // device_code desconocido o caducado
                403 -> PollResult.Denied("Vinculación rechazada")
                else -> PollResult.Pending
            }
        }
    }
}
