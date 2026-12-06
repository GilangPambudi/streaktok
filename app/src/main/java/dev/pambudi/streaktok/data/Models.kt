package dev.pambudi.streaktok.data

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** One TikTok chat that should receive a streak message: a friend (by @username) or a group (by name). */
@Serializable
data class ChatTarget(
    val id: String = UUID.randomUUID().toString(),
    val username: String = "",
    val displayName: String = "",
    val isGroup: Boolean = false,
    val enabled: Boolean = true,
    val lastSentAt: Long? = null,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val consecutiveFailures: Int = 0,
    /** Own daily send times (minutes after midnight); null = follow the app-wide schedule. */
    val times: List<Int>? = null,
) {
    /** What the automation script searches for: groups have no @handle, so they match by name. */
    val target: String get() = if (isGroup) displayName.trim() else username.trim().removePrefix("@")

    val label: String
        get() = when {
            isGroup -> displayName.ifBlank { "?" }
            displayName.isNotBlank() -> displayName
            else -> "@${username.removePrefix("@")}"
        }

    val handleLabel: String get() = if (isGroup) displayName else "@${username.removePrefix("@")}"

    fun sentOn(day: LocalDate): Boolean =
        lastSentAt != null && Instant.ofEpochMilli(lastSentAt).atZone(ZoneId.systemDefault()).toLocalDate() == day

    fun sentToday(): Boolean = sentOn(LocalDate.now())
}

@Serializable
data class ChatResult(
    val chatId: String,
    val label: String,
    val success: Boolean,
    val error: String? = null,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class RunRecord(
    val id: String = UUID.randomUUID().toString(),
    val startedAt: Long = System.currentTimeMillis(),
    val durationMs: Long = 0,
    val success: Boolean = false,
    val targetedRetry: Boolean = false,
    val error: String? = null,
    val skippedAlreadySent: Int = 0,
    val results: List<ChatResult> = emptyList(),
)

enum class ChatPriority { MIXED, FRIENDS_FIRST, GROUPS_FIRST }

enum class ThemeColor { WALLPAPER, VIOLET }

/** Bottom navigation looks, after Rivy's navbar styles (no + button here, so no centre variant). */
enum class NavStyle { CLASSIC, PILL, PILL_LABEL }

/** Main tabs, in their default order. */
enum class MainTab { HOME, CHATS, HISTORY, SETTINGS }

data class AppSettings(
    val message: String = DEFAULT_MESSAGE,
    val randomizeMessages: Boolean = false,
    val intervalHours: Int = DEFAULT_INTERVAL_HOURS,
    val useFixedTime: Boolean = false,
    /** Run times for the "set times" mode, as minutes after midnight, sorted, never empty. */
    val fixedTimes: List<Int> = listOf(DEFAULT_FIXED_TIME),
    val chatPriority: ChatPriority = ChatPriority.MIXED,
    val skipUnreachable: Boolean = true,
    val sendOnBatteryLow: Boolean = true,
    val scheduled: Boolean = false,
    val onboardingDone: Boolean = false,
    val themeColor: ThemeColor = ThemeColor.WALLPAPER,
    val navStyle: NavStyle = NavStyle.PILL,
    val tabOrder: List<MainTab> = MainTab.entries.toList(),
    val navAutoHide: Boolean = false,
) {
    companion object {
        const val DEFAULT_MESSAGE = "🔥"
        const val DEFAULT_INTERVAL_HOURS = 23
        const val DEFAULT_FIXED_TIME = 19 * 60
    }
}

/** Engine bookkeeping that the UI only reads. */
data class EngineState(
    val sessionValid: Boolean = false,
    val lastRunAt: Long? = null,
    val nextRunAt: Long? = null,
    val lastRunFailed: Boolean = false,
    val lastFailureReason: String? = null,
)

/** Live progress of the run in flight, published by the service. */
data class LiveRun(
    val running: Boolean = false,
    val index: Int = 0,
    val total: Int = 0,
    val currentLabel: String? = null,
    val status: String? = null,
)

enum class Health { GOOD, WARNING, CRITICAL, IDLE }

object StreakMessages {
    /** Built-in pool carried over from the original app, used when "Randomize messages" is on. */
    val builtIn = listOf(
        "Streak", "streak", "streakk", "streaak", "streaakkk", "streaaak", "strk", "Strk", "s", "S",
        "streaks", "Streaks", "streakss", "streak lol", "yo streak", "yoo streak", "yoo streakk",
        "hey streak", "hii streak", "hi streak", "heyy streak", "streak hii", "streak hi", "streak yo",
        "streak yoo", "streakkk", "strek", "streek", "streeek", "streeeek", "yo", "yoo", "yooo", "hey",
        "hii", "heyy", "heyyy", "here", "heree", "strkeee", "streak rn", "quick streak", "streakk lol",
        "streak lmao", "lol streak", "streaaakk", "streakkk lol", "daily streak", "streak streak",
        "ayo streak",
    )
}
