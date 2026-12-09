package app.iconlab

import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

data class UiState(
    val image: Bitmap? = null,
    val shape: IconShape = IconShape.PHONE,
    /** False until a shape tile is tapped (and cleared when the composer resets after a pin): no tile shows selected. */
    val shapePicked: Boolean = false,
    val zoom: Float = 1f,
    val name: String = "",
    val editingId: Int? = null,
    val editThumb: Bitmap? = null,
    val guides: Boolean = false,
    val status: String? = null,
    val launcherIconDp: Float = 48f,
    val page: Page = Page.MAIN,
    val feedbackText: String = "",
    val version: String = "",
    val checking: Boolean = false,
    val updateResult: String? = null,
    /** Bumped whenever the name field must lose focus and the keyboard must close (open, update, return to the app). */
    val blurTick: Int = 0,
)

enum class Page { MAIN, SETTINGS, FEEDBACK }

interface Actions {
    fun pick()
    fun setShape(s: IconShape)
    fun setName(n: String)
    fun submit()
    fun confirmPin()
    fun dismissStatus()
    fun openSettings()
    fun openFeedbackPage()
    fun back()
    fun setFeedbackText(t: String)
    fun sendFeedback()
    fun setAccent(c: Color)
    fun checkForUpdates()
    fun clearUpdateResult()
    fun setVibrate(on: Boolean)
    fun openPrivateForm()
}

// ---------- primitives ----------

/** The image cut to the shape as one bitmap with an anti-aliased edge (alpha mask, DST_IN), drawn at exact pixel size. */
fun shapedBitmap(res: android.content.res.Resources, src: Bitmap, shape: IconShape, zoom: Float, px: Int): Bitmap {
    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    val d = px * zoom
    val o = (px - d) / 2f
    val scaled = if (src.width > d * 2) IconWidget.downscale(src, Math.ceil(d.toDouble()).toInt()) else src
    c.drawBitmap(scaled, null, android.graphics.RectF(o, o, o + d, o + d), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
    if (shape == IconShape.PHONE) systemCut(out, res)?.let { return it }
    val mask = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(mask).drawPath(maskPath(shape, 0f, 0f, px.toFloat()), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    c.drawBitmap(mask, 0f, 0f, android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) })
    return out
}

@Composable
fun IconArt(bmp: Bitmap?, shape: IconShape, zoom: Float, size: Dp, modifier: Modifier = Modifier, guides: Boolean = false) {
    // Shape cut once per size with an anti-aliased mask, so every edge is smooth. clipPath is not anti-aliased and gave jagged, hand-cut edges.
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    // The empty-state placeholder has no bitmap for the system mask to cut, so the
    // Phone tile falls back to the detected phone shape, not the embedded squircle.
    val placeholderShape = androidx.compose.runtime.remember(res, shape) { if (shape == IconShape.PHONE) detectPhoneShape(res) else shape }
    Spacer(modifier.size(size).drawWithCache {
        val s = this.size.minDimension
        val px = s.roundToInt().coerceAtLeast(1)
        val cut = if (bmp != null) shapedBitmap(res, bmp, shape, zoom, px).asImageBitmap() else null
        val path = maskPath(if (bmp != null) shape else placeholderShape, 0f, 0f, s).asComposePath()
        onDrawBehind {
            if (cut != null) drawImage(cut) else drawPath(path, C.Outline.copy(alpha = 0.7f))
            if (guides) {
                val st = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                drawPath(path, Color.White.copy(alpha = 0.75f), style = st)
                drawCircle(Color.White.copy(alpha = 0.75f), radius = s * 66f / 72f / 2f, style = st)
            }
        }
    })
}

/** Keyboard and D-pad focus: a 2dp #F5F5F7 outline ring around the control. */
fun Modifier.focusRing(shape: androidx.compose.ui.graphics.Shape): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this.onFocusChanged { focused = it.hasFocus || it.isFocused }.then(if (focused) Modifier.border(2.dp, C.Text, shape) else Modifier)
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) = Text(text.uppercase(), style = T.Label, modifier = modifier)

