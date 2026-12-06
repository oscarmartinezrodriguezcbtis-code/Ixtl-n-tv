package mx.ixtlan.tv.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Respuesta de /auth/v1/signup (anónimo) y /auth/v1/token?grant_type=refresh_token */
@Serializable
data class AuthSessionResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long = 3600,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val user: AuthUser? = null,
)

@Serializable
data class AuthUser(val id: String)

@Serializable
data class RefreshRequest(@SerialName("refresh_token") val refreshToken: String)

/** Fila de public.devices que escribe la TV (solo sus propias columnas). */
@Serializable
data class DeviceUpsert(
    val id: String,
    val name: String,
    @SerialName("pairing_code") val pairingCode: String,
    @SerialName("code_expires_at") val codeExpiresAt: String,
)

@Serializable
data class DeviceUnlink(
    @SerialName("owner_id") val ownerId: String? = null,
    @SerialName("linked_at") val linkedAt: String? = null,
)

/** Respuesta de rpc/device_status */
@Serializable
data class DeviceStatus(
    val linked: Boolean = false,
    val access: Boolean = false,
    @SerialName("access_until") val accessUntil: String? = null,
)

/** Fila de public.playlists (la RLS solo devuelve las del dueño de esta TV con acceso activo). */
@Serializable
data class SupabasePlaylist(
    val id: String,
    val name: String? = null,
    val kind: String? = null,   // "m3u" | "xtream" (los archivos subidos se guardan como "m3u")
    val url: String? = null,
    val username: String? = null,
    val password: String? = null,
) {
    fun toPortalPlaylist() = PortalPlaylist(
        id = id,
        name = name.orEmpty(),
        type = kind.orEmpty(),
        url = url,
        server = if (kind.equals("xtream", ignoreCase = true)) url else null,
        username = username,
        password = password,
    )
}
