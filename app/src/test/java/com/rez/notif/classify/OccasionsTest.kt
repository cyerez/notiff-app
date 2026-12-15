package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OccasionsTest {
    @Test fun solarDays() {
        val nowruz = Jalali.toEpochDay(1405, 1, 1)
        assertEquals("نوروز", Occasions.on(nowruz).first().name)
        assertTrue(Occasions.isHoliday(nowruz))
        assertNotNull(Occasions.quip(Jalali.toEpochDay(1405, 9, 30))) // Yalda
        assertFalse(Occasions.isHoliday(Jalali.toEpochDay(1405, 9, 30)))
    }

    @Test fun mourningHasNoJoke() {
        val ashura = Occasions.lunarEpochDay(1448, 1, 10)!!
        assertTrue(Occasions.on(ashura).any { it.name == "عاشورای حسینی" })
        assertTrue(Occasions.isMourning(ashura))
        assertNull(Occasions.quip(ashura))
    }

    @Test fun eidAndBlackFriday() {
        val fitr = Occasions.lunarEpochDay(1448, 10, 1)!!
        assertTrue(Occasions.isHoliday(fitr))
        assertNotNull(Occasions.quip(fitr))
        assertTrue(Occasions.on(LocalDate.of(2026, 11, 27).toEpochDay()).any { it.en == "Black Friday" })
    }

    @Test fun chaharshanbeSuriIsTheLastTuesdayOfTheYear() {
        // 1404: Nowruz 1405 is Saturday 21 March 2026, so the last Wednesday is 18 March and the fire night is Tuesday 17 March.
        val d = LocalDate.of(2026, 3, 17).toEpochDay()
        assertTrue(Occasions.on(d).any { it.en == "Chaharshanbe Suri" })
        assertFalse(Occasions.on(d - 7).any { it.en == "Chaharshanbe Suri" })
    }

    @Test fun mostDaysHaveNothing() {
        assertTrue(Occasions.on(Jalali.toEpochDay(1405, 9, 7)).isEmpty())
    }

    @Test fun lunarOccasionsFollowIransOfficialCalendar() {
        // Iran's official calendar (time.ir), 1405:
        // Eid al-Fitr 1 Shawwal 1447 = 1 Farvardin 1405; 2 Shawwal = 2 Farvardin.
        assertEquals(Jalali.toEpochDay(1405, 1, 1), Occasions.lunarEpochDay(1447, 10, 1))
        assertTrue(Occasions.on(Jalali.toEpochDay(1405, 1, 1)).any { it.name == "عید فطر" })
        assertTrue(Occasions.isHoliday(Jalali.toEpochDay(1405, 1, 1)))
        assertTrue(Occasions.on(Jalali.toEpochDay(1405, 1, 2)).any { it.name.contains("عید فطر") })
        // Ashura 10 Muharram 1448 = 4 Tir 1405; Arbaeen 20 Safar = 13 Mordad 1405.
        assertEquals(Jalali.toEpochDay(1405, 4, 4), Occasions.lunarEpochDay(1448, 1, 10))
        assertEquals(Jalali.toEpochDay(1405, 5, 13), Occasions.lunarEpochDay(1448, 2, 20))
        // Martyrdom of Imam Reza is the last day of Safar; in 1405 Safar has 29 days = 22 Mordad.
        assertTrue(Occasions.on(Jalali.toEpochDay(1405, 5, 22)).any { it.name == "شهادت امام رضا" })
        assertFalse(Occasions.isHoliday(Jalali.toEpochDay(1405, 5, 23)))
        // Eid al-Fitr 1448 = 19 Esfand 1405 (not a day later, as Umm al-Qura would have).
        assertEquals(Jalali.toEpochDay(1405, 12, 19), Occasions.lunarEpochDay(1448, 10, 1))
        assertTrue(Occasions.isHoliday(Jalali.toEpochDay(1405, 12, 19)))
        assertTrue(Occasions.on(Jalali.toEpochDay(1405, 12, 20)).any { it.holiday })
        // Mother's Day 20 Jumada II 1448 = 9 Azar 1405.
        assertTrue(Occasions.on(Jalali.toEpochDay(1405, 9, 9)).any { it.name.contains("روز مادر") })
    }
}
