package app.iconlab

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** "Vibrate on press": on by default, saved in prefs "ui". */
object Feel { var vibrate by mutableStateOf(true) }

object C {
    // Design Language palette: gray backgrounds (never AMOLED black), the accent is the only loud thing.
    val Bg = Color(0xFF1B1B1E)
    val Surface = Color(0xFF26262D)
    val Raised = Color(0xFF2E2E36)
    val Outline = Color(0xFF3A3A43)
    val Text = Color(0xFFF5F5F7)
    val Muted = Color(0xFFA0A0AA)   // higher contrast gray text
    /** The user's accent pick (Settings). Sage is the default shared swatch. */
    var picked by mutableStateOf(Color(0xFF6F9C7E))  // Sage default (v1.0 look)
    val Accent: Color get() = picked
    /** Accent lightened 20% per channel, c + (1 - c) * 0.20: the top of the ombre. Always derived, never hardcoded. */
    val AccentTop: Color get() = Color(picked.red + (1f - picked.red) * 0.2f, picked.green + (1f - picked.green) * 0.2f, picked.blue + (1f - picked.blue) * 0.2f)
    val OnAccent = Color(0xFF0C0C0E)  // label on accent fills, as in the other apps
    val HeaderBtn = Color(0xFF232328) // back / gear tile, as in BingeMote
    val TrackGray = Color(0xFF4A4A52)
    val ThumbDark = Color(0xFF1B1B1E)
    val Tile = Color(0xFF383842)      // raised tile top (RaisedTileTop), one step above Raised
}

val AppFont = FontFamily.Default  // system font, like the other apps

object T {
    val Title = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp, color = C.Text)
    val Heading = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp, color = C.Text)
    val Body = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp, color = C.Text)
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold)
    val Caption = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, color = C.Muted)
    val Label = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 1.0.sp, color = C.Muted)
}

@Composable
fun IconLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = C.Bg, surface = C.Surface, primary = C.Accent, onPrimary = C.OnAccent, onSurface = C.Text),
        content = content
    )
}

/** The shared swatches: the standard eight in the standard order (Sage first and default). BingeMote and Zephyr carry the orange variant. */
val AccentSwatches: List<Pair<String, Color>> = listOf(
    "Sage" to Color(0xFF6F9C7E), "Burnt orange" to Color(0xFFCC5500), "Dusty blue" to Color(0xFF7BAFDB), "Gray-green" to Color(0xFF83A2A4),
    "Terracotta" to Color(0xFFB8735C), "Mauve" to Color(0xFFB3838F), "Indigo" to Color(0xFF8C8FC0), "Taupe" to Color(0xFFA89A8C),
)
