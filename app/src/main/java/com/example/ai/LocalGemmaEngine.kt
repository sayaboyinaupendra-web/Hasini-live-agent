package com.example.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.GeminiDiagnosticsLog
import com.example.data.OfflineModelStore
import com.example.model.VoiceLanguage
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.ProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.Executor

enum class LocalGemmaStatus(val label: String) {
    NOT_CONFIGURED("Not Configured"),
    MODEL_MISSING("Model Missing"),
    READY("Ready"),
    LOADING("Loading…"),
    LOADED("Loaded"),
    ERROR("Error")
}

data class LocalGemmaRuntimeState(
    val status: LocalGemmaStatus = LocalGemmaStatus.NOT_CONFIGURED,
    val fileName: String = "",
    val sizeMb: Long = 0L,
    val detail: String = "",
    val backend: String = ""
)

/**
 * Optional on-device Gemma offline LLM powered by MediaPipe LLM Inference (`tasks-genai`).
 *
 * - Never bundles large model files inside the APK.
 * - Loads a user-downloaded `.task` or `.bin` model from app-specific external storage
 *   (`getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)/models/`) or imported via SAF.
 * - Runs all file I/O, model loading, and inference strictly on [Dispatchers.IO] behind a [Mutex]
 *   so UI and `WakeWordService` never freeze.
 * - Guards cleanly against missing files, `OutOfMemoryError`, and unsupported hardware/ABI.
 */
object LocalGemmaEngine {

    private const val TAG = "LocalGemmaEngine"
    private const val MAX_TOKENS = 256
    private const val DEFAULT_TEMPERATURE = 0.4f
    private const val STRUCTURED_TEMPERATURE = 0.4f
    private const val DEFAULT_TOP_K = 20
    private const val DEFAULT_TOP_P = 0.9f
    private const val INFERENCE_TIMEOUT_MS = 15_000L
    private const val COPY_BUFFER_BYTES = 1024 * 64
    private const val MIN_REQUIRED_FREE_MB = 250L

    private val mutex = Mutex()
    private val directExecutor = Executor { runnable -> runnable.run() }

    @Volatile
    private var llmInference: LlmInference? = null

    @Volatile
    private var loadedModelPath: String? = null

    @Volatile
    private var activeBackend: LlmInference.Backend? = null

    private val _runtimeState = MutableStateFlow(LocalGemmaRuntimeState())
    val runtimeState: StateFlow<LocalGemmaRuntimeState> = _runtimeState.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    fun isLoaded(): Boolean = llmInference != null && !loadedModelPath.isNullOrBlank()

    fun isModelAvailable(context: Context): Boolean = resolveModelFile(context) != null

    fun resolveModelFile(context: Context): File? {
        val store = OfflineModelStore(context)
        val savedPath = store.getModelPath()
        if (savedPath.isNotBlank()) {
            val savedFile = File(savedPath)
            if (savedFile.isFile && savedFile.length() > 0L) return savedFile
        }
        val discovered = OfflineModelStore.discoverDownloadedModel(context)
        if (discovered != null && discovered.isFile && discovered.length() > 0L) {
            store.saveModelFile(discovered, "Ready")
            return discovered
        }
        return null
    }

    fun refreshStatus(context: Context) {
        val store = OfflineModelStore(context)
        val savedPath = store.getModelPath()
        val file = resolveModelFile(context)
        val loaded = isLoaded()
        when {
            loaded && file != null -> {
                val backendName = activeBackend?.name ?: "DEFAULT"
                _runtimeState.value = LocalGemmaRuntimeState(
                    status = LocalGemmaStatus.LOADED,
                    fileName = file.name,
                    sizeMb = toMb(file.length()),
                    detail = "Loaded on device ($backendName) and ready for offline replies.",
                    backend = backendName
                )
            }
            file != null -> {
                _runtimeState.value = LocalGemmaRuntimeState(
                    status = LocalGemmaStatus.READY,
                    fileName = file.name,
                    sizeMb = toMb(file.length()),
                    detail = "Model found on device. Loads automatically on offline fallback."
                )
            }
            savedPath.isNotBlank() -> {
                _runtimeState.value = LocalGemmaRuntimeState(
                    status = LocalGemmaStatus.MODEL_MISSING,
                    fileName = store.getFileName().ifBlank { File(savedPath).name },
                    sizeMb = store.getSizeMb(),
                    detail = "Selected model file was moved or deleted. Please select it again."
                )
            }
            else -> {
                _runtimeState.value = LocalGemmaRuntimeState(
                    status = LocalGemmaStatus.NOT_CONFIGURED,
                    fileName = "",
                    sizeMb = 0L,
                    detail = ""
                )
            }
        }
    }

