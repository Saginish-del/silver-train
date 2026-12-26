package com.netzgram.core.database

import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.DeliveryStatus
import com.netzgram.core.model.DocumentAttachment
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.LinkPreviewInfo
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.PhotoAttachment
import com.netzgram.core.model.PollOptionInfo
import com.netzgram.core.model.ReplyPreview
import com.netzgram.core.model.StickerFormat
import com.netzgram.core.model.TextSpan
import com.netzgram.core.model.TextSpanKind
import com.netzgram.core.model.toPlainText
import com.netzgram.core.model.toPreviewText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageBodyRoundTripTest {

    private fun sampleMediaFile(id: Int = 101, name: String = "file_$id"): MediaFile = MediaFile(
        fileId = id,
        remoteId = "remote_$name",
        localPath = "/cache/$name.bin",
        size = 4096L,
        expectedSize = 4096L,
        downloadedSize = 4096L,
        isDownloading = false,
        isDownloaded = true,
        canBeDownloaded = true,
    )

    private fun wrapMessage(body: MessageBody): ChatMessage = ChatMessage(
        id = 1001L,
        chatId = 42L,
        senderId = 7L,
        senderName = "Alice",
        isOutgoing = true,
        dateEpochSec = 1_700_000_000,
        editDateEpochSec = 1_700_000_050,
        body = body,
        replyToMessageId = 999L,
        replyPreview = ReplyPreview(
            messageId = 999L,
            senderName = "Bob",
            previewText = "Original",
        ),
        deliveryStatus = DeliveryStatus.READ,
        sendErrorMessage = null,
        canEdit = true,
        canDelete = true,
        isDeletedRemotely = false,
        reactions = listOf(MessageReactionInfo(emoji = "👍", count = 3, isChosen = true)),
        editHistoryCount = 1,
        mediaAlbumId = 55L,
        replyCount = 2,
        canOpenComments = true,
        isPinned = true,
        viewCount = 120,
        forwardSenderName = "Charlie",
        captionEntities = listOf(TextSpan(start = 0, end = 4, kind = TextSpanKind.BOLD)),
    )

    private fun assertRoundTrip(body: MessageBody) {
        val original = wrapMessage(body)
        val entity = original.toEntity()
        val decoded = entity.toDomain()
        assertEquals(original, decoded)
    }

    @Test
    fun roundTrip_textWithEntitiesAndLinkPreview() {
        val body = MessageBody.Text(
            text = "Check https://netzgram.dev for updates!",
            entities = listOf(
                TextSpan(start = 0, end = 5, kind = TextSpanKind.BOLD),
                TextSpan(start = 6, end = 26, kind = TextSpanKind.TEXT_URL, url = "https://netzgram.dev"),
                TextSpan(start = 27, end = 38, kind = TextSpanKind.CODE, language = "kotlin"),
            ),
            linkPreview = LinkPreviewInfo(
                url = "https://netzgram.dev",
                siteName = "NetzGram",
                title = "NetzGram Client",
                description = "Fast privacy-focused Telegram client",
                thumbnail = sampleMediaFile(202, "thumb"),
                displayUrl = "netzgram.dev",
            ),
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_photo() {
        val body = MessageBody.Photo(
            photo = PhotoAttachment(
                file = sampleMediaFile(10, "photo"),
                thumbnailPath = "/cache/photo_thumb.jpg",
                minithumbnailBytes = null,
                width = 1920,
                height = 1080,
                caption = "Emerald sunset",
            ),
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_document() {
        val body = MessageBody.Document(
            document = DocumentAttachment(
                file = sampleMediaFile(11, "doc"),
                fileName = "release-notes.pdf",
                mimeType = "application/pdf",
                caption = "v2.0 notes",
            ),
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_video() {
        val body = MessageBody.Video(
            file = sampleMediaFile(12, "video"),
            thumbnail = sampleMediaFile(13, "video_thumb"),
            minithumbnailBytes = null,
            durationSec = 45,
            width = 1280,
            height = 720,
            caption = "Demo clip",
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_videoNote() {
        val body = MessageBody.VideoNote(
            file = sampleMediaFile(14, "videonote"),
            thumbnail = sampleMediaFile(15, "videonote_thumb"),
            minithumbnailBytes = null,
            durationSec = 18,
            length = 480,
            isViewed = true,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_voice() {
        val body = MessageBody.Voice(
            file = sampleMediaFile(16, "voice"),
            durationSec = 12,
            waveform = null,
            caption = "Quick voice memo",
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_audio() {
        val body = MessageBody.Audio(
            file = sampleMediaFile(17, "audio"),
            title = "Midnight Pulse",
            performer = "Synthwave",
            durationSec = 215,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_sticker() {
        val body = MessageBody.Sticker(
            file = sampleMediaFile(18, "sticker"),
            emoji = "🚀",
            thumbnail = sampleMediaFile(19, "sticker_thumb"),
            format = StickerFormat.TGS,
            width = 512,
            height = 512,
            setId = 987654321L,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_animation() {
        val body = MessageBody.Animation(
            file = sampleMediaFile(20, "anim"),
            caption = "Celebration",
            thumbnail = sampleMediaFile(21, "anim_thumb"),
            minithumbnailBytes = null,
            width = 640,
            height = 360,
            durationSec = 4,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_pollRegularAndQuiz() {
        val regularPoll = MessageBody.Poll(
            pollId = 5001L,
            question = "Favorite accent color?",
            options = listOf(
                PollOptionInfo(text = "Emerald", voterCount = 12, votePercentage = 60, isChosen = true),
                PollOptionInfo(text = "Cyan", voterCount = 8, votePercentage = 40, isChosen = false, isBeingChosen = true),
            ),
            totalVoterCount = 20,
            isAnonymous = true,
            isMultipleChoice = true,
            isQuiz = false,
            correctOptionId = -1,
            explanation = "",
            isClosed = false,
        )
        assertRoundTrip(regularPoll)

        val quizPoll = MessageBody.Poll(
            pollId = 5002L,
            question = "What is 2 + 2?",
            options = listOf(
                PollOptionInfo(text = "3", voterCount = 1, votePercentage = 10, isChosen = false),
                PollOptionInfo(text = "4", voterCount = 9, votePercentage = 90, isChosen = true),
            ),
            totalVoterCount = 10,
            isAnonymous = false,
            isMultipleChoice = false,
            isQuiz = true,
            correctOptionId = 1,
            explanation = "Basic arithmetic",
            isClosed = true,
        )
        assertRoundTrip(quizPoll)
    }

    @Test
    fun roundTrip_contact() {
        val body = MessageBody.Contact(
            phoneNumber = "+15551234567",
            firstName = "Ada",
            lastName = "Lovelace",
            userId = 314159L,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_locationWithAndWithoutLivePeriod() {
        val staticLocation = MessageBody.Location(
            latitude = 37.7749,
            longitude = -122.4194,
            title = "San Francisco",
            address = "California, USA",
            livePeriodSec = 0,
        )
        assertRoundTrip(staticLocation)

        val liveLocation = MessageBody.Location(
            latitude = 51.5074,
            longitude = -0.1278,
            title = "Live Walk",
            address = "London, UK",
            livePeriodSec = 900,
        )
        assertRoundTrip(liveLocation)
    }

    @Test
    fun roundTrip_dice() {
        val body = MessageBody.Dice(
            emoji = "🎲",
            value = 6,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_callVariants() {
        assertRoundTrip(
            MessageBody.Call(
                isVideo = true,
                durationSec = 180,
                isMissed = false,
                isDeclined = false,
                isIncoming = true,
            ),
        )
        assertRoundTrip(
            MessageBody.Call(
                isVideo = false,
                durationSec = 0,
                isMissed = true,
                isDeclined = false,
                isIncoming = true,
            ),
        )
        assertRoundTrip(
            MessageBody.Call(
                isVideo = true,
                durationSec = 0,
                isMissed = false,
                isDeclined = true,
                isIncoming = false,
            ),
        )
    }

    @Test
    fun roundTrip_serviceWithTargetMessageId() {
        val body = MessageBody.Service(
            text = "Alice pinned a message",
            kind = "pin_message",
            targetMessageId = 888L,
        )
        assertRoundTrip(body)
    }

    @Test
    fun roundTrip_unsupported() {
        val body = MessageBody.Unsupported(label = "GiftPremium")
        assertRoundTrip(body)
    }

    @Test
    fun backwardCompatibility_legacyTextJsonWithoutLinkPreviewDecodesCleanly() {
        val legacyJsonWithEntities = """{"type":"text","text":"Hello legacy","entities":[{"start":0,"end":5,"kind":"BOLD"}]}"""
        val entityWithEntities = wrapMessage(MessageBody.Text("placeholder")).toEntity().copy(
            bodyJson = legacyJsonWithEntities,
        )
        val decodedWithEntities = entityWithEntities.toDomain().body as MessageBody.Text
        assertEquals("Hello legacy", decodedWithEntities.text)
        assertEquals(listOf(TextSpan(start = 0, end = 5, kind = TextSpanKind.BOLD)), decodedWithEntities.entities)
        assertNull(decodedWithEntities.linkPreview)

        val minimalLegacyJson = """{"type":"text","text":"Minimal legacy"}"""
        val minimalEntity = wrapMessage(MessageBody.Text("placeholder")).toEntity().copy(
            bodyJson = minimalLegacyJson,
        )
        val decodedMinimal = minimalEntity.toDomain().body as MessageBody.Text
        assertEquals("Minimal legacy", decodedMinimal.text)
        assertTrue(decodedMinimal.entities.isEmpty())
        assertNull(decodedMinimal.linkPreview)
    }

    @Test
    fun previewTextAndPlainTextHelpers_coverAllVariants() {
        val file = sampleMediaFile()

        val textBody = MessageBody.Text("Hello world")
        assertEquals("Hello world", textBody.toPreviewText())
        assertEquals("Hello world", textBody.toPlainText())

        val photoWithCaption = MessageBody.Photo(PhotoAttachment(file = file, caption = "View"))
        assertEquals("Photo: View", photoWithCaption.toPreviewText())
        assertEquals("View", photoWithCaption.toPlainText())
        val photoNoCaption = MessageBody.Photo(PhotoAttachment(file = file))
        assertEquals("Photo", photoNoCaption.toPreviewText())
        assertEquals("", photoNoCaption.toPlainText())

        val docWithCaption = MessageBody.Document(DocumentAttachment(file = file, fileName = "a.pdf", mimeType = "application/pdf", caption = "Spec"))
        assertEquals("a.pdf: Spec", docWithCaption.toPreviewText())
        assertEquals("Spec", docWithCaption.toPlainText())
        val docNoCaption = MessageBody.Document(DocumentAttachment(file = file, fileName = "a.pdf", mimeType = "application/pdf"))
        assertEquals("File: a.pdf", docNoCaption.toPreviewText())
        assertEquals("a.pdf", docNoCaption.toPlainText())

        val videoWithCaption = MessageBody.Video(file = file, caption = "Trailer")
        assertEquals("Video: Trailer", videoWithCaption.toPreviewText())
        assertEquals("Trailer", videoWithCaption.toPlainText())
        val videoNoCaption = MessageBody.Video(file = file)
        assertEquals("Video", videoNoCaption.toPreviewText())
        assertEquals("", videoNoCaption.toPlainText())

        val videoNote = MessageBody.VideoNote(file = file)
        assertEquals("Video message", videoNote.toPreviewText())
        assertEquals("Video message", videoNote.toPlainText())

        val voiceWithCaption = MessageBody.Voice(file = file, caption = "Memo")
        assertEquals("Voice: Memo", voiceWithCaption.toPreviewText())
        assertEquals("Memo", voiceWithCaption.toPlainText())
        val voiceNoCaption = MessageBody.Voice(file = file)
        assertEquals("Voice message", voiceNoCaption.toPreviewText())
        assertEquals("", voiceNoCaption.toPlainText())

        val audio = MessageBody.Audio(file = file, title = "Track", performer = "Artist")
        assertEquals("Artist - Track", audio.toPreviewText())
        assertEquals("Artist - Track", audio.toPlainText())
        assertEquals("Audio", MessageBody.Audio(file = file).toPreviewText())

        val stickerWithEmoji = MessageBody.Sticker(file = file, emoji = "😎")
        assertEquals("😎 Sticker", stickerWithEmoji.toPreviewText())
        assertEquals("😎 Sticker", stickerWithEmoji.toPlainText())
        assertEquals("Sticker", MessageBody.Sticker(file = file).toPreviewText())

        val animWithCaption = MessageBody.Animation(file = file, caption = "Loop")
        assertEquals("GIF: Loop", animWithCaption.toPreviewText())
        assertEquals("Loop", animWithCaption.toPlainText())
        val animNoCaption = MessageBody.Animation(file = file)
        assertEquals("GIF", animNoCaption.toPreviewText())
        assertEquals("", animNoCaption.toPlainText())

        val poll = MessageBody.Poll(pollId = 1L, question = "Lunch?", options = emptyList())
        assertEquals("📊 Lunch?", poll.toPreviewText())
        assertEquals("Lunch?", poll.toPlainText())

        val contact = MessageBody.Contact(phoneNumber = "+100", firstName = "Ada", lastName = "Lovelace")
        assertEquals("👤 Ada Lovelace", contact.toPreviewText())
        assertEquals("Ada Lovelace (+100)", contact.toPlainText())

        val titledLocation = MessageBody.Location(latitude = 1.0, longitude = 2.0, title = "HQ", address = "Main St")
        assertEquals("📍 HQ", titledLocation.toPreviewText())
        assertEquals("HQ, Main St", titledLocation.toPlainText())
        val coordsLocation = MessageBody.Location(latitude = 1.5, longitude = 2.5)
        assertEquals("📍 Location", coordsLocation.toPreviewText())
        assertEquals("1.5, 2.5", coordsLocation.toPlainText())

        val diceRolled = MessageBody.Dice(emoji = "🎲", value = 5)
        assertEquals("🎲 5", diceRolled.toPreviewText())
        assertEquals("🎲 5", diceRolled.toPlainText())
        val diceUnrolled = MessageBody.Dice(emoji = "🎯", value = 0)
        assertEquals("🎯", diceUnrolled.toPreviewText())

        assertEquals("Missed Video call", MessageBody.Call(isVideo = true, isMissed = true).toPreviewText())
        assertEquals("Declined Voice call", MessageBody.Call(isVideo = false, isDeclined = true).toPreviewText())
        assertEquals("Video call (30s)", MessageBody.Call(isVideo = true, durationSec = 30).toPreviewText())
        assertEquals("Voice call", MessageBody.Call(isVideo = false).toPreviewText())

        val service = MessageBody.Service(text = "Group created")
        assertEquals("Group created", service.toPreviewText())
        assertEquals("Group created", service.toPlainText())

        val unsupported = MessageBody.Unsupported(label = "Unsupported")
        assertEquals("Unsupported", unsupported.toPreviewText())
        assertEquals("Unsupported", unsupported.toPlainText())
    }

    @Test
    fun netzSettingsModels_newEnumEntriesExistWithExpectedMetadata() {
        assertEquals("Electric Cyan", EmeraldAccent.CYAN.displayName)
        assertEquals(0xFF06B6D4L, EmeraldAccent.CYAN.primaryHex)
        assertEquals(0xFF22D3EEL, EmeraldAccent.CYAN.glowHex)

        assertEquals("Neon Violet", EmeraldAccent.VIOLET.displayName)
        assertEquals(0xFF8B5CF6L, EmeraldAccent.VIOLET.primaryHex)
        assertEquals(0xFFA78BFAL, EmeraldAccent.VIOLET.glowHex)

        assertEquals("Warm Amber", EmeraldAccent.AMBER.displayName)
        assertEquals(0xFFF59E0BL, EmeraldAccent.AMBER.primaryHex)
        assertEquals(0xFFFBBF24L, EmeraldAccent.AMBER.glowHex)

        assertEquals("Crimson Red", EmeraldAccent.CRIMSON.displayName)
        assertEquals(0xFFEF4444L, EmeraldAccent.CRIMSON.primaryHex)
        assertEquals(0xFFF87171L, EmeraldAccent.CRIMSON.glowHex)

        assertEquals("Translate", DoubleTapAction.TRANSLATE.displayName)
    }
}
