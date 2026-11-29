package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class JokesTest {
    @Test fun plentyOfDifferentJokes() {
        assertTrue(Jokes.DAILY.size >= 100)
        assertEquals(Jokes.DAILY.size, Jokes.DAILY.toSet().size)
    }

    @Test fun randomAndNoRepeatsLately() {
        val rnd = Random(7)
        val recent = LinkedHashSet<String>()
        repeat(40) {
            val j = Jokes.forHome(5_000_000, 300_000, 3_000_000, 0, null, false, rnd, recent)!!
            assertTrue(j !in recent)
            recent += j
        }
        // Different users (seeds) see different jokes.
        val a = (1..5).map { Jokes.fresh(Jokes.DAILY, Random(it)) }.toSet()
        assertTrue(a.size > 1)
    }

    @Test fun seriousOnlyWhenMoneyIsReallyTightOrMourning() {
        assertEquals(Jokes.Mood.SERIOUS, Jokes.mood(totalToman = 100_000))
        assertEquals(Jokes.Mood.SERIOUS, Jokes.mood(totalToman = 9_000_000, mourning = true))
        assertEquals(Jokes.Mood.JOKE, Jokes.mood(totalToman = 5_570_000))
        assertEquals(Jokes.Mood.JOKE, Jokes.mood(null))
    }

    @Test fun overThePlanTeasesMostly() {
        val j = Jokes.forHome(5_570_000, 0, -2_000_000, 0, null, false, Random(1))
        assertTrue(j in Jokes.OVER || j in Jokes.DAILY)
    }

    @Test fun occasionFirstNothingWhenTightOrMourning() {
        assertEquals("یلدا!", Jokes.forHome(5_000_000, 200_000, 3_000_000, 0, "یلدا!", false, Random(1)))
        assertNull(Jokes.forHome(100_000, 200_000, 3_000_000, 0, "یلدا!", false, Random(1)))
        assertNull(Jokes.forHome(5_000_000, 200_000, 3_000_000, 0, null, true, Random(1)))
    }
}