    suspend fun importModelFromUri(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val store = OfflineModelStore(appCtx)
        val rawName = queryDisplayName(appCtx, uri)
            ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .orEmpty()
            .ifBlank { "gemma-offline.task" }
        val isSupported = rawName.endsWith(".task", ignoreCase = true) ||
            rawName.endsWith(".bin", ignoreCase = true)
        if (!isSupported) {
            return@withContext Result.failure(
                IllegalArgumentException("Please select a MediaPipe .task or .bin Gemma model file.")
            )
        }

        val modelsDir = OfflineModelStore.getModelsDirectory(appCtx)
        val freeMb = toMb(modelsDir.usableSpace)
        if (freeMb in 1 until MIN_REQUIRED_FREE_MB) {
            return@withContext Result.failure(
                IllegalStateException("Not enough storage space (${freeMb} MB free). Free up space and retry.")
            )
        }

        _runtimeState.value = LocalGemmaRuntimeState(
            status = LocalGemmaStatus.LOADING,
            fileName = rawName,
            sizeMb = 0L,
            detail = "Importing model into app storage…"
        )

        val destFile = File(modelsDir, rawName)
        val tempFile = File(modelsDir, "$rawName.part")
        return@withContext try {
            val input = appCtx.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(
                    IllegalStateException("Unable to read selected file.")
                )
            input.use { inStream ->
                FileOutputStream(tempFile).use { outStream ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var read: Int
                    while (inStream.read(buffer).also { read = it } != -1) {
                        outStream.write(buffer, 0, read)
                    }
                    outStream.flush()
                }
            }
            if (tempFile.length() <= 0L) {
                tempFile.delete()
                refreshStatus(appCtx)
                return@withContext Result.failure(
                    IllegalStateException("Selected model file appears to be empty.")
                )
            }
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            // Unload any previously loaded engine so the new file loads cleanly next time
            unloadInternal()
            store.saveModelFile(destFile, "Ready")
            refreshStatus(appCtx)
            Result.success(destFile)
        } catch (e: OutOfMemoryError) {
            tempFile.delete()
            val msg = "Device ran out of memory while importing the model."
            _runtimeState.value = LocalGemmaRuntimeState(
                status = LocalGemmaStatus.ERROR,
                fileName = rawName,
                detail = msg
            )
            Result.failure(RuntimeException(msg, e))
        } catch (e: Exception) {
            tempFile.delete()
            val msg = e.localizedMessage ?: "Failed to import model file."
            Log.w(TAG, "Import failed: $msg", e)
            _runtimeState.value = LocalGemmaRuntimeState(
                status = LocalGemmaStatus.ERROR,
                fileName = rawName,
                detail = msg
            )
            Result.failure(e)
        }
    }

    suspend fun loadModel(context: Context, path: String? = null): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val appCtx = context.applicationContext
            val store = OfflineModelStore(appCtx)
            val modelFile = if (!path.isNullOrBlank()) File(path) else resolveModelFile(appCtx)
            if (modelFile == null || !modelFile.isFile || modelFile.length() <= 0L) {
                _runtimeState.value = LocalGemmaRuntimeState(
                    status = LocalGemmaStatus.MODEL_MISSING,
                    fileName = store.getFileName(),
                    sizeMb = store.getSizeMb(),
                    detail = "Model file not found. Select a .task or .bin file in Settings."
                )
                return@withLock Result.failure(
                    IllegalStateException("Local Gemma model file not found.")
                )
            }

            if (llmInference != null && loadedModelPath == modelFile.absolutePath) {
                return@withLock Result.success(modelFile.name)
            }

            unloadInternal()
            _runtimeState.value = LocalGemmaRuntimeState(
                status = LocalGemmaStatus.LOADING,
                fileName = modelFile.name,
                sizeMb = toMb(modelFile.length()),
                detail = "Loading on-device Gemma model into memory…"
            )

