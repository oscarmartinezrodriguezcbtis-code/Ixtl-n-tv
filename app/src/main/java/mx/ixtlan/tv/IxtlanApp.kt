package mx.ixtlan.tv

import android.app.Application
import android.content.Context
import mx.ixtlan.tv.data.local.TokenStore
import mx.ixtlan.tv.data.network.NetworkModule
import mx.ixtlan.tv.data.repository.AuthRepository
import mx.ixtlan.tv.data.repository.PlaylistRepository

class IxtlanApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Inyección manual de dependencias (sin Hilt para mantenerlo simple). */
class AppContainer(context: Context) {
    val tokenStore = TokenStore(context)

    val authRepository = AuthRepository(
        context = context,
        api = NetworkModule.portalApi,
        json = NetworkModule.json,
        tokenStore = tokenStore,
    )

    val playlistRepository = PlaylistRepository(
        portalApi = NetworkModule.portalApi,
        xtreamApi = NetworkModule.xtreamApi,
        httpClient = NetworkModule.okHttp,
        json = NetworkModule.json,
    )
}
