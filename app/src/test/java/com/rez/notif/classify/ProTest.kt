package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
