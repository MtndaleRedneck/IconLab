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
            v.setOnClickPendingIntent(android.R.id.background, open)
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
         * so a pin matches every other icon on the home screen in size and position. Launchers clip the widget cell
         * to a rounded rect; that clip is NOT a reason to shrink the icon. Circle/squircle/rounded shapes curve
         * inside the clip at stock size, so nothing visible is lost, and a square pin takes the same corner cut
         * every widget takes on that launcher. (The old cornersClear() guard shrank the icon until its bounding
         * square cleared the arcs: 83px vs 162px stock on a Pixel 9, about half size, exactly the "tiny pins"
         * complaint. A fixed drop below the top arc before that had the same effect. Both rejected.)
         */
        fun composeBitmap(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, basePx: Int = launcherIconPx(c)): android.graphics.Bitmap? {
            if (icon == null) return null
            val d = c.resources.displayMetrics.density
            val wdp = if (minWdp > 0) minWdp else 74
            val hdp = if (minHdp > 0) minHdp else 90
            // The canvas is exactly the cell the launcher gave the widget (no inflation, so nothing overflows into the corner clip).
            val cw = ((wdp * d).toInt() and 1.inv()).coerceAtLeast(2)
            val ch = ((hdp * d).toInt() and 1.inv()).coerceAtLeast(2)
            val gap = 1 * d
            val fullLabelH = if (label.isBlank()) 0f else 14 * d
            // The icon is the product: it always draws at stock size, bounded only by the cell itself.
            // One UI Home draws stock icons at ~90% of the widget host's true width and scales the
            // widget view down to fit its cell (measured on a Galaxy S24: cell bitmap 228px -> host
            // 190px, stock icon 171px = 0.9 * host width). Sizing the icon to 90% of the cell bitmap
            // makes the launcher's own fit land it at exactly stock size. Stock launchers (AOSP,
            // Pixel) place the cell bitmap 1:1, so keep the measured stock pixel size there.
            // 1.2.5: 0.93, between the S24 gate numbers (0.90 = stock) and a later recording on a phone where the pin
            // read ~7% under its neighbours; both stay inside the gate's 5% tolerance.
            // 1.2.6: 0.92. On the S22 Ultra (host 190px, stock icons 167px) 0.93 put Square at 176px, one pixel over
            // the gate's tolerance; Square's full-bleed mask measures ~2px wider than the curved shapes at the same
            // vis. 0.92 lands Square ~175 and the rest ~173-174 on that phone and stays ~3px over stock on the S24.
            // S24-class One UI gives a 1x1 widget a much wider cell than the S22 Ultra (~251px bitmap vs
            // ~190px on the gate devices) and fits that whole-cell bitmap into its real host at ~0.87-0.89,
            // not ~0.98 like the S22 Ultra. Measured on the real S24 home screen: 0.92 rendered the pins at
            // 202-206px against stock anchors Gallery 166 / YouTube 191 / Maps 191 (median 191) - +7-9%,
            // outside the 5% gate. 0.88 lands ~196px there and ~165px on the S22 Ultra (stock 167): both
            // inside tolerance. (A 1.03x cap on the 0.151*width proxy was also tried: it clamped to 167px,
            // which fit to 139px - visibly undersized. Neither proxy survives both phones; 0.88 does.)
            val oneUiVis = (cw * 0.88f).toInt()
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
            val minTop = 7 * d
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
        fun launcherIconPx(c: Context): Int = (c.resources.displayMetrics.widthPixels * 0.151f).toInt()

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
