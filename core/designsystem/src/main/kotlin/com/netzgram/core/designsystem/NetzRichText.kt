package com.netzgram.core.designsystem

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.netzgram.core.model.TextSpan
import com.netzgram.core.model.TextSpanKind

private const val TAG_URL = "netz_url"
private const val TAG_MENTION = "netz_mention"
private const val TAG_HASHTAG = "netz_hashtag"
private const val TAG_SPOILER = "netz_spoiler"

@Composable
fun NetzRichText(
    text: String,
    spans: List<TextSpan>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = NetzTheme.colors.textPrimary,
    onMentionClick: ((String) -> Unit)? = null,
    onHashtagClick: ((String) -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    val uriHandler = LocalUriHandler.current
    var revealedSpoilers by remember(text) { mutableStateOf(emptySet<Int>()) }
    var textLayoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }

    val annotatedText = remember(text, spans, revealedSpoilers, colors) {
        buildRichAnnotatedString(
            text = text,
            spans = spans,
            revealedSpoilers = revealedSpoilers,
            colors = colors,
        )
    }

    val hasInteractiveSpans = remember(spans) {
        spans.any { span ->
            span.kind == TextSpanKind.URL ||
                span.kind == TextSpanKind.TEXT_URL ||
                span.kind == TextSpanKind.MENTION ||
                span.kind == TextSpanKind.HASHTAG ||
                span.kind == TextSpanKind.SPOILER
        }
    }

    val tapModifier = if (hasInteractiveSpans) {
        Modifier.pointerInput(annotatedText, onMentionClick, onHashtagClick, uriHandler) {
            detectTapGestures { offset ->
                val layout = textLayoutResult ?: return@detectTapGestures
                val line = layout.getLineForVerticalPosition(offset.y)
                if (offset.x < layout.getLineLeft(line) || offset.x > layout.getLineRight(line)) {
                    return@detectTapGestures
                }
                val charIndex = layout.getOffsetForPosition(offset)
                if (charIndex !in annotatedText.indices) return@detectTapGestures

                val spoilerAnnotation = annotatedText
                    .getStringAnnotations(tag = TAG_SPOILER, start = charIndex, end = charIndex)
                    .firstOrNull()
                if (spoilerAnnotation != null) {
                    val spoilerId = spoilerAnnotation.item.toIntOrNull()
                    if (spoilerId != null && spoilerId !in revealedSpoilers) {
                        revealedSpoilers = revealedSpoilers + spoilerId
                        return@detectTapGestures
                    }
                }

                val urlAnnotation = annotatedText
                    .getStringAnnotations(tag = TAG_URL, start = charIndex, end = charIndex)
                    .firstOrNull()
                if (urlAnnotation != null) {
                    val normalizedUrl = normalizeUri(urlAnnotation.item)
                    if (normalizedUrl.isNotEmpty()) {
                        runCatching { uriHandler.openUri(normalizedUrl) }
                    }
                    return@detectTapGestures
                }

                val mentionAnnotation = annotatedText
                    .getStringAnnotations(tag = TAG_MENTION, start = charIndex, end = charIndex)
                    .firstOrNull()
                if (mentionAnnotation != null && onMentionClick != null) {
                    onMentionClick(mentionAnnotation.item)
                    return@detectTapGestures
                }

                val hashtagAnnotation = annotatedText
                    .getStringAnnotations(tag = TAG_HASHTAG, start = charIndex, end = charIndex)
                    .firstOrNull()
                if (hashtagAnnotation != null && onHashtagClick != null) {
                    onHashtagClick(hashtagAnnotation.item)
                }
            }
        }
    } else {
        Modifier
    }

    Text(
        text = annotatedText,
        modifier = modifier.then(tapModifier),
        style = style,
        color = color,
        onTextLayout = { textLayoutResult = it },
    )
}

private fun buildRichAnnotatedString(
    text: String,
    spans: List<TextSpan>,
    revealedSpoilers: Set<Int>,
    colors: NetzExtendedColors,
): AnnotatedString {
    if (spans.isEmpty() || text.isEmpty()) {
        return AnnotatedString(text)
    }

    return buildAnnotatedString {
        append(text)
        val maxLen = text.length
        spans.forEachIndexed { index, span ->
            val start = span.start.coerceIn(0, maxLen)
            val end = span.end.coerceIn(0, maxLen)
            if (start >= end) return@forEachIndexed

            when (span.kind) {
                TextSpanKind.BOLD -> addStyle(
                    style = SpanStyle(fontWeight = FontWeight.Bold),
                    start = start,
                    end = end,
                )

                TextSpanKind.ITALIC -> addStyle(
                    style = SpanStyle(fontStyle = FontStyle.Italic),
                    start = start,
                    end = end,
                )

                TextSpanKind.UNDERLINE -> addStyle(
                    style = SpanStyle(textDecoration = TextDecoration.Underline),
                    start = start,
                    end = end,
                )

                TextSpanKind.STRIKETHROUGH -> addStyle(
                    style = SpanStyle(textDecoration = TextDecoration.LineThrough),
                    start = start,
                    end = end,
                )

                TextSpanKind.CODE,
                TextSpanKind.PRE,
                -> addStyle(
                    style = SpanStyle(
                        fontFamily = NetzMonoFontFamily,
                        color = colors.neonMint,
                        background = colors.obsidianBg.copy(alpha = 0.65f),
                    ),
                    start = start,
                    end = end,
                )

                TextSpanKind.URL,
                TextSpanKind.TEXT_URL,
                -> {
                    val targetUrl = span.url?.takeIf { it.isNotBlank() } ?: text.substring(start, end)
                    addStyle(
                        style = SpanStyle(
                            color = colors.emerald,
                            textDecoration = TextDecoration.Underline,
                        ),
                        start = start,
                        end = end,
                    )
                    addStringAnnotation(
                        tag = TAG_URL,
                        annotation = targetUrl,
                        start = start,
                        end = end,
                    )
                }

                TextSpanKind.MENTION -> {
                    val mentionText = text.substring(start, end)
                    addStyle(
                        style = SpanStyle(
                            color = colors.emerald,
                            fontWeight = FontWeight.Medium,
                        ),
                        start = start,
                        end = end,
                    )
                    addStringAnnotation(
                        tag = TAG_MENTION,
                        annotation = mentionText,
                        start = start,
                        end = end,
                    )
                }

                TextSpanKind.HASHTAG -> {
                    val hashtagText = text.substring(start, end)
                    addStyle(
                        style = SpanStyle(
                            color = colors.emerald,
                            fontWeight = FontWeight.Medium,
                        ),
                        start = start,
                        end = end,
                    )
                    addStringAnnotation(
                        tag = TAG_HASHTAG,
                        annotation = hashtagText,
                        start = start,
                        end = end,
                    )
                }

                TextSpanKind.SPOILER -> {
                    if (index !in revealedSpoilers) {
                        addStyle(
                            style = SpanStyle(
                                color = colors.emeraldSubtle,
                                background = colors.emerald.copy(alpha = 0.35f),
                            ),
                            start = start,
                            end = end,
                        )
                        addStringAnnotation(
                            tag = TAG_SPOILER,
                            annotation = index.toString(),
                            start = start,
                            end = end,
                        )
                    }
                }
            }
        }
    }
}

private fun normalizeUri(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if ("://" in trimmed || trimmed.startsWith("mailto:") || trimmed.startsWith("tel:") || trimmed.startsWith("tg:")) {
        trimmed
    } else {
        "https://$trimmed"
    }
}
