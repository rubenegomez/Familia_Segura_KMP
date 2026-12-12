package com.familiasegura.data.remote

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiDtosTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun deserializesBackendSnakeCaseResponses() {
        val authJson = """
            {
              "circle_id": "c-1",
              "circle_name": "Familia Gómez",
              "invite_code": "A2B3C4",
              "invite_expires_at": "2026-12-13T15:00:00Z",
              "member_id": "m-1",
              "display_name": "Rubén",
              "role": "ADMIN",
              "auth_token": "secret-token"
            }
        """.trimIndent()
        val auth = json.decodeFromString<AuthSessionDto>(authJson)
        assertEquals("Familia Gómez", auth.circleName)
        assertEquals("A2B3C4", auth.inviteCode)

        val circleJson = """
            {
              "id": "c-1",
              "name": "Familia Gómez",
              "invite_code": "A2B3C4",
              "invite_expires_at": "2026-12-13T15:00:00Z",
              "members": [
                {
                  "id": "m-2",
                  "display_name": "Abuela",
                  "role": "MEMBER",
                  "platform": "WEB_ONLY",
                  "sound_enabled": true,
                  "channels": [
                    {"id": "ch-1", "channel_type": "WEB_PUSH", "enabled": true, "linked": true}
                  ]
                }
              ]
            }
        """.trimIndent()
        val circle = json.decodeFromString<CircleDetailDto>(circleJson)
        assertEquals(1, circle.members.size)
        assertTrue(circle.members.first().channels.first().linked)

        val extJson = """
            {
              "member_id": "m-2",
              "channel_id": "ch-1",
              "channel_type": "TELEGRAM",
              "link_token": "tok123",
              "web_push_url": null,
              "telegram_url": "https://t.me/FamiliaSeguraBot?start=tok123",
              "whatsapp_share_url": "https://wa.me/?text=hola"
            }
        """.trimIndent()
        val ext = json.decodeFromString<ExternalContactLinkDto>(extJson)
        assertEquals("TELEGRAM", ext.channelType)
        assertEquals("https://t.me/FamiliaSeguraBot?start=tok123", ext.telegramUrl)
    }

    @Test
    fun deserializesNominatimAddressResults() {
        val nominatimJson = """
            [
              {
                "display_name": "Obelisco, Avenida 9 de Julio, Buenos Aires, Argentina",
                "lat": "-34.6037389",
                "lon": "-58.3815704"
              }
            ]
        """.trimIndent()
        val parsed = json.decodeFromString<List<NominatimPlaceDto>>(nominatimJson)
        assertEquals(1, parsed.size)
        assertEquals(-34.6037389, parsed.first().lat.toDouble(), absoluteTolerance = 0.0001)
        assertEquals(-58.3815704, parsed.first().lon.toDouble(), absoluteTolerance = 0.0001)
    }
}
