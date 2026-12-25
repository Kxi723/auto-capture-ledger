package com.itskxi.money.ui.ai

import android.content.Context
import android.media.MediaRecorder
import java.io.File
import java.io.IOException

/** Records speech to a temporary file that is deleted as soon as it was read. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    /** @return false when the microphone cannot be used now, e.g. during a call. */
    fun start(): Boolean {
        cancel()
        val target = File.createTempFile("voice", ".aac", context.cacheDir)
        val media = MediaRecorder(context)
        return try {
            media.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            media.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioSamplingRate(16_000)
            media.setAudioChannels(1)
            media.setAudioEncodingBitRate(48_000)
            media.setMaxDuration(MAX_MILLIS)
            media.setOutputFile(target)
            media.prepare()
            media.start()
            recorder = media
            file = target
            true
        } catch (_: IOException) {
            discard(media, target)
        } catch (_: RuntimeException) {
            discard(media, target)
        }
    }

    private fun discard(media: MediaRecorder, target: File): Boolean {
        media.release()
        target.delete()
        return false
    }

    /** @return the recording ([MIME_TYPE]), or null when there is nothing in it. */
    fun stop(): ByteArray? {
        val media = recorder ?: return null
        val target = file
        recorder = null
        file = null
        return try {
            media.stop()
            target?.readBytes()?.takeIf { it.isNotEmpty() }
        } catch (_: RuntimeException) {
            // Thrown when it was stopped before any sound arrived.
            null
        } catch (_: IOException) {
            null
        } finally {
            media.release()
            target?.delete()
        }
    }

    fun cancel() {
        stop()
    }

    companion object {
        const val MIME_TYPE = "audio/aac"
        private const val MAX_MILLIS = 60_000
    }
}