/** A light tick on press while Vibrate is on, like BingeMote's tapHaptic. */
@Composable
fun rememberTap(): () -> Unit {
    val view = androidx.compose.ui.platform.LocalView.current
    return { if (Feel.vibrate) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP) }
}

@Composable
fun TextAction(text: String, enabled: Boolean = true, color: Color = C.Accent, onClick: () -> Unit) {
    val tap = rememberTap()
    Text(
        text, style = T.BodyStrong.copy(color = if (enabled) color else C.Muted, fontSize = 14.sp),
        modifier = Modifier.focusRing(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { tap(); onClick() }.padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(C.Outline))

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = T.Body, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.Accent, checkedThumbColor = C.Bg, checkedBorderColor = C.Accent,
                uncheckedTrackColor = C.Raised, uncheckedThumbColor = C.Muted, uncheckedBorderColor = C.Outline
            )
        )
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Raised).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) C.Accent else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, style = T.BodyStrong.copy(color = if (on) C.OnAccent else C.Text, fontSize = 14.sp)) }
        }
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean, modifier: Modifier = Modifier, corner: Dp = 18.dp, minHeight: Dp = 60.dp, fontSize: TextUnit = 15.sp, onClick: () -> Unit) {
    // Ombre: vertical gradient, top = accent lightened 20%, bottom = accent. Corners 18dp like BingeMote's buttons
    // (14dp on its compact Settings buttons), 6dp shadow at rest, 2dp pressed, pressed shrinks to 0.94 with a 15% black overlay.
    val tap = rememberTap()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(if (pressed) 90 else 120), label = "press")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.heightIn(min = minHeight).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.45f }
            .shadow(if (!enabled) 0.dp else if (pressed) 2.dp else 6.dp, shape)
            .focusRing(shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(C.AccentTop, C.Accent)))
            .clickable(interactionSource = src, indication = null, enabled = enabled) { tap(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = T.Heading.copy(fontSize = fontSize, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = C.OnAccent))
        if (pressed && enabled) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.15f)))
    }
}

fun Modifier.dashedBorder(radius: Dp, color: Color = C.Outline) = this.drawBehind {
    drawRoundRect(
        color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
    )
}

// ---------- outline glyphs (thin stroke, rounded caps and corners) ----------

enum class Glyph { IMAGE, SHAPES, FIT, TEXT, PIN, STACK, GEAR, BACK, CHEVRON, PALETTE, CHAT, REFRESH }

