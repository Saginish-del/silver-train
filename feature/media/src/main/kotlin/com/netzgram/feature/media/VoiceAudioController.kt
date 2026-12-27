package com.netzgram.feature.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.os.SystemClock
import com.netzgram.core.model.AppResult
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PlaybackSpeed(val rate: Float, val label: String) {
    NORMAL(1.0f, "1x"),
    FAST(1.5f, "1.5x"),
    DOUBLE(2.0f, "2x"),
    ;

    fun next(): PlaybackSpeed = when (this) {
        NORMAL -> FAST
        FAST -> DOUBLE
        DOUBLE -> NORMAL
    }
}

data class VoicePlaybackState(
    val activeMessageId: Long? = null,
    val fileId: Int? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: PlaybackSpeed = PlaybackSpeed.NORMAL,
    val errorMessage: String? = null,
) {
    val progress: Float
        get() = if (durationMs <= 0L) {
            0f
        } else {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
}

object VoicePlayerManager {
    private const val POSITION_POLL_INTERVAL_MS = 80L

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    var onTrackCompleted: ((Long) -> Unit)? = null

    private var mediaPlayer: MediaPlayer? = null
    private var activeLocalPath: String? = null
    private var progressJob: Job? = null

    fun togglePlayPause(
        messageId: Long,
        fileId: Int,
        localPath: String,
        fallbackDurationSec: Int,
    ) {
        synchronized(lock) {
            val current = _state.value
            val existingPlayer = mediaPlayer
            if (
                current.activeMessageId == messageId &&
                activeLocalPath == localPath &&
                existingPlayer != null
            ) {
                if (current.isPlaying) {
                    pauseLocked(existingPlayer)
                } else {
                    resumeLocked(existingPlayer)
                }
                return
            }

            releasePlayerLocked()

            val audioFile = File(localPath)
            if (!audioFile.exists() || !audioFile.isFile || audioFile.length() <= 0L) {
                _state.value = VoicePlaybackState(
                    activeMessageId = messageId,
                    fileId = fileId,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = fallbackDurationSec.coerceAtLeast(0) * 1000L,
                    speed = current.speed,
                    errorMessage = "Аудиофайл недоступен или поврежден",
                )
                return
            }

            val player = MediaPlayer()
            try {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                player.setOnCompletionListener {
                    var completedMessageId: Long? = null
                    synchronized(lock) {
                        if (mediaPlayer === player) {
                            val previous = _state.value
                            completedMessageId = previous.activeMessageId
                            releasePlayerLocked()
                            _state.value = VoicePlaybackState(
                                activeMessageId = null,
                                fileId = null,
                                isPlaying = false,
                                positionMs = 0L,
                                durationMs = previous.durationMs,
                                speed = previous.speed,
                                errorMessage = null,
                            )
                        }
                    }
                    completedMessageId?.let { completedId ->
                        AudioPlaybackMetadataStore.clearIfMessage(completedId)
                        onTrackCompleted?.invoke(completedId)
                    }
                }
                player.setOnErrorListener { mp, what, extra ->
                    synchronized(lock) {
                        if (mediaPlayer === mp) {
                            val previous = _state.value
                            releasePlayerLocked()
                            _state.value = VoicePlaybackState(
                                activeMessageId = previous.activeMessageId,
                                fileId = previous.fileId,
                                isPlaying = false,
                                positionMs = 0L,
                                durationMs = previous.durationMs,
                                speed = previous.speed,
                                errorMessage = "Ошибка воспроизведения ($what/$extra)",
                            )
                        }
                    }
                    true
                }
                player.setDataSource(audioFile.absolutePath)
                player.prepare()

                val durationMs = player.duration.toLong()
                    .takeIf { it > 0L }
                    ?: (fallbackDurationSec.coerceAtLeast(0) * 1000L)

                mediaPlayer = player
                activeLocalPath = localPath

                player.start()
                applySpeedLocked(player, current.speed)

                _state.value = VoicePlaybackState(
                    activeMessageId = messageId,
                    fileId = fileId,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = durationMs,
                    speed = current.speed,
                    errorMessage = null,
                )
                startPollingLocked(messageId)
            } catch (t: Throwable) {
                runCatching { player.release() }
                mediaPlayer = null
                activeLocalPath = null
                stopPollingLocked()
                _state.value = VoicePlaybackState(
                    activeMessageId = messageId,
                    fileId = fileId,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = fallbackDurationSec.coerceAtLeast(0) * 1000L,
                    speed = current.speed,
                    errorMessage = t.message?.takeIf { it.isNotBlank() } ?: "Не удалось воспроизвести голосовое сообщение",
                )
            }
        }
    }

    fun seekTo(messageId: Long, fraction: Float) {
        synchronized(lock) {
            val current = _state.value
            val player = mediaPlayer ?: return
            if (current.activeMessageId != messageId || current.durationMs <= 0L) return

            val clamped = fraction.coerceIn(0f, 1f)
            val targetMs = (current.durationMs * clamped).toLong().coerceIn(0L, current.durationMs)
            try {
                player.seekTo(targetMs.toInt())
                _state.value = current.copy(positionMs = targetMs, errorMessage = null)
            } catch (_: Throwable) {
                // Ignore seek failures if player transitioned out of prepared state.
            }
        }
    }

    fun cycleSpeed() {
        synchronized(lock) {
            val current = _state.value
            val nextSpeed = current.speed.next()
            _state.value = current.copy(speed = nextSpeed)
            val player = mediaPlayer
            if (player != null && current.isPlaying) {
                applySpeedLocked(player, nextSpeed)
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            val speed = _state.value.speed
            releasePlayerLocked()
            _state.value = VoicePlaybackState(speed = speed)
        }
        AudioPlaybackMetadataStore.clear()
    }

    fun stopIfPlayingChat(chatId: Long) {
        val activeMessageId = _state.value.activeMessageId ?: return
        val meta = AudioPlaybackMetadataStore.metadata.value
        if (meta != null && meta.messageId == activeMessageId && meta.chatId == chatId) {
            stop()
        }
    }

    private fun pauseLocked(player: MediaPlayer) {
        stopPollingLocked()
        val position = try {
            if (player.isPlaying) {
                player.pause()
            }
            player.currentPosition.toLong().coerceAtLeast(0L)
        } catch (_: Throwable) {
            _state.value.positionMs
        }
        _state.value = _state.value.copy(
            isPlaying = false,
            positionMs = position,
        )
    }

    private fun resumeLocked(player: MediaPlayer) {
        val current = _state.value
        try {
            player.start()
            applySpeedLocked(player, current.speed)
            _state.value = current.copy(
                isPlaying = true,
                errorMessage = null,
            )
            current.activeMessageId?.let { startPollingLocked(it) }
        } catch (t: Throwable) {
            releasePlayerLocked()
            _state.value = current.copy(
                isPlaying = false,
                errorMessage = t.message?.takeIf { it.isNotBlank() } ?: "Не удалось возобновить воспроизведение",
            )
        }
    }

    private fun applySpeedLocked(player: MediaPlayer, speed: PlaybackSpeed) {
        try {
            val params: PlaybackParams = player.playbackParams ?: PlaybackParams()
            player.playbackParams = params.setSpeed(speed.rate)
        } catch (_: Throwable) {
            // Some devices/codecs may reject PlaybackParams speed changes.
        }
    }

    private fun startPollingLocked(messageId: Long) {
        stopPollingLocked()
        progressJob = scope.launch {
            while (isActive) {
                delay(POSITION_POLL_INTERVAL_MS)
                synchronized(lock) {
                    val current = _state.value
                    val player = mediaPlayer
                    if (player == null || current.activeMessageId != messageId || !current.isPlaying) {
                        return@launch
                    }
                    try {
                        val positionMs = player.currentPosition.toLong().coerceAtLeast(0L)
                        val durationMs = player.duration.toLong().takeIf { it > 0L } ?: current.durationMs
                        _state.value = current.copy(
                            positionMs = positionMs.coerceAtMost(max(durationMs, positionMs)),
                            durationMs = durationMs,
                        )
                    } catch (_: Throwable) {
                        return@launch
                    }
                }
            }
        }
    }

    private fun stopPollingLocked() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayerLocked() {
        stopPollingLocked()
        val player = mediaPlayer
        mediaPlayer = null
        activeLocalPath = null
        if (player != null) {
            try {
                if (player.isPlaying) {
                    player.stop()
                }
            } catch (_: Throwable) {
                // Ignore stop failures on invalid state.
            }
            try {
                player.reset()
            } catch (_: Throwable) {
                // Ignore reset failures.
            }
            try {
                player.release()
            } catch (_: Throwable) {
                // Ignore release failures.
            }
        }
    }
}

data class RecordedVoiceResult(
    val localPath: String,
    val durationSec: Int,
    val waveform: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecordedVoiceResult) return false
        return localPath == other.localPath &&
            durationSec == other.durationSec &&
            waveform.contentEquals(other.waveform)
    }

    override fun hashCode(): Int {
        var result = localPath.hashCode()
        result = 31 * result + durationSec
        result = 31 * result + waveform.contentHashCode()
        return result
    }
}

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudes: List<Float> = emptyList(),
    val errorMessage: String? = null,
)

