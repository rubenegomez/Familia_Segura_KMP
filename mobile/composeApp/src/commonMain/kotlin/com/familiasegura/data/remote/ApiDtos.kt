package com.familiasegura.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ApiErrorDto(
    val detail: String? = null,
)

@Serializable
data class ReleaseInfoDto(
    @SerialName("version_code") val versionCode: Int = 0,
    @SerialName("version_name") val versionName: String = "",
    @SerialName("download_url") val downloadUrl: String = "",
    val changelog: List<String> = emptyList(),
)

@Serializable
data class AppReleasesDto(
    val official: ReleaseInfoDto? = null,
    val beta: ReleaseInfoDto? = null,
)

@Serializable
data class HealthResponse(
    val status: String,
    val service: String,
    val channels: List<String> = emptyList(),
    val releases: AppReleasesDto? = null,
)

@Serializable
data class CreateCircleDto(
    @SerialName("circle_name") val circleName: String,
    @SerialName("display_name") val displayName: String,
    val platform: String = "ANDROID",
    @SerialName("fcm_token") val fcmToken: String? = null,
)

@Serializable
data class JoinCircleDto(
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("display_name") val displayName: String,
    val platform: String = "ANDROID",
    @SerialName("fcm_token") val fcmToken: String? = null,
)

@Serializable
data class AuthSessionDto(
    @SerialName("circle_id") val circleId: String,
    @SerialName("circle_name") val circleName: String,
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("invite_expires_at") val inviteExpiresAt: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("display_name") val displayName: String,
    val role: String,
    @SerialName("auth_token") val authToken: String,
)

@Serializable
data class ChannelDto(
    val id: String,
    @SerialName("channel_type") val channelType: String,
    val enabled: Boolean,
    val linked: Boolean,
)

@Serializable
data class MemberDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val role: String,
    val platform: String,
    @SerialName("sound_enabled") val soundEnabled: Boolean,
    val channels: List<ChannelDto> = emptyList(),
)

@Serializable
data class CircleDetailDto(
    val id: String,
    val name: String,
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("invite_expires_at") val inviteExpiresAt: String,
    val members: List<MemberDto> = emptyList(),
)

@Serializable
data class RotateInviteDto(
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("invite_expires_at") val inviteExpiresAt: String,
)

@Serializable
data class CreateExternalContactDto(
    @SerialName("display_name") val displayName: String,
    @SerialName("channel_type") val channelType: String = "WEB_PUSH",
)

@Serializable
data class ExternalContactLinkDto(
    @SerialName("member_id") val memberId: String,
    @SerialName("channel_id") val channelId: String,
    @SerialName("channel_type") val channelType: String,
    @SerialName("link_token") val linkToken: String,
    @SerialName("web_push_url") val webPushUrl: String? = null,
    @SerialName("telegram_url") val telegramUrl: String? = null,
    @SerialName("whatsapp_share_url") val whatsappShareUrl: String,
)

@Serializable
data class UpdateDeviceDto(
    @SerialName("sound_enabled") val soundEnabled: Boolean? = null,
    @SerialName("fcm_token") val fcmToken: String? = null,
)

@Serializable
data class UpdateMemberDto(
    @SerialName("display_name") val displayName: String,
)

@Serializable
data class PlaceCreateDto(
    val name: String,
    val category: String = "OTHER",
    val lat: Double,
    val lng: Double,
    @SerialName("radius_m") val radiusM: Int = 150,
)

@Serializable
data class PlaceUpdateDto(
    val name: String? = null,
    val category: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("radius_m") val radiusM: Int? = null,
)

@Serializable
data class PlaceDto(
    val id: String,
    @SerialName("circle_id") val circleId: String,
    @SerialName("owner_member_id") val ownerMemberId: String? = null,
    val name: String,
    val category: String,
    val lat: Double,
    val lng: Double,
    @SerialName("radius_m") val radiusM: Int,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class TripStartDto(
    @SerialName("origin_place_id") val originPlaceId: String? = null,
    @SerialName("dest_place_id") val destPlaceId: String? = null,
    @SerialName("dest_lat") val destLat: Double? = null,
    @SerialName("dest_lng") val destLng: Double? = null,
    @SerialName("dest_radius_m") val destRadiusM: Int = 150,
    @SerialName("dest_label") val destLabel: String? = null,
    @SerialName("is_open_destination") val isOpenDestination: Boolean = false,
    @SerialName("eta_minutes") val etaMinutes: Int,
    @SerialName("recipient_member_ids") val recipientMemberIds: List<String> = emptyList(),
)

@Serializable
data class TripHeartbeatDto(
    val lat: Double,
    val lng: Double,
    @SerialName("accuracy_m") val accuracyM: Float? = null,
    @SerialName("battery_pct") val batteryPct: Int? = null,
)

@Serializable
data class TripArriveDto(
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("battery_pct") val batteryPct: Int? = null,
)

@Serializable
data class TripDto(
    val id: String,
    @SerialName("circle_id") val circleId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("origin_place_id") val originPlaceId: String? = null,
    @SerialName("dest_place_id") val destPlaceId: String? = null,
    @SerialName("dest_lat") val destLat: Double,
    @SerialName("dest_lng") val destLng: Double,
    @SerialName("dest_radius_m") val destRadiusM: Int,
    @SerialName("dest_label") val destLabel: String,
    @SerialName("is_open_destination") val isOpenDestination: Boolean = false,
    val status: String,
    @SerialName("eta_minutes") val etaMinutes: Int,
    @SerialName("started_at") val startedAt: String,
    @SerialName("eta_at") val etaAt: String,
    @SerialName("arrived_at") val arrivedAt: String? = null,
    @SerialName("overdue_notified_at") val overdueNotifiedAt: String? = null,
    @SerialName("last_lat") val lastLat: Double? = null,
    @SerialName("last_lng") val lastLng: Double? = null,
    @SerialName("last_accuracy_m") val lastAccuracyM: Float? = null,
    @SerialName("last_battery_pct") val lastBatteryPct: Int? = null,
    @SerialName("last_heartbeat_at") val lastHeartbeatAt: String? = null,
    @SerialName("recipient_ids") val recipientIds: List<String> = emptyList(),
)

@Serializable
data class SosTriggerDto(
    @SerialName("trip_id") val tripId: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("battery_pct") val batteryPct: Int? = null,
)

@Serializable
data class SosCancelDto(
    @SerialName("trip_id") val tripId: String? = null,
)

@Serializable
data class SosAckDto(
    @SerialName("alert_id") val alertId: String,
)

@Serializable
data class AlertEventDto(
    val id: String,
    @SerialName("circle_id") val circleId: String,
    @SerialName("trip_id") val tripId: String? = null,
    @SerialName("triggered_by_member_id") val triggeredByMemberId: String,
    val type: String,
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("battery_pct") val batteryPct: Int? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class CircleAlertDto(
    val id: String,
    @SerialName("circle_id") val circleId: String,
    @SerialName("trip_id") val tripId: String? = null,
    @SerialName("triggered_by_member_id") val triggeredByMemberId: String,
    @SerialName("sender_name") val senderName: String,
    val type: String,
    val title: String,
    val body: String,
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("map_url") val mapUrl: String? = null,
    @SerialName("battery_pct") val batteryPct: Int? = null,
    @SerialName("is_critical") val isCritical: Boolean = false,
    @SerialName("created_at") val createdAt: String,
)
