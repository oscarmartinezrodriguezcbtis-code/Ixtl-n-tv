package mx.ixtlan.tv.ui.screens

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import mx.ixtlan.tv.data.model.PlaybackRequest
import mx.ixtlan.tv.player.PlayerFactory

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(request: PlaybackRequest, onExit: () -> Unit) {
    val context = LocalContext.current

    var currentUrl by remember(request) { mutableStateOf(request.url) }
    var usedFallback by remember(request) { mutableStateOf(false) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var retryTick by remember(request) { mutableIntStateOf(0) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }

    val player = remember(request) { PlayerFactory.create(context, request.headers) }

    // Escucha de errores + liberación del reproductor
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                when {
                    // Live HLS que se quedó atrás de la ventana: volver al borde en vivo
                    e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                        player.seekToDefaultPosition()
                        player.prepare()
                    }
                    // Xtream live: si .m3u8 falla, probar .ts (o viceversa)
                    !usedFallback && request.fallbackUrl != null -> {
                        usedFallback = true
                        currentUrl = request.fallbackUrl
                    }
                    else -> error = PlayerFactory.describe(e)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Cargar / recargar el stream
    LaunchedEffect(player, currentUrl, retryTick) {
        error = null
        player.setMediaItem(PlayerFactory.mediaItem(currentUrl, request.title))
        player.prepare()
        player.playWhenReady = true
    }

    BackHandler {
        val view = playerView
        if (error == null && view != null && view.isControllerFullyVisible) view.hideController() else onExit()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    useController = true
                    controllerShowTimeoutMs = 3_000
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    keepScreenOn = true
                    isFocusable = true
                    isFocusableInTouchMode = true
                    this.player = player
                    playerView = this
                    post { requestFocus() }
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
        )

        error?.let { message ->
            PlayerErrorOverlay(
                title = request.title,
                message = message,
                onRetry = {
                    usedFallback = false
                    currentUrl = request.url
                    retryTick++
                },
                onExit = onExit,
            )
        }
    }
}

@Composable
private fun PlayerErrorOverlay(title: String, message: String, onRetry: () -> Unit, onExit: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(message) {
        delay(80)
        runCatching { retryFocus.requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF161B22))
                .padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 22.sp, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text(message, fontSize = 18.sp, color = Color(0xFFFF6B6B))
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onRetry, modifier = Modifier.focusRequester(retryFocus)) { Text("Reintentar") }
                OutlinedButton(onClick = onExit) { Text("Volver") }
            }
        }
    }
}
