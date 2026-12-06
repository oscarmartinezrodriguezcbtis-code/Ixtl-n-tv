package mx.ixtlan.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.ixtlan.tv.ui.screens.BrowseScreen
import mx.ixtlan.tv.ui.screens.ErrorScreen
import mx.ixtlan.tv.ui.screens.LinkingScreen
import mx.ixtlan.tv.ui.screens.LoadingScreen
import mx.ixtlan.tv.ui.screens.NoAccessScreen
import mx.ixtlan.tv.ui.screens.PlayerScreen
import mx.ixtlan.tv.ui.screens.UpdateBanner
import mx.ixtlan.tv.ui.theme.IxtlanTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IxtlanTheme {
                AppRoot(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Al volver de Ajustes (permiso de instalación) o tras dejar la app en segundo plano
        viewModel.checkForUpdate()
    }
}

@Composable
fun AppRoot(vm: MainViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val playback by vm.playback.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val current = playback
        if (current != null) {
            PlayerScreen(request = current, onExit = vm::stopPlayback)
            return@Surface
        }
        Column(Modifier.fillMaxSize()) {
            UpdateBanner(state = update, onInstall = vm::installUpdate)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (val s = screen) {
                    AppScreen.Starting -> LoadingScreen("Conectando…")
                    is AppScreen.Linking -> LinkingScreen(s)
                    is AppScreen.NoAccess -> NoAccessScreen(s.accessUntil, onRetry = vm::start, onUnlink = vm::unlink)
                    AppScreen.LoadingLibrary -> LoadingScreen("Cargando tus listas…")
                    is AppScreen.Browse -> BrowseScreen(
                        state = s,
                        onCategory = vm::selectCategory,
                        onEntry = vm::onEntryClick,
                        onEpisode = vm::onEpisodeClick,
                        onCloseEpisodes = vm::closeEpisodes,
                        onRefresh = vm::start,
                        onUnlink = vm::unlink,
                    )
                    is AppScreen.Error -> ErrorScreen(
                        message = s.message,
                        canUnlink = s.canUnlink,
                        onRetry = vm::start,
                        onUnlink = vm::unlink,
                    )
                }
            }
        }
    }
}
