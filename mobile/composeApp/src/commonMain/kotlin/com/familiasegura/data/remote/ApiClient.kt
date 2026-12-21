package com.familiasegura.data.remote

import com.familiasegura.platform.createHttpClientEngine
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class ApiException(
    val statusCode: Int,
    override val message: String,
) : Exception(message)

class ApiClient(
    private val baseUrlProvider: () -> String = { DEFAULT_BASE_URL },
    private val tokenProvider: () -> String? = { null },
) {
    private val jsonConfig = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val httpClient = HttpClient(createHttpClientEngine()) {
        install(ContentNegotiation) {
            json(jsonConfig)
        }
        defaultRequest {
            contentType(ContentType.Application.Json)
            tokenProvider()?.let { token ->
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
    }

    private fun endpoint(path: String): String {
        val raw = baseUrlProvider().trim().ifEmpty { DEFAULT_BASE_URL }
        val normalized = if (raw.endsWith("/")) raw else "$raw/"
        val cleanPath = path.trimStart('/')
        return "$normalized$cleanPath"
    }

    private suspend inline fun <reified T> parseOrThrow(response: HttpResponse): T {
        if (!response.status.isSuccess()) {
            val rawBody = response.bodyAsText()
            val detail = runCatching {
                jsonConfig.decodeFromString<ApiErrorDto>(rawBody).detail
            }.getOrNull()
            throw ApiException(
                statusCode = response.status.value,
                message = detail?.takeIf { it.isNotBlank() }
                    ?: "Error HTTP ${response.status.value}",
            )
        }
        return response.body()
    }

    private suspend fun ensureSuccess(response: HttpResponse) {
        if (!response.status.isSuccess()) {
            val rawBody = response.bodyAsText()
            val detail = runCatching {
                jsonConfig.decodeFromString<ApiErrorDto>(rawBody).detail
            }.getOrNull()
            throw ApiException(
                statusCode = response.status.value,
                message = detail?.takeIf { it.isNotBlank() }
                    ?: "Error HTTP ${response.status.value}",
            )
        }
    }

    suspend fun checkHealth(): HealthResponse =
        parseOrThrow(httpClient.get { url(endpoint("health")) })

    suspend fun createCircle(dto: CreateCircleDto): AuthSessionDto =
        parseOrThrow(httpClient.post { url(endpoint("circles")); setBody(dto) })

    suspend fun joinCircle(dto: JoinCircleDto): AuthSessionDto =
        parseOrThrow(httpClient.post { url(endpoint("circles/join")); setBody(dto) })

    suspend fun getMyCircle(): CircleDetailDto =
        parseOrThrow(httpClient.get { url(endpoint("circles/me")) })

    suspend fun rotateInviteCode(): RotateInviteDto =
        parseOrThrow(httpClient.post { url(endpoint("circles/invite/rotate")) })

    suspend fun createExternalContact(dto: CreateExternalContactDto): ExternalContactLinkDto =
        parseOrThrow(httpClient.post { url(endpoint("circles/contacts/external")); setBody(dto) })

    suspend fun deleteCircleMember(memberId: String) {
        ensureSuccess(httpClient.delete { url(endpoint("circles/members/$memberId")) })
    }

    suspend fun updateCircleMember(memberId: String, dto: UpdateMemberDto): MemberDto =
        parseOrThrow(httpClient.patch { url(endpoint("circles/members/$memberId")); setBody(dto) })

    suspend fun updateMyDevice(dto: UpdateDeviceDto): MemberDto =
        parseOrThrow(httpClient.patch { url(endpoint("members/me/device")); setBody(dto) })

    suspend fun listPlaces(): List<PlaceDto> =
        parseOrThrow(httpClient.get { url(endpoint("places")) })

    suspend fun createPlace(dto: PlaceCreateDto): PlaceDto =
        parseOrThrow(httpClient.post { url(endpoint("places")); setBody(dto) })

    suspend fun updatePlace(placeId: String, dto: PlaceUpdateDto): PlaceDto =
        parseOrThrow(httpClient.patch { url(endpoint("places/$placeId")); setBody(dto) })

    suspend fun deletePlace(placeId: String) {
        ensureSuccess(httpClient.delete { url(endpoint("places/$placeId")) })
    }

    suspend fun startTrip(dto: TripStartDto): TripDto =
        parseOrThrow(httpClient.post { url(endpoint("trips")); setBody(dto) })

    suspend fun getActiveTrip(): TripDto? {
        val resp = httpClient.get { url(endpoint("trips/active")) }
        if (!resp.status.isSuccess()) {
            ensureSuccess(resp)
        }
        val text = resp.bodyAsText().trim()
        if (text.isEmpty() || text == "null") return null
        return jsonConfig.decodeFromString<TripDto>(text)
    }

    suspend fun getCircleTrips(): List<TripDto> =
        parseOrThrow(httpClient.get { url(endpoint("trips/circle")) })

    suspend fun getMyCircleForBearer(bearerToken: String): CircleDetailDto =
        parseOrThrow(
            httpClient.get {
                url(endpoint("circles/me"))
                header(HttpHeaders.Authorization, "Bearer $bearerToken")
            },
        )

    suspend fun getCircleTripsForBearer(bearerToken: String): List<TripDto> =
        parseOrThrow(
            httpClient.get {
                url(endpoint("trips/circle"))
                header(HttpHeaders.Authorization, "Bearer $bearerToken")
            },
        )

    suspend fun sendHeartbeat(tripId: String, dto: TripHeartbeatDto): TripDto =
        parseOrThrow(httpClient.post { url(endpoint("trips/$tripId/heartbeat")); setBody(dto) })

    suspend fun arriveTrip(tripId: String, dto: TripArriveDto = TripArriveDto()): TripDto =
        parseOrThrow(httpClient.post { url(endpoint("trips/$tripId/arrive")); setBody(dto) })

    suspend fun cancelTrip(tripId: String): TripDto =
        parseOrThrow(httpClient.post { url(endpoint("trips/$tripId/cancel")) })

    suspend fun triggerSos(dto: SosTriggerDto): AlertEventDto =
        parseOrThrow(httpClient.post { url(endpoint("sos/trigger")); setBody(dto) })

    suspend fun cancelSos(dto: SosCancelDto = SosCancelDto()): AlertEventDto =
        parseOrThrow(httpClient.post { url(endpoint("sos/cancel")); setBody(dto) })

    suspend fun triggerSosForBearer(bearerToken: String, dto: SosTriggerDto): AlertEventDto =
        parseOrThrow(
            httpClient.post {
                url(endpoint("sos/trigger"))
                header(HttpHeaders.Authorization, "Bearer $bearerToken")
                setBody(dto)
            },
        )

    suspend fun cancelSosForBearer(
        bearerToken: String,
        dto: SosCancelDto = SosCancelDto(),
    ): AlertEventDto =
        parseOrThrow(
            httpClient.post {
                url(endpoint("sos/cancel"))
                header(HttpHeaders.Authorization, "Bearer $bearerToken")
                setBody(dto)
            },
        )

    suspend fun ackSos(dto: SosAckDto): AlertEventDto =
        parseOrThrow(httpClient.post { url(endpoint("sos/ack")); setBody(dto) })

    suspend fun getCircleAlerts(): List<CircleAlertDto> =
        parseOrThrow(httpClient.get { url(endpoint("alerts")) })

    suspend fun registerFcmTokenForBearer(bearerToken: String, fcmToken: String) {
        val resp = httpClient.patch {
            url(endpoint("members/me/device"))
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            setBody(UpdateDeviceDto(fcmToken = fcmToken))
        }
        ensureSuccess(resp)
    }

    /** Envía un payload JSON crudo desde la cola offline. */
    suspend fun postRawJson(relativeEndpoint: String, rawJson: String) {
        val resp = httpClient.post {
            url(endpoint(relativeEndpoint))
            setBody(TextContent(rawJson, ContentType.Application.Json))
        }
        ensureSuccess(resp)
    }

    fun close() {
        httpClient.close()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://ellocodelpedal.duckdns.org/api/familia/"
    }
}
