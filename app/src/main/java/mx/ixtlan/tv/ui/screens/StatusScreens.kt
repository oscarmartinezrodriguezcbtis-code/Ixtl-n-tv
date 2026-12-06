package mx.ixtlan.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import mx.ixtlan.tv.ui.components.TvButton

@Composable
fun LoadingScreen(text: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(text, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ErrorScreen(message: String, canUnlink: Boolean, onRetry: () -> Unit, onUnlink: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(message) {
        delay(80)
        runCatching { retryFocus.requestFocus() }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Algo salió mal", fontSize = 32.sp, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Text(message, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 720.dp))
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvButton("Reintentar", onRetry, modifier = Modifier.focusRequester(retryFocus))
            if (canUnlink) TvButton("Desvincular TV", onUnlink, primary = false)
        }
    }
}

@Composable
fun NoAccessScreen(accessUntil: String?, onRetry: () -> Unit, onUnlink: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { retryFocus.requestFocus() }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("¡TV vinculada!", fontSize = 32.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(
            if (accessUntil != null) "Tu acceso venció. Pide al administrador que lo renueve."
            else "Tu cuenta todavía no tiene acceso activo. Pide al administrador que lo active.",
            fontSize = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 720.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Esta pantalla se actualiza sola en cuanto se active.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp,
        )
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvButton("Revisar ahora", onRetry, modifier = Modifier.focusRequester(retryFocus))
            TvButton("Desvincular TV", onUnlink, primary = false)
        }
    }
}
