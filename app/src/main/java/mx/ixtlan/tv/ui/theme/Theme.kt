package mx.ixtlan.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Teal = Color(0xFF2EC4B6)

private val IxtlanColors = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF00201D),
    secondary = Color(0xFFFFB703),
    onSecondary = Color.Black,
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF222A35),
    onSurfaceVariant = Color(0xFF9DA7B3),
    error = Color(0xFFFF6B6B),
)

@Composable
fun IxtlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = IxtlanColors, content = content)
}
