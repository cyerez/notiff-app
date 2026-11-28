package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountInfoTest {
    @Test fun codec() {
        val i = AccountInfo("رضا", "6219861979177762", "830-800-1234567-1", "IR120560000000000000000001", "حقوق")
        assertEquals(i, AccountInfo.decode(AccountInfo.encode(i)))
        assertEquals(AccountInfo(), AccountInfo.decode(""))
    }

    @Test fun cardFormatAndCheck() {
        assertEquals("6219 8619 7917 7762", AccountInfo.formatCard("6219861979177762"))
        assertEquals("6219 86** **** 7762", AccountInfo.maskCard("۶۲۱۹۸۶۱۹۷۹۱۷۷۷۶۲"))
        assertTrue(AccountInfo.cardValid("4111 1111 1111 1111"))
        assertFalse(AccountInfo.cardValid("4111 1111 1111 1112"))
        assertEquals("saman", AccountInfo.bankId(AccountInfo(card = "6219861979177762")))
    }

    @Test fun sheba() {
        // A made-up but correctly checked Sheba (check digits computed for this number).
        val body = "0170000000123456789012"
        val check = 98 - ((body + "182700").fold(0) { a, c -> (a * 10 + (c - '0')) % 97 })
        val s = "IR" + check.toString().padStart(2, '0') + body
        assertTrue(AccountInfo.shebaValid(s))
        assertTrue(AccountInfo.shebaValid(s.drop(2).chunked(4).joinToString(" ")))
        assertFalse(AccountInfo.shebaValid(s.dropLast(1) + ((s.last() - '0' + 1) % 10))) // one digit changed
        assertEquals("melli", AccountInfo.bankId(AccountInfo(sheba = s)))
    }

    @Test fun pasargadDottedAccount() {
        val sms = "205.800.12345678.1\n-2,000,000\n0905_12:30\nمانده: 270,000"
        assertEquals("B.Pasargad 5678", Ledger.accountOf("B.Pasargad", sms))
        assertEquals("B.Pasargad 5678", Ledger.accountOf("B.Pasargad", "205.800.12345678.1\n+500,000\nمانده: 1,000", deposit = true))
        assertEquals("205.800.12345678.1", AccountInfo.guess(listOf(sms, sms), "5678").accountNo)
    }

    @Test fun guessFromMessages() {
        val melli = List(3) { "بانك ملي ايران\nبرداشت:1,200,000\nحساب:0101234567\nمانده:3,000,000" }
        assertEquals("0101234567", AccountInfo.guess(melli, null).accountNo)
        val cards = listOf(
            "انتقال از کارت 6037-99**-****-1234 به کارت 5022-29**-****-9999",
            "خرید با کارت 603799******1234",
        )
        assertEquals("603799******1234", AccountInfo.guess(cards, "1234").card)
        assertEquals("", AccountInfo.guess(listOf("برداشت 1000"), "1234").card)
    }
}
