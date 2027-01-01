package app.iconlab

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

/**
 * Real-device proof for the release gate (Firebase Test Lab, physical phones): pins one widget per
 * shape on the actual home screen through the same pipeline the app uses, then measures every pinned
 * icon against the stock launcher icons next to it in a home-screen screenshot. Evidence (full
 * screenshot, per-shape crops, measurements.txt) is written to the app-specific external dir, which
 * the Test Lab run pulls into its results bucket.
 */
class HomeScreenPinTest {

    // Unusual art colors so a color scan of the home screen finds our pins and nothing else.
    private val pins = listOf(
        Triple(IconShape.PHONE, 0xFFC724B1.toInt(), "T Phone"),        // magenta (the phone's own shape, shown as Squircle on Samsung)
        Triple(IconShape.CIRCLE, 0xFFE67E22.toInt(), "T Circle"),      // orange
        Triple(IconShape.ROUNDED, 0xFF2AA198.toInt(), "T Rounded"),    // teal
        Triple(IconShape.SQUARE, 0xFF7D3C98.toInt(), "T Square"),      // purple
        Triple(IconShape.TEARDROP, 0xFFD35400.toInt(), "T Teardrop"),  // burnt orange
        Triple(IconShape.SQUIRCLE, 0xFF1F8A4C.toInt(), "T SquircleFixed"), // green (the fixed squircle)
    )

    private val stockLabels = listOf(
        "Phone", "Messages", "Chrome", "Camera", "Play Store", "Gmail", "Maps",
        "YouTube", "Photos", "Settings", "Internet", "Gallery", "Google",
    )

    @Test fun pinAllShapesAndMeasureAgainstStock() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val outDir = File(ctx.getExternalFilesDir(null), "testlab").apply { mkdirs() }
        val report = StringBuilder()
        val dm = ctx.resources.displayMetrics
        report.append("device: ${dm.widthPixels}x${dm.heightPixels}px density=${dm.density} dpi=${dm.densityDpi} drawnIconPx=${IconWidget.launcherIconPx(ctx)}\n")

        device.pressHome()
        Thread.sleep(1500)
        // The test device runs a 5 column x 6 row home grid. Try to switch One UI Home to it through its own settings and log what happened
        // (window dumps in the evidence dir); the run goes on with whatever grid results.
        val gridLog = trySetGrid5x6(device, outDir)
        report.append("grid: $gridLog\n")
        device.pressHome()
        Thread.sleep(1500)
        // Fresh Test Lab devices ship an empty home grid (dock only), and dock icons are not the grid
        // size anchor: seed real stock shortcuts through the app drawer's Add to Home.
        for (stock in listOf("Gallery", "YouTube", "Maps")) {
            report.append("seed $stock: ${addToHome(device, stock)}\n")
        }
        device.pressHome()
        Thread.sleep(1500)

