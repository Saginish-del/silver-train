package com.netzgram.feature.settings

import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultDiffHelperTest {

    @Test
    fun identicalTexts_returnSingleUnchangedOrEmpty() {
        assertTrue(computeTextDiff("", "").isEmpty())
        assertEquals(
            listOf(DiffSegment("hello world", DiffKind.UNCHANGED)),
            computeTextDiff("hello world", "hello world"),
        )
    }

    @Test
    fun emptyOldOrNew_returnSingleAddedOrRemoved() {
        assertEquals(
            listOf(DiffSegment("new text", DiffKind.ADDED)),
            computeTextDiff("", "new text"),
        )
        assertEquals(
            listOf(DiffSegment("old text", DiffKind.REMOVED)),
            computeTextDiff("old text", ""),
        )
    }

    @Test
    fun middleReplacement_preservesPrefixAndSuffixAndMergesSegments() {
        val segments = computeTextDiff("meet at 10am sharp", "meet at 11am sharp")
        assertEquals(
            listOf(
                DiffSegment("meet at ", DiffKind.UNCHANGED),
                DiffSegment("10am", DiffKind.REMOVED),
                DiffSegment("11am", DiffKind.ADDED),
                DiffSegment(" sharp", DiffKind.UNCHANGED),
            ),
            segments,
        )
    }

    @Test
    fun largeInput_fallsBackSafelyWithoutOom() {
        val oldText = (0 until 250).joinToString(" ") { "old$it" }
        val newText = (0 until 250).joinToString(" ") { "new$it" }
        val segments = computeTextDiff(oldText, newText)
        assertEquals(
            listOf(
                DiffSegment(oldText, DiffKind.REMOVED),
                DiffSegment(newText, DiffKind.ADDED),
            ),
            segments,
        )
    }

    @Test
    fun largeInputWithSharedPrefixAndSuffix_preservesAnchorsOnFallback() {
        val oldMid = (0 until 250).joinToString(" ") { "old$it" }
        val newMid = (0 until 250).joinToString(" ") { "new$it" }
        val segments = computeTextDiff("Header $oldMid Footer", "Header $newMid Footer")
        assertEquals(
            listOf(
                DiffSegment("Header ", DiffKind.UNCHANGED),
                DiffSegment(oldMid, DiffKind.REMOVED),
                DiffSegment(newMid, DiffKind.ADDED),
                DiffSegment(" Footer", DiffKind.UNCHANGED),
            ),
            segments,
        )
    }

    @Test
    fun formatVaultExportText_includesDeletedAndChronologicalEditedRevisions() {
        val deletedMsg = VaultDeletedMessage(
            chatId = 10L,
            chatTitle = "Alpha",
            message = ChatMessage(
                id = 1L,
                chatId = 10L,
                senderId = 100L,
                senderName = "Alice",
                isOutgoing = false,
                dateEpochSec = 1_700_000_000,
                body = MessageBody.Text("Secret deleted note"),
            ),
        )
        val editedMsg = VaultEditedMessage(
            chatId = 20L,
            chatTitle = "Beta",
            message = ChatMessage(
                id = 2L,
                chatId = 20L,
                senderId = 200L,
                senderName = "Bob",
                isOutgoing = false,
                dateEpochSec = 1_700_000_100,
                editDateEpochSec = 1_700_000_300,
                body = MessageBody.Text("Final version"),
            ),
            revisions = listOf(
                MessageEditRevision(id = 2L, chatId = 20L, messageId = 2L, previousText = "Second version", editedAtEpochSec = 1_700_000_250),
                MessageEditRevision(id = 1L, chatId = 20L, messageId = 2L, previousText = "First version", editedAtEpochSec = 1_700_000_150),
            ),
        )

        val exported = formatVaultExportText(deleted = listOf(deletedMsg), edited = listOf(editedMsg))
        assertTrue(exported.contains("Secret deleted note"))
        assertTrue(exported.contains("Final version"))
        val firstPos = exported.indexOf("First version")
        val secondPos = exported.indexOf("Second version")
        assertTrue(firstPos in 0 until secondPos)
    }
}
