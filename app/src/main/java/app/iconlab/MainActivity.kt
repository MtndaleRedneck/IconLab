package app.iconlab

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.*
import android.graphics.drawable.Icon
import android.net.Uri
import android.widget.RemoteViews
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.toArgb
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity(), Actions {
    private var ui by mutableStateOf(UiState())

    private fun prefs() = IconWidget.prefs(this)
    private fun visiblePx() = IconWidget.launcherIconPx(this).let { if (it > 0) it else (48 * resources.displayMetrics.density).toInt() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        ui = ui.copy(name = "", launcherIconDp = visiblePx() / resources.displayMetrics.density, version = Updater.currentVersion(this))
        Feel.vibrate = getSharedPreferences("ui", MODE_PRIVATE).getBoolean("vibrate", true)
        getSharedPreferences("ui", MODE_PRIVATE).getInt("accent", 0).takeIf { it != 0 }?.let { C.picked = androidx.compose.ui.graphics.Color(it) }
        // Re-draw existing widgets with the current sizing so old pins pick up fixes.
        try {
            val am = getSystemService(AppWidgetManager::class.java)
            for (id in am.getAppWidgetIds(ComponentName(this, IconWidget::class.java))) am.updateAppWidget(id, IconWidget.views(this, id))
        } catch (e: Exception) { }
        handle(intent)
        if (b != null) {
            // Restore the in-progress session after a configuration change (rotation).
            val imgPath = b.getString("session_img")
            val img = if (imgPath != null) BitmapFactory.decodeFile(imgPath) else null
            val thumbPath = b.getString("session_thumb")
            val thumb = if (thumbPath != null) BitmapFactory.decodeFile(thumbPath) else null
            ui = ui.copy(
                image = img ?: ui.image,
                editThumb = thumb ?: ui.editThumb,
                shape = runCatching { IconShape.valueOf(b.getString("shape", ui.shape.name)!!) }.getOrDefault(ui.shape),
                zoom = b.getFloat("zoom", ui.zoom),
                name = b.getString("name") ?: ui.name,
                page = runCatching { Page.valueOf(b.getString("page", "MAIN")!!) }.getOrDefault(Page.MAIN),
                feedbackText = b.getString("feedback") ?: "",
                editingId = b.getInt("editingId", -1).takeIf { it > 0 } ?: ui.editingId
            )
        }
        setContent {
            IconLabTheme {
                BackHandler(enabled = ui.page != Page.MAIN) { back() }
                IconLabScreen(ui, this)
                UpdateHost()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        ui.image?.let {
            val f = File(cacheDir, "session.png")
            runCatching { FileOutputStream(f).use { o -> it.compress(Bitmap.CompressFormat.PNG, 100, o) } }
            outState.putString("session_img", f.path)
        }
        ui.editThumb?.let {
            val f = File(cacheDir, "session_thumb.png")
            runCatching { FileOutputStream(f).use { o -> it.compress(Bitmap.CompressFormat.PNG, 100, o) } }
            outState.putString("session_thumb", f.path)
        }
        outState.putString("page", ui.page.name)
        outState.putString("feedback", ui.feedbackText)
        outState.putString("name", ui.name)
        outState.putString("shape", ui.shape.name)
        outState.putFloat("zoom", ui.zoom)
        outState.putInt("editingId", ui.editingId ?: -1)
    }

    // Coming back to the app from the home screen counts as opening it again: the name starts empty.
    // Not for the image picker round trip or rotation, and not while editing a pinned icon.
    private var picking = false
    private var leftApp = false
    override fun onStop() { super.onStop(); leftApp = !picking && !isChangingConfigurations }
    override fun onStart() {
        super.onStart()
        if (leftApp && ui.editingId == null) ui = ui.copy(name = "")
        leftApp = false
        picking = false
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }

    private fun handle(i: Intent?) {
        val wid = i?.getIntExtra("widget_id", -1) ?: -1
        if (wid > 0) {
            val f = IconWidget.file(this, wid)
            val sf = IconWidget.src(this, wid)
            val base = if (sf.exists()) BitmapFactory.decodeFile(sf.path) else if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { IconWidget.trim(it) } else null
            val sh = runCatching { IconShape.valueOf(prefs().getString("ws_$wid", "") ?: "") }.getOrDefault(ui.shape)
            ui = ui.copy(editingId = wid, image = null, editThumb = base, shape = sh,
                name = prefs().getString("wl_$wid", "").orEmpty(), status = null)
        } else if (i?.action == Intent.ACTION_MAIN && i.categories?.contains(Intent.CATEGORY_LAUNCHER) == true) {
            ui = ui.copy(editingId = null, editThumb = null)
        }
        if (i?.action == Intent.ACTION_SEND) {
            val u: Uri? = (if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM))
                ?: i.clipData?.let { if (it.itemCount > 0) it.getItemAt(0).uri else null }
            if (u != null) load(u)
        }
    }

    // ----- actions -----
    override fun pick() {
        picking = true
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }, 7)
    }
    override fun onActivityResult(r: Int, c: Int, d: Intent?) {
        super.onActivityResult(r, c, d)
        if (r == 7 && c == Activity.RESULT_OK && d?.data != null) load(d.data!!)
    }
    override fun setShape(s: IconShape) { ui = ui.copy(shape = s) }
    override fun setName(n: String) { ui = ui.copy(name = capWords(n)) }
    /** First letter of the name and of every word after a space is a capital. Length never changes, so the cursor stays put. */
    private fun capWords(n: String): String {
        val sb = StringBuilder(n.length)
        var start = true
        for (ch in n) { sb.append(if (start) ch.uppercaseChar() else ch); start = ch == ' ' }
        return sb.toString()
    }
    override fun submit() { if (ui.image != null || ui.editingId != null) confirmPin() }
    override fun dismissStatus() { ui = ui.copy(status = null) }
    override fun openSettings() { ui = ui.copy(page = Page.SETTINGS) }
    override fun openFeedbackPage() { ui = ui.copy(page = Page.FEEDBACK) }
    override fun back() { ui = ui.copy(page = if (ui.page == Page.FEEDBACK) Page.SETTINGS else Page.MAIN) }
    override fun setFeedbackText(t: String) { ui = ui.copy(feedbackText = t.take(3000)) }
    override fun sendFeedback() {
        if (ui.feedbackText.isBlank()) return
        openLink(Feedback.githubUrl(ui.feedbackText, Feedback.context(ui.version, this)))
    }
    override fun setAccent(c: androidx.compose.ui.graphics.Color) {
        C.picked = c
        getSharedPreferences("ui", MODE_PRIVATE).edit().putInt("accent", c.toArgb()).apply()
    }
    override fun setVibrate(on: Boolean) {
        Feel.vibrate = on
        getSharedPreferences("ui", MODE_PRIVATE).edit().putBoolean("vibrate", on).apply()
    }
    private fun openLink(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: android.content.ActivityNotFoundException) { Toast.makeText(this, "No app on this phone can open the link.", Toast.LENGTH_SHORT).show() }
    }
    override fun openPrivateForm() {
        if (ui.feedbackText.isBlank()) { Toast.makeText(this, "Write your message first.", Toast.LENGTH_SHORT).show(); return }
        openLink(Feedback.formUrl(ui.feedbackText, Feedback.context(ui.version, this)))
    }
    override fun clearUpdateResult() { ui = ui.copy(updateResult = null) }
    override fun checkForUpdates() {
        if (ui.checking) return
        ui = ui.copy(checking = true, updateResult = null)
        Thread {
            val outcome = Updater.checkDetailed(ui.version)
            runOnUiThread {
                ui = ui.copy(checking = false, updateResult = when (outcome) {
                    is Updater.CheckOutcome.Newer -> "Version " + outcome.info.versionName + " is available."
                    Updater.CheckOutcome.UpToDate -> "You're up to date."
                    Updater.CheckOutcome.Unavailable -> "Couldn't check right now. Try again later."
                })
                if (outcome is Updater.CheckOutcome.Newer) ManualUpdate.offer = outcome.info
            }
        }.start()
    }
    override fun confirmPin() { val e = ui.editingId; if (e != null) updateWidget(e) else pinWidget() }

    // ----- image handling -----
    private fun load(u: Uri) {
        try {
            val src = ImageDecoder.createSource(contentResolver, u)
            val bm = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val m = maxOf(info.size.width, info.size.height)
                if (m > 4096) dec.setTargetSize(info.size.width * 4096 / m, info.size.height * 4096 / m)
            }
            val s = minOf(bm.width, bm.height)
            val sq = Bitmap.createBitmap(bm, (bm.width - s) / 2, (bm.height - s) / 2, s, s)
            ui = ui.copy(image = sq, status = if (s < 400) "This image is only ${s}px, so it will look soft. Use a larger one." else if (bm.width != bm.height) "Image was center-cropped to a square." else null)
        } catch (e: Exception) { android.util.Log.w("IconLab", "load failed", e); ui = ui.copy(status = "Could not open that image.") }
    }

    /** Anti-aliased mask: clipPath edges are jagged, so cut the shape with an AA alpha mask. */
    private fun applyMask(img: Bitmap, path: Path): Bitmap {
        val mask = Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
        Canvas(mask).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val out = Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(img, 0f, 0f, null)
        c.drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        return out
    }

    private fun drawFit(c: Canvas, bm: Bitmap, box: Float, offX: Float, offY: Float) {
        val d = box * ui.zoom
        val o = (box - d) / 2f
        val bm = if (bm.width > d * 2) IconWidget.downscale(bm, Math.ceil(d.toDouble()).toInt()) else bm
        c.drawBitmap(bm, null, RectF(offX + o, offY + o, offX + o + d, offY + o + d), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    /** Shaped square (shape fills the bitmap): used for widgets and thumbnails. */
    private fun shaped(px: Int, src: Bitmap = ui.image!!): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        drawFit(Canvas(out), src, px.toFloat(), 0f, 0f)
        // Squircle is the phone's own shape: Android cuts it itself.
        if (ui.shape == IconShape.SQUIRCLE) systemCut(out)?.let { return it }
        return applyMask(out, maskPath(ui.shape, 0f, 0f, px.toFloat()))
    }

    private fun save(bm: Bitmap, f: File) = FileOutputStream(f).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun thumbFile(id: String) = File(filesDir, "thumb_$id.png")

    private fun pinWidget() {
        val m = getSystemService(AppWidgetManager::class.java)
        if (!m.isRequestPinAppWidgetSupported) { ui = ui.copy(status = "This launcher can't pin widgets."); return }
        val pinned = shaped(1024)
        save(pinned, IconWidget.pending(this))
        save(IconWidget.downscale(ui.image!!, minOf(ui.image!!.width, 1536)), IconWidget.pendingSrc(this))
        // Small preview: just the icon and its name at launcher size, no extra cell padding, so the launcher's prompt stays compact.
        val dens = resources.displayMetrics.density
        val iconDp = IconWidget.launcherIconPx(this) / dens
        // Canvas = launcher icon + 4dp gap + 18dp name line, plus 4dp on every side, so nothing clips.
        // Samsung's "Add to Home screen?" dialog scales the preview up to fill its box, so the icon is drawn small inside a
        // large transparent square (about 17% of its width) at double resolution: it then shows small and stays sharp.
        val big = android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true) || prefs().getBoolean("force_big_preview", false)
        val preview = if (big) RemoteViews(packageName, R.layout.widget_preview).also { v -> IconWidget.bigPreviewBitmap(this, pinned, ui.name)?.let { v.setImageViewBitmap(R.id.img, it) } }
            else IconWidget.compose(this, pinned, ui.name, Math.ceil(iconDp + 8.0).toInt(), Math.ceil(iconDp + 22.0 + 8.0).toInt(), extraDp = 0, layoutRes = R.layout.widget_preview)
        if (android.os.Build.VERSION.SDK_INT >= 35) try {
            m.setWidgetPreview(ComponentName(this, IconWidget::class.java), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, preview)
        } catch (e: Exception) { }
        prefs().edit().putString("pending_label", ui.name).putString("pending_shape", ui.shape.name).apply()
        // The launcher's own dialog shows this instead of a blank cell.
        m.requestPinAppWidget(ComponentName(this, IconWidget::class.java), Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }, null)
        ui = ui.copy(status = "Confirm on the launcher prompt. Remove it later like any widget.")
    }

    private fun updateWidget(id: Int) {
        val base = ui.image ?: ui.editThumb
        if (base != null) save(shaped(1024, base), IconWidget.file(this, id))
        if (ui.image != null) save(IconWidget.downscale(ui.image!!, minOf(ui.image!!.width, 1536)), IconWidget.src(this, id))
        prefs().edit().putString("ws_$id", ui.shape.name).apply()
        prefs().edit().putString("wl_$id", ui.name).apply()
        getSystemService(AppWidgetManager::class.java).updateAppWidget(id, IconWidget.views(this, id))
        ui = ui.copy(status = "Icon updated.", editThumb = base, image = null)
    }
}
