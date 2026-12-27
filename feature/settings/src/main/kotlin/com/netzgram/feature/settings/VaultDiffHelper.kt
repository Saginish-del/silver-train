package com.netzgram.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import com.netzgram.core.model.toPlainText
import com.netzgram.core.model.toPreviewText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiffKind {
    UNCHANGED,
    ADDED,
    REMOVED,
}

data class DiffSegment(
    val text: String,
    val kind: DiffKind,
)

private val diffTokenRegex = Regex("\\S+|\\s+")

private const val MAX_LCS_CELLS = 40_000

fun computeTextDiff(oldText: String, newText: String): List<DiffSegment> {
    if (oldText == newText) {
        return if (oldText.isEmpty()) emptyList() else listOf(DiffSegment(oldText, DiffKind.UNCHANGED))
    }
    if (oldText.isEmpty()) {
        return listOf(DiffSegment(newText, DiffKind.ADDED))
    }
    if (newText.isEmpty()) {
        return listOf(DiffSegment(oldText, DiffKind.REMOVED))
    }

    val oldTokens = diffTokenRegex.findAll(oldText).map { it.value }.toList()
    val newTokens = diffTokenRegex.findAll(newText).map { it.value }.toList()

    var prefixLen = 0
    val minLen = minOf(oldTokens.size, newTokens.size)
    while (prefixLen < minLen && oldTokens[prefixLen] == newTokens[prefixLen]) {
        prefixLen++
    }

    var suffixLen = 0
    while (
        suffixLen < (minLen - prefixLen) &&
        oldTokens[oldTokens.size - 1 - suffixLen] == newTokens[newTokens.size - 1 - suffixLen]
    ) {
        suffixLen++
    }

    val rawSegments = ArrayList<DiffSegment>()
    if (prefixLen > 0) {
        rawSegments.add(DiffSegment(oldTokens.subList(0, prefixLen).joinToString(""), DiffKind.UNCHANGED))
    }

    val oldMid = oldTokens.subList(prefixLen, oldTokens.size - suffixLen)
    val newMid = newTokens.subList(prefixLen, newTokens.size - suffixLen)

    if (oldMid.isNotEmpty() || newMid.isNotEmpty()) {
        if (oldMid.isEmpty()) {
            rawSegments.add(DiffSegment(newMid.joinToString(""), DiffKind.ADDED))
        } else if (newMid.isEmpty()) {
            rawSegments.add(DiffSegment(oldMid.joinToString(""), DiffKind.REMOVED))
        } else {
            val m = oldMid.size
            val n = newMid.size
            if (m.toLong() * n.toLong() > MAX_LCS_CELLS) {
                rawSegments.add(DiffSegment(oldMid.joinToString(""), DiffKind.REMOVED))
                rawSegments.add(DiffSegment(newMid.joinToString(""), DiffKind.ADDED))
            } else {
                val lcs = Array(m + 1) { IntArray(n + 1) }
                for (i in m - 1 downTo 0) {
                    for (j in n - 1 downTo 0) {
                        lcs[i][j] = if (oldMid[i] == newMid[j]) {
                            lcs[i + 1][j + 1] + 1
                        } else {
                            maxOf(lcs[i + 1][j], lcs[i][j + 1])
                        }
                    }
                }

                var i = 0
                var j = 0
                while (i < m && j < n) {
                    when {
                        oldMid[i] == newMid[j] -> {
                            rawSegments.add(DiffSegment(oldMid[i], DiffKind.UNCHANGED))
                            i++
                            j++
                        }
                        lcs[i + 1][j] >= lcs[i][j + 1] -> {
                            rawSegments.add(DiffSegment(oldMid[i], DiffKind.REMOVED))
                            i++
                        }
                        else -> {
                            rawSegments.add(DiffSegment(newMid[j], DiffKind.ADDED))
                            j++
                        }
                    }
                }
                while (i < m) {
                    rawSegments.add(DiffSegment(oldMid[i], DiffKind.REMOVED))
                    i++
                }
                while (j < n) {
                    rawSegments.add(DiffSegment(newMid[j], DiffKind.ADDED))
                    j++
                }
            }
        }
    }

    if (suffixLen > 0) {
        rawSegments.add(
            DiffSegment(
                oldTokens.subList(oldTokens.size - suffixLen, oldTokens.size).joinToString(""),
                DiffKind.UNCHANGED,
            ),
        )
    }

    return mergeAdjacentSegments(rawSegments)
}

private fun mergeAdjacentSegments(segments: List<DiffSegment>): List<DiffSegment> {
    if (segments.isEmpty()) return emptyList()
    val merged = ArrayList<DiffSegment>(segments.size)
    var currentText = StringBuilder(segments[0].text)
    var currentKind = segments[0].kind

    for (idx in 1 until segments.size) {
        val next = segments[idx]
        if (next.kind == currentKind) {
            currentText.append(next.text)
        } else {
            if (currentText.isNotEmpty()) {
                merged.add(DiffSegment(currentText.toString(), currentKind))
            }
            currentText = StringBuilder(next.text)
            currentKind = next.kind
        }
    }
    if (currentText.isNotEmpty()) {
        merged.add(DiffSegment(currentText.toString(), currentKind))
    }
    return merged
}

