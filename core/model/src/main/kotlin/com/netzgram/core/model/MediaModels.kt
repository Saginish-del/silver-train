package com.netzgram.core.model

data class MediaFile(
    val fileId: Int,
    val remoteId: String = "",
    val localPath: String? = null,
    val size: Long = 0L,
    val expectedSize: Long = 0L,
    val downloadedSize: Long = 0L,
    val isDownloading: Boolean = false,
    val isDownloaded: Boolean = false,
    val canBeDownloaded: Boolean = true,
) {
    val totalSize: Long
        get() = when {
            size > 0L -> size
            expectedSize > 0L -> expectedSize
            else -> 0L
        }

    val progress: Float
        get() = when {
            isDownloaded -> 1f
            totalSize <= 0L -> 0f
            else -> (downloadedSize.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f)
        }

    val hasUsableLocalFile: Boolean
        get() = isDownloaded && !localPath.isNullOrBlank()
}

data class PhotoAttachment(
    val file: MediaFile,
    val thumbnailPath: String? = null,
    val minithumbnailBytes: ByteArray? = null,
    val width: Int = 0,
    val height: Int = 0,
    val caption: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PhotoAttachment) return false
        return file == other.file &&
            thumbnailPath == other.thumbnailPath &&
            minithumbnailBytes.contentEquals(other.minithumbnailBytes) &&
            width == other.width &&
            height == other.height &&
            caption == other.caption
    }

    override fun hashCode(): Int {
        var result = file.hashCode()
        result = 31 * result + (thumbnailPath?.hashCode() ?: 0)
        result = 31 * result + (minithumbnailBytes?.contentHashCode() ?: 0)
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + caption.hashCode()
        return result
    }
}

data class DocumentAttachment(
    val file: MediaFile,
    val fileName: String,
    val mimeType: String,
    val caption: String = "",
)

enum class MediaType {
    PHOTO,
    DOCUMENT,
    VIDEO,
    VOICE,
    AUDIO,
    STICKER,
    ANIMATION,
    OTHER,
}

data class PendingAttachment(
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val type: MediaType,
    val width: Int = 0,
    val height: Int = 0,
)
