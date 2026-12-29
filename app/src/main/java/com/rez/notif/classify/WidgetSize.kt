package com.rez.notif.classify

/**
 * How much of the calendar widget to show, from the height the launcher really gives it (dp).
 * Launchers report very different heights for the same cell count (a 4×2 on a Samsung flagship is about 210dp,
 * a 4×3 about 300dp), so the widget picks its rows from that height instead of assuming one size and clipping.
 * Pure Kotlin, tested.
 */
object WidgetSize {
    /** Smallest height the widget draws without cutting anything: slim date row, prices, one upcoming line, buttons. */
    const val MIN_HEIGHT = 180

    /**
     * [bigDate]: the date is drawn large; [days]: the five day circles show; [lines]: how many more upcoming items
     * (after the first) fit under the card's first line.
     */
    data class Plan(val bigDate: Boolean, val days: Boolean, val lines: Int)

    /** [heightDp] <= 0 (unknown, e.g. right after adding): the safest small form. */
    fun plan(heightDp: Int): Plan = when {
        heightDp >= 355 -> Plan(bigDate = true, days = true, lines = 2)
        heightDp >= 330 -> Plan(bigDate = true, days = true, lines = 1)
        heightDp >= 300 -> Plan(bigDate = true, days = true, lines = 0)
        else -> Plan(bigDate = false, days = false, lines = 0)
    }
}
