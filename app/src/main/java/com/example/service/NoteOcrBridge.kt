package com.example.service

import android.content.Context
import android.content.Intent
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CameraCapturePurpose {
    NOTE_OCR,
    CAMERA_VISION
}

data class CameraCaptureRequest(
    val id: Long = System.currentTimeMillis(),
    val purpose: CameraCapturePurpose = CameraCapturePurpose.NOTE_OCR,
    val prompt: String = ""
)

/**
 * Lightweight bridge allowing VoiceAgent commands (from UI or WakeWordService)
 * to lazily launch the zero-permission system Camera via MainActivity for either
 * Notebook OCR or Camera Vision ("What is this?" / "Read this bill").
 * Zero CameraX overhead at startup; the system camera releases immediately after capture.
 */
object NoteOcrBridge {
    private val _pendingCaptureRequest = MutableStateFlow<CameraCaptureRequest?>(null)
    val pendingCaptureRequest: StateFlow<CameraCaptureRequest?> = _pendingCaptureRequest.asStateFlow()

    fun requestCameraCapture(
        context: Context,
        purpose: CameraCapturePurpose = CameraCapturePurpose.NOTE_OCR,
        prompt: String = ""
    ) {
        _pendingCaptureRequest.value = CameraCaptureRequest(
            id = System.currentTimeMillis(),
            purpose = purpose,
            prompt = prompt
        )
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_START_NOTE_OCR, true)
            putExtra(EXTRA_CAPTURE_PURPOSE, purpose.name)
            if (prompt.isNotBlank()) putExtra(EXTRA_CAPTURE_PROMPT, prompt)
        }
        runCatching { context.startActivity(intent) }
    }

    fun triggerInCurrentActivity(
        purpose: CameraCapturePurpose = CameraCapturePurpose.NOTE_OCR,
        prompt: String = ""
    ) {
        _pendingCaptureRequest.value = CameraCaptureRequest(
            id = System.currentTimeMillis(),
            purpose = purpose,
            prompt = prompt
        )
    }

    fun consumeRequest(): CameraCaptureRequest? {
        val current = _pendingCaptureRequest.value
        _pendingCaptureRequest.value = null
        return current
    }

    const val EXTRA_START_NOTE_OCR = "com.example.extra.START_NOTE_OCR"
    const val EXTRA_CAPTURE_PURPOSE = "com.example.extra.CAPTURE_PURPOSE"
    const val EXTRA_CAPTURE_PROMPT = "com.example.extra.CAPTURE_PROMPT"
}
