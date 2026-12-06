package mx.ixtlan.tv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mx.ixtlan.tv.data.model.Category
import mx.ixtlan.tv.data.model.Episode
import mx.ixtlan.tv.data.model.MediaEntry
import mx.ixtlan.tv.data.model.PlaybackRequest
import mx.ixtlan.tv.data.network.AppConfig
import mx.ixtlan.tv.data.repository.DeviceRepository
import mx.ixtlan.tv.data.repository.PairingCode
import mx.ixtlan.tv.data.repository.PlaylistRepository
import mx.ixtlan.tv.data.update.AppUpdater
import mx.ixtlan.tv.data.update.UpdateInfo

sealed interface AppScreen {
    data object Starting : AppScreen

    data class Linking(
        val userCode: String,
        val portalUrl: String,
        val secondsLeft: Int,
        val message: String? = null,
    ) : AppScreen

    /** Vinculada, pero la cuenta del dueño no tiene acceso activo (profiles.access_until). */
    data class NoAccess(val accessUntil: String?) : AppScreen

    data object LoadingLibrary : AppScreen

    data class Browse(
        val categories: List<Category>,
        val selected: Category? = null,
        val items: List<MediaEntry> = emptyList(),
        val loadingItems: Boolean = false,
        val episodesOf: MediaEntry? = null,
        val episodes: List<Episode> = emptyList(),
        val loadingEpisodes: Boolean = false,
        val lastEntryId: String? = null,
        val lastEpisodeId: String? = null,
        val warnings: List<String> = emptyList(),
    ) : AppScreen

    data class Error(val message: String, val canUnlink: Boolean) : AppScreen
}

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class NeedsPermission(val info: UpdateInfo) : UpdateState
    data class Failed(val info: UpdateInfo, val message: String) : UpdateState
}

