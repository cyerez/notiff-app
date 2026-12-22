package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallmentsTest {
    @Test fun installmentDeductionIsAPayment() {
        assertTrue(Installments.isPayment("برداشت: 25,000,000 ریال\nبابت قسط شماره ۳ وام مسکن\nمانده: 100,000,000"))
        assertTrue(Installments.isPayment("قسط شماره ۳ تسهیلات شما به مبلغ ۲۵,۰۰۰,۰۰۰ ریال از حساب شما کسر شد."))
        assertTrue(Installments.isPayment("پرداخت قسط ماهانه 2,500,000 ریال انجام شد"))
        assertEquals("قسط و وام", Installments.categoryFor("بابت قسط شماره ۳ وام مسکن"))
    }

    @Test fun billPaymentIsAPayment() {
        assertTrue(Installments.isPayment("پرداخت قبض برق به مبلغ 1,200,000 ریال از حساب شما انجام شد"))
        assertTrue(Installments.isPayment("قبض آب شما پرداخت شد. مبلغ: 390,000 ریال"))
        assertEquals("قبض آب و برق و گاز", Installments.categoryFor("پرداخت قبض برق"))
        // insurance is neither an installment nor a utility bill: the app still asks
        assertNull(Installments.categoryFor("پرداخت بیمه شخص ثالث"))
    }

    @Test fun remindersAndOtherMessagesAreNotPayments() {
        assertFalse(Installments.isPayment("مشتری گرامی، مهلت پرداخت قسط وام شما به مبلغ ۵,۰۰۰,۰۰۰ ریال تا تاریخ ۱۴۰۵/۰۸/۱۰ است."))
        assertFalse(Installments.isPayment("۳ روز تا سررسید قسط شما مانده است"))
        assertFalse(Installments.isPayment("قبض برق شما صادر شد. آخرین مهلت پرداخت 15 آبان"))
        assertFalse(Installments.isPayment("خرید اقساطی با کارت اعتباری"))
        assertFalse(Installments.isPayment("رمز پویا برای پرداخت قسط: ۱۲۳۴۵۶"))
        assertFalse(Installments.isPayment("خرید از سوپرمارکت مبلغ 850,000 ریال"))
    }

    @Test fun billRemindersAreKeptToo() {
        assertTrue(Installments.isBillOrInstallment("قبض برق شما صادر شد. آخرین مهلت پرداخت 15 آبان"))
        assertTrue(Installments.isBillOrInstallment("برداشت: 25,000,000 ریال\nبابت قسط شماره ۳ وام مسکن"))
        assertFalse(Installments.isBillOrInstallment("سلام، خوبی؟"))
    }

    @Test fun amountsCloseWithinTwoPercentOrTwentyThousand() {
        assertTrue(Installments.amountClose(2_500_000, 2_500_000))
        assertTrue(Installments.amountClose(2_500_000, 2_548_000)) // ~2% more: fee or insurance
        assertTrue(Installments.amountClose(2_500_000, 2_520_000))
        assertTrue(Installments.amountClose(500_000, 520_000)) // within 20,000
        assertFalse(Installments.amountClose(2_500_000, 2_700_000))
        assertFalse(Installments.amountClose(0, 100))
    }

    @Test fun matchesByAmountAndDay() {
        val due = Jalali.toEpochDay(1405, 9, 15)
        val bill = Installments.BillRef(id = 7, amount = 2_500_000, day = 15)
        assertEquals(mapOf(7L to 140509), Installments.matchPaid(listOf(bill), listOf(Installments.Pay(1, due, 2_500_000))))
        // a little more (insurance/fee) and two days later
        assertEquals(140509, Installments.matchPaid(listOf(bill), listOf(Installments.Pay(1, due + 2, 2_530_000)))[7L])
        // three days early: still this month's installment
        assertEquals(140509, Installments.matchPaid(listOf(bill), listOf(Installments.Pay(1, due - 3, 2_500_000)))[7L])
        // far from the due day: not this installment
        assertTrue(Installments.matchPaid(listOf(bill), listOf(Installments.Pay(1, due + 15, 2_500_000))).isEmpty())
        // very different amount
        assertTrue(Installments.matchPaid(listOf(bill), listOf(Installments.Pay(1, due, 2_000_000))).isEmpty())
    }

    @Test fun payingEarlyForNextMonthsBill() {
        // 30 Azar: paying a day or two before the 1st of Dey is Dey's installment.
        val lastDay = Jalali.toEpochDay(1405, 9, 30)
        val bill = Installments.BillRef(3, 1_000_000, day = 1)
        assertEquals(140510, Installments.matchPaid(listOf(bill), listOf(Installments.Pay(1, lastDay, 1_000_000)))[3L])
    }

    @Test fun onePaymentPaysOneBill() {
        val due = Jalali.toEpochDay(1405, 9, 15)
        val bills = listOf(Installments.BillRef(1, 3_000_000, 15), Installments.BillRef(2, 3_000_000, 15))
        assertEquals(1, Installments.matchPaid(bills, listOf(Installments.Pay(10, due, 3_000_000))).size)
        assertEquals(2, Installments.matchPaid(bills, listOf(Installments.Pay(10, due, 3_000_000), Installments.Pay(11, due, 3_000_000))).size)
    }

    @Test fun billsThatEndedOrDidNotStartDoNotMatch() {
        val due = Jalali.toEpochDay(1405, 9, 15)
        // remaining = 2 installments starting 140508: 140508 and 140509 count, 140510 does not.
        val b = Installments.BillRef(5, 1_000_000, 15, startYm = 140508, remaining = 2)
        assertEquals(140509, Installments.matchPaid(listOf(b), listOf(Installments.Pay(1, due, 1_000_000)))[5L])
        val nextMonth = Jalali.toEpochDay(1405, 10, 15)
        assertTrue(Installments.matchPaid(listOf(b), listOf(Installments.Pay(1, nextMonth, 1_000_000))).isEmpty())
        val before = Jalali.toEpochDay(1405, 7, 15)
        assertTrue(Installments.matchPaid(listOf(b), listOf(Installments.Pay(1, before, 1_000_000))).isEmpty())
    }
}
