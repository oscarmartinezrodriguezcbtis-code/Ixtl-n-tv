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
    val SUPABASE_URL: String = BuildConfig.SUPABASE_URL            // con "/" final
    val SUPABASE_ANON_KEY: String = BuildConfig.SUPABASE_ANON_KEY  // llave pública (la misma que usa el portal)
    val PORTAL_URL: String = BuildConfig.PORTAL_URL
    val GITHUB_REPO: String = BuildConfig.GITHUB_REPO              // owner/repo para auto-actualización

    /** User-Agent propio para listas y reproductor. */
    val USER_AGENT: String =
        "IxtlanTV/${BuildConfig.VERSION_NAME} (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL})"

    /** Formato preferido para canales en vivo Xtream; si falla se intenta el otro. */
    const val XTREAM_LIVE_PRIMARY = "m3u8"
    const val XTREAM_LIVE_FALLBACK = "ts"

    /** Igual que el canal de Roku: el código vale 10 minutos. */
    const val PAIRING_CODE_TTL_MS = 10 * 60 * 1000L
    const val STATUS_POLL_MS = 5_000L
}

object NetworkModule {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    /** Cliente general: listas M3U, Xtream, GitHub. */
    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request()
            chain.proceed(
                if (req.header("User-Agent") == null) req.newBuilder().header("User-Agent", AppConfig.USER_AGENT).build()
                else req
            )
        }
        .build()

    /** Cliente para Supabase: agrega siempre `apikey`. */
    private val supabaseHttp: OkHttpClient = okHttp.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("apikey", AppConfig.SUPABASE_ANON_KEY).build())
        }
        .build()

    private val converter = json.asConverterFactory("application/json; charset=UTF-8".toMediaType())

    val supabaseApi: SupabaseApi = Retrofit.Builder()
        .baseUrl(AppConfig.SUPABASE_URL)
        .client(supabaseHttp)
        .addConverterFactory(converter)
        .build()
        .create(SupabaseApi::class.java)

    /** Xtream usa @Url absoluta, la base es solo de relleno. */
    val xtreamApi: XtreamApi = Retrofit.Builder()
        .baseUrl("http://localhost/")
        .client(okHttp)
        .addConverterFactory(converter)
        .build()
        .create(XtreamApi::class.java)
}