class VoiceRecorderManager(private val context: Context) {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(VoiceRecordingState())
    val state: StateFlow<VoiceRecordingState> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var samplingJob: Job? = null
    private val rawAmplitudes = mutableListOf<Float>()

    fun startRecording(): AppResult<Unit> {
        synchronized(lock) {
            cancelRecordingLocked()

            val dir = File(context.cacheDir, RECORDINGS_DIR)
            if (!dir.exists() && !dir.mkdirs()) {
                val message = "Не удалось создать директорию для голосовой записи"
                _state.value = VoiceRecordingState(errorMessage = message)
                return AppResult.Error(message = message)
            }

            val useOggOpus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            val extension = if (useOggOpus) "ogg" else "m4a"
            val targetFile = File(dir, "voice_${System.currentTimeMillis()}.$extension")

            val newRecorder = createMediaRecorder()
            try {
                newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                if (useOggOpus) {
                    newRecorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                    newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                    newRecorder.setAudioSamplingRate(48_000)
                    newRecorder.setAudioEncodingBitRate(32_000)
                } else {
                    newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    newRecorder.setAudioSamplingRate(44_100)
                    newRecorder.setAudioEncodingBitRate(64_000)
                }
                newRecorder.setAudioChannels(1)
                newRecorder.setOutputFile(targetFile.absolutePath)
                newRecorder.prepare()
                newRecorder.start()

                recorder = newRecorder
                outputFile = targetFile
                startedAtMs = SystemClock.elapsedRealtime()
                rawAmplitudes.clear()

                _state.value = VoiceRecordingState(
                    isRecording = true,
                    elapsedMs = 0L,
                    amplitudes = emptyList(),
                    errorMessage = null,
                )
                startSamplingLocked()
                return AppResult.Success(Unit)
            } catch (t: Throwable) {
                runCatching { newRecorder.reset() }
                runCatching { newRecorder.release() }
                runCatching { targetFile.delete() }
                recorder = null
                outputFile = null
                val message = t.message?.takeIf { it.isNotBlank() } ?: "Не удалось начать запись голоса"
                _state.value = VoiceRecordingState(errorMessage = message)
                return AppResult.Error(message = message, cause = t)
            }
        }
    }

