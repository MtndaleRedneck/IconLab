package app.iconlab

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object C {
    // Design Language palette: gray backgrounds (never AMOLED black), the accent is the only loud thing.
    val Bg = Color(0xFF1B1B1E)
    val Surface = Color(0xFF26262D)
    val Raised = Color(0xFF2E2E36)
    val Outline = Color(0xFF3A3A43)
    val Text = Color(0xFFF5F5F7)
    val Muted = Color(0xFFA0A0AA)   // higher contrast gray text
    val Accent = Color(0xFF6F9C7E)  // sage, the shared default swatch
    val AccentTop = Color(0xFF8CB098) // accent lightened 20% per channel: top of the ombre
    val OnAccent = Color(0xFF1B1B1E)
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun mf(w: Int) = Font(R.font.manrope, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Manrope = FontFamily(mf(400), mf(500), mf(600), mf(700), mf(800))

object T {
    val Title = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp, color = C.Text)
    val Heading = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, color = C.Text)
    val Body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp, color = C.Text)
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold)
    val Caption = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, color = C.Muted)
    val Label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 1.0.sp, color = C.Muted)
}

@Composable
fun IconLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = C.Bg, surface = C.Surface, primary = C.Accent, onPrimary = C.OnAccent, onSurface = C.Text),
        content = content
    )
}
