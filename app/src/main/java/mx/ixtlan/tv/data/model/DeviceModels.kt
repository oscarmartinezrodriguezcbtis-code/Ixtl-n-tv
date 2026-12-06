package mx.ixtlan.tv.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** POST /api/device/code */
@Serializable
data class DeviceCodeRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String,
    @SerialName("platform") val platform: String = "android_tv",
)

@Serializable
data class DeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("expires_in") val expiresIn: Int = 600,
    @SerialName("interval") val interval: Int = 5,
    // Opcionales: si tu portal los manda, se muestran en pantalla
    @SerialName("verification_uri") val verificationUri: String? = null,
    @SerialName("verification_uri_complete") val verificationUriComplete: String? = null,
)

/** POST /api/device/token */
@Serializable
data class DeviceTokenRequest(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("device_id") val deviceId: String,
)

/**
 * Respuesta tolerante: éxito => access_token.
 * Pendiente/errores al estilo RFC 8628 => error = authorization_pending | slow_down | expired_token | access_denied.
 */
@Serializable
data class DeviceTokenResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("token_type") val tokenType: String? = null,
    @SerialName("error") val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)
