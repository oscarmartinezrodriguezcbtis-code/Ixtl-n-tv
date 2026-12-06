package mx.ixtlan.tv

import android.app.Application
import android.content.Context
import mx.ixtlan.tv.data.local.SessionStore
import mx.ixtlan.tv.data.network.NetworkModule
import mx.ixtlan.tv.data.repository.DeviceRepository
import mx.ixtlan.tv.data.repository.PlaylistRepository
import mx.ixtlan.tv.data.update.AppUpdater

class IxtlanApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Inyección manual de dependencias. */
class AppContainer(context: Context) {
    val sessionStore = SessionStore(context)

    val deviceRepository = DeviceRepository(
        api = NetworkModule.supabaseApi,
        store = sessionStore,
    )

    val playlistRepository = PlaylistRepository(
        xtreamApi = NetworkModule.xtreamApi,
        httpClient = NetworkModule.okHttp,
        json = NetworkModule.json,
    )

    val appUpdater = AppUpdater(
        context = context.applicationContext,
        http = NetworkModule.okHttp,
        json = NetworkModule.json,
    )
}