fun formatVaultExportText(
    deleted: List<VaultDeletedMessage>,
    edited: List<VaultEditedMessage>,
): String {
    val generatedAt = formatExportTimestampMillis(System.currentTimeMillis())
    val sb = StringBuilder()
    sb.appendLine("Netzgram Anti-Delete & Edit Vault Export")
    sb.appendLine("Generated: $generatedAt")
    sb.appendLine("Deleted Messages: ${deleted.size}")
    sb.appendLine("Edited Messages: ${edited.size}")
    sb.appendLine("========================================")

    if (deleted.isEmpty() && edited.isEmpty()) {
        sb.appendLine()
        sb.appendLine("No vault entries selected for export.")
        return sb.toString().trimEnd()
    }

    if (deleted.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("--- DELETED MESSAGES (${deleted.size}) ---")
        deleted.forEachIndexed { index, item ->
            val chatName = item.chatTitle.ifBlank { "Chat #${item.chatId}" }
            val sender = item.message.senderName.ifBlank { "User #${item.message.senderId}" }
            val plain = item.message.body.toPlainText().ifBlank { item.message.body.toPreviewText() }
            sb.appendLine()
            sb.appendLine("[D${index + 1}] $chatName (Chat ID: ${item.chatId})")
            sb.appendLine("Message ID: ${item.message.id}")
            sb.appendLine("Sender: $sender")
            sb.appendLine("Date: ${formatExportTimestampEpochSec(item.message.dateEpochSec)}")
            sb.appendLine("Content:")
            sb.appendLine(plain.ifBlank { "(Empty message)" })
            sb.appendLine("----------------------------------------")
        }
    }

    if (edited.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("--- EDITED MESSAGES (${edited.size}) ---")
        edited.forEachIndexed { index, item ->
            val chatName = item.chatTitle.ifBlank { "Chat #${item.chatId}" }
            val sender = item.message.senderName.ifBlank { "User #${item.message.senderId}" }
            val plain = item.message.body.toPlainText().ifBlank { item.message.body.toPreviewText() }
            val chronologicalRevisions = item.revisions.sortedWith(
                compareBy<MessageEditRevision>({ it.editedAtEpochSec }, { it.id }),
            )
            sb.appendLine()
            sb.appendLine("[E${index + 1}] $chatName (Chat ID: ${item.chatId})")
            sb.appendLine("Message ID: ${item.message.id}")
            sb.appendLine("Sender: $sender")
            sb.appendLine("Original Date: ${formatExportTimestampEpochSec(item.message.dateEpochSec)}")
            if (item.message.editDateEpochSec > 0) {
                sb.appendLine("Last Edited: ${formatExportTimestampEpochSec(item.message.editDateEpochSec)}")
            }
            sb.appendLine("Current Content:")
            sb.appendLine(plain.ifBlank { "(Empty message)" })
            if (chronologicalRevisions.isNotEmpty()) {
                sb.appendLine("Previous Revisions (${chronologicalRevisions.size}):")
                chronologicalRevisions.forEachIndexed { revIndex, rev ->
                    sb.appendLine(
                        "  #${revIndex + 1} [${formatExportTimestampEpochSec(rev.editedAtEpochSec)}]: ${rev.previousText}",
                    )
                }
            }
            sb.appendLine("----------------------------------------")
        }
    }

    return sb.toString().trimEnd()
}

@Composable
fun VaultEditDiffView(
    oldText: String,
    newText: String,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val segments = remember(oldText, newText) { computeTextDiff(oldText, newText) }

    val removedBg = Color(0xFFEF4444).copy(alpha = 0.20f)
    val removedFg = Color(0xFFFCA5A5)
    val addedBg = colors.emerald.copy(alpha = 0.22f)
    val addedFg = colors.neonMint

    val annotated = remember(segments, colors.textPrimary, removedBg, removedFg, addedBg, addedFg) {
        buildAnnotatedString {
            segments.forEach { segment ->
                when (segment.kind) {
                    DiffKind.UNCHANGED -> {
                        withStyle(SpanStyle(color = colors.textPrimary)) {
                            append(segment.text)
                        }
                    }
                    DiffKind.REMOVED -> {
                        withStyle(
                            SpanStyle(
                                background = removedBg,
                                color = removedFg,
                                textDecoration = TextDecoration.LineThrough,
                            ),
                        ) {
                            append(segment.text)
                        }
                    }
                    DiffKind.ADDED -> {
                        withStyle(
                            SpanStyle(
                                background = addedBg,
                                color = addedFg,
                                fontWeight = FontWeight.Bold,
                            ),
                        ) {
                            append(segment.text)
                        }
                    }
                }
            }
        }
    }

    Text(
        text = annotated,
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier,
    )
}

private fun formatExportTimestampEpochSec(epochSec: Int): String {
    if (epochSec <= 0) return "Unknown date"
    return formatExportTimestampMillis(epochSec.toLong() * 1000L)
}

private fun formatExportTimestampMillis(millis: Long): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return formatter.format(Date(millis))
}