    fun stopAndCollect(): AppResult<RecordedVoiceResult> {
        synchronized(lock) {
            val activeRecorder = recorder
            val file = outputFile
            if (activeRecorder == null || file == null) {
                _state.value = VoiceRecordingState()
                return AppResult.Error(message = "Нет активной записи")
            }

            stopSamplingLocked()
            val elapsedMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
            val collectedAmplitudes = rawAmplitudes.toList()
            rawAmplitudes.clear()

            var stopFailed = false
            try {
                activeRecorder.stop()
            } catch (_: RuntimeException) {
                stopFailed = true
            } finally {
                runCatching { activeRecorder.reset() }
                runCatching { activeRecorder.release() }
                recorder = null
                outputFile = null
            }

            if (stopFailed || elapsedMs < MIN_RECORDING_MS || !file.exists() || file.length() <= 0L) {
                runCatching { file.delete() }
                val error = "Запись слишком короткая"
                _state.value = VoiceRecordingState(errorMessage = error)
                return AppResult.Error(message = error)
            }

            val durationSec = (elapsedMs / 1000L).toInt().coerceAtLeast(1)
            val waveform = encodeTdLibWaveform(collectedAmplitudes, MAX_WAVEFORM_BARS)
            _state.value = VoiceRecordingState()
            return AppResult.Success(
                RecordedVoiceResult(
                    localPath = file.absolutePath,
                    durationSec = durationSec,
                    waveform = waveform,
                ),
            )
        }
    }

