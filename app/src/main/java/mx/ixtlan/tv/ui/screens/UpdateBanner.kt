package mx.ixtlan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.ixtlan.tv.UpdateState
import mx.ixtlan.tv.ui.components.TvButton

/** Barra superior: "Hay una versión nueva" + botón de un clic. */
@Composable
fun UpdateBanner(state: UpdateState, onInstall: () -> Unit) {
    if (state is UpdateState.None) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF12313A))
            .padding(horizontal = 32.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            is UpdateState.Available -> {
                Text("⬆ Hay una versión nueva de Ixtlán TV (build ${state.info.build}).", fontSize = 16.sp, modifier = Modifier.weight(1f))
                TvButton("Actualizar ahora", onInstall)
            }
            is UpdateState.NeedsPermission -> {
                Text(
                    "Activa \"Permitir de esta fuente\" para Ixtlán TV, regresa con Atrás y toca de nuevo.",
                    fontSize = 16.sp, modifier = Modifier.weight(1f),
                )
                TvButton("Ya lo activé, actualizar", onInstall)
            }
            is UpdateState.Downloading -> {
                Text("Descargando actualización… ${(state.progress * 100).toInt()}%", fontSize = 16.sp)
                Spacer(Modifier.width(16.dp))
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            is UpdateState.Failed -> {
                Text("No se pudo actualizar: ${state.message}", fontSize = 16.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                TvButton("Reintentar", onInstall)
            }
            UpdateState.None -> Unit
        }
    }
}
