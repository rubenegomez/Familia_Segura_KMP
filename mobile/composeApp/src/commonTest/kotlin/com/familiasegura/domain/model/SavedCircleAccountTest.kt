package com.familiasegura.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class SavedCircleAccountTest {

    @Test
    fun upsertsMultipleCirclesReplacesInPlaceAndRemovesCleanly() {
        val familia = SavedCircleAccount(
            circleId = "c1",
            circleName = "Familia Gómez",
            memberId = "m1",
            displayName = "Rubén",
            role = "ADMIN",
            authToken = "tok1",
        )
        val trabajo = SavedCircleAccount(
            circleId = "c2",
            circleName = "Trabajo",
            memberId = "m2",
            displayName = "Rubén G.",
            role = "MEMBER",
            authToken = "tok2",
        )

        val two = emptyList<SavedCircleAccount>()
            .upsertCircleAccount(familia)
            .upsertCircleAccount(trabajo)
        assertEquals(2, two.size)

        val updatedFamilia = familia.copy(displayName = "Papá", authToken = "tok1b")
        val replaced = two.upsertCircleAccount(updatedFamilia)
        assertEquals(2, replaced.size)
        assertEquals("c1", replaced[0].circleId)
        assertEquals("Papá", replaced[0].displayName)
        assertEquals("tok1b", replaced[0].authToken)

        val afterRemove = replaced.removeCircleAccount("c1")
        assertEquals(1, afterRemove.size)
        assertEquals("c2", afterRemove[0].circleId)
    }
}
