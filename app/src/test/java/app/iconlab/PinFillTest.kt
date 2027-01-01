package app.iconlab

import org.junit.Assert.assertEquals
import org.junit.Test

class PinFillTest {
    /** Values measured on a One UI 8 phone, 384dp wide: 81dp cells on the 4-column grid, 64dp on the 5-column grid. */
    @Test fun fiveColumnCellsTakeABiggerShare() {
        assertEquals(0.89f, IconWidget.oneUiFill(384f, 81), 0f)
        assertEquals(0.99f, IconWidget.oneUiFill(384f, 64), 0f)
    }
}
