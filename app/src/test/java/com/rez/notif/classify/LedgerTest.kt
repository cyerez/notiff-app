package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    private fun raw(id: Long, time: Long, text: String, sender: String = "Mellat"): Ledger.Raw {
        val m = Money.parse(text)
        return Ledger.Raw(id, time, sender, text, m?.out ?: 0, m?.inn ?: 0, m?.balance)
    }

    @Test fun readsMyCardAndTheOtherSide() {
        val text = "انتقال از کارت 6037-99**-1234\nبه کارت 6219-86**-4521\nمبلغ: 500,000\nمانده: 1,000,000"
        assertEquals("Mellat 1234", Ledger.accountOf("Mellat", text))
        assertEquals("card:4521", Ledger.partyOf(text))
    }

    @Test fun amountsAndDatesAreNotCards() {
        val text = "برداشت: ۱,۲۵۰,۰۰۰\nحساب ۱۲۳۴۵۶۷۸۹۰\nمانده: ۱۲,۳۴۵,۶۷۸\n۰۸۰۱-۱۲:۳۰"
        val nums = Ledger.numbers(text)
        assertEquals(listOf("7890"), nums.map { it.last4 })
        assertEquals("", Ledger.partyOf(text))
    }

    @Test fun shopIsTheParty() {
        val text = "خرید\nمبلغ: 85,000\nپذیرنده: سوپر مارکت گلها\nمانده: 2,000,000"
        assertEquals("shop:سوپر مارکت گلها", Ledger.partyOf(text))
    }

    @Test fun transferToMyOtherCardIsOwn() {
        val a = raw(1, 1000, "انتقال از کارت 6037-99**-1234\nبه کارت 6219-86**-4521\nمبلغ: 500,000\nمانده: 1,000,000")
        val b = raw(2, 5_000, "واریز به کارت 6219-86**-4521\nمبلغ: 300,000\nمانده: 900,000", sender = "Saman")
        // 4521 shows up as an account in Saman's SMS, so it is mine even though the amounts differ.
        val e = Ledger.build(listOf(a, b), emptyMap(), emptyMap(), emptySet())
        assertEquals(Ledger.OWN, e.first { it.id == 1L }.category)
    }

    @Test fun learnsFromTheSameCard() {
        val a = raw(1, 1000, "انتقال از کارت 6037-99**-1234\nبه کارت 5022-29**-7777\nمبلغ: 120,000\nمانده: 880,000")
        val unknown = Ledger.build(listOf(a), emptyMap(), emptyMap(), emptySet()).single()
        assertNull(unknown.category)
        assertTrue(unknown.needsCategory)
        val known = Ledger.build(listOf(a), emptyMap(), mapOf("card:7777" to "سیگار"), emptySet()).single()
        assertEquals("سیگار", known.category)
        val tagged = Ledger.build(listOf(a), mapOf(1L to "خوراک"), mapOf("card:7777" to "سیگار"), emptySet()).single()
        assertEquals("خوراک", tagged.category)
    }

    @Test fun ownCardListWorks() {
        val a = raw(1, 1000, "انتقال از کارت 6037-99**-1234\nبه کارت 5022-29**-7777\nمبلغ: 120,000\nمانده: 880,000")
        assertEquals(Ledger.OWN, Ledger.build(listOf(a), emptyMap(), emptyMap(), setOf("7777")).single().category)
    }

    @Test fun findsMissingSms() {
        val e = Ledger.build(
            listOf(
                raw(1, 1000, "کارت 6037-99**-1234\n-100,000\nمانده:1,000,000"),
                // 380,000 left the card with no SMS in between.
                raw(2, 2000, "کارت 6037-99**-1234\n-120,000\nمانده:500,000"),
                raw(3, 3000, "کارت 6037-99**-1234\n-100,000\nمانده:400,000"),
            ),
            emptyMap(), emptyMap(), emptySet(),
        )
        val gaps = Ledger.gaps(e)
        assertEquals(1, gaps.size)
        assertEquals(380_000L, gaps[0].amount)
        assertEquals("Mellat 1234", gaps[0].account)

        // Naming the gap (a hand-entered entry on that account) closes it.
        val named = Ledger.Entry(-1, 1500, "Mellat 1234", 380_000, 0, null, Spending.Kind.OTHER_OUT, "", "سیگار", manual = true)
        assertTrue(Ledger.gaps(e + named).isEmpty())
    }

    @Test fun smallDifferencesAreNotGaps() {
        val e = Ledger.build(
            listOf(
                raw(1, 1000, "کارت 6037-99**-1234\n-100,000\nمانده:1,000,000"),
                raw(2, 2000, "کارت 6037-99**-1234\n-100,000\nمانده:890,000"),
            ),
            emptyMap(), emptyMap(), emptySet(),
        )
        assertTrue(Ledger.gaps(e).isEmpty())
    }

    @Test fun summaryLeavesOwnAndIgnoredOut() {
        val k = Spending.Kind.OTHER_OUT
        val s = Ledger.summarize(
            listOf(
                Ledger.Entry(1, 1, "a", 100, 0, null, k, "", "سیگار"),
                Ledger.Entry(2, 2, "a", 50, 0, null, k, "", "سیگار"),
                Ledger.Entry(3, 3, "a", 70, 0, null, k, "", null),
                Ledger.Entry(4, 4, "a", 500, 0, null, k, "", Ledger.OWN),
                Ledger.Entry(5, 5, "a", 900, 0, null, k, "", Ledger.IGNORE),
                Ledger.Entry(6, 6, "a", 0, 1000, null, Spending.Kind.SALARY, "", "حقوق"),
            ),
        )
        assertEquals(220L, s.out)
        assertEquals(1000L, s.inn)
        assertEquals(500L, s.own)
        assertEquals("سیگار" to 150L, s.byCategory.first())
        assertEquals(1, s.unsorted)
    }

    @Test fun maskedCardDigitsAreNotTheAmount() {
        val m = Money.parse("واریز به کارت 6219-86**-4521\nمبلغ: 300,000\nمانده: 900,000")!!
        assertEquals(300_000L, m.inn)
        assertEquals(0L, m.out)
        val o = Money.parse("انتقال از کارت 6037-99**-1234\nبه کارت 6219-86**-4521\nمبلغ: 500,000\nمانده: 1,000,000")!!
        assertEquals(500_000L, o.out)
    }

    @Test fun balancePerAccountFromNewestSms() {
        fun e(id: Long, time: Long, acc: String, bal: Long?, manual: Boolean = false) =
            Ledger.Entry(id, time, acc, 1, 0, bal, Spending.Kind.OTHER_OUT, "", null, manual = manual)
        val now = 1_000_000_000L
        val list = listOf(
            e(1, now - 5000, "Sepah 1234", 40_000_000),
            e(2, now - 1000, "Sepah 1234", 42_000_000),
            e(3, now - 500, "Sepah 1234", null),
            e(4, now - 2000, "Blu", 8_500_000),
            e(5, now - 100, "Blu", null, manual = true),
            e(6, now - 200L * 86_400_000L, "Old 9999", 1_000),
        )
        val b = Ledger.balances(list, now)
        assertEquals(listOf("Sepah 1234" to 42_000_000L, "Blu" to 8_500_000L), b.map { it.account to it.rial })
    }

    @Test fun creditIsNotMoneyAndRepaymentIsNotSpentTwice() {
        val now = 100L * 86_400_000L
        val b = listOf(
            Ledger.Balance("Blu", 30_000_000, now - 3_600_000L),
            Ledger.Balance("Blu" + Banks.CREDIT, 80_000_000, now - 3_600_000L),
        )
        assertEquals(30_000_000L, Ledger.freshTotal(b, now))
        val e = Ledger.build(
            listOf(Ledger.Raw(1, now, "Blu", "بلو\nبازپرداخت اعتبار\nمبلغ: 9,000,000 ریال", 9_000_000, 0, null)),
            emptyMap(), emptyMap(), emptySet(),
        ).single()
        assertEquals(Ledger.OWN, e.category)
    }

    @Test fun noMissingSmsOnCredit() {
        fun e(id: Long, t: Long, bal: Long) = Ledger.Entry(id, t, "Blu" + Banks.CREDIT, 1, 0, bal, Spending.Kind.OTHER_OUT, "", null)
        assertTrue(Ledger.gaps(listOf(e(1, 1000, 9_000_000), e(2, 2000, 5_000_000))).isEmpty())
    }

    @Test fun remindersAreNotUnreadable() {
        assertTrue(!Ledger.unreadable("بلو\nرضا عزیز، ۳ روز تا سررسید قسط آذر ماه وام شما باقی مانده.\n۱۴۰۵.۰۹.۰۲", null))
        assertTrue(!Ledger.unreadable("بلو\nاعتبار بلو به مبلغ ۵۰،۰۰۰،۰۰۰ ریال شارژ شد.", null))
    }

    @Test fun totalLeavesOutBalancesOlderThanAWeek() {
        val now = 100L * 86_400_000L
        val b = listOf(
            Ledger.Balance("Saman", 50_000_000, now - 17L * 86_400_000L),
            Ledger.Balance("Tejarat 1584", 12_000_000, now - 6L * 86_400_000L),
            Ledger.Balance("Blu", 9_000_000, now - 3_600_000L),
        )
        assertEquals(21_000_000L, Ledger.freshTotal(b, now))
    }

    @Test fun installmentAndBillPaymentsAreSortedByThemselves() {
        val e = Ledger.build(
            listOf(
                raw(1, 1000, "برداشت: 25,000,000 ریال\nبابت قسط شماره ۳ وام مسکن\nمانده: 100,000,000"),
                raw(2, 2000, "پرداخت قبض برق به مبلغ 1,200,000 ریال از حساب شما انجام شد\nمانده: 98,800,000"),
                raw(3, 3000, "پرداخت بیمه شخص ثالث 3,000,000 ریال از حساب شما کسر شد\nمانده: 95,800,000"),
            ),
            emptyMap(), emptyMap(), emptySet(),
        )
        assertEquals("قسط و وام", e.first { it.id == 1L }.category)
        assertEquals("قبض آب و برق و گاز", e.first { it.id == 2L }.category)
        assertFalse(e.first { it.id == 1L }.needsCategory)
        // insurance is neither an installment nor a bill: the app still asks
        assertNull(e.first { it.id == 3L }.category)
    }

    @Test fun currentBalanceMovesWithBalanceLessSpending() {
        fun e(id: Long, t: Long, account: String, out: Long = 0, inn: Long = 0, bal: Long? = null) =
            Ledger.Entry(id, t, account, out, inn, bal, Spending.Kind.OTHER_OUT, "", null)
        val entries = listOf(
            e(1, 1000, "Mellat 1234", bal = 1_000_000),
            e(2, 2000, "Mellat 1234", out = 300_000), // Blu notification: no balance printed
            e(3, 2500, "Mellat 1234", inn = 50_000),
            e(4, 1500, "Saman", out = 70_000),
            e(5, 1600, "Saman", bal = 500_000),
            e(6, 2000, "Saman", out = 10_000),
        )
        // Old behaviour: only the printed balances (the home screen used to show these).
        assertEquals(
            listOf("Mellat 1234" to 1_000_000L, "Saman" to 500_000L),
            Ledger.balances(entries, 10_000).map { it.account to it.rial },
        )
        // New behaviour: moved by everything that came after the last printed balance.
        assertEquals(
            listOf("Mellat 1234" to 750_000L, "Saman" to 490_000L),
            Ledger.currentBalances(entries, 10_000).map { it.account to it.rial },
        )
        // The base time stays the printed balance's time, so freshness is judged the same way.
        assertEquals(1000L, Ledger.currentBalances(entries, 10_000).first { it.account == "Mellat 1234" }.time)
        // A newer printed balance takes over: only movements after it count.
        val newer = entries + Ledger.Entry(7, 3000, "Mellat 1234", 0, 0, 700_000, Spending.Kind.TRANSFER_IN, "", null)
        assertEquals(700_000L, Ledger.currentBalances(newer, 10_000).first { it.account == "Mellat 1234" }.rial)
        // No printed balance at all: nothing to show.
        assertTrue(Ledger.currentBalances(listOf(e(8, 1000, "Blu", out = 5_000)), 10_000).isEmpty())
    }

    @Test fun suggestsATagAfterThreeSimilarSpendings() {
        fun e(id: Long, party: String, out: Long = 50_000, category: String? = null, manual: Boolean = false) =
            Ledger.Entry(id, id * 1000, "Mellat 1234", out, 0, null, Spending.Kind.OTHER_OUT, party, category, "", manual)
        val entries = listOf(
            // 3 untagged purchases at the bakery: suggested.
            e(1, "shop:نانوایی"), e(2, "shop:نانوایی"), e(3, "shop:نانوایی", out = 80_000),
            // Only 2 at the card: not enough yet.
            e(4, "card:4521"), e(5, "card:4521"),
            // 3 at the cafe but one already tagged: only 2 untagged left.
            e(6, "shop:کافه", category = "سایر"), e(7, "shop:کافه", category = "سایر"), e(8, "shop:کافه", category = "سایر"),
            // 3 at the grocery, but the user already taught the app that this shop is "خوراک".
            e(9, "shop:بقالی"), e(10, "shop:بقالی"), e(11, "shop:بقالی"),
            // 3 at the pharmacy, sorted by the app's own rules ("سلامت"): no need to ask.
            e(12, "shop:داروخانه", category = "سلامت"), e(13, "shop:داروخانه", category = "سلامت"), e(14, "shop:داروخانه", category = "سلامت"),
            // 3 that the user already sorted as "سایر": still worth a real tag.
            e(15, "shop:لوازم"), e(16, "shop:لوازم", category = "سایر"), e(17, "shop:لوازم"),
            // Hand-entered spending is never suggested.
            e(18, "shop:دستی", manual = true), e(19, "shop:دستی", manual = true), e(20, "shop:دستی", manual = true),
            // Money the user said to ignore.
            e(21, "shop:نادیده"), e(22, "shop:نادیده"), e(23, "shop:نادیده", category = Ledger.IGNORE),
            // Money coming in is not spending.
            Ledger.Entry(24, 24_000, "Mellat 1234", 0, 50_000, null, Spending.Kind.TRANSFER_IN, "shop:حقوقی", null),
            Ledger.Entry(25, 25_000, "Mellat 1234", 0, 50_000, null, Spending.Kind.TRANSFER_IN, "shop:حقوقی", null),
            Ledger.Entry(26, 26_000, "Mellat 1234", 0, 50_000, null, Spending.Kind.TRANSFER_IN, "shop:حقوقی", null),
        )
        val got = Ledger.suggestCategories(entries, learned = mapOf("shop:بقالی" to "خوراک"), tags = mapOf(6L to "تفریح", 18L to "خوراک"), minCount = 3)
        assertEquals(listOf("shop:نانوایی", "shop:لوازم"), got.map { it.party })
        val bakery = got[0]
        assertEquals("نانوایی", bakery.label)
        assertEquals("نانوایی", bakery.name)
        assertEquals(3, bakery.count)
        assertEquals(180_000L, bakery.total)
        assertEquals(listOf(1L, 2L, 3L), bakery.ids)
        // More places than needed: biggest count first.
        val more = entries + listOf(e(30, "shop:میوه"), e(31, "shop:میوه"), e(32, "shop:میوه"), e(33, "shop:میوه"))
        assertEquals("shop:میوه", Ledger.suggestCategories(more, emptyMap(), emptyMap()).first().party)
        // A card without a name reads "کارت 4521".
        assertEquals("کارت 4521", Ledger.partyLabel("card:4521"))
        assertEquals("نانوایی", Ledger.partyLabel("shop:نانوایی"))
        assertEquals("", Ledger.partyLabel(""))
        // Three tagged entries leave nothing to suggest.
        val tagged = listOf(e(1, "shop:نانوایی"), e(2, "shop:نانوایی"), e(3, "shop:نانوایی"))
        assertTrue(Ledger.suggestCategories(tagged, emptyMap(), mapOf(1L to "خوراک", 2L to "خوراک", 3L to "خوراک")).isEmpty())
    }
}
