package com.netzgram.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComposerAssistHelpersTest {

    @Test
    fun `extractActiveMentionQuery parses trailing mention token`() {
        assertEquals("", ChatViewModel.extractActiveMentionQuery("@"))
        assertEquals("al", ChatViewModel.extractActiveMentionQuery("hello @al"))
        assertEquals("john_doe", ChatViewModel.extractActiveMentionQuery("line1\n@john_doe"))
        assertNull(ChatViewModel.extractActiveMentionQuery(""))
        assertNull(ChatViewModel.extractActiveMentionQuery("hello"))
        assertNull(ChatViewModel.extractActiveMentionQuery("hello @alice "))
        assertNull(ChatViewModel.extractActiveMentionQuery("hello @a@b"))
    }

    @Test
    fun `extractActiveBotCommandQuery parses leading slash command`() {
        assertEquals("", ChatViewModel.extractActiveBotCommandQuery("/"))
        assertEquals("start", ChatViewModel.extractActiveBotCommandQuery("/start"))
        assertNull(ChatViewModel.extractActiveBotCommandQuery(""))
        assertNull(ChatViewModel.extractActiveBotCommandQuery("hello /start"))
        assertNull(ChatViewModel.extractActiveBotCommandQuery("/start now"))
        assertNull(ChatViewModel.extractActiveBotCommandQuery("/a/b"))
    }

    @Test
    fun `replaceTrailingToken replaces only matching trigger token`() {
        assertEquals(
            "hello @alice ",
            ChatViewModel.replaceTrailingToken("hello @al", '@', "@alice "),
        )
        assertEquals(
            "/help ",
            ChatViewModel.replaceTrailingToken("/he", '/', "/help "),
        )
        assertEquals(
            "hello world",
            ChatViewModel.replaceTrailingToken("hello world", '@', "@alice "),
        )
    }
}