    fun cancelRecording() {
        synchronized(lock) {
            cancelRecordingLocked()
            _state.value = VoiceRecordingState()
        }
    }

    private fun cancelRecordingLocked() {
        stopSamplingLocked()
        rawAmplitudes.clear()
        val activeRecorder = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (activeRecorder != null) {
            try {
                activeRecorder.stop()
            } catch (_: Throwable) {
                // Ignore stop failure when cancelling.
            }
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }
        if (file != null && file.exists()) {
            runCatching { file.delete() }
        }
    }

    private fun startSamplingLocked() {
        stopSamplingLocked()
        samplingJob = scope.launch {
            while (isActive) {
                delay(AMPLITUDE_SAMPLE_INTERVAL_MS)
                synchronized(lock) {
                    val activeRecorder = recorder ?: return@launch
                    val elapsedMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
                    val normalized = try {
                        val raw = activeRecorder.maxAmplitude.coerceIn(0, MAX_RECORDER_AMPLITUDE)
                        sqrt(raw.toFloat() / MAX_RECORDER_AMPLITUDE.toFloat()).coerceIn(0.05f, 1f)
                    } catch (_: Throwable) {
                        0.05f
                    }
                    rawAmplitudes.add(normalized)
                    _state.value = VoiceRecordingState(
                        isRecording = true,
                        elapsedMs = elapsedMs,
                        amplitudes = rawAmplitudes.takeLast(LIVE_WAVEFORM_SAMPLE_COUNT),
                        errorMessage = null,
                    )
                }
            }
        }
    }

    private fun stopSamplingLocked() {
        samplingJob?.cancel()
        samplingJob = null
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }
    }

    private companion object {
        const val RECORDINGS_DIR = "voice_recordings"
        const val AMPLITUDE_SAMPLE_INTERVAL_MS = 100L
        const val MIN_RECORDING_MS = 1_000L
        const val MAX_RECORDER_AMPLITUDE = 32_767
        const val MAX_WAVEFORM_BARS = 63
        const val LIVE_WAVEFORM_SAMPLE_COUNT = 48
    }
}

/**
 * Packs normalized amplitudes (0f..1f) into TDLib's 5-bit little-endian waveform format.
 */
