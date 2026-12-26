package com.netzgram.core.model

enum class UserPresence {
    ONLINE,
    RECENTLY,
    LAST_WEEK,
    LAST_MONTH,
    OFFLINE,
    UNKNOWN,
}

data class UserProfile(
    val id: Long,
    val firstName: String,
    val lastName: String = "",
    val username: String? = null,
    val phoneNumber: String? = null,
    val bio: String? = null,
    val avatar: MediaFile? = null,
    val presence: UserPresence = UserPresence.UNKNOWN,
    val lastSeenEpochSec: Int? = null,
    val isPremium: Boolean = false,
    val isBot: Boolean = false,
    val isVerified: Boolean = false,
) {
    val fullName: String
        get() = listOf(firstName, lastName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { username?.let { "@$it" } ?: "User #$id" }

    val initials: String
        get() {
            val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "?"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            }
        }
}
