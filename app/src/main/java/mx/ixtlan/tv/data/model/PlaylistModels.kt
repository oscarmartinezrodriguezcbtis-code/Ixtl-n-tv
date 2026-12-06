@file:OptIn(ExperimentalSerializationApi::class)

package mx.ixtlan.tv.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class PlaylistType { M3U, XTREAM }

/** Un elemento de GET /api/device/playlists. */
@Serializable
data class PortalPlaylist(
    @Serializable(with = LenientStringSerializer::class)
    val id: String = "",
    @JsonNames("name", "title", "label")
    val name: String = "",
    val type: String = "",
    // M3U
    @JsonNames("url", "m3u_url", "playlist_url")
    val url: String? = null,
    /** Opcional: contenido M3U incrustado en vez de URL. */
    val content: String? = null,
    // Xtream Codes
    @JsonNames("server", "host", "server_url", "dns")
    val server: String? = null,
    @JsonNames("username", "user")
    val username: String? = null,
    @JsonNames("password", "pass")
    val password: String? = null,
) {
    fun resolvedType(): PlaylistType {
        val t = type.lowercase()
        return when {
            "xtream" in t -> PlaylistType.XTREAM
            "m3u" in t -> PlaylistType.M3U
            !server.isNullOrBlank() && !username.isNullOrBlank() -> PlaylistType.XTREAM
            else -> PlaylistType.M3U
        }
    }

    fun isUsable(): Boolean = when (resolvedType()) {
        PlaylistType.M3U -> !url.isNullOrBlank() || !content.isNullOrBlank()
        PlaylistType.XTREAM -> !(server ?: url).isNullOrBlank() && !username.isNullOrBlank() && password != null
    }
}

/**
 * Acepta varias formas de respuesta del portal:
 *  - [ {...}, {...} ]
 *  - { "playlists": [ ... ] }  (también "data", "items", "lists")
 *  - { "m3u": [ ... ], "xtream": [ ... ] }
 *  - strings sueltos dentro de los arrays = URL de M3U
 */
fun parsePortalPlaylists(json: Json, root: JsonElement): List<PortalPlaylist> {
    val out = mutableListOf<PortalPlaylist>()

    fun add(element: JsonElement, forcedType: String? = null) {
        if (element is JsonPrimitive && element.isString) {
            out += PortalPlaylist(url = element.content, type = forcedType ?: "m3u")
            return
        }
        val p = runCatching { json.decodeFromJsonElement(PortalPlaylist.serializer(), element) }.getOrNull() ?: return
        out += if (forcedType != null && p.type.isBlank()) p.copy(type = forcedType) else p
    }

    when (root) {
        is JsonArray -> root.forEach { add(it) }
        is JsonObject -> {
            listOf("playlists", "data", "items", "lists").forEach { key ->
                (root[key] as? JsonArray)?.forEach { add(it) }
            }
            (root["m3u"] as? JsonArray)?.forEach { add(it, "m3u") }
            (root["xtream"] as? JsonArray)?.forEach { add(it, "xtream") }
            if (out.isEmpty() && (root.containsKey("url") || root.containsKey("server"))) add(root)
        }
        else -> Unit
    }
    return out.filter { it.isUsable() }
}
