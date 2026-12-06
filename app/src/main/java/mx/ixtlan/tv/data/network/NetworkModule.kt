package mx.ixtlan.tv.data.network

import android.os.Build
import kotlinx.serialization.json.Json
import mx.ixtlan.tv.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

object AppConfig {
    val PORTAL_BASE_URL: String = BuildConfig.PORTAL_BASE_URL

    /** User-Agent propio para portal, listas y reproductor. */
    val USER_AGENT: String =
        "IxtlanTV/${BuildConfig.VERSION_NAME} (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL})"

    /** Formato preferido para canales en vivo Xtream; si falla se intenta el otro. */
    const val XTREAM_LIVE_PRIMARY = "m3u8"
    const val XTREAM_LIVE_FALLBACK = "ts"
}

object NetworkModule {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS) // listas M3U grandes
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request()
            val withUa = if (req.header("User-Agent") == null) {
                req.newBuilder().header("User-Agent", AppConfig.USER_AGENT).build()
            } else req
            chain.proceed(withUa)
        }
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(AppConfig.PORTAL_BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
        .build()

    val portalApi: PortalApi = retrofit.create(PortalApi::class.java)
    val xtreamApi: XtreamApi = retrofit.create(XtreamApi::class.java)
}
