package com.familiasegura.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class InviteCodeParserTest {

    @Test
    fun extractsInviteCodeFromPlainInputMessagesBackticksAndUrls() {
        assertEquals("A7K9M2", extractInviteCode("a7k9m2"))
        assertEquals("A7K9M2", extractInviteCode(" a7-k9 m2 "))
        assertEquals(
            "A7K9M2",
            extractInviteCode("Hola, soy Rubén. Unite a nuestro círculo 'Familia' con el código: A7K9M2"),
        )
        assertEquals(
            "X9P4L2",
            extractInviteCode("Unite a Familia Segura!\n\nCódigo:\n`X9P4L2`\n\nO tocá este enlace"),
        )
        assertEquals(
            "B8M3Q7",
            extractInviteCode("https://ellocodelpedal.duckdns.org/familia/unirse/b8m3q7"),
        )
        assertEquals(
            "C4D5E6",
            extractInviteCode("familiasegura://join/c4d5e6"),
        )
    }
}
