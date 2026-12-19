package com.example.waterreminder.widget

import org.junit.Assert.*
import org.junit.Test

class WidgetLayoutSelectionTest {
    @Test fun useMeasuredSpaceNotLauncherGridNames() {
        assertEquals(WidgetSize.DETAILS, widgetSize(500, 70, 1f))
        assertEquals(WidgetSize.COMPACT, widgetSize(110, 105, 1f))
        assertEquals(WidgetSize.WIDE, widgetSize(250, 110, 1f))
        assertEquals(WidgetSize.FULL, widgetSize(300, 155, 1f))
        assertEquals(WidgetSize.DETAILS, widgetSize(110, 105, 2f))
        assertEquals(WidgetSize.COMPACT, widgetSize(250, 150, 2f))
        assertEquals(WidgetSize.FULL, widgetSize(480, 210, 2f))
    }
}
