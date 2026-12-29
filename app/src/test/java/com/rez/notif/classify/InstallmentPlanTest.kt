package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallmentPlanTest {
    private val start = Jalali.toEpochDay(1405, 10, 15)
    private val today = Jalali.toEpochDay(1405, 11, 20)

    @Test fun installmentsFallOnTheSameDayEveryMonth() {
        assertEquals(start, InstallmentPlan.dueDay(start, 0))
        assertEquals(Jalali.toEpochDay(1405, 11, 15), InstallmentPlan.dueDay(start, 1))
        assertEquals(Jalali.toEpochDay(1406, 10, 15), InstallmentPlan.dueDay(start, 12))
        assertEquals(140510, InstallmentPlan.dueYm(start, 0))
        assertEquals(140601, InstallmentPlan.dueYm(start, 3))
    }

    @Test fun day31IsClampedToShorterMonths() {
        val s = Jalali.toEpochDay(1405, 6, 31) // Shahrivar has 31 days
        assertEquals(s, InstallmentPlan.dueDay(s, 0))
        // Mehr, Aban, Azar have 30 days
        assertEquals(Jalali.toEpochDay(1405, 7, 30), InstallmentPlan.dueDay(s, 1))
        assertEquals(Jalali.toEpochDay(1405, 8, 30), InstallmentPlan.dueDay(s, 2))
        // Bahman has 30 days, Esfand 29 (1405 is not a leap year)
        assertEquals(Jalali.toEpochDay(1405, 11, 30), InstallmentPlan.dueDay(s, 5))
        assertEquals(Jalali.toEpochDay(1405, 12, 29), InstallmentPlan.dueDay(s, 6))
        // Farvardin of the next year has 31 days again
        assertEquals(Jalali.toEpochDay(1406, 1, 31), InstallmentPlan.dueDay(s, 7))
    }

    @Test fun remainingCountsOnlyInstallmentsAhead() {
        // 1405/10/15 and 1405/11/15 are behind on 1405/11/20; 1405/12/15 onward is ahead.
        assertEquals(8, InstallmentPlan.remaining(start, 10, today))
        // Due today still counts as remaining.
        assertEquals(10, InstallmentPlan.remaining(start, 10, start))
        // A plan that starts in the future is all ahead.
        val future = Jalali.toEpochDay(1406, 1, 5)
        assertEquals(3, InstallmentPlan.remaining(future, 3, Jalali.toEpochDay(1405, 12, 1)))
        // Everything is behind.
        assertEquals(0, InstallmentPlan.remaining(start, 2, today))
        // No plan.
        assertEquals(0, InstallmentPlan.remaining(start, 0, today))
    }

    @Test fun progressAndNextNumber() {
        assertEquals(2, InstallmentPlan.paid(10, 8))
        assertEquals(3, InstallmentPlan.nextNumber(10, 8))
        assertEquals(20, InstallmentPlan.progressPct(10, 8))
        assertEquals(1, InstallmentPlan.nextNumber(10, 10))
        assertEquals(10, InstallmentPlan.nextNumber(10, 1))
        assertEquals(100, InstallmentPlan.progressPct(10, 0))
        // Legacy bills without a total.
        assertEquals(0, InstallmentPlan.paid(0, 5))
        assertEquals(0, InstallmentPlan.progressPct(0, 5))
        // Bad data never gives negative or over-100 numbers.
        assertEquals(0, InstallmentPlan.paid(10, 99))
        assertEquals(100, InstallmentPlan.progressPct(10, -3))
        assertTrue(InstallmentPlan.paid(10, 99) in 0..10)
    }

    @Test fun totalAndEndDate() {
        assertEquals(15_000_000L, InstallmentPlan.totalAmount(1_500_000, 10))
        assertEquals(0L, InstallmentPlan.totalAmount(1_500_000, 0))
        assertEquals(InstallmentPlan.dueDay(start, 9), InstallmentPlan.endDay(start, 10))
        assertEquals(140607, InstallmentPlan.endYm(start, 10))
        // A single installment ends on its first day.
        assertEquals(start, InstallmentPlan.endDay(start, 1))
    }
}
