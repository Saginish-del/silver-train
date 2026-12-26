package com.netzgram.feature.settings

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
}
