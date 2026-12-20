package com.familiasegura.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class GeoPoint(
    val lat: Double,
    val lng: Double,
)

@Serializable
enum class PlaceCategory {
    HOME,
    WORK,
    RELATIVE,
    FRIEND,
    OTHER,
}

fun PlaceCategory.displayNameEs(): String = when (this) {
    PlaceCategory.HOME -> "Casa"
    PlaceCategory.WORK -> "Trabajo"
    PlaceCategory.RELATIVE -> "Pariente"
    PlaceCategory.FRIEND -> "Amigo"
    PlaceCategory.OTHER -> "Otro"
}

@Serializable
data class Place(
    val id: String,
    val name: String,
    val category: PlaceCategory,
    val location: GeoPoint,
    val radiusMeters: Int = 150,
)

@Serializable
enum class MemberPlatform {
    ANDROID,
    IOS,
    WEB_ONLY,
    TELEGRAM_ONLY,
}

@Serializable
enum class ChannelType {
    FCM,
    WEB_PUSH,
    TELEGRAM,
    WHATSAPP_CLOUD,
    SMS,
}

@Serializable
data class Member(
    val id: String,
    val displayName: String,
    val role: String,
    val platform: MemberPlatform,
    val channels: List<ChannelType> = emptyList(),
)

@Serializable
enum class TripStatus {
    ACTIVE,
    ARRIVED,
    OVERDUE,
    SOS,
    CANCELLED,
}

@Serializable
data class ActiveTripState(
    val id: String,
    val destLabel: String,
    val destination: GeoPoint,
    val radiusMeters: Int = 150,
    val etaMinutes: Int,
    val startedAtEpochSec: Long,
    val etaAtEpochSec: Long,
    val recipientIds: List<String> = emptyList(),
    val isOpenDestination: Boolean = false,
)

@Serializable
data class SosState(
    val active: Boolean = false,
    val countdownRemainingSec: Int? = null,
    val startedAtEpochSec: Long? = null,
)

@Serializable
data class AppPreferences(
    val accessibleMode: Boolean = false,
    val soundEnabled: Boolean = true,
    val sosAllCircles: Boolean = false,
)

@Serializable
data class EmergencyContact(
    val name: String = "",
    val phone: String = "",
) {
    fun phoneDigits(): String = phone.filter { it.isDigit() }

    val isConfigured: Boolean
        get() = phoneDigits().length >= 8
}

fun List<EmergencyContact>.upsertContact(contact: EmergencyContact): List<EmergencyContact> {
    val digits = contact.phoneDigits()
    if (digits.length < 8) return this
    val cleaned = EmergencyContact(
        name = contact.name.trim().ifEmpty { "Contacto" },
        phone = contact.phone.trim(),
    )
    val idx = indexOfFirst { it.phoneDigits() == digits }
    return if (idx >= 0) {
        toMutableList().apply { set(idx, cleaned) }
    } else {
        this + cleaned
    }
}

fun List<EmergencyContact>.removeContact(phoneDigits: String): List<EmergencyContact> =
    filterNot { it.phoneDigits() == phoneDigits }
