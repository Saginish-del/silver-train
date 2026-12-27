package com.netzgram.core.designsystem

import com.netzgram.core.model.UserPresence
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Хелпер для естественных русских склонений числительных, относительных дат,
 * статусов присутствия и размеров файлов (в стиле официального Telegram для Android).
 */
object NetzRussianFormat {

    val LOCALE_RU: Locale = Locale.forLanguageTag("ru-RU")

    private val TIME_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", LOCALE_RU)
    private val TIME_HMS: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", LOCALE_RU)
    private val DATE_DAY_MONTH_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", LOCALE_RU)
    private val DATE_DAY_MONTH_LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", LOCALE_RU)
    private val DATE_DAY_MONTH_YEAR_LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", LOCALE_RU)
    private val DATE_TIME_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", LOCALE_RU)
    private val DATE_TIME_EXACT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm:ss", LOCALE_RU)

    fun pluralize(count: Int, one: String, few: String, many: String): String {
        val n = abs(count) % 100
        val mod10 = n % 10
        return when {
            n in 11..14 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    fun formatCount(count: Int, one: String, few: String, many: String): String =
        "$count ${pluralize(count, one, few, many)}"

    fun formatMessages(count: Int): String =
        formatCount(count, "сообщение", "сообщения", "сообщений")

    fun formatMembers(count: Int): String =
        formatCount(count, "участник", "участника", "участников")

    fun formatSubscribers(count: Int): String =
        formatCount(count, "подписчик", "подписчика", "подписчиков")

    fun formatFiles(count: Int): String =
        formatCount(count, "файл", "файла", "файлов")

    fun formatStickers(count: Int): String =
        formatCount(count, "стикер", "стикера", "стикеров")

    fun formatChats(count: Int): String =
        formatCount(count, "чат", "чата", "чатов")

    fun formatUsers(count: Int): String =
        formatCount(count, "пользователь", "пользователя", "пользователей")

    fun formatShields(count: Int): String =
        formatCount(count, "щит", "щита", "щитов")

    fun formatRevisions(count: Int): String =
        formatCount(count, "версия", "версии", "версий")

    fun formatVotes(count: Int): String = when {
        count <= 0 -> "Пока нет голосов"
        else -> formatCount(count, "голос", "голоса", "голосов")
    }

    fun formatComments(count: Int): String = when {
        count <= 0 -> "Оставить комментарий"
        else -> formatCount(count, "комментарий", "комментария", "комментариев")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 Б"
        val units = arrayOf("Б", "КБ", "МБ", "ГБ", "ТБ")
        val digitGroups = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups == 0) {
            "$bytes Б"
        } else {
            String.format(LOCALE_RU, "%.1f %s", value, units[digitGroups])
        }
    }

    fun formatViewCount(count: Int): String = when {
        count >= 1_000_000 -> {
            val value = count / 1_000_000.0
            if (value >= 10.0) {
                "${value.toInt()}M"
            } else {
                String.format(LOCALE_RU, "%.1fM", value).replace(",0M", "M")
            }
        }
        count >= 1_000 -> {
            val value = count / 1_000.0
            if (value >= 10.0) {
                "${value.toInt()}K"
            } else {
                String.format(LOCALE_RU, "%.1fK", value).replace(",0K", "K")
            }
        }
        else -> count.toString()
    }

    fun formatDurationSeconds(durationSec: Int): String {
        val safe = durationSec.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return when {
            hours > 0 -> String.format(LOCALE_RU, "%d:%02d:%02d", hours, minutes, seconds)
            else -> String.format(LOCALE_RU, "%d:%02d", minutes, seconds)
        }
    }

    fun formatCallDuration(durationSec: Int): String {
        val safe = durationSec.coerceAtLeast(0)
        val minutes = safe / 60
        val seconds = safe % 60
        return when {
            minutes > 0 && seconds > 0 -> "$minutes мин $seconds сек"
            minutes > 0 -> "$minutes мин"
            else -> "$seconds сек"
        }
    }

    fun formatDateDivider(
        date: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): String = when {
        date == today -> "Сегодня"
        date == today.minusDays(1) -> "Вчера"
        date.year == today.year -> DATE_DAY_MONTH_LONG.format(date)
        else -> DATE_DAY_MONTH_YEAR_LONG.format(date)
    }

    fun formatChatListTimestamp(
        epochSec: Int,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        showTimeWithSeconds: Boolean = false,
    ): String {
        if (epochSec <= 0) return ""
        val zoned = Instant.ofEpochSecond(epochSec.toLong()).atZone(zoneId)
        val msgDate = zoned.toLocalDate()
        val timeFmt = if (showTimeWithSeconds) TIME_HMS else TIME_HM
        return when {
            msgDate == today -> zoned.format(timeFmt)
            msgDate == today.minusDays(1) -> "Вчера"
            else -> zoned.format(DATE_DAY_MONTH_SHORT)
        }
    }

    fun formatShortDate(
        epochSec: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (epochSec <= 0) return ""
        val zoned = Instant.ofEpochSecond(epochSec.toLong()).atZone(zoneId)
        return zoned.format(DATE_DAY_MONTH_SHORT)
    }

    fun formatDateTime(
        epochSec: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (epochSec <= 0) return "—"
        val zoned = Instant.ofEpochSecond(epochSec.toLong()).atZone(zoneId)
        return zoned.format(DATE_TIME_SHORT)
    }

    fun formatExactDateTime(
        epochSec: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (epochSec <= 0) return "—"
        val zoned = Instant.ofEpochSecond(epochSec.toLong()).atZone(zoneId)
        return zoned.format(DATE_TIME_EXACT)
    }

    fun formatPresence(
        presence: UserPresence,
        lastSeenEpochSec: Int? = null,
        isBot: Boolean = false,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (isBot) return "бот"
        return when (presence) {
            UserPresence.ONLINE -> "в сети"
            UserPresence.RECENTLY -> "был(а) недавно"
            UserPresence.LAST_WEEK -> "был(а) на этой неделе"
            UserPresence.LAST_MONTH -> "был(а) в этом месяце"
            UserPresence.OFFLINE -> formatLastSeen(lastSeenEpochSec, nowEpochSec, zoneId)
            UserPresence.UNKNOWN -> if (lastSeenEpochSec != null && lastSeenEpochSec > 0) {
                formatLastSeen(lastSeenEpochSec, nowEpochSec, zoneId)
            } else {
                "был(а) давно"
            }
        }
    }

    fun formatLastSeen(
        lastSeenEpochSec: Int?,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (lastSeenEpochSec == null || lastSeenEpochSec <= 0) return "был(а) давно"
        val diffSec = (nowEpochSec - lastSeenEpochSec.toLong()).coerceAtLeast(0L)
        if (diffSec < 60L) return "был(а) только что"
        if (diffSec < 3600L) {
            val minutes = (diffSec / 60L).toInt().coerceAtLeast(1)
            return "был(а) $minutes мин. назад"
        }
        val seenZoned = Instant.ofEpochSecond(lastSeenEpochSec.toLong()).atZone(zoneId)
        val today = Instant.ofEpochSecond(nowEpochSec).atZone(zoneId).toLocalDate()
        val seenDate = seenZoned.toLocalDate()
        val time = seenZoned.format(TIME_HM)
        return when {
            seenDate == today -> "был(а) сегодня в $time"
            seenDate == today.minusDays(1) -> "был(а) вчера в $time"
            else -> "был(а) ${seenZoned.format(DATE_DAY_MONTH_SHORT)} в $time"
        }
    }
}
