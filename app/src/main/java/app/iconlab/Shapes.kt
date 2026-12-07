package app.iconlab

import android.graphics.Path
import android.graphics.RectF
import androidx.graphics.shapes.toPath

enum class IconShape(val label: String) {
    SQUIRCLE("Squircle"), CIRCLE("Circle"), ROUNDED("Rounded"), SQUARE("Square"), TEARDROP("Teardrop")
}

/**
 * Outlines built only from Android's own Path primitives (addCircle, addRect, addRoundRect), no path data of our own.
 * The Squircle is cut by the system itself (see systemCut); the outline below is only the fallback where the system has no mask.
 */
fun maskPath(shape: IconShape, x: Float, y: Float, s: Float): Path {
    val r = RectF(x, y, x + s, y + s)
    fun round(tl: Float, tr: Float, br: Float, bl: Float) = Path().apply {
        addRoundRect(r, floatArrayOf(tl * s, tl * s, tr * s, tr * s, br * s, br * s, bl * s, bl * s), Path.Direction.CW)
    }
    return when (shape) {
        IconShape.CIRCLE -> Path().apply { addCircle(x + s / 2f, y + s / 2f, s / 2f, Path.Direction.CW) }
        IconShape.SQUARE -> Path().apply { addRect(r, Path.Direction.CW) }
        IconShape.ROUNDED -> round(0.22f, 0.22f, 0.22f, 0.22f)
        IconShape.SQUIRCLE -> round(0.3f, 0.3f, 0.3f, 0.3f)
        IconShape.TEARDROP -> {
            // Official androidx.graphics.shapes RoundedPolygon: a square with the corners rounded to a circle, except the
            // bottom-right one, which keeps a small radius. Built in a unit square, then scaled to the icon.
            val teardrop = androidx.graphics.shapes.RoundedPolygon(
                vertices = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
                perVertexRounding = listOf(
                    androidx.graphics.shapes.CornerRounding(0.5f), androidx.graphics.shapes.CornerRounding(0.5f),
                    androidx.graphics.shapes.CornerRounding(0.15f), androidx.graphics.shapes.CornerRounding(0.5f)
                ),
                centerX = 0.5f, centerY = 0.5f
            )
            teardrop.toPath().also { it.transform(android.graphics.Matrix().apply { setScale(s, s); postTranslate(x, y) }) }
        }
    }
}

/**
 * Cuts a full-bleed square picture with Android itself: the picture becomes the layer of an AdaptiveIconDrawable and the
 * system applies the phone's own icon mask, exactly as it does for every app icon. Android has one mask per phone, so this
 * is the Squircle (the phone's shape). Returns null where the system has no mask to give (previews, tests): the caller then
 * falls back to the path.
 */
fun systemCut(img: android.graphics.Bitmap): android.graphics.Bitmap? = runCatching {
    val px = img.width
    val layerPx = (px * 1.5f).toInt()                     // adaptive layers are 108 units; the mask shows the middle 72
    val layer = android.graphics.Bitmap.createBitmap(layerPx, layerPx, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(layer).drawBitmap(img, (layerPx - px) / 2f, (layerPx - px) / 2f, null)
    val d = android.graphics.drawable.AdaptiveIconDrawable(
        android.graphics.drawable.BitmapDrawable(null, layer),
        android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
    )
    val out = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, px, px)
    d.draw(android.graphics.Canvas(out))
    out
}.getOrNull()
