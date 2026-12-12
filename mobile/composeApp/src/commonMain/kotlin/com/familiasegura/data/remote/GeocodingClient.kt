package com.familiasegura.data.remote

import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.platform.createHttpClientEngine
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NominatimPlaceDto(
    @SerialName("display_name") val displayName: String,
    val lat: String,
    val lon: String,
)

data class AddressSearchResult(
    val displayName: String,
    val point: GeoPoint,
)

class GeocodingClient {
    private val httpClient = HttpClient(createHttpClientEngine()) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                },
            )
        }
    }

    suspend fun search(query: String, limit: Int = 5): List<AddressSearchResult> {
        val trimmed = query.trim()
        if (trimmed.length < 3) return emptyList()

        val items: List<NominatimPlaceDto> = httpClient.get("https://nominatim.openstreetmap.org/search") {
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.AcceptLanguage, "es")
            parameter("q", trimmed)
            parameter("format", "json")
            parameter("limit", limit.toString())
            parameter("addressdetails", "1")
        }.body()

        return items.mapNotNull { dto ->
            val lat = dto.lat.toDoubleOrNull() ?: return@mapNotNull null
            val lon = dto.lon.toDoubleOrNull() ?: return@mapNotNull null
            AddressSearchResult(
                displayName = dto.displayName,
                point = GeoPoint(lat, lon),
            )
        }
    }

    fun close() {
        httpClient.close()
    }

    companion object {
        private const val USER_AGENT =
            "FamiliaSeguraApp/0.1 (https://github.com/rubenegomez/Familia_Segura_KMP)"
    }
}
