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
         * Composes the whole widget cell as one bitmap so the icon lands where the launcher puts its own icons:
         * launcher icon size (48dp class), horizontally centered, icon+label block vertically centered, name drawn under it.
         */
        fun views(c: Context, id: Int): RemoteViews {
            val f = file(c, id)
            val icon = if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { trim(it) } else null
            val opts = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
            val v = compose(c, icon, prefs(c).getString("wl_$id", "").orEmpty(),
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0))
            val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra("widget_id", id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.root, open)
            return v
        }

        /** Whole-cell bitmap. Icon drawn at the size the launcher draws its own icons. */
        fun compose(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, extraDp: Int = 80, layoutRes: Int = R.layout.widget, scale: Float = 1f, fixedCanvasPx: Int = 0): RemoteViews {
            val v = RemoteViews(c.packageName, layoutRes)
            composeBitmap(c, icon, label, minWdp, minHdp, extraDp, scale, fixedCanvasPx)?.let { v.setImageViewBitmap(R.id.img, it) }
            return v
        }

        fun composeBitmap(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, extraDp: Int = 80, scale: Float = 1f, fixedCanvasPx: Int = 0, basePx: Int = launcherIconPx(c)): android.graphics.Bitmap? {
            var result: android.graphics.Bitmap? = null
            val d = c.resources.displayMetrics.density
            val wdp = if (minWdp > 0) minWdp else 74
            val hdp = if (minHdp > 0) minHdp else 90
            val cw = if (fixedCanvasPx > 0) fixedCanvasPx else (((wdp + extraDp) * d).toInt() and 1.inv()).coerceAtLeast(2)
            val ch = if (fixedCanvasPx > 0) fixedCanvasPx else (((hdp + extraDp) * d).toInt() and 1.inv()).coerceAtLeast(2)
            if (icon != null) {
                val out = android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
                // The big preview gets a barely visible backing so a launcher dialog that trims empty margins keeps the whole canvas.
                if (fixedCanvasPx > 0) out.eraseColor(0x03FFFFFF)
                // No density: the host must not rescale these pixels.
                out.density = android.graphics.Bitmap.DENSITY_NONE
                val cv = android.graphics.Canvas(out)
                // The icon never exceeds the cell the launcher gave the widget: it shrinks to fit instead of being cut at the sides.
                // The launcher rounds the corners of the widget cell. Keep the icon far enough inside the cell that even the roundest
                // possible clip (a full pill) cannot touch it, so the shape shown is the shape picked.
                val inset = if (extraDp > 0 && fixedCanvasPx == 0) CLIP_SAFE_INSET * wdp * d else 0f
                val vis = (basePx * scale).toInt().let { v -> if (inset > 0f) minOf(v, (wdp * d - 2 * inset).toInt()) else v }.coerceAtLeast(8)
                val ds = d * scale
                val labelH = (18 * ds)
                val block = vis + 4 * ds + labelH
                val cellTop = if (inset > 0f) (ch - hdp * d) / 2f else 0f
                val top = Math.round(maxOf(((ch - block) / 2f).coerceAtLeast(0f), cellTop + inset)).toFloat()
                val left = Math.round((cw - vis) / 2f).toFloat()
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                cv.drawBitmap(downscale(icon, vis), null, android.graphics.RectF(left, top, left + vis, top + vis), p)
                if (label.isNotBlank()) {
                    val tp = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE; textSize = 13.2f * ds
                        setShadowLayer(3 * ds, 0f, 0f, 0x99000000.toInt())
                    }
                    val t = android.text.TextUtils.ellipsize(label, tp, cw - 4 * ds, android.text.TextUtils.TruncateAt.END).toString()
                    cv.drawText(t, (cw - tp.measureText(t)) / 2f, top + vis + 4 * ds + 13.2f * ds, tp)
                }
                result = out
            }
            return result
        }

        /** Share of the cell width kept clear on each side of the pinned icon: 0.15 clears a full-pill launcher clip (1 - 1/sqrt(2)) / 2. */
        const val CLIP_SAFE_INSET = 0.15f

        /** Largest side of the big (Samsung) add-to-home preview bitmap, enforced here for every screen size. */
        const val MAX_BIG_PREVIEW_PX = 1500

        /** Share of the preview's width the icon fills in Samsung's add-to-home dialog (was 28%, still too big). */
        const val PREVIEW_ICON_FRACTION = 0.17f

        /** Canvas side and icon scale for the big preview: icon is PREVIEW_ICON_FRACTION of the canvas, canvas at most MAX_BIG_PREVIEW_PX. */
        fun bigPreviewGeometry(basePx: Int): Pair<Int, Float> {
            val canvas = (minOf(MAX_BIG_PREVIEW_PX.toFloat(), basePx * 2f / PREVIEW_ICON_FRACTION).toInt()) and 1.inv()
            return canvas to (canvas * PREVIEW_ICON_FRACTION / basePx)
        }

        fun bigPreviewBitmap(c: Context, icon: android.graphics.Bitmap?, label: String, basePx: Int = launcherIconPx(c)): android.graphics.Bitmap? {
            val (canvas, scale) = bigPreviewGeometry(basePx)
            return composeBitmap(c, icon, label, 0, 0, extraDp = 0, scale = scale, fixedCanvasPx = canvas, basePx = basePx)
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
