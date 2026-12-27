package com.netzgram.core.designsystem

import com.netzgram.core.model.ChatKind
import org.junit.Assert.assertEquals
import org.junit.Test

class NetzDeleteChatLabelsTest {

    @Test
    fun testChatDeleteMenuLabels() {
        assertEquals("Очистить историю", chatDeleteMenuLabel(ChatKind.PRIVATE, true))
        assertEquals("Удалить чат", chatDeleteMenuLabel(ChatKind.PRIVATE, false))
        assertEquals("Удалить чат", chatDeleteMenuLabel(ChatKind.SECRET, false))
        assertEquals("Покинуть группу", chatDeleteMenuLabel(ChatKind.BASIC_GROUP, false))
        assertEquals("Покинуть группу", chatDeleteMenuLabel(ChatKind.SUPERGROUP, false))
        assertEquals("Покинуть канал", chatDeleteMenuLabel(ChatKind.CHANNEL, false))
    }
}
