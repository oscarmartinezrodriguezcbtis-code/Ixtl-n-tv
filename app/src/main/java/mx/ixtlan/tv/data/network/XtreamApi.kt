package mx.ixtlan.tv.data.network

import kotlinx.serialization.json.JsonElement
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * player_api.php de Xtream Codes. Se usa @Url porque cada lista apunta a un servidor distinto.
 * Los parámetros null se omiten automáticamente en la query.
 */
interface XtreamApi {

    @GET
    suspend fun playerApi(
        @Url url: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String?,
        @Query("category_id") categoryId: String?,
        @Query("series_id") seriesId: String?,
    ): JsonElement
}
