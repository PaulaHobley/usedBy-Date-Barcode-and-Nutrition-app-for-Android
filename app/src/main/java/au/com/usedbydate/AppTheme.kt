package au.com.usedbydate

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeChoice { SYSTEM, LIGHT, DARK }

private val LightColors = lightColorScheme(
    primary = Color(0xFF3E236E), onPrimary = Color.White,
    secondary = Color(0xFF3E236E), onSecondary = Color.White,
    background = Color(0xFFF2EDF5), onBackground = Color(0xFF33283A),
    surface = Color.White, onSurface = Color(0xFF33283A),
    surfaceVariant = Color(0xFFF8F3FB), onSurfaceVariant = Color(0xFF514657),
    outline = Color(0xFF927CA1)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFD3BEFF), onPrimary = Color(0xFF25123F),
    secondary = Color(0xFFD3BEFF), onSecondary = Color(0xFF25123F),
    background = Color(0xFF17131D), onBackground = Color.White,
    surface = Color(0xFF241E2C), onSurface = Color.White,
    surfaceVariant = Color(0xFF30283A), onSurfaceVariant = Color(0xFFF2EAFB),
    outline = Color(0xFFC3ADD4)
)

@Composable
fun UsedByDateTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