@Composable
fun GlyphIcon(g: Glyph, color: Color = C.Muted, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val st = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
            drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), androidx.compose.ui.geometry.CornerRadius(r * u), style = st)
        when (g) {
            Glyph.IMAGE -> {
                rr(3f, 4f, 18f, 16f, 3.5f)
                drawCircle(color, 1.8f * u, Offset(9f * u, 9.5f * u), style = st)
                val p = Path().apply { moveTo(4f * u, 17f * u); lineTo(9.5f * u, 12.5f * u); lineTo(13.5f * u, 16f * u); lineTo(16f * u, 14f * u); lineTo(20f * u, 17.5f * u) }
                drawPath(p, color, style = st)
            }
            Glyph.SHAPES -> {
                drawCircle(color, 5f * u, Offset(8.5f * u, 8.5f * u), style = st)
                rr(10f, 10f, 10f, 10f, 3f)
            }
            Glyph.FIT -> {
                fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                    val p = Path().apply { moveTo(x * u, (y + dy * 5) * u); lineTo(x * u, y * u); lineTo((x + dx * 5) * u, y * u) }
                    drawPath(p, color, style = st)
                }
                corner(4f, 4f, 1f, 1f); corner(20f, 4f, -1f, 1f); corner(4f, 20f, 1f, -1f); corner(20f, 20f, -1f, -1f)
                rr(9f, 9f, 6f, 6f, 1.5f)
            }
            Glyph.TEXT -> {
                drawLine(color, Offset(5f * u, 6f * u), Offset(19f * u, 6f * u), st.width, StrokeCap.Round)
                drawLine(color, Offset(12f * u, 6f * u), Offset(12f * u, 19f * u), st.width, StrokeCap.Round)
                drawLine(color, Offset(9f * u, 19f * u), Offset(15f * u, 19f * u), st.width, StrokeCap.Round)
            }
            Glyph.PIN -> {
                val p = Path().apply {
                    moveTo(12f * u, 21f * u)
                    cubicTo(6f * u, 15f * u, 5f * u, 12f * u, 5f * u, 9.5f * u)
                    cubicTo(5f * u, 6f * u, 8f * u, 3.5f * u, 12f * u, 3.5f * u)
                    cubicTo(16f * u, 3.5f * u, 19f * u, 6f * u, 19f * u, 9.5f * u)
                    cubicTo(19f * u, 12f * u, 18f * u, 15f * u, 12f * u, 21f * u)
                }
                drawPath(p, color, style = st)
                drawCircle(color, 2.4f * u, Offset(12f * u, 9.5f * u), style = st)
            }
            Glyph.STACK -> {
                rr(3f, 3f, 12f, 12f, 3.5f)
                rr(9f, 9f, 12f, 12f, 3.5f)
            }
            Glyph.GEAR -> {
                val p = Path()
                val n = 32
                for (i in 0 until n) {
                    val a = (i * 2.0 * Math.PI / n).toFloat()
                    val r = if ((i % 4) < 2) 9.2f else 7.2f
                    val x = (12f + r * kotlin.math.cos(a)) * u; val y = (12f + r * kotlin.math.sin(a)) * u
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, color, style = st)
                drawCircle(color, 3.2f * u, Offset(12f * u, 12f * u), style = st)
            }
            Glyph.BACK -> {
                val p = Path().apply { moveTo(19f * u, 12f * u); lineTo(5f * u, 12f * u); moveTo(11f * u, 6f * u); lineTo(5f * u, 12f * u); lineTo(11f * u, 18f * u) }
                drawPath(p, color, style = st)
            }
            Glyph.CHEVRON -> {
                val p = Path().apply { moveTo(9f * u, 5f * u); lineTo(16f * u, 12f * u); lineTo(9f * u, 19f * u) }
                drawPath(p, color, style = st)
            }
            Glyph.PALETTE -> {
                drawCircle(color, 8.5f * u, Offset(12f * u, 12f * u), style = st)
                drawCircle(color, 1.3f * u, Offset(8.5f * u, 10f * u), style = st)
                drawCircle(color, 1.3f * u, Offset(12f * u, 7.8f * u), style = st)
                drawCircle(color, 1.3f * u, Offset(15.8f * u, 10f * u), style = st)
            }
            Glyph.CHAT -> {
                rr(3f, 4f, 18f, 13f, 4f)
                val p = Path().apply { moveTo(9f * u, 17f * u); lineTo(9f * u, 21f * u); lineTo(13f * u, 17f * u) }
                drawPath(p, color, style = st)
            }
            Glyph.REFRESH -> {
                drawArc(color, 40f, 280f, false, Offset(4.5f * u, 4.5f * u), Size(15f * u, 15f * u), style = st)
                val p = Path().apply { moveTo(17f * u, 3.5f * u); lineTo(17.5f * u, 7.8f * u); lineTo(13.2f * u, 7.4f * u) }
                drawPath(p, color, style = st)
            }
        }
    }
}

// ---------- sections: one card per section, plain header, identical gaps ----------

val CARD = RoundedCornerShape(20.dp)

