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
}
