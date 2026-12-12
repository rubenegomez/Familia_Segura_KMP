package com.familiasegura.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmergencyContactTest {

    @Test
    fun extractsDigitsAndValidatesConfiguredContact() {
        val empty = EmergencyContact()
        assertFalse(empty.isConfigured)

        val short = EmergencyContact(name = "Mamá", phone = "12345")
        assertFalse(short.isConfigured)

        val valid = EmergencyContact(name = "Mamá", phone = "+54 9 351 555-1234")
        assertTrue(valid.isConfigured)
        assertEquals("5493515551234", valid.phoneDigits())
    }
}
