package com.familiasegura.data.remote

import com.familiasegura.platform.createHttpClientEngine
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class HealthResponse(
    val status: String,
    val service: String,
    val channels: List<String> = emptyList(),
)

class ApiClient(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val tokenProvider: () -> String? = { null },
) {
    private val httpClient = HttpClient(createHttpClientEngine()) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    encodeDefaults = true
                },
            )
        }
        defaultRequest {
            url(baseUrl)
            contentType(ContentType.Application.Json)
            tokenProvider()?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
    }

    suspend fun checkHealth(): HealthResponse {
        return httpClient.get("health").body()
    }

    fun close() {
        httpClient.close()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://ellocodelpedal.duckdns.org/api/familia/"
    }
}
