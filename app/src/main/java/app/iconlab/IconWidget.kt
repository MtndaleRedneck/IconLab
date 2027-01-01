package app.iconlab

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import java.io.File

/** Badge-free pin: a 1x1 home-screen widget that shows a pre-shaped bitmap. Tapping it opens the app. */
class IconWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        synchronized(LOCK) {
            for (id in ids) {
                claimPending(c, id)
                m.updateAppWidget(id, views(c, id))
            }
        }
    }

    override fun onDeleted(c: Context, ids: IntArray) {
        synchronized(LOCK) { for (id in ids) { file(c, id).delete(); src(c, id).delete(); prefs(c).edit().remove("wl_$id").remove("ws_$id").apply() } }
    }

    companion object {
        /** Guards the saved pin bitmaps between the background refresh and an edit. */
        val LOCK = Any()

        /** Halve step by step (each step is a clean 2x average), then one final step, so fine texture survives a big shrink. */
        fun downscale(src: android.graphics.Bitmap, target: Int): android.graphics.Bitmap {
            var b = src
            while (b.width / 2 >= target) b = android.graphics.Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
            if (b.width != target) b = android.graphics.Bitmap.createScaledBitmap(b, target, target, true)
            return b
        }

        /** Crops transparent margin so an old, padded icon fills the frame (full bleed). Returns the input when nothing to crop. */
        fun trim(b: android.graphics.Bitmap): android.graphics.Bitmap {
            val w = b.width; val h = b.height
            val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
            var x0 = w; var x1 = -1; var y0 = h; var y1 = -1
            for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 8) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
            if (x1 < 0 || (x0 == 0 && y0 == 0 && x1 == w - 1 && y1 == h - 1)) return b
            val s = maxOf(x1 - x0 + 1, y1 - y0 + 1)
            val cx = (x0 + x1 + 1) / 2; val cy = (y0 + y1 + 1) / 2
            val l = (cx - s / 2).coerceIn(0, maxOf(0, w - s)); val t = (cy - s / 2).coerceIn(0, maxOf(0, h - s))
            return android.graphics.Bitmap.createBitmap(b, l, t, minOf(s, w - l), minOf(s, h - t))
        }

        fun prefs(c: Context) = c.getSharedPreferences("iconlab", Context.MODE_PRIVATE)
        fun file(c: Context, id: Int) = File(c.filesDir, "w_$id.png")
        fun pending(c: Context) = File(c.filesDir, "pending_widget.png")
        fun src(c: Context, id: Int) = File(c.filesDir, "s_$id.png")
        fun pendingSrc(c: Context) = File(c.filesDir, "pending_src.png")

        fun claimPending(c: Context, id: Int) {
            val f = file(c, id)
            val p = pending(c)
            if (!f.exists() && p.exists()) {
                p.copyTo(f, overwrite = true); p.delete()
                val ps = pendingSrc(c)
                if (ps.exists()) { ps.copyTo(src(c, id), overwrite = true); ps.delete() }
                prefs(c).edit().putString("wl_$id", prefs(c).getString("pending_label", "") ?: "")
                    .putString("ws_$id", prefs(c).getString("pending_shape", "") ?: "")
                    .remove("pending_label").remove("pending_shape").apply()
            }
        }

        /**
         * Re-cuts one pin's saved bitmap with the current pipeline. A pin keeps the cut and padding of the app
         * version that made it, so pins from old versions sat at different heights with old, jagged edges even
         * after the drawing code was fixed. A pin with a saved source image is re-cut fresh at 1024; one without
         * is trimmed of its legacy padding (trim is a no-op on a current full-bleed cut, which touches all four
         * edges, so this never shifts a good pin). True when the pin is current afterwards - re-cut,
         * trimmed, or nothing to do - false when a needed re-cut failed, so the caller retries next launch.
         */
        fun recut(c: Context, id: Int): Boolean {
            val f = file(c, id); val sf = src(c, id)
            val shape = shapeBySavedName(prefs(c).getString("ws_$id", "")) ?: IconShape.PHONE
            if (sf.exists()) {
                val s = BitmapFactory.decodeFile(sf.path) ?: return false
                return runCatching {
                    replacePng(f, shapedBitmap(c.resources, s, shape, 1f, 1024))
                }.isSuccess
            } else if (f.exists()) {
                val old = BitmapFactory.decodeFile(f.path) ?: return false
                val t = trim(old)
                if (t !== old) return runCatching { replacePng(f, t) }.isSuccess
            }
            return true
        }

        /** Writes beside the file and then renames, so a pin's only copy is never left half written. */
        fun replacePng(f: File, b: android.graphics.Bitmap) {
            val tmp = File(f.path + ".tmp")
            java.io.FileOutputStream(tmp).use { check(b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            check(tmp.renameTo(f))
        }

        /** Side of the icon bitmap handed to the pin preview (192px = 147 KB, far under the Binder limit for RemoteViews). */
        const val PREVIEW_ICON_PX = 192

        /**
         * The add-to-home preview as a real layout: the launcher inflates an actual ImageView and TextView, so the
         * picture shows sharp at any dialog size. The old way composed one huge bitmap (up to 640px, 1.6 MB);
         * that is over the Binder transaction limit, the preview never arrived, and Samsung's dialog fell back to
         * a giant white box filling the sheet.
         */
        fun widgetPreview(c: Context, icon: android.graphics.Bitmap?, label: String): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_preview)
            if (icon != null) v.setImageViewBitmap(R.id.preview_icon, downscale(icon, PREVIEW_ICON_PX))
            v.setTextViewText(R.id.preview_label, label)
            v.setViewVisibility(R.id.preview_label, if (label.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
            return v
        }

        /**
         * Composes the whole widget cell as one bitmap so the icon lands where the launcher puts its own icons:
         * launcher icon size (48dp class), horizontally centered, name drawn under it.
         */
        fun views(c: Context, id: Int): RemoteViews {
            val f = file(c, id)
            // Never trim() here: the saved bitmap is already a full-bleed cut (recut handles legacy padding once per version).
            val icon = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            val opts = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
            val label = prefs(c).getString("wl_$id", "").orEmpty()
            val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra("widget_id", id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // The home grid is read from the portrait cell for both pictures.
            val portraitWdp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            fun cell(wKey: String, hKey: String) = compose(c, icon, label, opts.getInt(wKey, 0), opts.getInt(hKey, 0), portraitWdp)
                .apply { setOnClickPendingIntent(android.R.id.background, open) }
            // The launcher's cell is narrow and tall in portrait (min width, max height) and wide and short in landscape
            // (max width, min height). Each orientation gets a picture drawn for its own cell.
            return RemoteViews(
                cell(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
                cell(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            )
        }

        /**
         * How much of the cell width a pin's icon takes on One UI Home. One UI shrinks the widget to about 84% of what it
         * reports, and shrinks its own icons less than the cells when the grid gets a column more, so the narrow 5-column
         * cell needs a bigger share to match. [screenWdp] over [cellWdp] tells the two grids apart.
         */
        fun fiveColumns(screenWdp: Float, cellWdp: Int): Boolean = screenWdp / cellWdp > 5.4f

        /** True for a picture that reaches into its corners (Square, and Rounded with its small radius). */
        fun filledCorners(icon: android.graphics.Bitmap): Boolean = icon.getPixel(icon.width / 25, icon.height / 25) ushr 24 > 8

        /**
         * A picture with filled corners keeps the smaller share on 5 columns too, so it lands a little under the stock
         * size there: at full size the launcher's round host corners visibly cut its top corners.
         */
        fun oneUiFill(screenWdp: Float, cellWdp: Int, filledCorners: Boolean = false): Float =
            if (fiveColumns(screenWdp, cellWdp) && !filledCorners) 0.99f else 0.89f

        /** Icon side in pixels on One UI Home. The short screen side is the portrait width however the phone is held. */
        fun oneUiVis(screenWpx: Int, screenHpx: Int, density: Float, portraitWdp: Int, filledCorners: Boolean = false): Int {
            val cell = (portraitWdp * density).toInt() and 1.inv()
            return (cell * oneUiFill(minOf(screenWpx, screenHpx) / density, portraitWdp, filledCorners)).toInt()
        }

        /** Whole-cell bitmap in the widget layout. */
        fun compose(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, portraitWdp: Int = minWdp): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget)
            composeBitmap(c, icon, label, minWdp, minHdp, portraitWdp = portraitWdp)?.let { v.setImageViewBitmap(R.id.img, it) }
            return v
        }

        /**
         * Whole-cell bitmap. The icon draws at the measured stock launcher size with the icon+label block centered,
         * so a pin matches every other icon on the home screen in size and position. Launchers clip the widget cell
         * to a rounded rect; that clip is NOT a reason to shrink the icon. Circle/squircle/rounded shapes curve
         * inside the clip at stock size, so nothing visible is lost, and a square pin takes the same corner cut
         * every widget takes on that launcher. (The old cornersClear() guard shrank the icon until its bounding
         * square cleared the arcs: 83px vs 162px stock on a Pixel 9, about half size, exactly the "tiny pins"
         * complaint. A fixed drop below the top arc before that had the same effect. Both rejected.)
         */
        fun composeBitmap(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, basePx: Int = launcherIconPx(c), portraitWdp: Int = minWdp): android.graphics.Bitmap? {
            if (icon == null) return null
            val d = c.resources.displayMetrics.density
            val wdp = if (minWdp > 0) minWdp else 74
            val hdp = if (minHdp > 0) minHdp else 90
            // The canvas is exactly the cell the launcher gave the widget (no inflation, so nothing overflows into the corner clip).
            val cw = ((wdp * d).toInt() and 1.inv()).coerceAtLeast(2)
            val ch = ((hdp * d).toInt() and 1.inv()).coerceAtLeast(2)
            val fullLabelH = if (label.isBlank()) 0f else 14 * d
            // The icon always draws at stock size, bounded only by the cell itself. One UI Home scales the whole widget
            // down, so the icon takes a share of the cell width there (see oneUiFill); stock launchers place the
            // bitmap 1:1. Measurements behind the numbers are in docs/details.md; HomeScreenPinTest guards them.
            val dm = c.resources.displayMetrics
            val gridWdp = if (portraitWdp > 0) portraitWdp else wdp
            val cornerFilled = icon.getPixel(icon.width / 25, icon.height / 25) ushr 24 > 8
            val cornerFilled = filledCorners(icon)
            val tight = cornerFilled && oneUiHome(c) && fiveColumns(minOf(dm.widthPixels, dm.heightPixels) / d, gridWdp)
            val oneUiVis = oneUiVis(dm.widthPixels, dm.heightPixels, d, gridWdp, cornerFilled)
            val vis = minOf(if (oneUiHome(c)) oneUiVis else basePx, cw, ch).coerceAtLeast(8)
            // The label yields. On a short cell (some launchers give a 1x1 widget ~60dp of height) the old
            // "shrink the whole block to fit" loop cut the icon ~21-23% below stock to keep the label - the exact
            // defect the real-device gate measures. Now the label allowance shrinks first and the label drops
            // entirely when it cannot fit whole; the icon never moves.
            // The top clearance is reserved BEFORE the label gets any space: One UI rounds the widget host's
            // corners (~15dp on current builds), and an icon flush with the cell's top edge has its top corners
            // cut by that clip (measured on a Galaxy S22 Ultra: top edge span 105px vs bottom 175px at zero
            // clearance, 150px vs 173px at 5dp - still over the gate's 10% span loss). 7dp clears the arc far
            // enough on that phone. When the cell cannot give the icon its size, this clearance and a whole
            // label, the label shrinks to the text's own height first and drops only below that.
            // Only a picture with filled corners needs it: a curved shape already keeps clear of the arc and sits level
            // with the neighbouring icons when it starts higher.
            // A full square on the 5-column grid sits 2dp lower still: the round corner there reaches further in.
            val minTop = (if (tightSquare) 9 else if (cornerFilled) 7 else 2) * d
            // A curved shape starts higher, so its name takes a little more room to stay level with the other names.
            val gap = (if (cornerFilled && !tightSquare) 1 else 4) * d
            var labelH = fullLabelH
            if (vis + gap + labelH + minTop > ch) {
                labelH = ch - vis - gap - minTop
                if (labelH < 12 * d) labelH = 0f
            }
            val block = vis + if (labelH > 0f) gap + labelH else 0f
            // Stock icons sit a little above the centre of their cell (measured against the neighbours on a real home screen).
            // The nudge never pulls the icon into the host's top corner clip, and the block never overflows the cell bottom.
            val top = Math.round(((ch - block) / 2f - vis * 0.045f).coerceAtLeast(minTop).coerceAtMost((ch - block).coerceAtLeast(0f))).toFloat()
            val left = Math.round((cw - vis) / 2f).toFloat()
            val out = android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
            // No density: the host must not rescale these pixels.
            out.density = android.graphics.Bitmap.DENSITY_NONE
            val cv = android.graphics.Canvas(out)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            cv.drawBitmap(downscale(icon, vis), null, android.graphics.RectF(left, top, left + vis, top + vis), p)
            if (label.isNotBlank() && labelH > 0f) {
                val tp = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE; textSize = 12f * d
                    setShadowLayer(3 * d, 0f, 0f, 0x99000000.toInt())
                }
                val t = android.text.TextUtils.ellipsize(label, tp, cw - 4 * d, android.text.TextUtils.TruncateAt.END).toString()
                cv.drawText(t, (cw - tp.measureText(t)) / 2f, top + vis + gap + 12f * d, tp)
            }
            return out
        }

        /**
         * Size a launcher draws its own app icons, as a fraction of the screen width. Measured from home-screen
         * screenshots on the physical release-gate devices: Pixel 9 stock icons ~162px on a 1080px-wide screen
         * (15.0%), Galaxy S22 Ultra ~219px on 1440px (15.2%). The platform's launcherLargeIconSize value draws
         * smaller than the launcher's real icons, so this measured factor is used instead.
         */
        fun launcherIconPx(c: Context): Int = c.resources.displayMetrics.let { launcherIconPx(it.widthPixels, it.heightPixels) }

        fun launcherIconPx(screenWpx: Int, screenHpx: Int): Int = (minOf(screenWpx, screenHpx) * 0.151f).toInt()

        /** True when the default home launcher is Samsung One UI Home. */
        fun oneUiHome(c: Context): Boolean {
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
            return c.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName == "com.sec.android.app.launcher"
        }
    }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) {
        m.updateAppWidget(id, views(c, id))
    }
}
