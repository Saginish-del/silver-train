package com.netzgram.core.tdlib

import com.netzgram.core.model.*
import com.netzgram.core.tdlib.TdMappers.toDomain
import com.netzgram.core.tdlib.TdMappers.toTypingText
import org.drinkless.tdlib.TdApi
import org.junit.Assert.*
import org.junit.Test

class TdMappersTest {

    @Test
    fun testAuthorizationStateMapping() {
        val waitPhone = TdApi.AuthorizationStateWaitPhoneNumber()
        assertEquals(AuthState.WaitPhoneNumber, waitPhone.toDomain())

        val codeInfo = TdApi.AuthenticationCodeInfo(
            "+123456789",
            TdApi.AuthenticationCodeTypeTelegramMessage(5),
            null,
            60
        )
        val waitCode = TdApi.AuthorizationStateWaitCode(codeInfo)
        val mappedCode = waitCode.toDomain() as AuthState.WaitCode
        assertEquals("+123456789", mappedCode.phoneNumber)
        assertEquals(5, mappedCode.codeLength)
        assertEquals(CodeDeliveryType.TELEGRAM_MESSAGE, mappedCode.deliveryType)
        assertEquals(60, mappedCode.timeoutSeconds)

        val waitPassword = TdApi.AuthorizationStateWaitPassword("hint", true, false, "a***@b.com")
        val mappedPassword = waitPassword.toDomain() as AuthState.WaitPassword
        assertEquals("hint", mappedPassword.passwordHint)
        assertTrue(mappedPassword.hasRecoveryEmail)
        assertEquals("a***@b.com", mappedPassword.recoveryEmailPattern)

        val ready = TdApi.AuthorizationStateReady()
        assertEquals(AuthState.Ready, ready.toDomain())

        val closed = TdApi.AuthorizationStateClosed()
        assertEquals(AuthState.Closed, closed.toDomain())
    }

    @Test
    fun testConnectionStateMapping() {
        assertEquals(ConnectionStatus.WAITING_FOR_NETWORK, TdApi.ConnectionStateWaitingForNetwork().toDomain())
        assertEquals(ConnectionStatus.CONNECTING, TdApi.ConnectionStateConnecting().toDomain())
        assertEquals(ConnectionStatus.UPDATING, TdApi.ConnectionStateUpdating().toDomain())
        assertEquals(ConnectionStatus.READY, TdApi.ConnectionStateReady().toDomain())
    }

    @Test
    fun testUserMapping() {
        val tdUser = TdApi.User().apply {
            id = 42L
            firstName = "John"
            lastName = "Doe"
            usernames = TdApi.Usernames(arrayOf("johndoe"), emptyArray<String>(), "johndoe", emptyArray<String>(), "")
            phoneNumber = "+15550100"
            status = TdApi.UserStatusOnline(12345)
            isPremium = true
            type = TdApi.UserTypeRegular()
            verificationStatus = TdApi.VerificationStatus(true, false, false, 0L)
        }

        val profile = tdUser.toDomain()
        assertEquals(42L, profile.id)
        assertEquals("John", profile.firstName)
        assertEquals("Doe", profile.lastName)
        assertEquals("johndoe", profile.username)
        assertEquals("+15550100", profile.phoneNumber)
        assertEquals(UserPresence.ONLINE, profile.presence)
        assertEquals(12345, profile.lastSeenEpochSec)
        assertTrue(profile.isPremium)
        assertFalse(profile.isBot)
        assertTrue(profile.isVerified)
    }

    @Test
    fun testMessageMapping() {
        val tdMsg = TdApi.Message().apply {
            id = 100L
            chatId = 10L
            senderId = TdApi.MessageSenderUser(42L)
            isOutgoing = true
            date = 1000000
            editDate = 1000010
            content = TdApi.MessageText(TdApi.FormattedText("Hello world", null), null, null)
            sendingState = TdApi.MessageSendingStatePending()
        }

        val chatMessage = tdMsg.toDomain("Alice", lastReadOutboxMessageId = 50L)
        assertEquals(100L, chatMessage.id)
        assertEquals(10L, chatMessage.chatId)
        assertEquals(42L, chatMessage.senderId)
        assertEquals("Alice", chatMessage.senderName)
        assertTrue(chatMessage.isOutgoing)
        assertEquals(1000000, chatMessage.dateEpochSec)
        assertEquals(1000010, chatMessage.editDateEpochSec)
        assertTrue(chatMessage.isEdited)
        assertEquals(DeliveryStatus.SENDING, chatMessage.deliveryStatus)
        assertTrue(chatMessage.canEdit)
        assertTrue(chatMessage.canDelete)

        val textBody = chatMessage.body as MessageBody.Text
        assertEquals("Hello world", textBody.text)
    }

    @Test
    fun testChatActionMapping() {
        assertEquals("печатает...", TdApi.ChatActionTyping().toTypingText())
        assertEquals("записывает видео...", TdApi.ChatActionRecordingVideo().toTypingText())
        assertNull(TdApi.ChatActionCancel().toTypingText())
        assertNull(null.toTypingText())
    }

