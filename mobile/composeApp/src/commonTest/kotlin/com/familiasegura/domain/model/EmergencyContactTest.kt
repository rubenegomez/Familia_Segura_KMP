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

    @Test
    fun upsertsMultipleContactsDeduplicatingByDigitsAndRemovesCleanly() {
        val c1 = EmergencyContact(name = "Mamá", phone = "+54 9 351 555-1234")
        val c2 = EmergencyContact(name = "Hermano", phone = "+54 9 351 444-5678")
        val c1Renamed = EmergencyContact(name = "Mamá Casa", phone = "5493515551234")

        val list = emptyList<EmergencyContact>()
            .upsertContact(c1)
            .upsertContact(c2)
            .upsertContact(c1Renamed)

        assertEquals(2, list.size)
        assertEquals("Mamá Casa", list[0].name)
        assertEquals("Hermano", list[1].name)

        val afterDelete = list.removeContact("5493515551234")
        assertEquals(1, afterDelete.size)
        assertEquals("Hermano", afterDelete[0].name)
    }
}
