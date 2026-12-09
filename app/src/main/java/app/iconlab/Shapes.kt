package app.iconlab

import android.graphics.Path

enum class IconShape(val label: String) {
    // PHONE is the phone's own icon mask (see systemCut); its picker label is the live shape's name. SQUIRCLE is the
    // embedded AOSP squircle, a fixed shape of its own (used as the substitute when the phone's mask duplicates a fixed option).
    PHONE("Phone"), SQUIRCLE("Squircle"), CIRCLE("Circle"), ROUNDED("Rounded"), SQUARE("Square"), TEARDROP("Teardrop")
}

/** Saved-preference mapping: a saved "SQUIRCLE" from before PHONE existed meant the phone's mask. */
fun shapeBySavedName(n: String?): IconShape? = when (n) {
    "SQUIRCLE" -> IconShape.PHONE
    "SQUIRCLE_FIXED" -> IconShape.SQUIRCLE
    else -> runCatching { IconShape.valueOf(n ?: "") }.getOrNull()
}
fun savedNameOf(shape: IconShape): String = if (shape == IconShape.SQUIRCLE) "SQUIRCLE_FIXED" else shape.name

/**
 * The picker entries: the phone's own mask first (labeled with the live shape's name), then the fixed shapes. When the
 * phone's mask duplicates a fixed shape, that box switches to the embedded AOSP squircle so two identical shapes never show.
 */
fun pickerEntries(phoneShape: IconShape): List<Pair<IconShape, String>> {
    val fixed = listOf(IconShape.CIRCLE, IconShape.ROUNDED, IconShape.SQUARE, IconShape.TEARDROP)
    return listOf(IconShape.PHONE to phoneShape.label) + fixed.map { f ->
        if (f == phoneShape) IconShape.SQUIRCLE to IconShape.SQUIRCLE.label else f to f.label
    }
}

/**
 * The phone's live icon-mask shape: the system mask from AdaptiveIconDrawable, rasterized once and compared by pixel
 * overlap against the shapes we carry. Defaults to SQUIRCLE where the system gives no mask (previews, tests).
 */
fun detectPhoneShape(res: android.content.res.Resources): IconShape {
    val px = 112
    val probe = runCatching {
        val d = android.graphics.drawable.AdaptiveIconDrawable(
            android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE),
            android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
        )
        val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ALPHA_8)
        d.setBounds(0, 0, px, px)
        d.draw(android.graphics.Canvas(b))
        b
    }.getOrNull() ?: return IconShape.SQUIRCLE
    var covered = 0
    for (y in 0 until px) for (x in 0 until px) if ((probe.getPixel(x, y) ushr 24) > 127) covered++
    if (covered < px * px * 3 / 10) return IconShape.SQUIRCLE   // no real mask (previews, tests)
    // Samsung and AOSP squircles fill the diagonal corner point (87.5%, 12.5%) that a circle leaves empty, so that one test
    // keeps a squircle from ever being read as a circle (and the other way round), then overlap picks among what is left.
    fun at(x: Int, y: Int): Boolean { var n = 0; for (dy in -1..1) for (dx in -1..1) if ((probe.getPixel(x + dx, y + dy) ushr 24) > 127) n++; return n >= 5 }
    val cornerFilled = at((px * 0.875f).toInt(), (px * 0.125f).toInt()) && at((px * 0.125f).toInt(), (px * 0.875f).toInt())
    val candidates = if (cornerFilled) listOf(IconShape.SQUIRCLE, IconShape.ROUNDED, IconShape.SQUARE) else listOf(IconShape.CIRCLE, IconShape.TEARDROP)
    var best = candidates.first(); var bestScore = -1.0
    for (c in candidates) {
        val m = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ALPHA_8)
        android.graphics.Canvas(m).drawPath(maskPath(c, 0f, 0f, px.toFloat()), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        var inter = 0L; var union = 0L
        for (y in 0 until px) for (x in 0 until px) {
            val a = (probe.getPixel(x, y) ushr 24) > 127
            val b = (m.getPixel(x, y) ushr 24) > 127
            if (a && b) inter++ ; if (a || b) union++
        }
        val score = if (union == 0L) 0.0 else inter.toDouble() / union
        if (score > bestScore) { bestScore = score; best = c }
    }
    return best
}