            val backendCandidates = resolveBackendCandidates(modelFile.name)
            var lastError: Throwable? = null

            for ((index, backend) in backendCandidates.withIndex()) {
                val isLastAttempt = index == backendCandidates.lastIndex
                val backendLabel = backend.name
                var candidateEngine: LlmInference? = null
                try {
                    val options = buildInferenceOptions(modelFile.absolutePath, backend)
                    candidateEngine = LlmInference.createFromOptions(appCtx, options)
                    llmInference = candidateEngine
                    loadedModelPath = modelFile.absolutePath
                    activeBackend = backend
                    val fellBackToCpu = index > 0 && backend == LlmInference.Backend.CPU
                    val statusNote = if (fellBackToCpu) "Loaded (CPU)" else "Loaded ($backendLabel)"
                    store.saveModelFile(modelFile, statusNote)
                    _runtimeState.value = LocalGemmaRuntimeState(
                        status = LocalGemmaStatus.LOADED,
                        fileName = modelFile.name,
                        sizeMb = toMb(modelFile.length()),
                        detail = if (fellBackToCpu) {
                            "Loaded on CPU fallback and ready for offline replies."
                        } else {
                            "Loaded on device ($backendLabel) and ready for offline replies."
                        },
                        backend = backendLabel
                    )
                    GeminiDiagnosticsLog.recordSuccess(
                        "Offline Gemma Loaded (${modelFile.name} • $backendLabel)"
                    )
                    return@withLock Result.success(modelFile.name)
                } catch (e: OutOfMemoryError) {
                    runCatching { candidateEngine?.close() }
                    unloadInternal()
                    lastError = e
                    Log.w(TAG, "OOM loading ${modelFile.name} on $backendLabel", e)
                    if (!isLastAttempt && backend != LlmInference.Backend.CPU) {
                        Log.i(TAG, "Retrying ${modelFile.name} on CPU fallback…")
                        continue
                    }
                    val msg = "Not enough RAM to load ${modelFile.name}. Try a smaller 1B quantized model."
                    GeminiDiagnosticsLog.recordFailure("Offline Gemma", null, msg)
                    _runtimeState.value = LocalGemmaRuntimeState(
                        status = LocalGemmaStatus.ERROR,
                        fileName = modelFile.name,
                        sizeMb = toMb(modelFile.length()),
                        detail = msg
                    )
                    return@withLock Result.failure(RuntimeException(msg, e))
                } catch (e: UnsatisfiedLinkError) {
                    runCatching { candidateEngine?.close() }
                    unloadInternal()
                    lastError = e
                    val msg = "On-device Gemma is not supported on this device architecture."
                    Log.w(TAG, msg, e)
                    GeminiDiagnosticsLog.recordFailure("Offline Gemma", null, msg)
                    _runtimeState.value = LocalGemmaRuntimeState(
                        status = LocalGemmaStatus.ERROR,
                        fileName = modelFile.name,
                        sizeMb = toMb(modelFile.length()),
                        detail = msg
                    )
                    return@withLock Result.failure(RuntimeException(msg, e))
                } catch (e: Exception) {
                    runCatching { candidateEngine?.close() }
                    unloadInternal()
                    lastError = e
                    Log.w(TAG, "Failed loading ${modelFile.name} on $backendLabel: ${e.localizedMessage}", e)
                    if (!isLastAttempt && backend != LlmInference.Backend.CPU) {
                        Log.i(TAG, "Falling back to CPU backend for ${modelFile.name}…")
                        continue
                    }
                }
            }

