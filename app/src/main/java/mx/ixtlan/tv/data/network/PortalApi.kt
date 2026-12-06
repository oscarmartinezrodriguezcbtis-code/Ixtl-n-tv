package mx.ixtlan.tv.data.network

import kotlinx.serialization.json.JsonElement
import mx.ixtlan.tv.data.model.DeviceCodeRequest
import mx.ixtlan.tv.data.model.DeviceCodeResponse
import mx.ixtlan.tv.data.model.DeviceTokenRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

/** API de tu portal (base: BuildConfig.PORTAL_BASE_URL). */
interface PortalApi {

    @POST("api/device/code")
    suspend fun requestDeviceCode(@Body body: DeviceCodeRequest): DeviceCodeResponse

    /** Se lee como JsonElement crudo: pendiente puede venir como 200, 400 o 428 según tu backend. */
    @POST("api/device/token")
    suspend fun pollDeviceToken(@Body body: DeviceTokenRequest): Response<JsonElement>

    @GET("api/device/playlists")
    suspend fun getPlaylists(@Header("Authorization") authorization: String): Response<JsonElement>
}
