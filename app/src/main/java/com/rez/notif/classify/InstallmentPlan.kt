package com.rez.notif.classify

/**
 * A detailed installment plan (a loan with its details): how many installments in total, the date of the
 * first one, which one is next, the total sum and the date of the last one. Pure Persian-calendar math, tested.
 *
 * The reminder engine still counts [com.rez.notif.data.Db.MyBill.remaining] down month by month; these helpers
 * fill it in from the user's details (total + first date) and describe the plan for the screen.
 */
object InstallmentPlan {
    /** Day clamped to the length of the Persian month (day 31 in a 30-day month = 30). */
    fun clampDay(y: Int, m: Int, day: Int): Int = day.coerceIn(1, Jalali.daysInMonth(y, m))

    /** Due date (epoch day) of the [k]-th installment (0 = the first one) for a plan whose first date is [startDay]. */
    fun dueDay(startDay: Long, k: Int): Long {
        val d = Jalali.ofEpochDay(startDay)
        val (y, m) = Jalali.plusMonths(d.y, d.m, k)
        return Jalali.toEpochDay(y, m, clampDay(y, m, d.d))
    }

    /** Persian yyyymm of the [k]-th installment. */
    fun dueYm(startDay: Long, k: Int): Int = Jalali.ofEpochDay(dueDay(startDay, k)).ym

    /** How many of [total] installments are still ahead (due today or later) on [todayDay]. */
    fun remaining(startDay: Long, total: Int, todayDay: Long): Int {
        if (total <= 0) return 0
        var n = 0
        for (k in 0 until total) if (dueDay(startDay, k) >= todayDay) n++
        return n
    }

    /** How many installments are already behind: total − remaining. */
    fun paid(total: Int, remaining: Int): Int = (total - remaining.coerceAtLeast(0)).coerceIn(0, total.coerceAtLeast(0))

    /** The number of the next installment (1-based); equals [total] when everything is paid. */
    fun nextNumber(total: Int, remaining: Int): Int = (paid(total, remaining) + 1).coerceAtMost(total.coerceAtLeast(1))

    /** Whole-percent progress, 0..100. */
    fun progressPct(total: Int, remaining: Int): Int = if (total <= 0) 0 else paid(total, remaining) * 100 / total

    /** Sum of all installments (same unit as [amount], toman). */
    fun totalAmount(amount: Long, total: Int): Long = amount * total.coerceAtLeast(0)

    /** Epoch day of the last installment. */
    fun endDay(startDay: Long, total: Int): Long = dueDay(startDay, (total - 1).coerceAtLeast(0))

    /** Persian yyyymm of the last installment. */
    fun endYm(startDay: Long, total: Int): Int = dueYm(startDay, (total - 1).coerceAtLeast(0))
}