/**
 * Android's own icon-shape outlines. Icon Lab draws no shape of its own and picks no radius:
 * - Phone: the phone's own icon mask (see systemCut); the embedded AOSP squircle below is only its fallback where the phone gives none.
 * - Squircle: the embedded AOSP squircle, a fixed shape of its own and the substitute when the phone's mask duplicates a fixed option.
 * - Circle: Android's native circle (Path.addCircle).
 * - Square, Rounded, Teardrop (and the Squircle fallback): the config_icon_mask path data of the platform's own icon-shape
 *   overlays (IconShapeSquareOverlay, IconShapeRoundedRectOverlay, IconShapeTeardropOverlay, IconShapeSquircleOverlay in
 *   platform/frameworks/base, packages/overlays), read with the platform's path parser. Same 0..100 grid Android uses.
 */
private const val AOSP_SQUIRCLE = "M50,0 C10,0 0,10 0,50 0,90 10,100 50,100 90,100 100,90 100,50 100,10 90,0 50,0 Z"
private const val AOSP_ROUNDED_RECT = "M50,0L88,0 C94.4,0 100,5.4 100 12 L100,88 C100,94.6 94.6 100 88 100 L12,100 C5.4,100 0,94.6 0,88 L0 12 C0 5.4 5.4 0 12 0 L50,0 Z"
private const val AOSP_TEARDROP = "M50,0 C77.6,0 100,22.4 100,50 L100,88 C100,94.6 94.6,100 88,100 L50,100 C22.4 100 0 77.6 0 50C0 22.4 22.4 0 50 0 Z"
private const val AOSP_SQUARE = "M50,0L100,0 100,100 0,100 0,0z"   // IconShapeSquareOverlay, android-11.0.0_r1

fun maskPath(shape: IconShape, x: Float, y: Float, s: Float): Path {
    // Circle is Android's native circle (Path.addCircle); the AOSP overlays have no circle file.
    if (shape == IconShape.CIRCLE) return Path().also { it.addCircle(s / 2f + x, s / 2f + y, s / 2f, Path.Direction.CW) }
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
fun systemCut(img: android.graphics.Bitmap, res: android.content.res.Resources): android.graphics.Bitmap? = runCatching {
    // AdaptiveIconDrawable draws its layers 1.5x the size of its bounds (108 units against the 72 the mask shows,
    // DEFAULT_VIEW_PORT_SCALE = 2/3) and the mask cuts the middle of that. A full-bleed picture used as the layer is
    // therefore cropped to its middle two thirds: the "zoomed in" Squircle. So the picture goes in the middle of a
    // layer 1.5x its size: the mask then cuts exactly the whole picture, like the path-cut shapes and the preview.
    val px = img.width
    // Round up so an odd width still gets a whole-pixel layer, and draw the picture into exactly the middle 1/1.5 of it
    // (plain integer division would shrink the layer below 1.5x and crop the picture a little).
    val layerPx = (px * 3 + 1) / 2
    val layer = android.graphics.Bitmap.createBitmap(layerPx, layerPx, android.graphics.Bitmap.Config.ARGB_8888)
    val side = layerPx / 1.5f
    val off = (layerPx - side) / 2f
    android.graphics.Canvas(layer).drawBitmap(img, null, android.graphics.RectF(off, off, off + side, off + side), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    val d = android.graphics.drawable.AdaptiveIconDrawable(
        android.graphics.drawable.BitmapDrawable(res, layer),
        android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
    )
    val out = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, px, px)
    d.draw(android.graphics.Canvas(out))
    out
}.getOrNull()
