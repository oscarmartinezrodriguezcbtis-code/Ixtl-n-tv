package mx.ixtlan.tv.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mx.ixtlan.tv.data.model.XtreamCategory
import mx.ixtlan.tv.data.model.XtreamCredentials
import mx.ixtlan.tv.data.model.XtreamEpisode
import mx.ixtlan.tv.data.model.XtreamLiveStream
import mx.ixtlan.tv.data.model.XtreamSeries
import mx.ixtlan.tv.data.model.XtreamVodStream
import java.io.IOException

/** Cliente de alto nivel para un servidor Xtream concreto. */
class XtreamClient(
    private val api: XtreamApi,
    private val json: Json,
    creds: XtreamCredentials,
) {
    private val username = creds.username.trim()
    private val password = creds.password.trim()
    val baseUrl: String = normalizeServer(creds.server)
    private val apiUrl = "$baseUrl/player_api.php"

    /** Lanza IOException si el servidor dice explícitamente auth = 0. */
    suspend fun checkAuth() {
        val root = call(action = null)
        val userInfo = (root as? JsonObject)?.get("user_info") as? JsonObject ?: return
        val auth = (userInfo["auth"] as? JsonPrimitive)?.content
        if (auth == "0") throw IOException("credenciales Xtream inválidas")
        val status = (userInfo["status"] as? JsonPrimitive)?.content
        if (status != null && !status.equals("Active", ignoreCase = true)) {
            throw IOException("cuenta Xtream con estado \"$status\"")
        }
    }

    suspend fun liveCategories(): List<XtreamCategory> = list("get_live_categories")
    suspend fun vodCategories(): List<XtreamCategory> = list("get_vod_categories")
    suspend fun seriesCategories(): List<XtreamCategory> = list("get_series_categories")

    suspend fun liveStreams(categoryId: String?): List<XtreamLiveStream> = list("get_live_streams", categoryId)
    suspend fun vodStreams(categoryId: String?): List<XtreamVodStream> = list("get_vod_streams", categoryId)
    suspend fun series(categoryId: String?): List<XtreamSeries> = list("get_series", categoryId)

    /** get_series_info: "episodes" puede ser { "1": [...], "2": [...] } o un array. */
    suspend fun seriesEpisodes(seriesId: String): List<XtreamEpisode> {
        val root = call(action = "get_series_info", seriesId = seriesId) as? JsonObject ?: return emptyList()
        val raw: List<JsonElement> = when (val episodes = root["episodes"]) {
            is JsonObject -> episodes.values.flatMap { (it as? JsonArray)?.toList() ?: emptyList() }
            is JsonArray -> episodes.flatMap { if (it is JsonArray) it.toList() else listOf(it) }
            else -> emptyList()
        }
        return raw.mapNotNull { runCatching { json.decodeFromJsonElement(XtreamEpisode.serializer(), it) }.getOrNull() }
    }

    // ---- URLs de reproducción ----
    fun liveUrl(streamId: String, ext: String = AppConfig.XTREAM_LIVE_PRIMARY) =
        "$baseUrl/live/$username/$password/$streamId.$ext"

    fun movieUrl(streamId: String, ext: String) =
        "$baseUrl/movie/$username/$password/$streamId.${ext.ifBlank { "mp4" }}"

    fun episodeUrl(episodeId: String, ext: String) =
        "$baseUrl/series/$username/$password/$episodeId.${ext.ifBlank { "mp4" }}"

    // ---- Internos ----
    private suspend fun call(
        action: String?,
        categoryId: String? = null,
        seriesId: String? = null,
    ): JsonElement = api.playerApi(apiUrl, username, password, action, categoryId, seriesId)

    private suspend inline fun <reified T> list(action: String, categoryId: String? = null): List<T> {
        val element = call(action, categoryId?.takeIf { it.isNotBlank() })
        if (element !is JsonArray) return emptyList()
        return element.mapNotNull { item ->
            runCatching { json.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), item) }.getOrNull()
        }
    }

    companion object {
        fun normalizeServer(raw: String): String {
            var s = raw.trim()
            s = s.substringBefore("/player_api.php").substringBefore("/get.php")
            s = s.trimEnd('/')
            if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
                s = "http://$s"
            }
            return s
        }
    }
}
