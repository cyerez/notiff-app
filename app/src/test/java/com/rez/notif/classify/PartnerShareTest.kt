package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PartnerShareTest {
    @Test fun roundTrip() {
        val s = PartnerShare.Snapshot(
            name = "سارا\tتست", made = 1_800_000_000_000, totalRial = 120_000_000, month = 140509,
            spentRial = 45_000_000, incomeRial = 90_000_000,
            categories = listOf("خوراک" to 20_000_000L, "رفت‌وآمد" to 5_000_000L),
            plans = listOf(PartnerShare.Plan("قسط ماشین", 20_800, 3_000_000, "INSTALLMENT")),
            savings = listOf(PartnerShare.Saving("قلک سفر", 50_000_000, 12_000_000)),
        )
        assertEquals(s, PartnerShare.decode(PartnerShare.encode(s)))
    }

    @Test fun otherFilesAreRejected() {
        assertNull(PartnerShare.decode("hello"))
        assertNull(PartnerShare.decode(Records.encode(listOf(listOf("x", "1")))))
    }

    @Test fun billsGoWithTheirPaidState() {
        val s = PartnerShare.Snapshot(
            name = "رضا", made = 1_800_000_000_000, totalRial = 120_000_000, month = 140509,
            spentRial = 45_000_000, incomeRial = 90_000_000,
            categories = listOf("قسط و وام" to 20_000_000L),
            plans = emptyList(),
            savings = emptyList(),
            bills = listOf(
                PartnerShare.Bill("قسط وام مسکن", 4_500_000, 5, remaining = 12, paid = true),
                PartnerShare.Bill("قبض برق", 380_000, 10),
                PartnerShare.Bill("قسط ماشین", 3_000_000, 20, remaining = 3, paid = false),
            ),
        )
        val back = PartnerShare.decode(PartnerShare.encode(s))!!
        assertEquals(s, back)
        assertEquals(listOf("قسط وام مسکن·5·true", "قبض برق·10·false", "قسط ماشین·20·false"), back.bills.map { "${it.title}·${it.day}·${it.paid}" })
        assertEquals(4_500_000L, back.paidToman)
        assertEquals(3_380_000L, back.unpaidToman)
    }

    @Test fun filesFromTheOlderVersionStillOpen() {
        // Version 1: no bill rows at all.
        val v1 = Records.encode(
            listOf(
                listOf("shakhegav-partner", "1"),
                listOf("me", "سارا", "1800000000000", "120000000", "140509", "45000000", "90000000"),
                listOf("cat", "خوراک", "20000000"),
            ),
        )
        val s = PartnerShare.decode(v1)!!
        assertEquals("سارا", s.name)
        assertEquals(140509, s.month)
        assertEquals(listOf("خوراک" to 20_000_000L), s.categories)
        org.junit.Assert.assertTrue(s.bills.isEmpty())
        assertEquals(0L, s.unpaidToman)
    }
}
