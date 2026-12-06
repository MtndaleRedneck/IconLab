package app.iconlab

import android.graphics.Path
import android.graphics.RectF

enum class IconShape(val label: String) {
    SQUIRCLE("Squircle"), CIRCLE("Circle"), ROUNDED("Rounded"), SQUARE("Square"), TEARDROP("Teardrop")
}

/** Paths follow the AOSP icon-shape overlays (100x100 mask space), scaled to s. */
fun maskPath(shape: IconShape, x: Float, y: Float, s: Float): Path {
    val k = s / 100f
    fun X(v: Float) = x + v * k
    fun Y(v: Float) = y + v * k
    val p = Path()
    when (shape) {
        IconShape.CIRCLE -> p.addCircle(X(50f), Y(50f), 50f * k, Path.Direction.CW)
        IconShape.SQUARE -> p.addRect(X(0f), Y(0f), X(100f), Y(100f), Path.Direction.CW)
        IconShape.ROUNDED -> {
            // Four identical corners, drawn explicitly so top and bottom are exactly the same.
            val r = 22f; val c = r * 0.5523f
            p.moveTo(X(r), Y(0f)); p.lineTo(X(100f - r), Y(0f))
            p.cubicTo(X(100f - r + c), Y(0f), X(100f), Y(r - c), X(100f), Y(r)); p.lineTo(X(100f), Y(100f - r))
            p.cubicTo(X(100f), Y(100f - r + c), X(100f - r + c), Y(100f), X(100f - r), Y(100f)); p.lineTo(X(r), Y(100f))
            p.cubicTo(X(r - c), Y(100f), X(0f), Y(100f - r + c), X(0f), Y(100f - r)); p.lineTo(X(0f), Y(r))
            p.cubicTo(X(0f), Y(r - c), X(r - c), Y(0f), X(r), Y(0f))
            p.close()
        }
        IconShape.SQUIRCLE -> {
            val sys = systemMask()
            if (sys != null) {
                // The phone's own icon cut, so the preview and the pinned icon match the real home screen exactly.
                val m = android.graphics.Matrix().apply { setScale(k, k); postTranslate(x, y) }
                sys.transform(m, p)
                return p
            }
            p.moveTo(X(50f), Y(0f))
            p.cubicTo(X(90f), Y(0f), X(100f), Y(10f), X(100f), Y(50f))
            p.cubicTo(X(100f), Y(90f), X(90f), Y(100f), X(50f), Y(100f))
            p.cubicTo(X(10f), Y(100f), X(0f), Y(90f), X(0f), Y(50f))
            p.cubicTo(X(0f), Y(10f), X(10f), Y(0f), X(50f), Y(0f))
            p.close()
        }
        IconShape.TEARDROP -> {
            p.moveTo(X(50f), Y(0f))
            p.arcTo(RectF(X(0f), Y(0f), X(100f), Y(100f)), -90f, 90f)
            p.lineTo(X(100f), Y(85f))
            p.arcTo(RectF(X(70f), Y(70f), X(100f), Y(100f)), 0f, 90f)
            p.lineTo(X(50f), Y(100f))
            p.arcTo(RectF(X(0f), Y(0f), X(100f), Y(100f)), 90f, 180f)
            p.close()
        }
    }
    return p
}

/** The launcher-independent system icon mask (AdaptiveIconDrawable), in a 100x100 box, or null when unavailable. */
private val systemMaskPath: Path? by lazy {
    try {
        val d = android.graphics.drawable.AdaptiveIconDrawable(android.graphics.drawable.ColorDrawable(0), android.graphics.drawable.ColorDrawable(0))
        d.setBounds(0, 0, 100, 100)
        Path(d.iconMask).takeIf { !it.isEmpty }
    } catch (e: Throwable) { null }
}
private fun systemMask(): Path? = systemMaskPath
