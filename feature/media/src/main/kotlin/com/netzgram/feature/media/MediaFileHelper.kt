package com.netzgram.feature.media

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.MediaType
import com.netzgram.core.model.PendingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

object MediaFileHelper {

    private const val OUTGOING_MEDIA_DIR = "outgoing_media"
    private const val COPY_BUFFER_SIZE = 8 * 1024

    suspend fun copyUriToCache(
        context: Context,
        uri: Uri,
        preferredType: MediaType? = null,
    ): AppResult<PendingAttachment> = withContext(Dispatchers.IO) {
        var destFile: File? = null
        try {
            val contentResolver = context.contentResolver
            val rawMimeType = runCatching { contentResolver.getType(uri) }.getOrNull()
            val (queriedName, queriedSize) = queryDisplayNameAndSize(context, uri)

            val extensionFromMime = rawMimeType
                ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?.takeIf { it.isNotBlank() }

            val baseName = sanitizeFileName(
                queriedName
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "attachment",
            )

            val finalFileName = if (baseName.contains('.') || extensionFromMime == null) {
                baseName
            } else {
                "$baseName.$extensionFromMime"
            }

            val resolvedMimeType = rawMimeType
                ?: finalFileName.substringAfterLast('.', "")
                    .lowercase(Locale.ROOT)
                    .takeIf { it.isNotEmpty() }
                    ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
                ?: "application/octet-stream"

            val mediaDir = File(context.cacheDir, OUTGOING_MEDIA_DIR).apply {
                if (!exists()) mkdirs()
            }
            val uniquePrefix = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
            destFile = File(mediaDir, "${uniquePrefix}_$finalFileName")

            var copiedBytes = 0L
            val inputStream = contentResolver.openInputStream(uri)
                ?: return@withContext AppResult.Error(message = "Unable to open selected file")

            inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                    }
                    output.flush()
                }
            }

            if (!destFile.exists() || destFile.length() == 0L && copiedBytes == 0L) {
                destFile.delete()
                return@withContext AppResult.Error(message = "Selected file is empty")
            }

            val finalSize = when {
                copiedBytes > 0L -> copiedBytes
                queriedSize > 0L -> queriedSize
                else -> destFile.length()
            }

            val mediaType = preferredType ?: resolveMediaType(resolvedMimeType)
            val (width, height) = if (
                mediaType == MediaType.PHOTO ||
                mediaType == MediaType.ANIMATION ||
                resolvedMimeType.startsWith("image/")
            ) {
                decodeImageBounds(destFile)
            } else {
                0 to 0
            }

            AppResult.Success(
                PendingAttachment(
                    localPath = destFile.absolutePath,
                    fileName = finalFileName,
                    mimeType = resolvedMimeType,
                    sizeBytes = finalSize,
                    type = mediaType,
                    width = width,
                    height = height,
                ),
            )
        } catch (t: Throwable) {
            runCatching { destFile?.delete() }
            AppResult.Error(
                message = t.message ?: "Failed to prepare attachment",
                cause = t,
            )
        }
    }

    fun openDocumentExternally(
        context: Context,
        localPath: String,
        mimeType: String,
    ): AppResult<Unit> {
        val file = File(localPath)
        if (!file.exists() || !file.canRead()) {
            return AppResult.Error(message = "File is missing or no longer accessible")
        }

        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val resolvedMime = mimeType.ifBlank { "*/*" }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            AppResult.Success(Unit)
        } catch (e: ActivityNotFoundException) {
            AppResult.Error(
                message = "No installed app can open this file type",
                cause = e,
            )
        } catch (t: Throwable) {
            AppResult.Error(
                message = t.message ?: "Unable to open file",
                cause = t,
            )
        }
    }

    fun shareFile(
        context: Context,
        localPath: String,
        mimeType: String,
    ): AppResult<Unit> {
        val file = File(localPath)
        if (!file.exists() || !file.canRead()) {
            return AppResult.Error(message = "File is missing or cannot be shared")
        }

        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val resolvedMime = mimeType.ifBlank { "*/*" }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = resolvedMime
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserIntent = Intent.createChooser(sendIntent, "Share file").apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooserIntent)
            AppResult.Success(Unit)
        } catch (e: ActivityNotFoundException) {
            AppResult.Error(
                message = "No app available to share this file",
                cause = e,
            )
        } catch (t: Throwable) {
            AppResult.Error(
                message = t.message ?: "Unable to share file",
                cause = t,
            )
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        return if (unitIndex == 0) {
            "${value.toLong()} ${units[unitIndex]}"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[unitIndex])
        }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }

    private fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .take(120)
        return cleaned.ifBlank { "attachment" }
    }

    private fun resolveMediaType(mimeType: String): MediaType {
        val normalized = mimeType.lowercase(Locale.ROOT)
        return when {
            normalized == "image/gif" -> MediaType.ANIMATION
            normalized.startsWith("image/") -> MediaType.PHOTO
            normalized.startsWith("video/") -> MediaType.VIDEO
            normalized.startsWith("audio/") -> MediaType.AUDIO
            else -> MediaType.DOCUMENT
        }
    }

    private fun decodeImageBounds(file: File): Pair<Int, Int> {
        return runCatching {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
            val w = options.outWidth.coerceAtLeast(0)
            val h = options.outHeight.coerceAtLeast(0)
            w to h
        }.getOrDefault(0 to 0)
    }
}
