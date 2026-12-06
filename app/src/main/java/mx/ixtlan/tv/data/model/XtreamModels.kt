package mx.ixtlan.tv.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

data class XtreamCredentials(
    val server: String,
    val username: String,
    val password: String,
)

@Serializable
data class XtreamCategory(
    @SerialName("category_id") @Serializable(with = LenientStringSerializer::class)
    val categoryId: String = "",
    @SerialName("category_name") @Serializable(with = LenientStringSerializer::class)
    val categoryName: String = "",
    @SerialName("parent_id") @Serializable(with = LenientStringSerializer::class)
    val parentId: String = "",
)

@Serializable
data class XtreamLiveStream(
    @SerialName("stream_id") @Serializable(with = LenientStringSerializer::class)
    val streamId: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val name: String = "",
    @SerialName("stream_icon") @Serializable(with = LenientStringSerializer::class)
    val streamIcon: String = "",
    @SerialName("epg_channel_id") @Serializable(with = LenientStringSerializer::class)
    val epgChannelId: String = "",
    @SerialName("category_id") @Serializable(with = LenientStringSerializer::class)
    val categoryId: String = "",
)

@Serializable
data class XtreamVodStream(
    @SerialName("stream_id") @Serializable(with = LenientStringSerializer::class)
    val streamId: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val name: String = "",
    @SerialName("stream_icon") @Serializable(with = LenientStringSerializer::class)
    val streamIcon: String = "",
    @SerialName("category_id") @Serializable(with = LenientStringSerializer::class)
    val categoryId: String = "",
    @SerialName("container_extension") @Serializable(with = LenientStringSerializer::class)
    val containerExtension: String = "",
)

@Serializable
data class XtreamSeries(
    @SerialName("series_id") @Serializable(with = LenientStringSerializer::class)
    val seriesId: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val name: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val cover: String = "",
    @SerialName("category_id") @Serializable(with = LenientStringSerializer::class)
    val categoryId: String = "",
)

@Serializable
data class XtreamEpisode(
    @Serializable(with = LenientStringSerializer::class)
    val id: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val title: String = "",
    @SerialName("container_extension") @Serializable(with = LenientStringSerializer::class)
    val containerExtension: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val season: String = "",
    @SerialName("episode_num") @Serializable(with = LenientStringSerializer::class)
    val episodeNum: String = "",
    /** A veces objeto con movie_image, a veces [] vacío. */
    val info: JsonElement? = null,
)