    @Test
    fun testReactionsAndVoiceWaveformMapping() {
        val waveformBytes = byteArrayOf(1, 15, 31, 7)
        val tdVoiceMsg = TdApi.Message().apply {
            id = 200L
            chatId = 10L
            senderId = TdApi.MessageSenderUser(42L)
            isOutgoing = false
            date = 1000050
            content = TdApi.MessageVoiceNote(
                TdApi.VoiceNote(
                    12,
                    waveformBytes,
                    "audio/ogg",
                    null,
                    TdApi.File(77, 4096L, 4096L, TdApi.LocalFile("", true, true, false, false, 0L, 0L, 0L), null),
                ),
                TdApi.FormattedText("Voice note caption", null),
                false,
            )
            interactionInfo = TdApi.MessageInteractionInfo(
                0,
                0,
                null,
                TdApi.MessageReactions(
                    arrayOf(
                        TdApi.MessageReaction(TdApi.ReactionTypeEmoji("🔥"), 5, true, null, emptyArray()),
                        TdApi.MessageReaction(TdApi.ReactionTypeEmoji("👍"), 2, false, null, emptyArray()),
                    ),
                    false,
                    emptyArray(),
                    false,
                ),
            )
        }

        val mapped = tdVoiceMsg.toDomain("Bob", lastReadOutboxMessageId = 0L)
        val voice = mapped.body as MessageBody.Voice
        assertEquals(12, voice.durationSec)
        assertArrayEquals(waveformBytes, voice.waveform)
        assertEquals("Voice note caption", voice.caption)
        assertEquals(2, mapped.reactions.size)
        assertEquals("🔥", mapped.reactions[0].emoji)
        assertEquals(5, mapped.reactions[0].count)
        assertTrue(mapped.reactions[0].isChosen)
        assertEquals("👍", mapped.reactions[1].emoji)
        assertFalse(mapped.reactions[1].isChosen)
    }

    @Test
    fun testVideoAndVideoNoteMapping() {
        val miniBytes = byteArrayOf(1, 2, 3, 4)
        val thumbFile = TdApi.File(55, 1024L, 1024L, TdApi.LocalFile("/tmp/t.jpg", true, true, false, true, 0L, 1024L, 1024L), null)
        val videoFile = TdApi.File(56, 50000L, 50000L, TdApi.LocalFile("", true, true, false, false, 0L, 0L, 0L), null)
        val tdVideoNoteMsg = TdApi.Message().apply {
            id = 301L
            chatId = -10012345L
            senderId = TdApi.MessageSenderChat(-10012345L)
            isOutgoing = false
            isChannelPost = true
            date = 1000100
            content = TdApi.MessageVideoNote(
                TdApi.VideoNote(
                    24,
                    byteArrayOf(5, 10),
                    384,
                    TdApi.Minithumbnail(40, 40, miniBytes),
                    TdApi.Thumbnail(TdApi.ThumbnailFormatJpeg(), 320, 320, thumbFile),
                    null,
                    videoFile,
                ),
                true,
                false,
            )
        }
        val mapped = tdVideoNoteMsg.toDomain("", lastReadOutboxMessageId = 0L)
        val vn = mapped.body as MessageBody.VideoNote
        assertEquals(24, vn.durationSec)
        assertEquals(384, vn.length)
        assertTrue(vn.isViewed)
        assertEquals(55, vn.thumbnail?.fileId)
        assertEquals(56, vn.file.fileId)
        assertArrayEquals(miniBytes, vn.minithumbnailBytes)
    }

    @Test
    fun testRichTextEntitiesAndStickerMapping() {
        val tdTextMsg = TdApi.Message().apply {
            id = 401L
            chatId = 10L
            senderId = TdApi.MessageSenderUser(1L)
            date = 1000200
            mediaAlbumId = 999L
            content = TdApi.MessageText(
                TdApi.FormattedText(
                    "Bold secret https://t.me/netzgram",
                    arrayOf(
                        TdApi.TextEntity(0, 4, TdApi.TextEntityTypeBold()),
                        TdApi.TextEntity(5, 6, TdApi.TextEntityTypeSpoiler()),
                        TdApi.TextEntity(12, 21, TdApi.TextEntityTypeUrl()),
                    ),
                ),
                null,
                null,
            )
        }
        val mapped = tdTextMsg.toDomain("Alice", 0L)
        assertEquals(999L, mapped.mediaAlbumId)
        val textBody = mapped.body as MessageBody.Text
        assertEquals(3, textBody.entities.size)
        assertEquals(TextSpanKind.BOLD, textBody.entities[0].kind)
        assertEquals(TextSpanKind.SPOILER, textBody.entities[1].kind)
        assertEquals(TextSpanKind.URL, textBody.entities[2].kind)
    }
}
