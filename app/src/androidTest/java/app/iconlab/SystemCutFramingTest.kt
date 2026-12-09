package app.iconlab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Framing proof for the phone-shape (Squircle) cut. The picture has a magenta ring at its very edge. A cut that shows the
 * whole picture shows the ring at the top, bottom, left and right of the icon; a cut that crops the picture (the zoomed-in
 * Squircle) shows none of it.
 */
class SystemCutFramingTest {
    private fun picture(px: Int): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint().apply { style = Paint.Style.FILL }
        p.color = Color.rgb(255, 0, 255); c.drawRect(0f, 0f, px.toFloat(), px.toFloat(), p)
        p.color = Color.rgb(50, 70, 220); val r = px * 0.05f; c.drawRect(r, r, px - r, px - r, p)
        return b
    }

    private fun isRing(c: Int) = Color.red(c) > 200 && Color.green(c) < 80 && Color.blue(c) > 200

    @Test fun cutShowsTheWholePicture() = check(432)

    @Test fun cutShowsTheWholePictureOddSize() = check(433)

    /** The real caller: the "phone shape" tile (IconShape.PHONE, labelled with the phone's own mask name, e.g. Squircle on Samsung). */
    @Test fun phoneShapeTileShowsTheWholePicture() {
        val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val px = 432
        assertRing(shapedBitmap(res, picture(px), IconShape.PHONE, 1f, px), px)
    }

    private fun check(px: Int) {
        val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val cut = systemCut(picture(px), res)
        assertNotNull("system gave no icon mask", cut)
        assertRing(cut!!, px)
    }

    private fun assertRing(cut: Bitmap, px: Int) {
        val m = px / 2
        val inset = (px * 0.025f).toInt()
        val top = cut.getPixel(m, inset); val bottom = cut.getPixel(m, px - 1 - inset)
        val left = cut.getPixel(inset, m); val right = cut.getPixel(px - 1 - inset, m)
        println("SYSTEMCUT top=${Integer.toHexString(top)} bottom=${Integer.toHexString(bottom)} left=${Integer.toHexString(left)} right=${Integer.toHexString(right)}")
        assertTrue("top edge shows no ring: picture is cropped", isRing(top))
        assertTrue("bottom edge shows no ring: picture is cropped", isRing(bottom))
        assertTrue("left edge shows no ring: picture is cropped", isRing(left))
        assertTrue("right edge shows no ring: picture is cropped", isRing(right))
    }
}
