package mx.ixtlan.tv.data.network

import kotlinx.serialization.json.JsonObject
import mx.ixtlan.tv.data.model.AuthSessionResponse
import mx.ixtlan.tv.data.model.DeviceStatus
import mx.ixtlan.tv.data.model.DeviceUnlink
import mx.ixtlan.tv.data.model.DeviceUpsert
import mx.ixtlan.tv.data.model.RefreshRequest
import mx.ixtlan.tv.data.model.SupabasePlaylist
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * API de Supabase del proyecto (base: AppConfig.SUPABASE_URL).
 * El header `apikey` con la anon key lo agrega un interceptor en NetworkModule.
 */
interface SupabaseApi {

    // ---------- Auth (cada TV es un usuario anónimo; su id = devices.id) ----------
    @POST("auth/v1/signup")
    suspend fun signUpAnonymous(@Body body: JsonObject): Response<AuthSessionResponse>

    @POST("auth/v1/token")
    suspend fun refresh(
        @Query("grant_type") grantType: String,
        @Body body: RefreshRequest,
    ): Response<AuthSessionResponse>

    // ---------- Vinculación ----------
    /** Upsert de la fila propia con el código de 6 caracteres (política devices_insert/update: id = auth.uid()). */
    @Headers("Prefer: resolution=merge-duplicates,return=minimal")
    @POST("rest/v1/devices")
    suspend fun upsertDevice(
        @Header("Authorization") bearer: String,
        @Query("on_conflict") onConflict: String,
        @Body rows: List<DeviceUpsert>,
    ): Response<Unit>

    /** rpc/device_status → { linked, access, access_until } */
    @POST("rest/v1/rpc/device_status")
    suspend fun deviceStatus(
        @Header("Authorization") bearer: String,
        @Body body: JsonObject,
    ): Response<DeviceStatus>

    /** Desvincular desde la TV: limpia owner_id de su propia fila. */
    @Headers("Prefer: return=minimal")
    @PATCH("rest/v1/devices")
    suspend fun unlinkDevice(
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String,
        @Body body: DeviceUnlink,
    ): Response<Unit>

    // ---------- Listas ----------
    @GET("rest/v1/playlists")
    suspend fun playlists(
        @Header("Authorization") bearer: String,
        @Query("select") select: String = "id,name,kind,url,username,password",
        @Query("order") order: String = "created_at.asc",
    ): Response<List<SupabasePlaylist>>
}