            val fallbackErr = lastError
            val msg = "Could not load Gemma model: ${fallbackErr?.localizedMessage ?: fallbackErr?.javaClass?.simpleName ?: "Unknown error"}"
            GeminiDiagnosticsLog.recordFailure("Offline Gemma", null, msg)
            _runtimeState.value = LocalGemmaRuntimeState(
                status = LocalGemmaStatus.ERROR,
                fileName = modelFile.name,
                sizeMb = toMb(modelFile.length()),
                detail = msg
            )
            return@withLock Result.failure(fallbackErr ?: IllegalStateException(msg))
        }
    }

    suspend fun generateResponse(
        prompt: String,
        context: Context? = null,
        preferredLanguage: VoiceLanguage = VoiceLanguage.TELUGU,
        structuredMode: Boolean = false,
        agentName: String = "Hasini",
        onPartialResult: ((String) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (llmInference == null && context != null) {
            val loadResult = loadModel(context)
            if (loadResult.isFailure) {
                return@withContext Result.failure(
                    loadResult.exceptionOrNull()
                        ?: IllegalStateException("Local Gemma model is not loaded.")
                )
            }
        }

        mutex.withLock {
            val engine = llmInference
                ?: return@withLock Result.failure(
                    IllegalStateException("Local Gemma model is not loaded.")
                )

            val wrappedPrompt = buildSystemWrappedPrompt(
                userPrompt = prompt,
                preferredLanguage = preferredLanguage,
                structuredMode = structuredMode,
                agentName = agentName
            )

            var session: LlmInferenceSession? = null
            val partialBuffer = StringBuilder()
            _streamingReply.value = ""

            return@withLock try {
                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTopK(DEFAULT_TOP_K)
                    .setTopP(DEFAULT_TOP_P)
                    .setTemperature(if (structuredMode) STRUCTURED_TEMPERATURE else DEFAULT_TEMPERATURE)
                    .build()
                session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
                session.addQueryChunk(wrappedPrompt)

                val deferred = CompletableDeferred<String>()
                val lock = Any()
                val activeSession = session

                val listener = ProgressListener<String> { partial, done ->
                    val emitText: String?
                    synchronized(lock) {
                        if (!partial.isNullOrEmpty()) {
                            partialBuffer.append(partial)
                        }
                        emitText = partialBuffer.toString().let { acc ->
                            if (structuredMode) acc else cleanForSpeech(acc)
                        }
                    }
                    if (!emitText.isNullOrBlank()) {
                        _streamingReply.value = emitText
                        onPartialResult?.invoke(emitText)
                    }
                    if (done && !deferred.isCompleted) {
                        val finalText = synchronized(lock) { partialBuffer.toString() }
                        deferred.complete(finalText)
                    }
                }

                val future = activeSession.generateResponseAsync(listener)
                future.addListener({
                    if (!deferred.isCompleted) {
                        try {
                            val resultText = future.get().orEmpty()
                            val combined = synchronized(lock) {
                                if (partialBuffer.isNotEmpty()) partialBuffer.toString() else resultText
                            }
                            deferred.complete(combined)
                        } catch (ce: CancellationException) {
                            deferred.completeExceptionally(ce)
                        } catch (t: Throwable) {
                            deferred.completeExceptionally(t.cause ?: t)
                        }
                    }
                }, directExecutor)

                val rawResult = withTimeoutOrNull(INFERENCE_TIMEOUT_MS) {
                    deferred.await()
                }

                if (rawResult == null) {
                    runCatching { activeSession.cancelGenerateResponseAsync() }
                    runCatching { future.cancel(true) }
                    val timeoutMsg = "Local Gemma timed out after ${INFERENCE_TIMEOUT_MS / 1000}s; falling back to Offline Brain."
                    Log.w(TAG, timeoutMsg)
                    GeminiDiagnosticsLog.recordFailure("Offline Gemma", null, timeoutMsg)
                    if (context != null) {
                        val fallback = OfflineKnowledgeBrain.answerOffline(
                            context = context,
                            question = prompt,
                            preferredLanguage = preferredLanguage,
                            agentName = agentName
                        )
                        onPartialResult?.invoke(fallback.text)
                        Result.success(fallback.text)
                    } else {
                        Result.failure(IllegalStateException(timeoutMsg))
                    }
                } else {
                    val trimmed = rawResult.trim()
                    val cleaned = if (structuredMode) trimmed else cleanForSpeech(trimmed)
                    if (cleaned.isBlank()) {
                        if (context != null) {
                            val fallback = OfflineKnowledgeBrain.answerOffline(
                                context = context,
                                question = prompt,
                                preferredLanguage = preferredLanguage,
                                agentName = agentName
                            )
                            onPartialResult?.invoke(fallback.text)
                            Result.success(fallback.text)
                        } else {
                            Result.failure(IllegalStateException("Local Gemma returned an empty reply."))
                        }
                    } else {
                        GeminiDiagnosticsLog.recordEngineUsed("Offline Gemma")
                        Result.success(cleaned)
                    }
                }
            } catch (e: OutOfMemoryError) {
                unloadInternal()
                val msg = "Out of memory during on-device Gemma inference."
                Log.w(TAG, msg, e)
                GeminiDiagnosticsLog.recordFailure("Offline Gemma", null, msg)
                _runtimeState.value = _runtimeState.value.copy(
                    status = LocalGemmaStatus.ERROR,
                    detail = msg
                )
                Result.failure(RuntimeException(msg, e))
            } catch (e: Exception) {
                val msg = "Local Gemma inference error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                Log.w(TAG, msg, e)
                GeminiDiagnosticsLog.recordFailure("Offline Gemma", null, msg)
                Result.failure(e)
            } finally {
                _streamingReply.value = ""
                runCatching { session?.close() }
            }
        }
    }

    suspend fun unloadModel(context: Context? = null, clearSavedConfig: Boolean = false) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                unloadInternal()
                if (clearSavedConfig && context != null) {
                    val store = OfflineModelStore(context)
                    val path = store.getModelPath()
                    if (path.isNotBlank()) {
                        val file = File(path)
                        val modelsDir = OfflineModelStore.getModelsDirectory(context)
                        if (file.exists() && file.absolutePath.startsWith(modelsDir.absolutePath)) {
                            runCatching { file.delete() }
                        }
                    }
                    store.clear()
                }
                if (context != null) {
                    refreshStatus(context)
                } else {
                    _runtimeState.value = _runtimeState.value.copy(
                        status = LocalGemmaStatus.NOT_CONFIGURED,
                        detail = ""
                    )
                }
            }
        }
    }

    private fun resolveBackendCandidates(fileName: String): List<LlmInference.Backend> {
        val lower = fileName.lowercase()
        return when {
            lower.contains("cpu") -> listOf(LlmInference.Backend.CPU)
            lower.contains("gpu") -> listOf(LlmInference.Backend.GPU, LlmInference.Backend.CPU)
            else -> listOf(LlmInference.Backend.DEFAULT, LlmInference.Backend.CPU)
        }
    }

    private fun buildInferenceOptions(
        modelPath: String,
        backend: LlmInference.Backend
    ): LlmInference.LlmInferenceOptions =
        LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(MAX_TOKENS)
            .setMaxTopK(DEFAULT_TOP_K)
            .setPreferredBackend(backend)
            .build()

    private fun unloadInternal() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedModelPath = null
        activeBackend = null
    }

    private fun buildSystemWrappedPrompt(
        userPrompt: String,
        preferredLanguage: VoiceLanguage,
        structuredMode: Boolean,
        agentName: String
    ): String {
        val name = agentName.trim().ifBlank { "Hasini" }
        val instruction = if (structuredMode) {
            when (preferredLanguage) {
                VoiceLanguage.TELUGU ->
                    "You are $name, an offline Telugu & English assistant. Answer in clear, formal, well-structured Telugu (with English terms where helpful) for legal, complaint, or report drafts. Be concise and practical."
                VoiceLanguage.ENGLISH ->
                    "You are $name, an offline assistant fluent in English and Telugu. Answer in clear, formal, well-structured English for legal, complaint, or report drafts. Be concise and practical."
            }
        } else {
            when (preferredLanguage) {
                VoiceLanguage.TELUGU ->
                    "You are $name, the user's loyal Telugu best friend ('Sare mama' friendly tone). Reply briefly in natural, warm Telugu (1 to 3 sentences). No markdown symbols."
                VoiceLanguage.ENGLISH ->
                    "You are $name, the user's loyal best friend ('Sare mama' friendly tone). Reply briefly in natural, warm English (1 to 3 sentences). No markdown symbols."
            }
        }
        // Keep prompt clean without raw User:/Assistant: markers so MediaPipe .task
        // bundles (Gemma 3 / 3n) apply their embedded chat template without double-wrapping.
        return "$instruction\n\n${userPrompt.trim()}"
    }

    private fun cleanForSpeech(raw: String): String = raw
        .replace(Regex("```[a-zA-Z]*\\s*"), "")
        .replace("```", "")
        .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
        .replace(Regex("[*_#`]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }.getOrNull()

    private fun toMb(bytes: Long): Long =
        (bytes / (1024L * 1024L)).coerceAtLeast(if (bytes > 0L) 1L else 0L)
}
