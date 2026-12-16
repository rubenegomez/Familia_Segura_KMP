package com.familiasegura.domain.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminModeAuthTest {

    @Test
    fun sha256MatchesStandardTestVectors() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            AdminModeAuth.sha256Hex(""),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            AdminModeAuth.sha256Hex("abc"),
        )
    }

    @Test
    fun verifiesConfiguredAdminPinAndRejectsInvalidOnes() {
        assertTrue(AdminModeAuth.verifyPin("74839261"))
        assertTrue(AdminModeAuth.verifyPin("  74839261  "))
        assertFalse(AdminModeAuth.verifyPin(""))
        assertFalse(AdminModeAuth.verifyPin("   "))
        assertFalse(AdminModeAuth.verifyPin("00000000"))
        assertFalse(AdminModeAuth.verifyPin("123456"))
    }
}
