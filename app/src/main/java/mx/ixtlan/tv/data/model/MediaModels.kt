package mx.ixtlan.tv.data.model

/** Modelos de dominio unificados para M3U y Xtream. */

enum class ContentKind(val label: String) {
    LIVE("TV en vivo"),
    MOVIE("Películas"),
    SERIES("Series"),
}

data class Category(
    /** Clave única global: sourceId|tipo|kind|id */
    val key: String,
    val sourceId: String,
    val sourceName: String,
    /** category_id de Xtream o group-title de M3U */
    val remoteId: String,
    val name: String,
    val kind: ContentKind,
)

data class MediaEntry(
    val id: String,
    val name: String,
    val logo: String?,
    val group: String,
    val kind: ContentKind,
    /** null => es una serie Xtream y hay que pedir sus episodios */
    val streamUrl: String?,
    /** URL alternativa (ej. .ts si .m3u8 falla en canales Xtream) */
    val fallbackUrl: String? = null,
    val tvgId: String? = null,
    val seriesId: String? = null,
    val sourceId: String,
    /** Headers por canal (#EXTVLCOPT o sufijo |User-Agent=...) */
    val httpHeaders: Map<String, String> = emptyMap(),
)

data class Episode(
    val id: String,
    val title: String,
    val season: Int,
    val number: Int,
    val streamUrl: String,
    val logo: String?,
)

data class LibraryResult(
    val categories: List<Category>,
    val warnings: List<String>,
)

data class PlaybackRequest(
    val title: String,
    val url: String,
    val fallbackUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
)
