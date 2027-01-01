package app.iconlab

import org.junit.Assert.assertEquals
import org.junit.Test

class PinFillTest {
    /** Values measured on a One UI 8 phone, 384dp wide: 81dp cells on the 4-column grid, 64dp on the 5-column grid. */
    @Test fun fiveColumnCellsTakeABiggerShare() {
        assertEquals(0.89f, IconWidget.oneUiFill(384f, 81), 0f)
        assertEquals(0.99f, IconWidget.oneUiFill(384f, 64), 0f)
        assertEquals(0.89f, IconWidget.oneUiFill(384f, 64, filledCorners = true), 0f)
    }

    /** A redraw while the phone is held sideways must size the pin exactly as an upright one does. */
    @Test fun landscapeRedrawSizesLikePortrait() {
        for (cell in listOf(81, 64)) assertEquals(IconWidget.oneUiVis(1080, 2316, 2.8125f, cell), IconWidget.oneUiVis(2316, 1080, 2.8125f, cell))
        assertEquals(IconWidget.launcherIconPx(1080, 2316), IconWidget.launcherIconPx(2316, 1080))
    }
}