class MainViewModel(
    private val device: DeviceRepository,
    private val repo: PlaylistRepository,
    private val updater: AppUpdater,
) : ViewModel() {

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Starting)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _playback = MutableStateFlow<PlaybackRequest?>(null)
    val playback: StateFlow<PlaybackRequest?> = _playback.asStateFlow()

    private val _update = MutableStateFlow<UpdateState>(UpdateState.None)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    private var mainJob: Job? = null
    private var itemsJob: Job? = null
    private var episodesJob: Job? = null

    init {
        start()
        checkForUpdate()
    }

    /** Arranque: ¿la TV ya está vinculada en Supabase? */
    fun start() {
        cancelAll()
        _screen.value = AppScreen.Starting
        mainJob = viewModelScope.launch {
            try {
                val st = device.status()
                when {
                    !st.linked -> runLinking()
                    !st.access -> runNoAccess(st.accessUntil)
                    else -> runLibrary()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _screen.value = AppScreen.Error("No se pudo conectar con el servidor.\n${e.readable()}", canUnlink = false)
            }
        }
    }

    fun unlink() {
        cancelAll()
        _screen.value = AppScreen.Starting
        mainJob = viewModelScope.launch {
            device.unlink()
            repo.clear()
            try {
                runLinking()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _screen.value = AppScreen.Error("No se pudo generar el código.\n${e.readable()}", canUnlink = false)
            }
        }
    }

    // ------------------------------------------------------------------
    // 1) Código de 6 caracteres (cambia cada 10 min) + espera de vinculación
    // ------------------------------------------------------------------
    private suspend fun runLinking() {
        var code: PairingCode? = null
        var message: String? = null
        var nextPoll = now() + AppConfig.STATUS_POLL_MS

        while (viewModelScope.isActive) {
            val c = code
            if (c == null || now() >= c.expiresAtMs - 3_000) {
                code = device.newPairingCode()   // si falla, lo atrapa start()/unlink()
                message = null
                continue
            }
            _screen.value = AppScreen.Linking(
                userCode = c.code,
                portalUrl = AppConfig.PORTAL_URL,
                secondsLeft = ((c.expiresAtMs - now()) / 1000).toInt().coerceAtLeast(0),
                message = message,
            )
            delay(1000)
            if (now() < nextPoll) continue

            val st = try {
                device.status()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Sin conexión, reintentando…"
                null
            }
            nextPoll = now() + AppConfig.STATUS_POLL_MS
            if (st?.linked == true) {
                if (st.access) runLibrary() else runNoAccess(st.accessUntil)
                return
            } else if (st != null) {
                message = null
            }
        }
    }

    // ------------------------------------------------------------------
    // Vinculada sin acceso: revisa cada 30 s hasta que el admin lo active
    // ------------------------------------------------------------------
    private suspend fun runNoAccess(accessUntil: String?) {
        _screen.value = AppScreen.NoAccess(accessUntil)
        while (viewModelScope.isActive) {
            delay(30_000)
            val st = try { device.status() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            when {
                st == null -> Unit
                !st.linked -> { runLinking(); return }
                st.access -> { runLibrary(); return }
            }
        }
    }

    // ------------------------------------------------------------------
    // 2) Listas asignadas (RLS de playlists) → M3U / Xtream
    // ------------------------------------------------------------------
    private suspend fun runLibrary() {
        _screen.value = AppScreen.LoadingLibrary
        try {
            val playlists = device.playlists()
            if (playlists.isEmpty()) {
                val st = device.status()
                if (!st.linked) { runLinking(); return }
                if (!st.access) { runNoAccess(st.accessUntil); return }
                _screen.value = AppScreen.Error(
                    "Esta TV está vinculada, pero tu cuenta no tiene listas.\nAgrégalas en ${AppConfig.PORTAL_URL} → Agregar lista.",
                    canUnlink = true,
                )
                return
            }
            val result = repo.loadLibrary(playlists)
            if (result.categories.isEmpty()) {
                _screen.value = AppScreen.Error(
                    "No se pudo abrir ninguna lista.\n" + result.warnings.joinToString("\n"),
                    canUnlink = true,
                )
            } else {
                _screen.value = AppScreen.Browse(categories = result.categories, warnings = result.warnings)
                selectCategory(result.categories.first())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _screen.value = AppScreen.Error("No se pudieron cargar tus listas.\n${e.readable()}", canUnlink = true)
        }
    }

    fun selectCategory(category: Category) {
        updateBrowse {
            it.copy(
                selected = category, items = emptyList(), loadingItems = true,
                episodesOf = null, episodes = emptyList(), lastEntryId = null, lastEpisodeId = null,
            )
        }
        itemsJob?.cancel()
        itemsJob = viewModelScope.launch {
            val items = try {
                repo.itemsFor(category)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            updateBrowse { if (it.selected?.key == category.key) it.copy(items = items, loadingItems = false) else it }
        }
    }

    fun onEntryClick(entry: MediaEntry) {
        updateBrowse { it.copy(lastEntryId = entry.id) }
        val url = entry.streamUrl
        if (url != null) {
            _playback.value = PlaybackRequest(entry.name, url, entry.fallbackUrl, entry.httpHeaders)
            return
        }
        if (entry.seriesId == null) return

        updateBrowse { it.copy(episodesOf = entry, episodes = emptyList(), loadingEpisodes = true, lastEpisodeId = null) }
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            val eps = try {
                repo.episodesFor(entry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            updateBrowse { if (it.episodesOf?.id == entry.id) it.copy(episodes = eps, loadingEpisodes = false) else it }
        }
    }

    fun onEpisodeClick(episode: Episode) {
        val series = (screen.value as? AppScreen.Browse)?.episodesOf
        updateBrowse { it.copy(lastEpisodeId = episode.id) }
        val title = buildString {
            if (series != null) append(series.name).append(" · ")
            append("T${episode.season} E${episode.number}")
        }
        _playback.value = PlaybackRequest(title, episode.streamUrl)
    }

    fun closeEpisodes() {
        episodesJob?.cancel()
        updateBrowse { it.copy(episodesOf = null, episodes = emptyList(), loadingEpisodes = false, lastEpisodeId = null) }
    }

    // ------------------------------------------------------------------
    // 3) Reproductor
    // ------------------------------------------------------------------
    fun stopPlayback() {
        _playback.value = null
    }

    // ------------------------------------------------------------------
    // Auto-actualización (GitHub Releases)
    // ------------------------------------------------------------------
    fun checkForUpdate() {
        viewModelScope.launch {
            val info = try { updater.check() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (info != null && _update.value !is UpdateState.Downloading) _update.value = UpdateState.Available(info)
        }
    }

    /** Un clic: pide el permiso si falta, descarga y abre el instalador. */
    fun installUpdate() {
        val info = when (val s = _update.value) {
            is UpdateState.Available -> s.info
            is UpdateState.NeedsPermission -> s.info
            is UpdateState.Failed -> s.info
            else -> return
        }
        if (!updater.canInstall()) {
            _update.value = UpdateState.NeedsPermission(info)
            updater.openInstallPermissionSettings()
            return
        }
        viewModelScope.launch {
            _update.value = UpdateState.Downloading(info, 0f)
            try {
                val apk = updater.download(info) { p -> _update.value = UpdateState.Downloading(info, p) }
                _update.value = UpdateState.Available(info) // si cancelan el instalador, pueden volver a intentar
                updater.install(apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _update.value = UpdateState.Failed(info, e.readable())
            }
        }
    }

    // ------------------------------------------------------------------
    private fun updateBrowse(transform: (AppScreen.Browse) -> AppScreen.Browse) {
        _screen.update { s -> if (s is AppScreen.Browse) transform(s) else s }
    }

    private fun cancelAll() {
        mainJob?.cancel(); itemsJob?.cancel(); episodesJob?.cancel()
    }

    private fun now() = System.currentTimeMillis()

    private fun Throwable.readable(): String = message ?: javaClass.simpleName

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as IxtlanApp
                val c = app.container
                MainViewModel(c.deviceRepository, c.playlistRepository, c.appUpdater)
            }
        }
    }
}
