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
            val icon = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            val opts = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
            val v = compose(c, icon, prefs(c).getString("wl_$id", "").orEmpty(),
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0))
            val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra("widget_id", id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.root, open)
            return v
        }

        /** Whole-cell bitmap. Icon drawn at the size the launcher draws its own icons. */
        fun compose(c: Context, icon: android.graphics.Bitmap?, label: String, minWdp: Int, minHdp: Int, extraDp: Int = 80, layoutRes: Int = R.layout.widget): RemoteViews {
            val v = RemoteViews(c.packageName, layoutRes)
            val d = c.resources.displayMetrics.density
            val wdp = if (minWdp > 0) minWdp else 74
            val hdp = if (minHdp > 0) minHdp else 90
            val cw = (((wdp + extraDp) * d).toInt() and 1.inv()).coerceAtLeast(2)
            val ch = (((hdp + extraDp) * d).toInt() and 1.inv()).coerceAtLeast(2)
            if (icon != null) {
                val out = android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
                // No density: the host must not rescale these pixels.
                out.density = android.graphics.Bitmap.DENSITY_NONE
                val cv = android.graphics.Canvas(out)
                val vis = launcherIconPx(c)
                val labelH = (18 * d)
                val block = vis + 4 * d + labelH
                val top = Math.round(((ch - block) / 2f).coerceAtLeast(0f)).toFloat()
                val left = Math.round((cw - vis) / 2f).toFloat()
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                cv.drawBitmap(downscale(icon, vis), null, android.graphics.RectF(left, top, left + vis, top + vis), p)
                if (label.isNotBlank()) {
                    val tp = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE; textSize = 13.2f * d
                        setShadowLayer(3 * d, 0f, 0f, 0x99000000.toInt())
                    }
                    val t = android.text.TextUtils.ellipsize(label, tp, cw - 4 * d, android.text.TextUtils.TruncateAt.END).toString()
                    cv.drawText(t, (cw - tp.measureText(t)) / 2f, top + vis + 4 * d + 13.2f * d, tp)
                }
                v.setImageViewBitmap(R.id.img, out)
            }
            return v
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
