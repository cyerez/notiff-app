package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProTest {
    // Made with: node tools/pro-code.js test@example.com
    private val code = "9a8obLOFeVBex4H73xlp4aDFd2-ULshS5sde61LKXmgSWy33VmRQKv6q79lM0udvrv4kAF20Ba2aAdRiX-Md_Q"

    @Test fun codeFitsItsEmailOnly() {
        assertTrue(Pro.verify("test@example.com", code))
        assertTrue(Pro.verify("  Test@Example.com ", code)) // case and spaces do not matter
        assertTrue(Pro.verify("test@example.com", code.chunked(20).joinToString("\n"))) // pasted with line breaks
        assertFalse(Pro.verify("other@example.com", code))
        assertFalse(Pro.verify("test@example.com", code.dropLast(2) + "AA"))
        assertFalse(Pro.verify("test@example.com", "hello"))
        assertFalse(Pro.verify("", code))
    }

    // Made with: node tools/pro-code.js --license TEST01
    private val license = "SGPRO-TEST01-V85A3wSUU6Kecm6ws4lRPTVlo4wCe8eOxveeZ0FGyCVD_X4GCCpU9ZmwF0gjcjJvlkJEnsDXDaqsl3qmhcVOhQ"

    @Test fun licenseKey() {
        assertTrue(Pro.verifyLicense(license))
        assertTrue(Pro.verifyLicense("  " + license + "\n")) // pasted with spaces
        assertTrue(Pro.verifyLicense(license.replace("SGPRO-TEST01", "sgpro-test01"))) // id case does not matter
        assertEquals("TEST01", Pro.licenseId(license))
        assertFalse(Pro.verifyLicense(license.replace("TEST01", "TEST02")))
        assertFalse(Pro.verifyLicense("SGPRO-TEST01-abc"))
        assertFalse(Pro.verifyLicense(code))
    }

    @Test fun secretCodesAreTenAndCheckBySaltedHash() {
        // Ten unique entries, each a 64-char hex SHA-256 of a different code.
        assertEquals(10, Pro.SECRET_CODES.size)
        assertEquals(10, Pro.SECRET_CODES.map { it.first }.toSet().size)
        assertEquals(10, Pro.SECRET_CODES.map { it.second }.toSet().size)
        assertTrue(Pro.SECRET_CODES.all { it.second.matches(Regex("[0-9a-f]{64}")) })
        // The real list rejects wrong codes and accepts nothing made up.
        assertFalse(Pro.verifySecret("GAU-AAAA-BBBB-CCCC-DDDD"))
        assertFalse(Pro.verifySecret(""))
        assertFalse(Pro.verifySecret("P01"))
        assertFalse(Pro.verifySecret("SGPRO-TEST01-V85A3wSUU6Kecm6ws4lRPTVlo4wCe8eOxveeZ0FGyCVD_X4GCCpU9ZmwF0gjcjJvlkJEnsDXDaqsl3qmhcVOhQ"))
        // A made-up code hashed the same way matches, with or without dashes / lower case.
        val fake = "GAU-TEST-CODE-1234-ABCD"
        val norm = Pro.normalizeSecret(fake)
        assertEquals("GAUTESTCODE1234ABCD", norm)
        val list = listOf("P01" to Pro.sha256Hex("shakhegav-pro:secret:v1:P01:" + norm))
        assertEquals("P01", Pro.secretMatches(fake, list))
        assertEquals("P01", Pro.secretMatches(" gau test code 1234 abcd ", list))
        assertEquals("P01", Pro.secretMatches("gau-test-code-1234-abcd", list))
        assertNull(Pro.secretMatches("GAU-TEST-CODE-1234-ABCE", list))
        assertNull(Pro.secretMatches("GAU-TEST", list)) // too short: not even hashed
    }

    @Test fun sevenQuickTapsOpenTheHiddenPlace() {
        val t = Pro.TapCounter(7, 3000L)
        // Six taps are not enough; the seventh (within the window) opens it once.
        (1..6).forEach { assertFalse(t.tap(1000L + it * 200)) }
        assertTrue(t.tap(1000L + 7 * 200))
        // Counting starts over: need seven again, and the gap resets it.
        assertFalse(t.tap(3000L)); assertFalse(t.tap(3100L))
        assertFalse(t.tap(9000L)) // too late: count restarts at 1
        (1..5).forEach { assertFalse(t.tap(9100L + it * 100)) }
        assertTrue(t.tap(9700L)) // the 7th since the restart
    }
}
