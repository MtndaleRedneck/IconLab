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
        // Status bar and navigation bar match Bg (#1B1B1E) with light icons, no scrim.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(0xFF1B1B1E.toInt()),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(0xFF1B1B1E.toInt())
        )
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        ui = ui.copy(name = "", launcherIconDp = visiblePx() / resources.displayMetrics.density, version = Updater.currentVersion(this))
        Feel.vibrate = getSharedPreferences("ui", MODE_PRIVATE).getBoolean("vibrate", true)
        getSharedPreferences("ui", MODE_PRIVATE).getInt("accent", 0).takeIf { it != 0 }?.let { C.picked = androidx.compose.ui.graphics.Color(it) }
        refreshPins()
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
                shape = shapeBySavedName(b.getString("shape", savedNameOf(ui.shape))) ?: ui.shape,
                shapePicked = b.getBoolean("shapePicked", ui.shapePicked),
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

    /**
     * Redraws existing pins so old ones pick up sizing fixes, off the main thread so it never delays the first frame.
     * A pin keeps the cut and padding of the version that made it, so once per app version every pin is re-cut from
     * its saved source (or trimmed of legacy padding): same position, same clean edges, whatever version pinned it.
     */
    private fun refreshPins() {
        val app = applicationContext
        val version = Updater.currentVersion(this)
        Thread {
            try {
                val am = app.getSystemService(AppWidgetManager::class.java)
                val ids = am.getAppWidgetIds(ComponentName(app, IconWidget::class.java))
                val recutKey = "recut_$version"
                val prefs = IconWidget.prefs(app)
                if (!prefs.getBoolean(recutKey, false)) {
                    var allRecut = true
                    for (id in ids) allRecut = synchronized(IconWidget.LOCK) { IconWidget.recut(app, id) } and allRecut
                    // The flag only sticks when every pin came out current: a failed re-cut retries on the next launch.
                    if (allRecut) prefs.edit().putBoolean(recutKey, true).apply()
                }
                for (id in ids) synchronized(IconWidget.LOCK) { am.updateAppWidget(id, IconWidget.views(app, id)) }
            } catch (e: Exception) { android.util.Log.w("IconLab", "pin refresh failed", e) }
        }.start()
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
        outState.putString("shape", savedNameOf(ui.shape))
        outState.putBoolean("shapePicked", ui.shapePicked)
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
        ui = ui.copy(blurTick = ui.blurTick + 1)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }

    private fun handle(i: Intent?) {
        val wid = i?.getIntExtra("widget_id", -1) ?: -1
        if (wid > 0) {
            val f = IconWidget.file(this, wid)
            val sf = IconWidget.src(this, wid)
            val base = if (sf.exists()) BitmapFactory.decodeFile(sf.path) else if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            val sh = shapeBySavedName(prefs().getString("ws_$wid", "")) ?: ui.shape
            ui = ui.copy(editingId = wid, image = null, editThumb = base, shape = sh, shapePicked = true,
                name = prefs().getString("wl_$wid", "").orEmpty(), status = null, blurTick = ui.blurTick + 1)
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
    override fun setShape(s: IconShape) { ui = ui.copy(shape = s, shapePicked = true, blurTick = ui.blurTick + 1) } // picking a tile also finishes the name field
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
        if (ui.feedbackText.isBlank()) { Toast.makeText(this, "Write your message first.", Toast.LENGTH_SHORT).show(); return }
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

    private fun drawFit(c: Canvas, bm: Bitmap, box: Float, offX: Float, offY: Float) {
        val d = box * ui.zoom
        val o = (box - d) / 2f
        val bm = if (bm.width > d * 2) IconWidget.downscale(bm, Math.ceil(d.toDouble()).toInt()) else bm
        c.drawBitmap(bm, null, RectF(offX + o, offY + o, offX + o + d, offY + o + d), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    /** Shaped square (shape fills the bitmap): the same cut as the in-app preview, so the pinned icon matches it exactly. */
    private fun shaped(px: Int, src: Bitmap = ui.image!!): Bitmap = shapedBitmap(resources, src, ui.shape, ui.zoom, px)

    private fun save(bm: Bitmap, f: File) = IconWidget.replacePng(f, bm)
    private fun thumbFile(id: String) = File(filesDir, "thumb_$id.png")

    private fun pinWidget() {
        val m = getSystemService(AppWidgetManager::class.java)
        if (!m.isRequestPinAppWidgetSupported) { ui = ui.copy(status = "This launcher can't pin widgets."); return }
        val pinned = shaped(1024)
        // Under the widget lock, so a widget callback never claims a picture from one pin and a source from another.
        synchronized(IconWidget.LOCK) {
            save(pinned, IconWidget.pending(this))
            save(IconWidget.downscale(ui.image!!, minOf(ui.image!!.width, 1536)), IconWidget.pendingSrc(this))
        }
        // Small real-view preview (icon + name): no giant bitmap, so the launcher's sheet shows the picture
        // instead of falling back to a white box.
        val preview = IconWidget.widgetPreview(this, pinned, ui.name)
        if (android.os.Build.VERSION.SDK_INT >= 35) try {
            m.setWidgetPreview(ComponentName(this, IconWidget::class.java), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, preview)
        } catch (e: Exception) { }
        prefs().edit().putString("pending_label", ui.name).putString("pending_shape", savedNameOf(ui.shape)).apply()
        // The launcher's own dialog shows this instead of a blank cell.
        m.requestPinAppWidget(ComponentName(this, IconWidget::class.java), Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }, null)
        // This icon is done: the composer starts over - no picture, no name, nothing selected in the picker -
        // whether the sheet is confirmed or backed out of. Right away, not
        // on return: some launchers show their sheet as an overlay that never pauses this activity.
        ui = UiState(launcherIconDp = ui.launcherIconDp, version = ui.version, blurTick = ui.blurTick + 1,
            status = "Confirm on the launcher prompt. Remove it later like any widget.")
    }

    private fun updateWidget(id: Int) {
        val base = ui.image ?: ui.editThumb
        synchronized(IconWidget.LOCK) {
            if (base != null) save(shaped(1024, base), IconWidget.file(this, id))
            if (ui.image != null) save(IconWidget.downscale(ui.image!!, minOf(ui.image!!.width, 1536)), IconWidget.src(this, id))
            prefs().edit().putString("ws_$id", savedNameOf(ui.shape)).apply()
            prefs().edit().putString("wl_$id", ui.name).apply()
            getSystemService(AppWidgetManager::class.java).updateAppWidget(id, IconWidget.views(this, id))
        }
        ui = ui.copy(status = "Icon updated.", editThumb = base, image = null, blurTick = ui.blurTick + 1)
    }
}
