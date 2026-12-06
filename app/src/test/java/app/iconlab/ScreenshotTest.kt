package app.iconlab

import android.graphics.*
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

class ScreenshotTest {
    // Ezzy's phone: Galaxy S22 Ultra at its default 1080x2316 screen, 480 dpi (360x772 dp, the width BingeMote reports on his phone).
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2316, xdpi = 480, ydpi = 480, density = com.android.resources.Density(480)))

    private fun art(): Bitmap {
        val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, 512f, 512f, Paint().apply { shader = LinearGradient(0f, 0f, 512f, 512f, 0xFFB69CFF.toInt(), 0xFF6B52E0.toInt(), Shader.TileMode.CLAMP) })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        c.drawRoundRect(RectF(206f, 120f, 306f, 290f), 50f, 50f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 22f; p.strokeCap = Paint.Cap.ROUND
        c.drawArc(RectF(160f, 190f, 352f, 340f), 0f, 180f, false, p)
        c.drawLine(256f, 340f, 256f, 390f, p)
        return b
    }

    private val noop = object : Actions {
        override fun pick() {}; override fun setShape(s: IconShape) {}
        override fun setName(n: String) {}
        override fun submit() {}
        override fun confirmPin() {}; override fun dismissStatus() {}
        override fun openSettings() {}; override fun openFeedbackPage() {}; override fun back() {}
        override fun setFeedbackText(t: String) {}; override fun sendFeedback() {}
        override fun setAccent(c: androidx.compose.ui.graphics.Color) {}; override fun checkForUpdates() {}; override fun setVibrate(on: Boolean) {}; override fun openPrivateForm() {}
    }

    private fun shot(s: UiState, scroll: Int = 0) = paparazzi.snapshot { IconLabTheme { IconLabScreen(s, noop, scroll) } }

    @Test fun empty() = shot(UiState())
    @Test fun loaded() = shot(UiState(image = art(), name = "Podcasts"))
    @Test fun editing() = shot(UiState(editingId = 5, editThumb = art(), name = "Podcasts", status = "Editing this icon. Pick a new picture or change the name."))

    @Test fun settings() = shot(UiState(page = Page.SETTINGS, version = "1.0.1"))
    @Test fun settingsUpToDate() = shot(UiState(page = Page.SETTINGS, version = "1.0.1", updateResult = "You're up to date."))
    @Test fun feedback() = shot(UiState(page = Page.FEEDBACK, version = "1.0.1", feedbackText = "The shape tiles looked empty while editing."))
    @Test fun loadedAccentBlue() { C.picked = androidx.compose.ui.graphics.Color(0xFF7BAFDB); try { shot(UiState(image = art(), name = "Podcasts")) } finally { C.picked = androidx.compose.ui.graphics.Color(0xFF6F9C7E) } }
    @Test fun settingsAccentBlue() { C.picked = androidx.compose.ui.graphics.Color(0xFF7BAFDB); try { shot(UiState(page = Page.SETTINGS, version = "1.0.1")) } finally { C.picked = androidx.compose.ui.graphics.Color(0xFF6F9C7E) } }
    @Test fun settingsOrange() { C.picked = androidx.compose.ui.graphics.Color(0xFFF97C02); try { shot(UiState(page = Page.SETTINGS, version = "1.0.1")) } finally { C.picked = androidx.compose.ui.graphics.Color(0xFF6F9C7E) } }
}