internal fun encodeTdLibWaveform(amplitudes: List<Float>, maxBars: Int = 63): ByteArray {
    if (amplitudes.isEmpty()) return ByteArray(0)
    val targetCount = amplitudes.size.coerceAtMost(maxBars).coerceAtLeast(1)
    val sampled = resampleAmplitudes(amplitudes, targetCount)
    val totalBits = targetCount * 5
    val totalBytes = (totalBits + 7) / 8
    val bytes = ByteArray(totalBytes)

    for (i in 0 until targetCount) {
        val value = (sampled[i].coerceIn(0f, 1f) * 31f).roundToInt().coerceIn(0, 31)
        val bitOffset = i * 5
        val byteIndex = bitOffset / 8
        val bitInByte = bitOffset % 8

        bytes[byteIndex] = (bytes[byteIndex].toInt() or ((value shl bitInByte) and 0xFF)).toByte()
        if (bitInByte > 3 && byteIndex + 1 < totalBytes) {
            bytes[byteIndex + 1] = (
                bytes[byteIndex + 1].toInt() or ((value ushr (8 - bitInByte)) and 0xFF)
                ).toByte()
        }
    }
    return bytes
}

/**
 * Decodes TDLib's 5-bit waveform ByteArray into normalized bar heights (0.12f..1f).
 * Falls back to a deterministic harmonic pattern seeded by [seed] if [waveform] is missing/empty.
 */
internal fun decodeTdLibWaveform(
    waveform: ByteArray?,
    seed: Int,
    targetBars: Int = 36,
): List<Float> {
    val safeTarget = targetBars.coerceAtLeast(1)
    if (waveform == null || waveform.isEmpty()) {
        return generateFallbackWaveform(seed = seed, count = safeTarget)
    }
    val totalBars = (waveform.size * 8) / 5
    if (totalBars <= 0) {
        return generateFallbackWaveform(seed = seed, count = safeTarget)
    }

    val decoded = ArrayList<Float>(totalBars)
    for (i in 0 until totalBars) {
        val bitOffset = i * 5
        val byteIndex = bitOffset / 8
        val bitInByte = bitOffset % 8
        if (byteIndex >= waveform.size) break

        var value = (waveform[byteIndex].toInt() and 0xFF) ushr bitInByte
        if (bitInByte > 3 && byteIndex + 1 < waveform.size) {
            value = value or ((waveform[byteIndex + 1].toInt() and 0xFF) shl (8 - bitInByte))
        }
        decoded.add(((value and 0x1F) / 31f).coerceIn(0f, 1f))
    }

    if (decoded.isEmpty()) {
        return generateFallbackWaveform(seed = seed, count = safeTarget)
    }
    return resampleAmplitudes(decoded, safeTarget).map { it.coerceIn(0.12f, 1f) }
}

private fun resampleAmplitudes(source: List<Float>, targetCount: Int): List<Float> {
    if (source.isEmpty()) return List(targetCount) { 0.2f }
    if (source.size == targetCount) return source

    return List(targetCount) { index ->
        val start = (index.toFloat() / targetCount.toFloat() * source.size).toInt()
            .coerceIn(0, source.lastIndex)
        val end = (((index + 1).toFloat() / targetCount.toFloat()) * source.size).toInt()
            .coerceIn(start + 1, source.size)
        var sum = 0f
        for (i in start until end) {
            sum += source[i]
        }
        (sum / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
    }
}

private fun generateFallbackWaveform(seed: Int, count: Int): List<Float> {
    val phase = ((seed and 0xFF) / 255f) * (2f * PI.toFloat())
    val secondaryPhase = (((seed ushr 8) and 0xFF) / 255f) * (2f * PI.toFloat())
    return List(count) { i ->
        val t = i.toFloat() / count.coerceAtLeast(1).toFloat()
        val wave1 = abs(sin(t * 7.5f * PI.toFloat() + phase))
        val wave2 = abs(sin(t * 15.0f * PI.toFloat() + secondaryPhase))
        val envelope = 0.55f + 0.45f * sin(t * PI.toFloat())
        ((wave1 * 0.65f + wave2 * 0.35f) * envelope).coerceIn(0.15f, 0.96f)
    }
}

internal fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return "%02d:%02d".format(minutes, seconds)
}
