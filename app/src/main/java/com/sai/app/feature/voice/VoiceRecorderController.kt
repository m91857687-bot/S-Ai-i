package com.sai.app.feature.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

enum class VoiceRecordingStage {
    IDLE,
    RECORDING,
    TRANSCRIBING
}

/**
 * Manages local audio capture (.m4a AAC) for Whisper Large V3 Turbo speech-to-text.
 */
class VoiceRecorderController(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var activeOutputFile: File? = null

    fun startRecording(): File {
        stopAndDiscard()
        val voiceDir = File(context.cacheDir, "sai_voice").apply { mkdirs() }
        val outputFile = File(voiceDir, "voice_${System.currentTimeMillis()}.m4a")

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(16_000)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            activeOutputFile = outputFile
            return outputFile
        } catch (t: Throwable) {
            runCatching { mediaRecorder.release() }
            runCatching { outputFile.delete() }
            recorder = null
            activeOutputFile = null
            throw IllegalStateException("تعذر بدء تسجيل الصوت: ${t.message ?: "خطأ في الميكروفون"}", t)
        }
    }

    fun stopRecording(): File? {
        val current = recorder ?: return null
        val file = activeOutputFile
        recorder = null
        activeOutputFile = null
        return try {
            current.stop()
            current.release()
            file?.takeIf { it.isFile && it.length() > 0L }
        } catch (_: Throwable) {
            runCatching { current.release() }
            runCatching { file?.delete() }
            null
        }
    }

    fun stopAndDiscard() {
        val current = recorder
        val file = activeOutputFile
        recorder = null
        activeOutputFile = null
        if (current != null) {
            runCatching { current.stop() }
            runCatching { current.release() }
        }
        runCatching { file?.delete() }
    }
}
