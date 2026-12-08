package app.iconlab

import android.graphics.*
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class ScreenshotTest {
    // Reference phone: 1080x2316 screen at 480 dpi (360x772 dp).
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2316, xdpi = 480, ydpi = 480, density = com.android.resources.Density(480)))

    private fun art(): Bitmap {
        val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, 512f, 512f, Paint().apply { shader = LinearGradient(0f, 0f, 512f, 512f, 0xFFB69CFF.toInt(), 0xFF6B52E0.toInt(), Shader.TileMode.CLAMP) })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        c.drawRoundRect(RectF(206f, 120f, 306f, 290f), 50f, 50f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 22f; p.strokeCap = Paint.Cap.ROUND
        c.drawArc(RectF(160f, 190f, 352f, 340f), 0f, 180f, false, p)
        c.drawLine(256f, 340f, 256f, 390f, p)
        return b
    }

    private val noop = object : Actions {
        override fun pick() {}; override fun setShape(s: IconShape) {}
        override fun setName(n: String) {}
        override fun submit() {}
        override fun confirmPin() {}; override fun dismissStatus() {}
        override fun openSettings() {}; override fun openFeedbackPage() {}; override fun back() {}
        override fun setFeedbackText(t: String) {}; override fun sendFeedback() {}
        override fun setAccent(c: androidx.compose.ui.graphics.Color) {}; override fun checkForUpdates() {}; override fun clearUpdateResult() {}; override fun setVibrate(on: Boolean) {}; override fun openPrivateForm() {}
    }

    private fun shot(s: UiState, scroll: Int = 0) = paparazzi.snapshot { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) { IconLabTheme { IconLabScreen(s, noop, scroll) } } }

    @Test fun empty() = shot(UiState())
    @Test fun loaded() = shot(UiState(image = art(), name = "Podcasts"))
    @Test fun editing() = shot(UiState(editingId = 5, editThumb = art(), name = "Podcasts", status = "Editing this icon. Pick a new picture or change the name."))

    @Test fun settings() = shot(UiState(page = Page.SETTINGS, version = "1.0.1"))
    @Test fun settingsUpToDate() = shot(UiState(page = Page.SETTINGS, version = "1.0.1", updateResult = "You're up to date."))
    @Test fun feedback() = shot(UiState(page = Page.FEEDBACK, version = "1.0.1", feedbackText = "The shape tiles looked empty while editing."))
    @Test fun loadedAccentBlue() { C.picked = androidx.compose.ui.graphics.Color(0xFF7BAFDB); try { shot(UiState(image = art(), name = "Podcasts")) } finally { C.picked = androidx.compose.ui.graphics.Color(0xFF6F9C7E) } }
    @Test fun settingsAccentBlue() { C.picked = androidx.compose.ui.graphics.Color(0xFF7BAFDB); try { shot(UiState(page = Page.SETTINGS, version = "1.0.1")) } finally { C.picked = androidx.compose.ui.graphics.Color(0xFF6F9C7E) } }
    @Test fun settingsOrange() { C.picked = androidx.compose.ui.graphics.Color(0xFFF97C02); try { shot(UiState(page = Page.SETTINGS, version = "1.0.1")) } finally { C.picked = androidx.compose.ui.graphics.Color(0xFF6F9C7E) } }

    // ---- shape quality: real code, real size, plus enlarged copies for edge inspection ----
    private fun gradientArt(): Bitmap {
        val b = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        Canvas(b).drawRect(0f, 0f, 1024f, 1024f, Paint().apply { shader = LinearGradient(0f, 0f, 1024f, 1024f, 0xFF1AA6B7.toInt(), 0xFF8BE0A0.toInt(), Shader.TileMode.CLAMP) })
        return b
    }

    @Test fun shapesRealSizeAndZoom() = paparazzi.snapshot {
        IconLabTheme {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(C.Bg).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                val art = gradientArt()
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                    IconShape.values().forEach { IconArt(art, it, 1f, 48.dp) }
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf(IconShape.SQUIRCLE, IconShape.CIRCLE, IconShape.ROUNDED).forEach { IconArt(art, it, 1f, 104.dp) }
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf(IconShape.SQUARE, IconShape.TEARDROP).forEach { IconArt(art, it, 1f, 104.dp) }
                }
            }
        }
    }

    @Test fun maskEdgesSmoothAndSymmetric() {
        val n = 400
        for (sh in IconShape.values()) {
            val m = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            Canvas(m).drawPath(maskPath(sh, 0f, 0f, n.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            var partial = 0
            for (y in 0 until n) for (x in 0 until n) { val a = Color.alpha(m.getPixel(x, y)); if (a in 20..235) partial++ }
            if (sh != IconShape.SQUARE) org.junit.Assert.assertTrue("$sh edge has anti-aliased pixels ($partial)", partial > (if (sh == IconShape.ROUNDED) 80 else 200))
            if (sh == IconShape.TEARDROP) continue
            // Four corner blocks (a quarter each) hold the same coverage within 0.5 percent.
            val h = n / 2; val q = LongArray(4)
            for (y in 0 until n) for (x in 0 until n) q[(if (y < h) 0 else 2) + (if (x < h) 0 else 1)] += Color.alpha(m.getPixel(x, y)).toLong()
            val hi = q.max().toDouble(); val lo = q.min().toDouble()
            org.junit.Assert.assertTrue("$sh corner blocks differ ${(hi - lo) / hi * 100}%", (hi - lo) / hi <= 0.003)
            val topHalf = q[0] + q[1]; val botHalf = q[2] + q[3]; val leftHalf = q[0] + q[2]; val rightHalf = q[1] + q[3]
            org.junit.Assert.assertTrue("$sh top and bottom halves differ", Math.abs(topHalf - botHalf) <= 0.003 * topHalf && Math.abs(leftHalf - rightHalf) <= 0.003 * leftHalf)
            if (sh == IconShape.ROUNDED) {
                // Explicit Rounded check: the top-left corner pixel is empty and the same at all four corners, and the edge midpoints are full.
                val corners = listOf(m.getPixel(2, 2), m.getPixel(n - 3, 2), m.getPixel(2, n - 3), m.getPixel(n - 3, n - 3)).map { Color.alpha(it) }
                org.junit.Assert.assertTrue("Rounded corner pixels $corners", corners.all { it < 10 })
                org.junit.Assert.assertTrue("Rounded edge midpoints", listOf(m.getPixel(n / 2, 1), m.getPixel(n / 2, n - 2), m.getPixel(1, n / 2), m.getPixel(n - 2, n / 2)).all { Color.alpha(it) > 245 })
            }
        }
    }

    @Test fun samsungPreviewSizeOnEveryScreen() {
        val ctx = paparazzi.context
        val icon = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(0xFF2AA198.toInt()) }
        // screen widths 1080, 1440 (S22 Ultra class), 1600 and 2160 px; launcherIconPx is 127.4/746 of the width
        for (w in listOf(1080, 1440, 1600, 2160)) {
            val base = (w * 127.4f / 746f).toInt()
            val big = IconWidget.bigPreviewBitmap(ctx, icon, "Icon", base)!!
            org.junit.Assert.assertTrue("width $w: preview ${big.width} px must be at most ${IconWidget.MAX_BIG_PREVIEW_PX}", big.width <= IconWidget.MAX_BIG_PREVIEW_PX && big.height <= IconWidget.MAX_BIG_PREVIEW_PX)
            var x0 = big.width; var x1 = -1
            for (y in 0 until big.height step 4) for (x in 0 until big.width) if (Color.alpha(big.getPixel(x, y)) > 200 && Color.green(big.getPixel(x, y)) > 120) { if (x < x0) x0 = x; if (x > x1) x1 = x }
            val frac = (x1 - x0 + 1).toFloat() / big.width
            org.junit.Assert.assertTrue("width $w: icon is $frac of the preview width", frac in 0.15f..0.19f)
        }
    }

    // Light picture with a dark center: light corners on every side, so any shape difference shows on all four corners.
    @Test fun cornersLight() = paparazzi.snapshot {
        IconLabTheme {
            val art = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888).also {
                val c = Canvas(it); c.drawColor(0xFFF2F2F2.toInt())
                c.drawCircle(512f, 512f, 260f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A6F97.toInt() })
            }
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3A3A3A)).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                IconArt(art, IconShape.ROUNDED, 1f, 300.dp)
                IconArt(art, IconShape.SQUIRCLE, 1f, 300.dp)
            }
        }
    }

    // The add-to-home preview as the Samsung dialog shows it: scaled to fill the dialog's box.
    @Test fun samsungPreviewInDialog() = paparazzi.snapshot {
        val ctx = paparazzi.context
        val icon = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); c.drawColor(0xFF1AA6B7.toInt()); c.drawCircle(512f, 512f, 250f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }) }
        val shaped = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        shaped.let { s -> val c = Canvas(s); c.drawBitmap(icon, 0f, 0f, null); val m = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888); Canvas(m).drawPath(maskPath(IconShape.SQUIRCLE, 0f, 0f, 1024f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }); c.drawBitmap(m, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }) }
        val big = IconWidget.bigPreviewBitmap(ctx, shaped, "Icon")!!
        val dens = ctx.resources.displayMetrics.density
        val stock = IconWidget.composeBitmap(ctx, shaped, "Icon", Math.ceil(IconWidget.launcherIconPx(ctx) / dens + 8.0).toInt(), Math.ceil(IconWidget.launcherIconPx(ctx) / dens + 30.0).toInt(), extraDp = 0)!!
        IconLabTheme {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                androidx.compose.foundation.Image(big.asImageBitmap(), null, androidx.compose.ui.Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFFEEEEEE)), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth)
                androidx.compose.foundation.Image(stock.asImageBitmap(), null, androidx.compose.ui.Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFFEEEEEE)), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth)
            }
        }
    }

    // Every shape as pinned at full launcher-icon size: the real widget cell bitmap with a Samsung-style rounded cell
    // clip applied on top (rows: 18dp corners, the One UI value measured on device, and 28dp, well past it). The first
    // tile of each row is a normal launcher icon with its name at the same size, for a size and shape comparison.
    @Test fun pinnedShapesWithLauncherClip() = paparazzi.snapshot {
        val ctx = paparazzi.context
        val d = ctx.resources.displayMetrics.density
        val base = IconWidget.launcherIconPx(ctx)
        val art = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it); c.drawColor(0xFF2AA198.toInt())
            c.drawCircle(512f, 512f, 250f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2C14E.toInt() })
        }
        val wdp = 68; val hdp = 88
        fun refTile(): Bitmap {
            val icon = shapedBitmap(ctx.resources, art, IconShape.PHONE, 1f, 1024)
            val bmp = IconWidget.composeBitmap(ctx, icon, "Apps", 0, 0, extraDp = 0, basePx = base)!!
            val cw = (wdp * d).toInt(); val ch = (hdp * d).toInt()
            val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(bmp, (cw - bmp.width) / 2f, (ch - bmp.height) / 2f, null)
            return out
        }
        fun cell(sh: IconShape, radiusDp: Float): Bitmap {
            val pinned = shapedBitmap(ctx.resources, art, sh, 1f, 1024)
            val big = IconWidget.composeBitmap(ctx, pinned, "Icon", wdp, hdp, basePx = base)!!
            val cw = (wdp * d).toInt(); val ch = (hdp * d).toInt()
            val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawBitmap(big, (cw - big.width) / 2f, (ch - big.height) / 2f, null)
            val m = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            val r = minOf(radiusDp * d, cw / 2f)
            Canvas(m).drawRoundRect(android.graphics.RectF(0f, 0f, cw.toFloat(), ch.toFloat()), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            c.drawBitmap(m, 0f, 0f, Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) })
            return out
        }
        IconLabTheme {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3A3A3A)).padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                for (rad in listOf(18f, 28f)) {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                        // Shown at 44dp so all seven tiles fit the render; every tile is composed at the real cell size above.
                        androidx.compose.foundation.Image(refTile().asImageBitmap(), null, androidx.compose.ui.Modifier.size(44.dp, 57.dp).background(androidx.compose.ui.graphics.Color(0x33FFFFFF)))
                        IconShape.values().forEach { sh ->
                            androidx.compose.foundation.Image(cell(sh, rad).asImageBitmap(), null, androidx.compose.ui.Modifier.size(44.dp, 57.dp).background(androidx.compose.ui.graphics.Color(0x33FFFFFF)))
                        }
                    }
                }
            }
        }
    }

    // The picker row as each phone builds it: the phone's own mask first, named after the live shape. When the phone's
    // mask duplicates a fixed option, that box switches to the embedded AOSP squircle so two identical shapes never show.
    // Top row: Samsung-style (live mask = squircle). Bottom row: Pixel-style (live mask = circle, Circle box shows the substitute).
    @Test fun pickerRowsByPhoneShape() = paparazzi.snapshot {
        IconLabTheme {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(C.Bg).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp)) {
                for (phone in listOf(IconShape.SQUIRCLE, IconShape.CIRCLE)) {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                        pickerEntries(phone).forEach { (sh, label) ->
                            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                // Previews have no system mask, so the phone tile is drawn with the shape the
                                // phone's mask was detected as - what the phone itself would draw there.
                                IconArt(art(), if (sh == IconShape.PHONE) phone else sh, 1f, 48.dp)
                                androidx.compose.material3.Text(label, style = T.Caption.copy(fontSize = 11.sp, color = C.Muted), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
