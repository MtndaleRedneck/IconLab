package app.iconlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).offset(x = (-8).dp).clip(CircleShape).clickable(onClickLabel = "Back") { onBack() },
            contentAlignment = Alignment.Center
        ) { GlyphIcon(Glyph.BACK, C.Text, 24.dp) }
        Spacer(Modifier.width(4.dp))
        Text(title, style = T.Heading.copy(fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
    }
}

/** Same compact button BingeMote uses on its Settings screens: 48dp tall, 14dp corners, ombre. */
@Composable
private fun SettingsButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    PrimaryButton(text, enabled, Modifier.fillMaxWidth(), corner = 14.dp, minHeight = 48.dp, fontSize = 14.sp, onClick = onClick)

/**
 * Settings, in the BingeMote/BumpLog pattern: one card per section, Feedback card, and the Updates card at the very
 * bottom with the version inside it. The update check itself runs on every open, with no switch.
 */
@Composable
fun SettingsScreen(s: UiState, a: Actions) {
    Column(
        Modifier.fillMaxSize().background(C.Bg).windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Header("Settings", a::back)

        SectionCard("Accent color", Glyph.PALETTE) {
            AccentSwatches.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { (name, col) ->
                        val on = C.picked == col
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .semantics { contentDescription = "Accent color, $name"; selected = on }
                                    .clickable(role = Role.RadioButton) { a.setAccent(col) },
                                contentAlignment = Alignment.Center
                            ) {
                                // Selected: a ring with a gap, then a smaller swatch, so the ring never sits on the swatch edge.
                                if (on) Box(Modifier.size(46.dp).border(2.dp, C.Text, CircleShape), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(36.dp).clip(CircleShape).background(col))
                                } else Box(Modifier.size(42.dp).clip(CircleShape).background(col))
                            }
                        }
                    }
                }
            }
        }

        SectionCard("Feedback & bugs", Glyph.CHAT) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { a.openFeedbackPage() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Send feedback, report a bug, or suggest a feature", style = T.BodyStrong.copy(fontSize = 14.sp, lineHeight = 20.sp), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                GlyphIcon(Glyph.CHEVRON, C.Text, 24.dp)
            }
        }

        // Updates card: locked at the very bottom of Settings, the version inside it.
        SectionCard("Updates", Glyph.REFRESH) {
            SettingsButton(if (s.checking) "Checking\u2026" else "Check for updates", enabled = !s.checking) { a.checkForUpdates() }
            if (s.updateResult != null && s.updateResult != "You're up to date.") {
                Spacer(Modifier.height(8.dp))
                Text(s.updateResult, style = T.Caption.copy(fontSize = 12.sp))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Version ${s.version}", style = T.Caption.copy(fontSize = 12.sp))
                Spacer(Modifier.weight(1f))
                if (s.updateResult == "You're up to date.") Text(s.updateResult, style = T.Caption.copy(fontSize = 12.sp))
            }
        }
    }
}

@Composable
fun FeedbackScreen(s: UiState, a: Actions) {
    val c = Feedback.context(s.version)
    Column(
        Modifier.fillMaxSize().background(C.Bg).windowInsetsPadding(WindowInsets.systemBars).imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Header("Feedback", a::back)

        SectionCard("Your message", Glyph.CHAT) {
            Text("Tell us what is on your mind: a bug, an idea, or general feedback. Reports become public issues on GitHub, so leave out personal details.", style = T.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp))
            Spacer(Modifier.height(10.dp))
            BasicTextField(
                value = s.feedbackText, onValueChange = a::setFeedbackText,
                textStyle = T.Body, cursorBrush = SolidColor(C.Accent), minLines = 4,
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Raised).padding(horizontal = 16.dp, vertical = 14.dp)) {
                        if (s.feedbackText.isEmpty()) Text("Your message", style = T.Body.copy(color = C.Muted))
                        inner()
                    }
                }
            )
        }

        SectionCard("What will be sent", Glyph.TEXT) {
            Text(Feedback.preview(s.feedbackText, c), style = T.Caption.copy(fontSize = 13.sp, lineHeight = 19.sp))
        }

        SectionCard("GitHub issue", Glyph.PIN) {
            Text("Opens a prefilled issue on the Icon Lab page in your browser. You review it there before posting.", style = T.Caption.copy(fontSize = 12.sp))
            Spacer(Modifier.height(10.dp))
            SettingsButton("Open GitHub issue", enabled = s.feedbackText.isNotBlank()) { a.sendFeedback() }
        }
    }
}
