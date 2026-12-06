package mx.ixtlan.tv.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mx.ixtlan.tv.data.model.Category
import mx.ixtlan.tv.data.model.ContentKind
import mx.ixtlan.tv.data.model.Episode
import mx.ixtlan.tv.data.model.LibraryResult
import mx.ixtlan.tv.data.model.MediaEntry
import mx.ixtlan.tv.data.model.PlaylistType
import mx.ixtlan.tv.data.model.PortalPlaylist
import mx.ixtlan.tv.data.model.XtreamCredentials
import mx.ixtlan.tv.data.model.parsePortalPlaylists
import mx.ixtlan.tv.data.network.AppConfig
import mx.ixtlan.tv.data.network.PortalApi
import mx.ixtlan.tv.data.network.XtreamApi
import mx.ixtlan.tv.data.network.XtreamClient
import mx.ixtlan.tv.data.parser.M3uEntry
import mx.ixtlan.tv.data.parser.M3uParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** El portal respondió 401/403: el token ya no es válido. */
class UnauthorizedException : IOException("Token inválido o revocado")

class PlaylistRepository(
    private val portalApi: PortalApi,
    private val xtreamApi: XtreamApi,
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    private val portalHost = AppConfig.PORTAL_BASE_URL.toHttpUrl().host

    /** categoryKey -> items (M3U se carga completo; Xtream bajo demanda). */
    private val itemsCache = ConcurrentHashMap<String, List<MediaEntry>>()
    private val xtreamClients = ConcurrentHashMap<String, XtreamClient>()

    fun clear() {
        itemsCache.clear()
        xtreamClients.clear()
    }

    /** Descarga las listas del portal y construye todas las categorías. */
    suspend fun loadLibrary(token: String): LibraryResult = withContext(Dispatchers.IO) {
        clear()
        val playlists = fetchPlaylists(token)

        val results = coroutineScope {
            playlists.mapIndexed { index, p ->
                async<Pair<List<Category>, String?>> {
                    val sourceId = p.id.ifBlank { "src$index" }
                    val sourceName = p.name.ifBlank { "Lista ${index + 1}" }
                    try {
                        val cats = when (p.resolvedType()) {
                            PlaylistType.M3U -> loadM3u(sourceId, sourceName, p, token)
                            PlaylistType.XTREAM -> loadXtream(sourceId, sourceName, p)
                        }
                        cats to null
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList<Category>() to "$sourceName: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
            }.awaitAll()
        }

        val categories = results.flatMap { it.first }.sortedBy { it.kind.ordinal } // sortedBy es estable
        LibraryResult(categories = categories, warnings = results.mapNotNull { it.second })
    }

    suspend fun itemsFor(category: Category): List<MediaEntry> = withContext(Dispatchers.IO) {
        itemsCache[category.key]?.let { return@withContext it }
        val client = xtreamClients[category.sourceId] ?: return@withContext emptyList()

        val items: List<MediaEntry> = when (category.kind) {
            ContentKind.LIVE -> client.liveStreams(category.remoteId).map { s ->
                MediaEntry(
                    id = "${category.sourceId}:live:${s.streamId}",
                    name = s.name,
                    logo = s.streamIcon.ifBlank { null },
                    group = category.name,
                    kind = ContentKind.LIVE,
                    streamUrl = client.liveUrl(s.streamId, AppConfig.XTREAM_LIVE_PRIMARY),
                    fallbackUrl = client.liveUrl(s.streamId, AppConfig.XTREAM_LIVE_FALLBACK),
                    tvgId = s.epgChannelId.ifBlank { null },
                    sourceId = category.sourceId,
                )
            }
            ContentKind.MOVIE -> client.vodStreams(category.remoteId).map { v ->
                MediaEntry(
                    id = "${category.sourceId}:vod:${v.streamId}",
                    name = v.name,
                    logo = v.streamIcon.ifBlank { null },
                    group = category.name,
                    kind = ContentKind.MOVIE,
                    streamUrl = client.movieUrl(v.streamId, v.containerExtension),
                    sourceId = category.sourceId,
                )
            }
            ContentKind.SERIES -> client.series(category.remoteId).map { s ->
                MediaEntry(
                    id = "${category.sourceId}:series:${s.seriesId}",
                    name = s.name,
                    logo = s.cover.ifBlank { null },
                    group = category.name,
                    kind = ContentKind.SERIES,
                    streamUrl = null,
                    seriesId = s.seriesId,
                    sourceId = category.sourceId,
                )
            }
        }
        itemsCache[category.key] = items
        items
    }

    suspend fun episodesFor(entry: MediaEntry): List<Episode> = withContext(Dispatchers.IO) {
        val client = xtreamClients[entry.sourceId] ?: return@withContext emptyList()
        val seriesId = entry.seriesId ?: return@withContext emptyList()
        client.seriesEpisodes(seriesId).map { ep ->
            val image = ((ep.info as? JsonObject)?.get("movie_image") as? JsonPrimitive)?.content
            Episode(
                id = ep.id,
                title = ep.title.ifBlank { "Episodio ${ep.episodeNum}" },
                season = ep.season.toIntOrNull() ?: 0,
                number = ep.episodeNum.toIntOrNull() ?: 0,
                streamUrl = client.episodeUrl(ep.id, ep.containerExtension),
                logo = image?.ifBlank { null } ?: entry.logo,
            )
        }.sortedWith(compareBy({ it.season }, { it.number }))
    }

    // -------------------------------------------------------------------

    private suspend fun fetchPlaylists(token: String): List<PortalPlaylist> {
        val response = portalApi.getPlaylists("Bearer $token")
        if (response.code() == 401 || response.code() == 403) throw UnauthorizedException()
        if (!response.isSuccessful) throw IOException("El portal respondió HTTP ${response.code()}")
        val body = response.body() ?: return emptyList()
        return parsePortalPlaylists(json, body)
    }

    private fun loadM3u(sourceId: String, sourceName: String, p: PortalPlaylist, token: String): List<Category> {
        val entries: List<M3uEntry> = when {
            !p.url.isNullOrBlank() -> downloadM3u(p.url, token)
            !p.content.isNullOrBlank() -> M3uParser.parse(p.content)
            else -> emptyList()
        }
        if (entries.isEmpty()) throw IOException("la lista M3U está vacía")

        val grouped = entries.mapIndexed { idx, e ->
            MediaEntry(
                id = "$sourceId:$idx",
                name = e.name,
                logo = e.logo,
                group = e.group ?: "Sin categoría",
                kind = guessKind(e.url),
                streamUrl = e.url,
                tvgId = e.tvgId,
                sourceId = sourceId,
                httpHeaders = e.headers,
            )
        }.groupBy { it.kind to it.group } // LinkedHashMap: respeta el orden de la lista

        return grouped.map { (k, items) ->
            val (kind, group) = k
            val key = "$sourceId|m3u|${kind.name}|$group"
            itemsCache[key] = items
            Category(key = key, sourceId = sourceId, sourceName = sourceName, remoteId = group, name = group, kind = kind)
        }
    }

    private fun downloadM3u(url: String, token: String): List<M3uEntry> {
        val builder = Request.Builder().url(url)
        // Solo mandamos el token si la lista vive en tu propio portal
        if (url.toHttpUrlOrNull()?.host == portalHost) builder.header("Authorization", "Bearer $token")

        httpClient.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 401 && url.toHttpUrlOrNull()?.host == portalHost) throw UnauthorizedException()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} al descargar la M3U")
            val body = resp.body ?: throw IOException("respuesta vacía")
            return body.charStream().buffered().use { M3uParser.parse(it) }
        }
    }

    private suspend fun loadXtream(sourceId: String, sourceName: String, p: PortalPlaylist): List<Category> {
        val client = XtreamClient(
            api = xtreamApi,
            json = json,
            creds = XtreamCredentials(
                server = p.server ?: p.url.orEmpty(),
                username = p.username.orEmpty(),
                password = p.password.orEmpty(),
            ),
        )
        client.checkAuth()
        xtreamClients[sourceId] = client

        return coroutineScope {
            val live = async { runCatching { client.liveCategories() }.getOrDefault(emptyList()) }
            val vod = async { runCatching { client.vodCategories() }.getOrDefault(emptyList()) }
            val series = async { runCatching { client.seriesCategories() }.getOrDefault(emptyList()) }

            fun map(list: List<mx.ixtlan.tv.data.model.XtreamCategory>, kind: ContentKind) = list.map { c ->
                Category(
                    key = "$sourceId|xt|${kind.name}|${c.categoryId}",
                    sourceId = sourceId,
                    sourceName = sourceName,
                    remoteId = c.categoryId,
                    name = c.categoryName.ifBlank { "Categoría ${c.categoryId}" },
                    kind = kind,
                )
            }
            map(live.await(), ContentKind.LIVE) + map(vod.await(), ContentKind.MOVIE) + map(series.await(), ContentKind.SERIES)
        }
    }

    private fun guessKind(url: String): ContentKind {
        val u = url.lowercase()
        return when {
            "/movie/" in u -> ContentKind.MOVIE
            "/series/" in u -> ContentKind.SERIES // episodio directo, reproducible
            u.substringBefore('?').endsWith(".mp4") || u.substringBefore('?').endsWith(".mkv") -> ContentKind.MOVIE
            else -> ContentKind.LIVE
        }
    }
}
