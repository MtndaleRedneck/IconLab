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
            // Android's own rounded-rect icon mask (AOSP IconShapeRoundedRectOverlay, 100x100): 8-unit corners, the same cut the
            // system applies to launcher icons. Written once from the mask data; every corner is the same segment, mirrored.
            p.moveTo(X(50f), Y(0f)); p.lineTo(X(92f), Y(0f))
            p.cubicTo(X(96.42f), Y(0f), X(100f), Y(3.58f), X(100f), Y(8f)); p.lineTo(X(100f), Y(92f))
            p.cubicTo(X(100f), Y(96.42f), X(96.42f), Y(100f), X(92f), Y(100f)); p.lineTo(X(8f), Y(100f))
            p.cubicTo(X(3.58f), Y(100f), X(0f), Y(96.42f), X(0f), Y(92f)); p.lineTo(X(0f), Y(8f))
            p.cubicTo(X(0f), Y(3.58f), X(3.58f), Y(0f), X(8f), Y(0f)); p.lineTo(X(50f), Y(0f))
            p.close()
        }
        IconShape.SQUIRCLE -> {
            // A true squircle: superellipse |x|^n + |y|^n = 1 with n = 2.6, calibrated to the corner roundness measured on
            // the Samsung home-screen icons. Drawn by the app, so it never depends on the phone's own icon cut.
            val n = 2.6
            val steps = 720
            for (i in 0..steps) {
                val a = 2.0 * Math.PI * i / steps
                val c = Math.cos(a); val sn = Math.sin(a)
                val px = 50.0 + 50.0 * Math.signum(c) * Math.pow(Math.abs(c), 2.0 / n)
                val py = 50.0 + 50.0 * Math.signum(sn) * Math.pow(Math.abs(sn), 2.0 / n)
                if (i == 0) p.moveTo(X(px.toFloat()), Y(py.toFloat())) else p.lineTo(X(px.toFloat()), Y(py.toFloat()))
            }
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