        for ((shape, color, label) in pins) {
            var claimed = false
            for (attempt in 1..2) {
                val art = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
                Canvas(art).apply {
                    drawColor(color)
                    drawCircle(512f, 512f, 260f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFF2C14E.toInt() })
                }
                val pinned = shapedBitmap(ctx.resources, art, shape, 1f, 1024)
                FileOutputStream(IconWidget.pending(ctx)).use { pinned.compress(Bitmap.CompressFormat.PNG, 100, it) }
                FileOutputStream(IconWidget.pendingSrc(ctx)).use { art.compress(Bitmap.CompressFormat.PNG, 100, it) }
                IconWidget.prefs(ctx).edit()
                    .putString("pending_label", label)
                    .putString("pending_shape", savedNameOf(shape))
                    .apply()
                val m = AppWidgetManager.getInstance(ctx)
                val preview = IconWidget.widgetPreview(ctx, pinned, label)
                val accepted = m.requestPinAppWidget(
                    ComponentName(ctx, IconWidget::class.java),
                    Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) },
                    null,
                )
                assertTrue("launcher refused the pin request for $label", accepted)
                confirmPinSheet(device)
                val deadline = System.currentTimeMillis() + 15000
                while (IconWidget.pending(ctx).exists() && System.currentTimeMillis() < deadline) Thread.sleep(300)
                if (!IconWidget.pending(ctx).exists()) { claimed = true; break }
                report.append("$label: pin attempt $attempt not claimed, retrying\n")
            }
            assertTrue("$label was never pinned (pending art never claimed)", claimed)
            report.append("$label: pinned\n")
        }

        device.pressHome()
        Thread.sleep(3500)

        // The placed widget is a single ImageView: its label is drawn into the bitmap, so
        // UiAutomator can only see the host container (content description = the provider
        // label "Icon Lab"). Swipe through the home pages and measure every pinned widget
        // where the launcher dropped it, anchoring each measurement to the widget's own bounds.
        // Two traps, both seen on real runs: launchers show an app-SUGGESTION icon (dock/app
        // shelf) whose content description is also "Icon Lab" - it is not a widget host, and
        // reading it produced a 75px sliver and a bogus OK; and a pin still landing mid-settle
        // reads wider than it was drawn. Real widget hosts are AppWidgetHostView containers;
        // dock icons are not. Reads outside the plausible band around the drawn size are
        // rejected so the same shape is re-read on the next host or page.
        val drawnPx = IconWidget.launcherIconPx(ctx)
        val maxAccept = drawnPx + maxOf(8, drawnPx / 12)
        val widthsByLabel = mutableMapOf<String, Int>()
        val measured = mutableSetOf<String>()
        val cornerFailures = mutableListOf<String>()
        for (swipe in 0..5) {
            val found = device.findObjects(By.descContains("Icon Lab"))
            // One UI 6.1 widget hosts carry no "Icon Lab" desc; also collect host containers by class.
            val byClass = try {
                device.findObjects(By.clazz(java.util.regex.Pattern.compile(".*AppWidgetHostView.*")))?.filter { it.visibleBounds.width() >= 20 }.orEmpty()
            } catch (e: Throwable) { emptyList() }
            val all = (found?.filter { it.visibleBounds.width() >= 20 }.orEmpty() + byClass)
                .distinctBy { it.visibleBounds.run { "$left,$top,$right,$bottom" } }
            val widgetHosts = all.filter { (it.className ?: "").lowercase().let { n -> n.contains("appwidgethostview") || n.contains("widgetcell") } }
            // Dock suggestion icons carry the same desc but are plain TextViews: never those, even as a fallback.
            val widgets = if (widgetHosts.isNotEmpty()) widgetHosts else all.filter { it.className != "android.widget.TextView" }
            if (widgets.isNotEmpty()) {
                val shot = File(outDir, "home-page$swipe.png")
                device.takeScreenshot(shot)
                val bmp = BitmapFactory.decodeFile(shot.path)
                if (bmp != null) {
                    val px = IntArray(bmp.width * bmp.height)
                    bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                    for (w in widgets) {
                        val r = w.visibleBounds
                        if (r.width() < 20) continue
                        report.append("widget host bounds: ${r.width()}x${r.height()}px at (${r.left},${r.top}) class=${w.className}\n")
                        val region = intArrayOf(r.left, r.top, r.right, r.bottom)
                        for ((shape, color, label) in pins) {
                            if (label in measured) continue
                            val bb = colorBBox(px, bmp.width, bmp.height, color, region) ?: continue
                            val width = bb[2] - bb[0] + 1
                            // Upper bound follows the host, not a fixed proxy: One UI on S24-class phones
                            // renders the pin near 0.88 of a ~250px-wide host (~205px), past the old
                            // drawnPx-anchored band, which rejected every correct read as "wrong object".
                            val hostAccept = r.width() * 92 / 100 + maxOf(8, r.width() / 12)
                            if (width < drawnPx / 2 || width > maxOf(maxAccept, hostAccept)) {
                                report.append("$label: rejected read ${width}x${bb[3]-bb[1]+1}px (drawn $drawnPx, wrong object or still settling)\n")
                                continue
                            }
                            measured += label
                            widthsByLabel[label] = width
                            report.append("$label: ${width}x${bb[3]-bb[1]+1}px, center x=${(bb[0]+bb[2])/2}\n")
                            crop(bmp, bb, File(outDir, "pin-${shape.name}.png"))
                            // The launcher must not clip the pin's top corners: the flat span of the top edge has to match the bottom edge.
                            run {
                                fun span(y: Int): Int {
                                    var n = 0
                                    for (x in bb[0]..bb[2]) {
                                        val q = px[y * bmp.width + x]
                                        val dr = (q shr 16 and 0xFF) - (color shr 16 and 0xFF); val dg = (q shr 8 and 0xFF) - (color shr 8 and 0xFF); val db = (q and 0xFF) - (color and 0xFF)
                                        if (dr * dr + dg * dg + db * db < 38 * 38) n++
                                    }
                                    return n
                                }
                                val topSpan = span(bb[1] + 1); val botSpan = span(bb[3] - 1)
                                report.append("$label: edge spans top=$topSpan bottom=$botSpan\n")
                                if (shape == IconShape.SQUARE || shape == IconShape.ROUNDED) {
                                    if (topSpan < botSpan - maxOf(6, botSpan / 10)) cornerFailures += "$label top corners clipped (top edge span $topSpan vs bottom $botSpan)"
                                }
                            }
                        }
                    }
                }
            }
            if (measured.size == pins.size) break
            device.swipe(
                device.displayWidth * 4 / 5, device.displayHeight / 2,
                device.displayWidth / 5, device.displayHeight / 2, 20,
            )
            Thread.sleep(1200)
        }
        // Persist what the scan saw BEFORE asserting, so a failed gate keeps its numbers.
        File(outDir, "measurements.txt").writeText(report.toString())
        assertTrue("pinned widgets not found on any home screen page", measured.isNotEmpty())

        // Stock icons: the launcher labels them, so find a label, take the square region above it
        // (the icon), and measure the pixels that differ from the wallpaper. Swipe through the pages:
        // seeded shortcuts can land past the default page. Dock-row labels are skipped: the dock is
        // not the grid.
        device.pressHome()
        Thread.sleep(1500)
        val stockWidths = mutableListOf<Int>()
        val stockSeen = mutableSetOf<String>()
        var stockIndex = 0
        val dockTop = device.displayHeight * 82 / 100
        for (page in 0..5) {
            if (page > 0) {
                device.swipe(device.displayWidth * 4 / 5, device.displayHeight / 2, device.displayWidth / 5, device.displayHeight / 2, 20)
                Thread.sleep(1200)
            }
            val stockShot = File(outDir, "home-stock$page.png")
            device.takeScreenshot(stockShot)
            val sbmp = BitmapFactory.decodeFile(stockShot.path) ?: continue
            for (lbl in stockLabels) {
                if (stockWidths.size >= 4) break
                if (lbl in stockSeen) continue
                val obj = device.findObject(By.desc(lbl)) ?: device.findObject(By.text(lbl)) ?: continue
                val r = obj.visibleBounds
                // The dock row is not the grid anchor: its icons can be a different size.
                if (r.top > dockTop) continue
                val side = r.width()
                if (side < 20) continue
                val region = intArrayOf(r.left, r.top, r.right, minOf(r.top + side, r.bottom))
                val bb = iconBBox(sbmp, region) ?: continue
                val w = bb[2] - bb[0] + 1
                if (w < side / 2 || w > side) continue
                stockWidths += w
                stockSeen += lbl
                stockIndex += 1
                report.append("stock[$lbl]: ${w}px wide, center x=${(bb[0] + bb[2]) / 2} (page $page)\n")
                crop(sbmp, bb, File(outDir, "stock-$stockIndex-$lbl.png"))
            }
            if (stockWidths.size >= 4) break
        }

        // One run reports EVERYTHING: every shape measured, every comparison logged, every failure
        // collected and asserted once at the end - never stop at the first failed shape.
        val failures = mutableListOf<String>()
        failures += cornerFailures
        val unmeasured = pins.map { it.third }.filter { it !in measured }
        if (unmeasured.isNotEmpty()) failures += "shapes not measured on the home screen: $unmeasured"
        if (stockWidths.size < 2) failures += "fewer than 2 stock launcher icons measured for comparison (${stockWidths.size})"
        if (stockWidths.isNotEmpty()) {
            val stockMedian = stockWidths.sorted()[stockWidths.size / 2]
            // Square and Rounded on One UI's 5-column grid are meant to land under stock (0.89 against 0.99 of the cell), so the
            // launcher's round corners do not cut it. The corner check above still applies to them.
            val am = AppWidgetManager.getInstance(ctx)
            val cellWdp = am.getAppWidgetIds(ComponentName(ctx, IconWidget::class.java)).firstOrNull()
                ?.let { am.getAppWidgetOptions(it).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) } ?: 0
            val fiveColumns = cellWdp > 0 && IconWidget.oneUiHome(ctx) &&
                IconWidget.fiveColumns(minOf(dm.widthPixels, dm.heightPixels) / dm.density, cellWdp)
            for (triple in pins) {
                val w = widthsByLabel[triple.third] ?: continue
                val expected = if (fiveColumns && (triple.first == IconShape.SQUARE || triple.first == IconShape.ROUNDED)) (stockMedian * 0.89f / 0.99f).toInt() else stockMedian
                val tol = maxOf(3, (stockMedian * 0.05f).toInt())
                val line = "${triple.third} is ${w}px vs expected ~${expected}px, stock ~${stockMedian}px (tol $tol)"
                if (kotlin.math.abs(w - expected) <= tol) report.append("OK: $line\n") else failures += line
            }
        }
        // "Update icon" flow, as the app does it (re-save the shaped bitmap, push a fresh view into the live widget), then look again:
        // the pinned icons must not change size or corners after an update. Evidence only; shown for several seconds in the run video.
        runCatching {
            val am = AppWidgetManager.getInstance(ctx)
            val ids = am.getAppWidgetIds(ComponentName(ctx, IconWidget::class.java))
            report.append("update flow: ${ids.size} live widgets\n")
            for (id in ids) {
                val label = IconWidget.prefs(ctx).getString("wl_$id", "") ?: ""
                val shape = pins.firstOrNull { it.third == label }?.let { it.first } ?: continue
                val color = pins.first { it.third == label }.second
                val art = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
                Canvas(art).apply {
                    drawColor(color)
                    drawCircle(512f, 512f, 260f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFF2C14E.toInt() })
                }
                FileOutputStream(IconWidget.file(ctx, id)).use { shapedBitmap(ctx.resources, art, shape, 1f, 1024).compress(Bitmap.CompressFormat.PNG, 100, it) }
                am.updateAppWidget(id, IconWidget.views(ctx, id))
            }
            Thread.sleep(2500)
            device.pressHome(); Thread.sleep(1500)
            val upd = File(outDir, "home-after-update.png"); device.takeScreenshot(upd)
            for (swipe in 0..3) {
                if (swipe > 0) { device.swipe(device.displayWidth * 4 / 5, device.displayHeight / 2, device.displayWidth / 5, device.displayHeight / 2, 20); Thread.sleep(1200) }
                device.takeScreenshot(File(outDir, "home-after-update-page$swipe.png"))
                Thread.sleep(3000)
            }
        }
        File(outDir, "measurements.txt").writeText(report.toString())
        println("TestLabPin: report follows\n$report")
        assertTrue("pin gate failures (all shapes):\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun dump(device: UiDevice, outDir: File, name: String) {
        runCatching { FileOutputStream(File(outDir, "ui-$name.xml")).use { device.dumpWindowHierarchy(it) } }
        runCatching { device.takeScreenshot(File(outDir, "ui-$name.png")) }
    }

    private fun trySetGrid5x6(device: UiDevice, outDir: File): String {
        return try {
            device.pressHome(); Thread.sleep(1000)
            // Long press on an empty spot of the home screen opens the One UI edit menu.
            device.swipe(device.displayWidth / 2, (device.displayHeight * 0.20f).toInt(), device.displayWidth / 2, (device.displayHeight * 0.20f).toInt(), 220)
            Thread.sleep(1500); dump(device, outDir, "grid1-editmenu")
            val settings = device.findObject(By.text("Settings")) ?: return "no Settings entry in the edit menu"
            settings.click(); Thread.sleep(2000); dump(device, outDir, "grid2-homesettings")
            val grid = device.findObject(By.textContains("Home screen grid")) ?: return "no Home screen grid entry"
            grid.click(); Thread.sleep(2000); dump(device, outDir, "grid3-gridpicker")
            val five = device.findObject(By.text("5x6")) ?: device.findObject(By.textContains("5x6")) ?: return "no 5x6 option"
            five.click(); Thread.sleep(1000)
            val apply = device.findObject(By.text("Apply")) ?: device.findObject(By.text("Done")) ?: device.findObject(By.text("Save"))
            apply?.click(); Thread.sleep(3000); dump(device, outDir, "grid4-applied")
            "5x6 requested (apply=${apply != null})"
        } catch (e: Throwable) { "grid change failed: ${e.javaClass.simpleName} ${e.message}" }
    }

    /** Adds a stock app's shortcut to the home screen through the app drawer's long-press menu. Best effort: returns a log line. */
    private fun addToHome(device: UiDevice, label: String): String {
        return try {
            device.pressHome(); Thread.sleep(800)
            // Swipe up opens the One UI app drawer.
            device.swipe(device.displayWidth / 2, (device.displayHeight * 0.85f).toInt(), device.displayWidth / 2, (device.displayHeight * 0.15f).toInt(), 25)
            Thread.sleep(1500)
            val icon = device.findObject(By.desc(label)) ?: device.findObject(By.text(label)) ?: return "app not found in drawer"
            icon.longClick(); Thread.sleep(1500)
            val add = device.findObject(By.text("Add to Home")) ?: device.findObject(By.text("Add to home"))
                ?: device.findObject(By.descContains("Add to Home")) ?: return "no Add to Home entry"
            add.click(); Thread.sleep(2500)
            device.pressHome(); Thread.sleep(800)
            "added"
        } catch (e: Throwable) { "failed: ${e.javaClass.simpleName} ${e.message}" }
    }

    private fun confirmPinSheet(device: UiDevice) {
        val labels = listOf("Add to home screen", "Add to Home screen", "Add automatically", "Add", "OK")
        val deadline = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < deadline) {
            for (t in labels) {
                val o = device.findObject(By.clickable(true).text(t))
                if (o != null) {
                    runCatching { o.click() }
                    Thread.sleep(1500)
                    return
                }
            }
            Thread.sleep(250)
        }
        // The sheet can hide from the accessibility tree; on a stock launcher its Add button sits
        // at about 69% of the width and 95% of the height. A stray tap there is harmless.
        device.click((device.displayWidth * 0.69f).toInt(), (device.displayHeight * 0.95f).toInt())
        Thread.sleep(1500)
    }

    private fun colorBBox(px: IntArray, w: Int, h: Int, color: Int, region: IntArray? = null): IntArray? {
        val cr = color shr 16 and 0xFF; val cg = color shr 8 and 0xFF; val cb = color and 0xFF
        val rx0 = (region?.get(0) ?: 0).coerceIn(0, w - 1); val ry0 = (region?.get(1) ?: 0).coerceIn(0, h - 1)
        val rx1 = (region?.get(2) ?: (w - 1)).coerceIn(0, w - 1); val ry1 = (region?.get(3) ?: (h - 1)).coerceIn(0, h - 1)
        var x0 = w; var x1 = -1; var y0 = h; var y1 = -1; var n = 0
        for (y in ry0..ry1) {
            for (x in rx0..rx1) {
                val p = px[y * w + x]
                val pr = p shr 16 and 0xFF; val pg = p shr 8 and 0xFF; val pb = p and 0xFF
                val d = (pr - cr) * (pr - cr) + (pg - cg) * (pg - cg) + (pb - cb) * (pb - cb)
                if (d < 38 * 38) {
                    if (x < x0) x0 = x; if (x > x1) x1 = x
                    if (y < y0) y0 = y; if (y > y1) y1 = y
                    n++
                }
            }
        }
        if (n < 400 || x1 < 0) return null
        return intArrayOf(x0, y0, x1, y1)
    }

    /** Colored pixels inside a region, compared against the wallpaper sampled at the region corners. */
    private fun iconBBox(bmp: Bitmap, region: IntArray): IntArray? {
        val x0 = region[0].coerceIn(0, bmp.width - 1); val y0 = region[1].coerceIn(0, bmp.height - 1)
        val x1 = region[2].coerceIn(0, bmp.width - 1); val y1 = region[3].coerceIn(0, bmp.height - 1)
        if (x1 - x0 < 10 || y1 - y0 < 10) return null
        val corners = listOf(bmp.getPixel(x0, y0), bmp.getPixel(x1, y0), bmp.getPixel(x0, y1), bmp.getPixel(x1, y1))
        var bx0 = Int.MAX_VALUE; var bx1 = -1; var by0 = 0; var by1 = 0; var n = 0
        for (y in y0..y1) {
            for (x in x0..x1) {
                val p = bmp.getPixel(x, y)
                val pr = p shr 16 and 0xFF; val pg = p shr 8 and 0xFF; val pb = p and 0xFF
                val far = corners.all { c ->
                    val dr = pr - (c shr 16 and 0xFF); val dg = pg - (c shr 8 and 0xFF); val db = pb - (c and 0xFF)
                    dr * dr + dg * dg + db * db > 70 * 70
                }
                if (far) {
                    if (x < bx0) bx0 = x; if (x > bx1) bx1 = x
                    if (n == 0 || y < by0) by0 = y
                    if (y > by1) by1 = y
                    n++
                }
            }
        }
        if (n < 300 || bx1 < 0) return null
        return intArrayOf(bx0, by0, bx1, by1)
    }

    private fun crop(bmp: Bitmap, bb: IntArray, out: File) {
        val pad = 8
        val x0 = (bb[0] - pad).coerceAtLeast(0); val y0 = (bb[1] - pad).coerceAtLeast(0)
        val x1 = (bb[2] + pad).coerceAtMost(bmp.width - 1); val y1 = (bb[3] + pad).coerceAtMost(bmp.height - 1)
        val c = Bitmap.createBitmap(bmp, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
        FileOutputStream(out).use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
