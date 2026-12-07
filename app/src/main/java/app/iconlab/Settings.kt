package app.iconlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
        HeaderTile("Back", onBack) { GlyphIcon(Glyph.BACK, C.Text, 24.dp) }
        Spacer(Modifier.width(12.dp))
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
/** BingeMote's settings toggle: track 52x32dp, 16dp radius; ON crossfades gray into the accent ombre; 24dp thumb with 4dp margins. */
@Composable
fun SettingToggle(checked: Boolean) {
    val fade by androidx.compose.animation.core.animateFloatAsState(if (checked) 1f else 0f, androidx.compose.animation.core.tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "track")
    val thumbPad by androidx.compose.animation.core.animateDpAsState(if (checked) 24.dp else 4.dp, androidx.compose.animation.core.tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "thumb")
    Box(Modifier.width(52.dp).height(32.dp).clip(RoundedCornerShape(16.dp)).background(C.TrackGray)) {
        Box(Modifier.fillMaxSize().alpha(fade).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(C.AccentTop, C.Accent))))
        Box(Modifier.padding(start = thumbPad, top = 4.dp).size(24.dp).clip(CircleShape).background(if (checked) C.ThumbDark else C.Text))
    }
}

/** Whole row toggles. The Vibrate toggle ticks once when turned ON and stays silent when turned OFF. */
@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 32.dp)
            .toggleable(value = checked, role = Role.Switch) { next ->
                if (next) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                onChange(next)
            }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = T.Body.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), modifier = Modifier.weight(1f))
        SettingToggle(checked)
    }
}

@Composable
fun SettingsScreen(s: UiState, a: Actions) {
    val tap = rememberTap()
    val view = androidx.compose.ui.platform.LocalView.current
    // Same as BingeMote: "You're up to date." shows for 5 seconds, then the row goes back to just the version.
    androidx.compose.runtime.LaunchedEffect(s.updateResult, s.checking) {
        if (s.updateResult == "You're up to date." && !s.checking) { kotlinx.coroutines.delay(5000); a.clearUpdateResult() }
    }
    Column(
        Modifier.fillMaxSize().background(C.Bg).windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Header("Settings", a::back)

        SectionCard("Accent color", bottomPad = 14.dp) {
            AccentSwatches.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { (name, col) ->
                        val on = C.picked == col
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .semantics { contentDescription = "Accent color, $name"; selected = on }
                                    .clickable(role = Role.RadioButton) { tap(); a.setAccent(col) },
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
            Spacer(Modifier.height(8.dp))
            ToggleRow("Vibrate on press", Feel.vibrate) { a.setVibrate(it) }
        }

        SectionCard("Feedback & bugs", bottomPad = 10.dp) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { tap(); a.openFeedbackPage() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Send feedback, report a bug, or suggest a feature", style = T.BodyStrong.copy(fontSize = 14.sp, lineHeight = 20.sp), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                GlyphIcon(Glyph.CHEVRON, C.Text, 28.dp)
            }
        }

        // Updates card: locked at the very bottom of Settings, the version inside it.
        SectionCard("", topPad = 17.dp, bottomPad = 13.dp) {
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
    val c = Feedback.context(s.version, androidx.compose.ui.platform.LocalContext.current)
    Column(
        Modifier.fillMaxSize().background(C.Bg).windowInsetsPadding(WindowInsets.systemBars).imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Header("Feedback", a::back)

        SectionCard("") {
            Text("Tell us what is on your mind: a bug, an idea, or general feedback. Reports may become public issues on GitHub, so leave out personal details.", style = T.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp))
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.OutlinedTextField(
                s.feedbackText, { a.setFeedbackText(it.take(3000)) },
                label = { Text("Your message") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = C.Text, unfocusedTextColor = C.Text,
                    focusedBorderColor = C.Accent, unfocusedBorderColor = C.TrackGray,
                    cursorColor = C.Accent,
                ),
            )
        }

        SectionCard("What will be sent") {
            Text(Feedback.preview(s.feedbackText, c), style = T.Caption.copy(fontSize = 13.sp, lineHeight = 19.sp))
        }

        SectionCard("GitHub issue") {
            Text("Public and easiest to follow up.", style = T.Caption.copy(fontSize = 12.sp))
            Spacer(Modifier.height(10.dp))
            SettingsButton("Open GitHub issue", enabled = true) { a.sendFeedback() }
        }

        SectionCard("Private form") {
            Text("No name needed. A reply email is optional.", style = T.Caption.copy(fontSize = 12.sp))
            Spacer(Modifier.height(10.dp))
            SettingsButton("Open private form", enabled = true) { a.openPrivateForm() }
        }
    }
}
