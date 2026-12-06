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
        IconShape.ROUNDED -> p.addRoundRect(X(0f), Y(0f), X(100f), Y(100f), 8f * k, 8f * k, Path.Direction.CW)
        IconShape.SQUIRCLE -> {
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