/** The shared card: 20dp corners, top-to-bottom ombre (Card2 to Card), 16dp padding, plain 16sp bold title (none when empty), no icon, no shadow. */
@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, topPad: Dp = 16.dp, bottomPad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    // Even top and bottom: a title row carries about 4dp of line slack above the glyphs, so titled cards take 12dp on top; bottomPad is trimmed where the last row carries its own slack.
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(C.Raised, C.Surface))).padding(start = 16.dp, end = 16.dp, top = if (title.isNotEmpty()) 12.dp else topPad, bottom = bottomPad)) {
        if (title.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = T.Heading, modifier = Modifier.weight(1f))
                if (trailing != null) trailing()
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

/** The shared header action tile: 48dp rounded square, corner 32/3 dp. */
@Composable
fun HeaderTile(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val tap = rememberTap()
    Box(
        Modifier.size(48.dp).focusRing(RoundedCornerShape((32f / 3f).dp)).clip(RoundedCornerShape((32f / 3f).dp)).background(C.HeaderBtn)
            .semantics { contentDescription = label }
            .clickable(onClickLabel = label, role = Role.Button) { tap(); onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * The one top bar on every screen (BingeMote's rule: 12dp above, 48dp row, 8dp below, 8dp after the leading icon, same position on every screen). Home shows the app
 * icon, sub-screens a back tile; the action tile (Settings) is optional.
 */
@Composable
fun TopBar(title: String, leading: @Composable () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        leading()
        Spacer(Modifier.width(8.dp))
        Text(title, style = T.Heading.copy(fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), modifier = Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

/** The picture area never takes more than a third of the screen height. */
@Composable
fun pictureHeight(): Dp = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / 3f).dp.coerceAtLeast(120.dp)

@Composable
fun ImageCard(s: UiState, a: Actions, modifier: Modifier = Modifier) {
    val tap = rememberTap()
    SectionCard("Your image", modifier, trailing = { if (s.image != null || s.editingId != null) Box(Modifier.offset(x = 12.dp)) { TextAction("Change") { a.pick() } } }) {
        Box(
            Modifier.fillMaxWidth().height(pictureHeight()).focusRing(RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(C.Bg)
                .clickable { tap(); a.pick() },
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val iconSize = minOf(maxHeight * 0.76f, maxWidth * 0.6f)
                if (s.image != null || s.editThumb != null) {
                    IconArt(s.image ?: s.editThumb, s.shape, 1f, iconSize, guides = s.guides)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(iconSize * 0.5f).dashedBorder(22.dp, C.Muted.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                            GlyphIcon(Glyph.IMAGE, C.Muted, 28.dp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Choose an image", style = T.BodyStrong)
                        Spacer(Modifier.height(2.dp))
                        Text("or share one to Icon Lab from any app", style = T.Caption, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ShapeCard(s, a)
    }
}


@Composable
fun ShapeCard(s: UiState, a: Actions) {
    val tap = rememberTap()
    val pickerRes = androidx.compose.ui.platform.LocalContext.current.resources
    val phoneShape = remember(pickerRes) { detectPhoneShape(pickerRes) }
    // Near-square tiles with the icon at about half the tile width, so a shape never touches the tile edge.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        pickerEntries(phoneShape).forEach { (sh, label) ->
            val on = sh == s.shape && s.shapePicked
            Column(
                Modifier.weight(1f).aspectRatio(0.86f).focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(if (on) listOf(C.AccentTop, C.Accent) else listOf(C.Tile, C.Raised)))
                    .clickable { tap(); a.setShape(sh) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    IconArt(s.image ?: s.editThumb, sh, 1f, maxWidth * 0.5f)
                }
                Spacer(Modifier.height(6.dp))
                Text(label, style = T.Caption.copy(fontSize = 12.sp, color = if (on) C.OnAccent else C.Muted), maxLines = 1)
            }
        }
    }
}

@Composable
fun NameCard(s: UiState, a: Actions) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    SectionCard("Name") {
        BasicTextField(
            value = s.name, onValueChange = a::setName, singleLine = true,
            // Done = the user is finished with the field: drop focus and close the keyboard, so the accent border
            // and cursor go fully dead until the field is tapped again. (Focus used to stay, keeping the field lit.)
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus(); kb?.hide() }),
            textStyle = T.Body, cursorBrush = SolidColor(C.Accent),
            interactionSource = src,
            decorationBox = { inner ->
                val nameShape = RoundedCornerShape(14.dp)
                Box(Modifier.fillMaxWidth().clip(nameShape).background(C.Raised).border(1.dp, if (focused) C.Accent else C.TrackGray, nameShape).padding(horizontal = 16.dp, vertical = 14.dp)) {
                    if (s.name.isEmpty()) Text("No name", style = T.Body.copy(color = C.Muted))
                    inner()
                }
            }
        )
    }
}

// ---------- screen ----------

@Composable
fun IconLabScreen(s: UiState, a: Actions, initialScroll: Int = 0) {
    val settingsScroll = rememberScrollState()   // kept across Settings -> Feedback -> back
    if (s.page == Page.SETTINGS) { SettingsScreen(s, a, settingsScroll); return }
    if (s.page == Page.FEEDBACK) { FeedbackScreen(s, a); return }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // The name field never opens the keyboard by itself: on every open, update and return, drop focus and close it.
    LaunchedEffect(s.blurTick) { focus.clearFocus(true); kb?.hide() }
    // A tap anywhere outside a control also finishes the field (taps on real controls are consumed by them).
    Box(Modifier.fillMaxSize().background(C.Bg).pointerInput(Unit) { detectTapGestures(onTap = { focus.clearFocus(); kb?.hide() }) }) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()
                .padding(horizontal = 16.dp).padding(bottom = 16.dp)
        ) {
            TopBar("Icon Lab", leading = { AppIcon(34.dp) }) {
                HeaderTile("Settings", a::openSettings) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Settings, contentDescription = null, tint = C.Accent) }
            }
            // The button stays pinned at the bottom; the cards above it scroll. In landscape the fixed
            // picture height no longer pushes the name field and button off the screen (rotation check).
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ImageCard(s, a)
                NameCard(s, a)
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(if (s.editingId != null) "Update icon" else "Add to home screen", s.image != null || s.editingId != null, Modifier.fillMaxWidth()) { a.submit() }
        }
        if (s.status != null) {
            LaunchedEffect(s.status) { kotlinx.coroutines.delay(4500); a.dismissStatus() }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp, start = 16.dp, end = 16.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
                Text(
                    s.status, style = T.Caption.copy(color = C.Text),
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(C.Raised).border(1.dp, C.Outline, RoundedCornerShape(14.dp))
                        .clickable { a.dismissStatus() }.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}

/**
 * Header app icon, the same as BingeMote's: the app's own launcher adaptive icon, drawn through the phone's own icon mask,
 * so it is exactly the icon on the home screen. No manual cropping.
 */
@Composable
fun AppIcon(size: Dp = 34.dp, modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val inspect = androidx.compose.ui.platform.LocalInspectionMode.current
    val drawable = androidx.compose.runtime.remember(ctx.resources.configuration, inspect) {
        if (inspect) null else runCatching {
            val d = androidx.core.content.ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher)
            (d?.constantState?.newDrawable(ctx.resources)?.mutate() ?: d) as? android.graphics.drawable.AdaptiveIconDrawable
        }.getOrNull()
    }
    // Previews and screenshot tests cannot draw a launcher AdaptiveIconDrawable, so they show the same two layers through the squircle.
    if (drawable == null) {
        Box(modifier.size(size).clip(RoundedCornerShape(size * 0.27f))) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize())
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
        }
    } else {
        androidx.compose.foundation.Canvas(modifier.size(size)) {
            drawIntoCanvas { c ->
                drawable.setBounds(0, 0, this.size.width.toInt(), this.size.height.toInt())
                drawable.draw(c.nativeCanvas)
            }
        }
    }
}
