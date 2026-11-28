package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BanksTest {
    @Test fun sendersOnThePhone() {
        assertEquals("pasargad", Banks.of("B.Pasargad")?.id)
        assertEquals("pasargad", Banks.of("5000114")?.id)
        assertEquals("tejarat", Banks.of("TejaratBank")?.id)
        assertEquals("mellat", Banks.of("Bank Mellat")?.id)
        assertEquals("parsian", Banks.of("PARSIANBANK")?.id)
        assertEquals("saman", Banks.of("+989999920000")?.id)
        assertEquals("blu", Banks.of("Blu")?.id)
        assertEquals("sepah", Banks.of("بانک سپه")?.id)
    }

    @Test fun longerNamesWinAndShortCodesAreExact() {
        assertEquals("edbi", Banks.of("بانک توسعه صادرات")?.id)
        assertEquals("saderat", Banks.of("BSI")?.id)
        assertNull(Banks.of("Bimeh Iran"))
        assertNull(Banks.of("9830009417"))
        assertNull(Banks.of(""))
    }

    @Test fun userNameFindsTheBank() {
        val names = mapOf("9830009417" to "ملت حقوق", "1234567" to "صندوق خانوادگی")
        val a = Banks.shown("9830009417 4321", names)
        assertEquals("mellat", a.bank?.id)
        assertEquals("ملت حقوق", a.name)
        assertEquals("4321", a.last4)
        val b = Banks.shown("1234567", names)
        assertNull(b.bank)
        assertEquals("صندوق خانوادگی", b.name)
        assertEquals("پاسارگاد", Banks.shown("B.Pasargad 1111", names).name)
        assertEquals("9999", Banks.shown("9999", emptyMap()).name)
    }

    @Test fun arabicLettersAreTheSame() {
        assertEquals("melli", Banks.of("بانك ملي ايران")?.id)
        assertEquals("blu", Banks.of("+989999987641")?.id)
    }

    @Test fun detectsTheBankFromItsMessages() {
        val melli = List(3) { "بانك ملي ايران\nبرداشت:1,200,000\nحساب:0101234567\nمانده:3,000,000\n12:30" }
        assertEquals("melli", Banks.detect(melli)?.id)
        val pad = listOf(
            "*بانکداري ديجيتالي پاسارگاد*\nاقساط قرارداد 1 به مبلغ 100 ریال پرداخت گردید.",
            "*بانکداري ديجيتالي پاسارگاد*\nشماره شبای مقصد: IR560560000000000000000001",
            "*بانکداري ديجيتالي پاسارگاد*\nمانده: 2,000",
        )
        assertEquals("pasargad", Banks.detect(pad)?.id) // the Saman Sheba is the other side, not the bank
        assertEquals("saman", Banks.detect(List(2) { "انتقال از 830-800-1234567-1\nمبلغ 1000" })?.id)
        assertNull(Banks.detect(listOf("برداشت 1000")))
    }

    @Test fun numberSenderUsesWhatTheMessagesSay() {
        val auto = mapOf("9830009417" to "melli", "B.Pasargad" to "saman")
        val melli = Banks.shown("9830009417 1234", emptyMap(), auto = auto)
        assertEquals("ملی", melli.name)
        assertEquals("1234", melli.last4)
        // A named sender keeps its own name.
        assertEquals("pasargad", Banks.shown("B.Pasargad", emptyMap(), auto = auto).bank?.id)
    }

    @Test fun bluCredit() {
        assertTrue(Banks.isCreditText("بلو\nخرید از اعتبار\nمبلغ: 500,000 ریال"))
        assertTrue(!Banks.isCreditText("بلو\nخرید\nاعتبارسنجی ایران\nمبلغ: 50,000 ریال"))
        val s = Banks.shown("Blu" + Banks.CREDIT, emptyMap())
        assertEquals("اعتبار بلو", s.name)
        assertEquals("blu", s.bank?.id)
        assertTrue(Banks.isCredit("Blu" + Banks.CREDIT))
        assertTrue(!Banks.isCredit("Blu"))
    }

    @Test fun splitsAccount() {
        assertEquals("B.Pasargad" to "1234", Banks.split("B.Pasargad 1234"))
        assertEquals("Blu" to null, Banks.split("Blu"))
    }
}
