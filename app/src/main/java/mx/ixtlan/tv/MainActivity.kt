package mx.ixtlan.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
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
import mx.ixtlan.tv.ui.screens.PlayerScreen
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
}

@Composable
fun AppRoot(vm: MainViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val playback by vm.playback.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val current = playback
        if (current != null) {
            PlayerScreen(request = current, onExit = vm::stopPlayback)
        } else {
            when (val s = screen) {
                AppScreen.Starting -> LoadingScreen("Iniciando…")
                is AppScreen.Linking -> LinkingScreen(s)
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
