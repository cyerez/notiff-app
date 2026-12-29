package com.rez.notif

import com.rez.notif.classify.WidgetSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizeTest {
    @Test fun unknownHeightIsTheSmallForm() {
        val p = WidgetSize.plan(0)
        assertFalse(p.bigDate); assertFalse(p.days); assertEquals(0, p.lines)
    }

    @Test fun twoRowsOnAFlagshipPhoneFitsWithoutClipping() {
        // 4×2 on a Samsung S25 Ultra is about 211dp: only the slim row, prices, one line and the buttons.
        val p = WidgetSize.plan(211)
        assertFalse(p.bigDate); assertFalse(p.days); assertEquals(0, p.lines)
    }

    @Test fun threeRowsShowBigDateAndDayCircles() {
        val p = WidgetSize.plan(310)
        assertTrue(p.bigDate); assertTrue(p.days); assertEquals(0, p.lines)
    }

    @Test fun tallerWidgetsAddTheNextLines() {
        assertEquals(1, WidgetSize.plan(330).lines)
        assertEquals(2, WidgetSize.plan(355).lines)
        assertEquals(2, WidgetSize.plan(460).lines)
        assertTrue(WidgetSize.plan(460).days)
    }

    @Test fun thresholdsAreMonotonic() {
        var prev = WidgetSize.plan(100)
        for (h in 100..500) {
            val p = WidgetSize.plan(h)
            assertTrue(p.lines >= prev.lines)
            assertTrue(!prev.days || p.days)
            assertTrue(!prev.bigDate || p.bigDate)
            prev = p
        }
    }
}
