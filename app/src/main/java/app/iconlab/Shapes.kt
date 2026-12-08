package app.iconlab

import android.graphics.Path
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.toPath

enum class IconShape(val label: String) {
    SQUIRCLE("Squircle"), CIRCLE("Circle"), ROUNDED("Rounded"), SQUARE("Square"), TEARDROP("Teardrop")
}

/**
 * Android's own icon-shape outlines. Icon Lab draws no shape of its own and picks no radius:
 * - Squircle: the phone's own icon mask (see systemCut). The outline below is only the fallback where the phone gives none.
 * - Circle: the androidx.graphics.shapes circle preset.
 * - Square, Rounded, Teardrop (and the Squircle fallback): the config_icon_mask path data of the platform's own icon-shape
 *   overlays (IconShapeSquareOverlay, IconShapeRoundedRectOverlay, IconShapeTeardropOverlay, IconShapeSquircleOverlay in
 *   platform/frameworks/base, packages/overlays), read with the platform's path parser. Same 0..100 grid Android uses.
 */
private const val AOSP_SQUIRCLE = "M50,0 C10,0 0,10 0,50 0,90 10,100 50,100 90,100 100,90 100,50 100,10 90,0 50,0 Z"
private const val AOSP_ROUNDED_RECT = "M50,0L88,0 C94.4,0 100,5.4 100 12 L100,88 C100,94.6 94.6 100 88 100 L12,100 C5.4,100 0,94.6 0,88 L0 12 C0 5.4 5.4 0 12 0 L50,0 Z"
private const val AOSP_TEARDROP = "M50,0 C77.6,0 100,22.4 100,50 L100,88 C100,94.6 94.6,100 88,100 L50,100 C22.4 100 0 77.6 0 50C0 22.4 22.4 0 50 0 Z"
private const val AOSP_SQUARE = "M50,0L100,0 100,100 0,100 0,0z"

fun maskPath(shape: IconShape, x: Float, y: Float, s: Float): Path {
    if (shape == IconShape.CIRCLE) {
        val circle = RoundedPolygon.circle(radius = 0.5f, centerX = 0.5f, centerY = 0.5f)
        return circle.toPath().also { it.transform(android.graphics.Matrix().apply { setScale(s, s); postTranslate(x, y) }) }
    }
    val data = when (shape) {
        IconShape.ROUNDED -> AOSP_ROUNDED_RECT
        IconShape.TEARDROP -> AOSP_TEARDROP
        IconShape.SQUARE -> AOSP_SQUARE
        else -> AOSP_SQUIRCLE
    }
    val path = androidx.core.graphics.PathParser.createPathFromPathData(data)
    return path.also { it.transform(android.graphics.Matrix().apply { setScale(s / 100f, s / 100f); postTranslate(x, y) }) }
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
