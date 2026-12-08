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
        for (id in ids) {
            claimPending(c, id)
            m.updateAppWidget(id, views(c, id))
        }
    }

    override fun onDeleted(c: Context, ids: IntArray) {
        for (id in ids) { file(c, id).delete(); src(c, id).delete(); prefs(c).edit().remove("wl_$id").remove("ws_$id").apply() }
    }

    companion object {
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
                    .putString("ws_$id", prefs(c).getString("pending_shape", "") ?: "").apply()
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
                    java.io.FileOutputStream(f).use { shapedBitmap(c.resources, s, shape, 1f, 1024).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                }.isSuccess
            } else if (f.exists()) {
                val old = BitmapFactory.decodeFile(f.path) ?: return false
                val t = trim(old)
                if (t !== old) return runCatching { java.io.FileOutputStream(f).use { t.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }.isSuccess
            }
            return true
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
         * The launcher's 1x1 widget corner clip, in px. The system publishes it on API 31+ (Samsung overlays it);
         * 18dp measured on One UI is the floor - One UI 8 cuts small widgets deeper than 18dp, so a lower published
         * value is never trusted. 1dp of margin covers the antialiased fringe of the cut.
         */
        fun widgetCornerRadiusPx(c: Context): Float {
            val d = c.resources.displayMetrics.density
            val sys = if (android.os.Build.VERSION.SDK_INT >= 31)
                runCatching { c.resources.getDimension(android.R.dimen.system_app_widget_background_radius) }.getOrNull() else null
            return maxOf(sys ?: 0f, 18f * d) + d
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
            val v = compose(c, icon, prefs(c).getString("wl_$id", "").orEmpty(),
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0))
            val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra("widget_id", id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.root, open)
            return v
        }

        /** Whole-cell bitmap in the widget layout. */
        fun compose(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget)
            composeBitmap(c, icon, label, minWdp, minHdp)?.let { v.setImageViewBitmap(R.id.img, it) }
            return v
        }

        /**
         * Whole-cell bitmap. The icon draws at the measured stock launcher size with the icon+label block centered,
         * so a pin matches every other icon on the home screen in size and position. One UI rounds the corners of
         * every 1x1 widget cell: the launcher itself cuts whatever sits outside the corner arcs. cornersClear() is
         * the guard - it checks the actual corner points against the arcs, so at stock size nothing is shaved on a
         * normal cell, and on a tighter cell only the minimum pixels go. (The old fixed drop below the top arc made
         * every icon smaller and lower than stock, which is exactly what he measured and rejected.)
         */
        fun composeBitmap(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, basePx: Int = launcherIconPx(c)): android.graphics.Bitmap? {
            if (icon == null) return null
            val d = c.resources.displayMetrics.density
            val wdp = if (minWdp > 0) minWdp else 74
            val hdp = if (minHdp > 0) minHdp else 90
            // The canvas is exactly the cell the launcher gave the widget (no inflation, so nothing overflows into the corner clip).
            val cw = ((wdp * d).toInt() and 1.inv()).coerceAtLeast(2)
            val ch = ((hdp * d).toInt() and 1.inv()).coerceAtLeast(2)
            val r = widgetCornerRadiusPx(c)
            val gap = 1 * d
            val labelH = if (label.isBlank()) 0f else 14 * d
            var vis = minOf(basePx, (wdp * d).toInt()).coerceAtLeast(8)
            var block = vis + gap + labelH
            var top = Math.round((ch - block) / 2f).toFloat()
            var left = Math.round((cw - vis) / 2f).toFloat()
            fun cornersClear(): Boolean {
                if (r <= 0f) return true
                for (y in floatArrayOf(top, top + vis)) for (x in floatArrayOf(left, left + vis)) {
                    if (y < r && x < r && (x - r) * (x - r) + (y - r) * (y - r) > r * r) return false
                    if (y < r && x > cw - r && (x - (cw - r)) * (x - (cw - r)) + (y - r) * (y - r) > r * r) return false
                    if (y > ch - r && x < r && (x - r) * (x - r) + (y - (ch - r)) * (y - (ch - r)) > r * r) return false
                    if (y > ch - r && x > cw - r && (x - (cw - r)) * (x - (cw - r)) + (y - (ch - r)) * (y - (ch - r)) > r * r) return false
                }
                return true
            }
            // Shrink only as much as the cell truly demands: the block fits and every icon corner clears the arcs.
            var guard = 0
            while ((top < 0f || top + block > ch || !cornersClear()) && vis > 24 && guard++ < 200) {
                vis -= 2
                block = vis + gap + labelH
                top = Math.round((ch - block) / 2f).toFloat()
                left = Math.round((cw - vis) / 2f).toFloat()
            }
            val out = android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
            // No density: the host must not rescale these pixels.
            out.density = android.graphics.Bitmap.DENSITY_NONE
            val cv = android.graphics.Canvas(out)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            cv.drawBitmap(downscale(icon, vis), null, android.graphics.RectF(left, top, left + vis, top + vis), p)
            if (label.isNotBlank()) {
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
         * Size a launcher draws its own app icons, as a fraction of the screen width. Measured against stock
         * One UI icons; the platform's launcherLargeIconSize value draws smaller than the launcher's real icons,
         * so this factor is used instead.
         */
        fun launcherIconPx(c: Context): Int = (c.resources.displayMetrics.widthPixels * 127.4f / 746f).toInt()
    }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) {
        m.updateAppWidget(id, views(c, id))
    }
}
