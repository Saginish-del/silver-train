package com.netzgram.core.tdlib

import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.TextSpanKind
import com.netzgram.core.model.toPreviewText
import com.netzgram.core.tdlib.TdMappers.toDomainBody
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TdMappersWave7Test {

    @Test
    fun testMessageTextWithLinkPreviewAndEntities() {
        val thumbFile = TdApi.File(
            88,
            2048L,
            2048L,
            TdApi.LocalFile("/tmp/lp.jpg", true, true, false, true, 0L, 2048L, 2048L),
            null,
        )
        val photoSize = TdApi.PhotoSize().apply {
            photo = thumbFile
            width = 640
            height = 360
        }
        val articlePreview = TdApi.LinkPreviewTypeArticle().apply {
            photo = TdApi.Photo().apply {
                sizes = arrayOf(photoSize)
            }
        }
        val preview = TdApi.LinkPreview().apply {
            url = "https://netzgram.dev/wave7"
            displayUrl = "netzgram.dev/wave7"
            siteName = "Netzgram"
            title = "Wave 7 Release"
            description = TdApi.FormattedText("Rich messages and polls", null)
            type = articlePreview
        }

        val rawText = "Bold Italic Spoiler Code Pre Link @user #tag"
        val formatted = TdApi.FormattedText(
            rawText,
            arrayOf(
                TdApi.TextEntity(0, 4, TdApi.TextEntityTypeBold()),
                TdApi.TextEntity(5, 6, TdApi.TextEntityTypeItalic()),
                TdApi.TextEntity(12, 7, TdApi.TextEntityTypeSpoiler()),
                TdApi.TextEntity(20, 4, TdApi.TextEntityTypeCode()),
                TdApi.TextEntity(25, 3, TdApi.TextEntityTypePreCode().apply { language = "kotlin" }),
                TdApi.TextEntity(29, 4, TdApi.TextEntityTypeTextUrl().apply { url = "https://netzgram.dev" }),
                TdApi.TextEntity(34, 5, TdApi.TextEntityTypeMention()),
                TdApi.TextEntity(40, 4, TdApi.TextEntityTypeHashtag()),
            ),
        )

        val messageText = TdApi.MessageText().apply {
            text = formatted
            linkPreview = preview
        }

        val body = messageText.toDomainBody() as MessageBody.Text
        assertEquals(rawText, body.text)
        assertEquals(8, body.entities.size)

        assertEquals(TextSpanKind.BOLD, body.entities[0].kind)
        assertEquals(TextSpanKind.ITALIC, body.entities[1].kind)
        assertEquals(TextSpanKind.SPOILER, body.entities[2].kind)
        assertEquals(TextSpanKind.CODE, body.entities[3].kind)
        assertEquals(TextSpanKind.PRE, body.entities[4].kind)
        assertEquals("kotlin", body.entities[4].language)
        assertEquals(TextSpanKind.TEXT_URL, body.entities[5].kind)
        assertEquals("https://netzgram.dev", body.entities[5].url)
        assertEquals(TextSpanKind.MENTION, body.entities[6].kind)
        assertEquals(TextSpanKind.HASHTAG, body.entities[7].kind)

        val mappedPreview = body.linkPreview
        assertNotNull(mappedPreview)
        assertEquals("https://netzgram.dev/wave7", mappedPreview?.url)
        assertEquals("netzgram.dev/wave7", mappedPreview?.displayUrl)
        assertEquals("Netzgram", mappedPreview?.siteName)
        assertEquals("Wave 7 Release", mappedPreview?.title)
        assertEquals("Rich messages and polls", mappedPreview?.description)
        assertEquals(88, mappedPreview?.thumbnail?.fileId)
        assertEquals("/tmp/lp.jpg", mappedPreview?.thumbnail?.localPath)
        assertEquals(rawText, body.toPreviewText())
    }

    @Test
    fun testMessageTextWithEmptyLinkPreviewReturnsNullPreview() {
        val emptyPreview = TdApi.LinkPreview().apply {
            url = ""
            title = ""
            description = TdApi.FormattedText("", null)
            type = null
        }
        val body = TdApi.MessageText().apply {
            text = TdApi.FormattedText("Plain", null)
            linkPreview = emptyPreview
        }.toDomainBody() as MessageBody.Text

        assertNull(body.linkPreview)
    }

    @Test
    fun testMessagePollRegularMultipleChoice() {
        val tdPoll = TdApi.Poll().apply {
            id = 1001L
            question = TdApi.FormattedText("Preferred languages?", null)
            options = arrayOf(
                TdApi.PollOption().apply {
                    text = TdApi.FormattedText("Kotlin", null)
                    voterCount = 12
                    votePercentage = 60
                    isChosen = true
                    isBeingChosen = false
                },
                TdApi.PollOption().apply {
                    text = TdApi.FormattedText("Rust", null)
                    voterCount = 8
                    votePercentage = 40
                    isChosen = false
                    isBeingChosen = true
                },
            )
            totalVoterCount = 20
            isAnonymous = true
            allowsMultipleAnswers = true
            type = TdApi.PollTypeRegular()
            isClosed = false
        }

        val body = TdApi.MessagePoll().apply { poll = tdPoll }.toDomainBody() as MessageBody.Poll
        assertEquals(1001L, body.pollId)
        assertEquals("Preferred languages?", body.question)
        assertEquals(20, body.totalVoterCount)
        assertTrue(body.isAnonymous)
        assertTrue(body.isMultipleChoice)
        assertFalse(body.isQuiz)
        assertEquals(-1, body.correctOptionId)
        assertEquals("", body.explanation)
        assertFalse(body.isClosed)
        assertEquals(2, body.options.size)
        assertEquals("Kotlin", body.options[0].text)
        assertEquals(12, body.options[0].voterCount)
        assertEquals(60, body.options[0].votePercentage)
        assertTrue(body.options[0].isChosen)
        assertFalse(body.options[0].isBeingChosen)
        assertEquals("Rust", body.options[1].text)
        assertTrue(body.options[1].isBeingChosen)
        assertEquals("📊 Preferred languages?", body.toPreviewText())
    }

    @Test
    fun testMessagePollQuizAndClosed() {
        val tdPoll = TdApi.Poll().apply {
            id = 2002L
            question = TdApi.FormattedText("2 + 2 = ?", null)
            options = arrayOf(
                TdApi.PollOption().apply {
                    text = TdApi.FormattedText("3", null)
                    voterCount = 1
                    votePercentage = 10
                },
                TdApi.PollOption().apply {
                    text = TdApi.FormattedText("4", null)
                    voterCount = 9
                    votePercentage = 90
                    isChosen = true
                },
            )
            totalVoterCount = 10
            isAnonymous = false
            allowsMultipleAnswers = false
            type = TdApi.PollTypeQuiz().apply {
                correctOptionIds = intArrayOf(1)
                explanation = TdApi.FormattedText("Basic arithmetic", null)
            }
            isClosed = true
        }

        val body = TdApi.MessagePoll().apply { poll = tdPoll }.toDomainBody() as MessageBody.Poll
        assertEquals(2002L, body.pollId)
        assertTrue(body.isQuiz)
        assertFalse(body.isAnonymous)
        assertFalse(body.isMultipleChoice)
        assertEquals(1, body.correctOptionId)
        assertEquals("Basic arithmetic", body.explanation)
        assertTrue(body.isClosed)
    }

    @Test
    fun testMessageContactMapping() {
        val tdContact = TdApi.Contact().apply {
            phoneNumber = "+15550199"
            firstName = "Ada"
            lastName = "Lovelace"
            userId = 42L
        }

        val body = TdApi.MessageContact().apply { contact = tdContact }.toDomainBody() as MessageBody.Contact
        assertEquals("+15550199", body.phoneNumber)
        assertEquals("Ada", body.firstName)
        assertEquals("Lovelace", body.lastName)
        assertEquals(42L, body.userId)
        assertEquals("Ada Lovelace", body.fullName)
        assertEquals("👤 Ada Lovelace", body.toPreviewText())
    }

    @Test
    fun testMessageLocationAndVenueMapping() {
        val tdLocation = TdApi.MessageLocation().apply {
            location = TdApi.Location().apply {
                latitude = 52.5200
                longitude = 13.4050
            }
        }
        val locationBody = tdLocation.toDomainBody() as MessageBody.Location
        assertEquals(52.5200, locationBody.latitude, 0.0001)
        assertEquals(13.4050, locationBody.longitude, 0.0001)
        assertEquals("", locationBody.title)
        assertEquals("", locationBody.address)
        assertEquals(0, locationBody.livePeriodSec)
        assertEquals("📍 Геопозиция", locationBody.toPreviewText())

        val tdVenue = TdApi.MessageVenue().apply {
            venue = TdApi.Venue().apply {
                location = TdApi.Location().apply {
                    latitude = 37.7749
                    longitude = -122.4194
                }
                title = "Central Cafe"
                address = "123 Market St"
            }
        }
        val venueBody = tdVenue.toDomainBody() as MessageBody.Location
        assertEquals(37.7749, venueBody.latitude, 0.0001)
        assertEquals(-122.4194, venueBody.longitude, 0.0001)
        assertEquals("Central Cafe", venueBody.title)
        assertEquals("123 Market St", venueBody.address)
        assertEquals("📍 Central Cafe", venueBody.toPreviewText())
    }

    @Test
    fun testMessageDiceMapping() {
        val tdDice = TdApi.MessageDice().apply {
            emoji = "🎲"
            value = 6
        }
        val body = tdDice.toDomainBody() as MessageBody.Dice
        assertEquals("🎲", body.emoji)
        assertEquals(6, body.value)
        assertEquals("🎲 6", body.toPreviewText())

        val rolling = TdApi.MessageDice().apply {
            emoji = "🎯"
            value = 0
        }.toDomainBody() as MessageBody.Dice
        assertEquals("🎯", rolling.toPreviewText())
    }

    @Test
    fun testMessageCallVariantsAndPreviewText() {
        val videoAnswered = TdApi.MessageCall().apply {
            isVideo = true
            duration = 125
            discardReason = TdApi.CallDiscardReasonHungUp()
        }.toDomainBody() as MessageBody.Call
        assertTrue(videoAnswered.isVideo)
        assertEquals(125, videoAnswered.durationSec)
        assertFalse(videoAnswered.isMissed)
        assertFalse(videoAnswered.isDeclined)
        assertEquals("Видеозвонок (125 с)", videoAnswered.toPreviewText())

        val missedVoice = TdApi.MessageCall().apply {
            isVideo = false
            duration = 0
            discardReason = TdApi.CallDiscardReasonMissed()
        }.toDomainBody() as MessageBody.Call
        assertFalse(missedVoice.isVideo)
        assertTrue(missedVoice.isMissed)
        assertFalse(missedVoice.isDeclined)
        assertEquals("Пропущенный звонок", missedVoice.toPreviewText())

        val declinedVideo = TdApi.MessageCall().apply {
            isVideo = true
            duration = 0
            discardReason = TdApi.CallDiscardReasonDeclined()
        }.toDomainBody() as MessageBody.Call
        assertTrue(declinedVideo.isVideo)
        assertFalse(declinedVideo.isMissed)
        assertTrue(declinedVideo.isDeclined)
        assertEquals("Отклонённый видеозвонок", declinedVideo.toPreviewText())

        val plainVoice = TdApi.MessageCall().apply {
            isVideo = false
            duration = 0
            discardReason = null
        }.toDomainBody() as MessageBody.Call
        assertEquals("Звонок", plainVoice.toPreviewText())
    }

    @Test
    fun testServiceMessagesMappingAndPreviewText() {
        val cases = listOf(
            TdApi.MessageChatAddMembers() to Triple("Новые участники присоединились", "join", null),
            TdApi.MessageChatDeleteMember() to Triple("Участник покинул чат", "leave", null),
            TdApi.MessageChatChangeTitle().apply { title = "Netzgram Dev" } to Triple("Название изменено на «Netzgram Dev»", "title", null),
            TdApi.MessageChatChangePhoto() to Triple("Фото чата обновлено", "photo", null),
            TdApi.MessagePinMessage().apply { messageId = 777L } to Triple("Сообщение закреплено", "pin", 777L),
            TdApi.MessageScreenshotTaken() to Triple("Сделан скриншот", "screenshot", null),
            TdApi.MessageChatJoinByLink() to Triple("Вступил(а) по ссылке-приглашению", "join", null),
            TdApi.MessageChatJoinByRequest() to Triple("Заявка на вступление одобрена", "join", null),
            TdApi.MessageChatSetMessageAutoDeleteTime() to Triple("Таймер автоудаления обновлён", "autodelete", null),
        )

        for ((tdContent, expected) in cases) {
            val body = tdContent.toDomainBody() as MessageBody.Service
            assertEquals(expected.first, body.text)
            assertEquals(expected.second, body.kind)
            assertEquals(expected.third, body.targetMessageId)

            val preview = body.toPreviewText()
            assertEquals(expected.first, preview)
            assertFalse(preview.contains("MessageBody"))
            assertFalse(preview.contains("TdApi"))
            assertFalse(preview.contains("$"))
        }
    }
}
