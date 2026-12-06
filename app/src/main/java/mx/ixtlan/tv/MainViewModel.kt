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
import mx.ixtlan.tv.data.local.TokenStore
import mx.ixtlan.tv.data.model.Category
import mx.ixtlan.tv.data.model.Episode
import mx.ixtlan.tv.data.model.MediaEntry
import mx.ixtlan.tv.data.model.PlaybackRequest
import mx.ixtlan.tv.data.network.AppConfig
import mx.ixtlan.tv.data.repository.AuthRepository
import mx.ixtlan.tv.data.repository.PlaylistRepository
import mx.ixtlan.tv.data.repository.PollResult
import mx.ixtlan.tv.data.repository.UnauthorizedException

sealed interface AppScreen {
    data object Starting : AppScreen

    data class Linking(
        val userCode: String,
        val verificationUrl: String,
        val secondsLeft: Int,
        val message: String? = null,
    ) : AppScreen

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

class MainViewModel(
    private val tokenStore: TokenStore,
    private val auth: AuthRepository,
    private val repo: PlaylistRepository,
) : ViewModel() {

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Starting)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _playback = MutableStateFlow<PlaybackRequest?>(null)
    val playback: StateFlow<PlaybackRequest?> = _playback.asStateFlow()

    private var linkJob: Job? = null
    private var libraryJob: Job? = null
    private var itemsJob: Job? = null
    private var episodesJob: Job? = null

    init {
        start()
    }

    /** Punto de entrada: con token => cargar listas; sin token => vincular. */
    fun start() {
        cancelAll()
        _screen.value = AppScreen.Starting
        viewModelScope.launch {
            val token = tokenStore.current()
            if (token.isNullOrBlank()) startLinking() else loadLibrary(token)
        }
    }

    fun unlink() {
        cancelAll()
        viewModelScope.launch {
            tokenStore.clear()
            repo.clear()
            startLinking()
        }
    }

    // ------------------------------------------------------------------
    // 1) Device Authorization Flow
    // ------------------------------------------------------------------
    private fun startLinking() {
        linkJob?.cancel()
        linkJob = viewModelScope.launch {
            while (isActive) {
                val code = try {
                    auth.requestCode()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _screen.value = AppScreen.Error(
                        "No se pudo contactar el portal para obtener un código.\n${e.readable()}",
                        canUnlink = false,
                    )
                    return@launch
                }

                var intervalMs = code.interval.coerceAtLeast(1) * 1000L
                val expiresAt = now() + code.expiresIn.coerceAtLeast(30) * 1000L
                val url = code.verificationUri
                    ?: AppConfig.PORTAL_BASE_URL.removePrefix("https://").removeSuffix("/")
                var nextPoll = now() + intervalMs
                var message: String? = null

                pollLoop@ while (isActive && now() < expiresAt) {
                    _screen.value = AppScreen.Linking(
                        userCode = code.userCode,
                        verificationUrl = url,
                        secondsLeft = ((expiresAt - now()) / 1000).toInt(),
                        message = message,
                    )
                    delay(1000)
                    if (now() < nextPoll) continue@pollLoop

                    val result = try {
                        auth.poll(code.deviceCode)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = "Sin conexión con el portal, reintentando…"
                        null
                    }
                    when (result) {
                        is PollResult.Authorized -> {
                            loadLibrary(result.token)
                            return@launch
                        }
                        PollResult.SlowDown -> intervalMs += 5_000
                        PollResult.Expired -> break@pollLoop
                        is PollResult.Denied -> {
                            message = "${result.message}. Generando un código nuevo…"
                            break@pollLoop
                        }
                        PollResult.Pending -> message = null
                        null -> Unit
                    }
                    nextPoll = now() + intervalMs
                }
                // Código expirado o rechazado: el while externo pide uno nuevo.
            }
        }
    }

    // ------------------------------------------------------------------
    // 2) Listas del portal
    // ------------------------------------------------------------------
    private fun loadLibrary(token: String) {
        libraryJob?.cancel()
        libraryJob = viewModelScope.launch {
            _screen.value = AppScreen.LoadingLibrary
            try {
                val result = repo.loadLibrary(token)
                if (result.categories.isEmpty()) {
                    val detail = if (result.warnings.isNotEmpty()) "\n" + result.warnings.joinToString("\n") else ""
                    _screen.value = AppScreen.Error(
                        "Esta TV está vinculada, pero no tiene listas disponibles en tu portal.$detail",
                        canUnlink = true,
                    )
                } else {
                    _screen.value = AppScreen.Browse(categories = result.categories, warnings = result.warnings)
                    selectCategory(result.categories.first())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnauthorizedException) {
                tokenStore.clear()
                startLinking()
            } catch (e: Exception) {
                _screen.value = AppScreen.Error("No se pudieron cargar tus listas.\n${e.readable()}", canUnlink = true)
            }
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
    private fun updateBrowse(transform: (AppScreen.Browse) -> AppScreen.Browse) {
        _screen.update { s -> if (s is AppScreen.Browse) transform(s) else s }
    }

    private fun cancelAll() {
        linkJob?.cancel(); libraryJob?.cancel(); itemsJob?.cancel(); episodesJob?.cancel()
    }

    private fun now() = System.currentTimeMillis()

    private fun Throwable.readable(): String = message ?: javaClass.simpleName

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as IxtlanApp
                val c = app.container
                MainViewModel(c.tokenStore, c.authRepository, c.playlistRepository)
            }
        }
    }
}
