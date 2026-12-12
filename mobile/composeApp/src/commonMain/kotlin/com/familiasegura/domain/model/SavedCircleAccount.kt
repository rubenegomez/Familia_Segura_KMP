package com.familiasegura.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedCircleAccount(
    val circleId: String,
    val circleName: String,
    val memberId: String,
    val displayName: String,
    val role: String,
    val authToken: String,
)

fun List<SavedCircleAccount>.upsertCircleAccount(account: SavedCircleAccount): List<SavedCircleAccount> {
    val idx = indexOfFirst { it.circleId == account.circleId }
    return if (idx >= 0) {
        toMutableList().apply { set(idx, account) }
    } else {
        this + account
    }
}

fun List<SavedCircleAccount>.removeCircleAccount(circleId: String): List<SavedCircleAccount> =
    filterNot { it.circleId == circleId }
