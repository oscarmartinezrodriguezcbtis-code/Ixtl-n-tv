package mx.ixtlan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.ixtlan.tv.AppScreen

@Composable
fun LinkingScreen(state: AppScreen.Linking) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Text("Ixtlán TV", color = colors.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Vincula esta TV", fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(32.dp))
            Step("1", "Desde tu celular o computadora entra a:")
            Text(
                state.verificationUrl,
                color = colors.primary,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 44.dp, top = 4.dp, bottom = 20.dp),
            )
            Step("2", "Inicia sesión y ve a la sección de dispositivos.")
            Spacer(Modifier.height(20.dp))
            Step("3", "Escribe el código que aparece aquí.")
        }

        Spacer(Modifier.width(48.dp))

        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surface)
                .padding(horizontal = 56.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Tu código", color = colors.onSurfaceVariant, fontSize = 18.sp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = state.userCode,
                fontSize = 72.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 10.sp,
                color = colors.onSurface,
            )
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Esperando vinculación…", color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Text("El código expira en ${formatSeconds(state.secondsLeft)}", color = colors.onSurfaceVariant, fontSize = 14.sp)
            state.message?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = colors.secondary, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun Step(number: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(32.dp).height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { Text(number, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 20.sp)
    }
}

private fun formatSeconds(total: Int): String {
    val s = total.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
