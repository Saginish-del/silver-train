package com.netzgram.core.designsystem

import com.netzgram.core.model.UserPresence
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class NetzRussianFormatTest {

    @Test
    fun testPluralizationMessages() {
        assertEquals("0 сообщений", NetzRussianFormat.formatMessages(0))
        assertEquals("1 сообщение", NetzRussianFormat.formatMessages(1))
        assertEquals("2 сообщения", NetzRussianFormat.formatMessages(2))
        assertEquals("4 сообщения", NetzRussianFormat.formatMessages(4))
        assertEquals("5 сообщений", NetzRussianFormat.formatMessages(5))
        assertEquals("11 сообщений", NetzRussianFormat.formatMessages(11))
        assertEquals("12 сообщений", NetzRussianFormat.formatMessages(12))
        assertEquals("14 сообщений", NetzRussianFormat.formatMessages(14))
        assertEquals("21 сообщение", NetzRussianFormat.formatMessages(21))
        assertEquals("22 сообщения", NetzRussianFormat.formatMessages(22))
        assertEquals("25 сообщений", NetzRussianFormat.formatMessages(25))
        assertEquals("101 сообщение", NetzRussianFormat.formatMessages(101))
        assertEquals("111 сообщений", NetzRussianFormat.formatMessages(111))
    }

    @Test
    fun testPluralizationMembers() {
        assertEquals("0 участников", NetzRussianFormat.formatMembers(0))
        assertEquals("1 участник", NetzRussianFormat.formatMembers(1))
        assertEquals("2 участника", NetzRussianFormat.formatMembers(2))
        assertEquals("5 участников", NetzRussianFormat.formatMembers(5))
        assertEquals("21 участник", NetzRussianFormat.formatMembers(21))
    }

    @Test
    fun testPluralizationFiles() {
        assertEquals("0 файлов", NetzRussianFormat.formatFiles(0))
        assertEquals("1 файл", NetzRussianFormat.formatFiles(1))
        assertEquals("2 файла", NetzRussianFormat.formatFiles(2))
        assertEquals("5 файлов", NetzRussianFormat.formatFiles(5))
    }

    @Test
    fun testPluralizationChats() {
        assertEquals("0 чатов", NetzRussianFormat.formatChats(0))
        assertEquals("1 чат", NetzRussianFormat.formatChats(1))
        assertEquals("2 чата", NetzRussianFormat.formatChats(2))
        assertEquals("5 чатов", NetzRussianFormat.formatChats(5))
    }

    @Test
    fun testPluralizationVotes() {
        assertEquals("Пока нет голосов", NetzRussianFormat.formatVotes(0))
        assertEquals("1 голос", NetzRussianFormat.formatVotes(1))
        assertEquals("2 голоса", NetzRussianFormat.formatVotes(2))
        assertEquals("5 голосов", NetzRussianFormat.formatVotes(5))
    }

    @Test
    fun testPluralizationComments() {
        assertEquals("Оставить комментарий", NetzRussianFormat.formatComments(0))
        assertEquals("1 комментарий", NetzRussianFormat.formatComments(1))
        assertEquals("2 комментария", NetzRussianFormat.formatComments(2))
        assertEquals("5 комментариев", NetzRussianFormat.formatComments(5))
    }

    @Test
    fun testFormatBytes() {
        assertEquals("0 Б", NetzRussianFormat.formatBytes(0L))
        assertEquals("512 Б", NetzRussianFormat.formatBytes(512L))
        assertEquals("1,0 КБ", NetzRussianFormat.formatBytes(1024L))
        assertEquals("1,0 МБ", NetzRussianFormat.formatBytes(1024L * 1024L))
        assertEquals("1,0 ГБ", NetzRussianFormat.formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun testFormatDurationSeconds() {
        assertEquals("0:05", NetzRussianFormat.formatDurationSeconds(5))
        assertEquals("1:05", NetzRussianFormat.formatDurationSeconds(65))
        assertEquals("1:01:05", NetzRussianFormat.formatDurationSeconds(3665))
    }

    @Test
    fun testFormatCallDuration() {
        assertEquals("5 сек", NetzRussianFormat.formatCallDuration(5))
        assertEquals("1 мин", NetzRussianFormat.formatCallDuration(60))
        assertEquals("1 мин 5 сек", NetzRussianFormat.formatCallDuration(65))
    }

    @Test
    fun testFormatDateDivider() {
        val today = LocalDate.of(2023, 10, 15)
        assertEquals("Сегодня", NetzRussianFormat.formatDateDivider(today, today))
        assertEquals("Вчера", NetzRussianFormat.formatDateDivider(today.minusDays(1), today))
        assertEquals("10 октября", NetzRussianFormat.formatDateDivider(LocalDate.of(2023, 10, 10), today))
        assertEquals("10 октября 2022", NetzRussianFormat.formatDateDivider(LocalDate.of(2022, 10, 10), today))
    }

    @Test
    fun testFormatChatListTimestamp() {
        val epochToday = 1697373000L // 2023-10-15T12:30:00Z
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2023, 10, 15)
        
        val timeToday = NetzRussianFormat.formatChatListTimestamp(epochToday.toInt(), today, zone, false)
        assertEquals("12:30", timeToday)

        val epochYesterday = 1697286600L // 2023-10-14T12:30:00Z
        val timeYesterday = NetzRussianFormat.formatChatListTimestamp(epochYesterday.toInt(), today, zone, false)
        assertEquals("Вчера", timeYesterday)

        val epochOlder = 1694349000L // 2023-09-10T12:30:00Z
        val timeOlder = NetzRussianFormat.formatChatListTimestamp(epochOlder.toInt(), today, zone, false)
        assertEquals("10 сент.", timeOlder)
    }

    @Test
    fun testFormatPresenceAndLastSeen() {
        val zone = ZoneId.of("UTC")
        val nowEpoch = 1697373000L // 2023-10-15T12:30:00Z

        assertEquals("в сети", NetzRussianFormat.formatPresence(UserPresence.ONLINE, nowEpochSec = nowEpoch, zoneId = zone))
        assertEquals("бот", NetzRussianFormat.formatPresence(UserPresence.OFFLINE, isBot = true, nowEpochSec = nowEpoch, zoneId = zone))
        assertEquals("был(а) недавно", NetzRussianFormat.formatPresence(UserPresence.RECENTLY, nowEpochSec = nowEpoch, zoneId = zone))

        assertEquals("был(а) только что", NetzRussianFormat.formatLastSeen(1697372950, nowEpoch, zone))
        assertEquals("был(а) 5 мин. назад", NetzRussianFormat.formatLastSeen(1697372700, nowEpoch, zone))
        assertEquals("был(а) сегодня в 10:00", NetzRussianFormat.formatLastSeen(1697364000, nowEpoch, zone))
        assertEquals("был(а) вчера в 10:00", NetzRussianFormat.formatLastSeen(1697277600, nowEpoch, zone))
    }
}
