package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface VoiceCaptureOutcome {
    data class Success(val vector: FloatArray) : VoiceCaptureOutcome
    data class Failure(val userMessage: String) : VoiceCaptureOutcome
}

/**
 * Lightweight on-device speaker fingerprinting using 13-coefficient MFCC + spectral summary
 * extracted from 16 kHz mono 16-bit PCM audio. Runs entirely offline with zero external libraries.
 */
object VoiceFingerprintExtractor {
    private const val TAG = "VoiceFingerprint"
    const val SAMPLE_RATE = 16_000
    const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
    const val AUDIO_ENCODING = AudioFormat.ENCODING_PCM_16BIT
    const val AUDIO_SOURCE = MediaRecorder.AudioSource.VOICE_RECOGNITION
    private const val FRAME_SIZE = 400 // 25 ms @ 16 kHz
    private const val FRAME_HOP = 160 // 10 ms @ 16 kHz
    private const val FFT_SIZE = 512
    private const val NUM_MEL_FILTERS = 20
    const val NUM_MFCC = 13
    private const val TARGET_RMS = 0.10
    private const val MIN_ACTIVE_RMS = 0.006
    private const val SILENCE_PAD_FRAMES = 2

    private val hammingWindow: DoubleArray by lazy {
        DoubleArray(FRAME_SIZE) { n ->
            0.54 - 0.46 * cos((2.0 * PI * n) / (FRAME_SIZE - 1))
        }
    }

    private val melFilterbank: Array<DoubleArray> by lazy { buildMelFilterbank() }

    /**
     * Records a short voice sample via [AudioRecord] on an IO thread using consistent sample rate,
     * channel config, audio source, and normalization, and returns its MFCC centroid vector.
     * Returns a friendly message (no raw error codes) on any failure.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordAndExtract(durationMs: Long = 2_200L): VoiceCaptureOutcome = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_ENCODING)
        if (minBuf <= 0) {
            return@withContext VoiceCaptureOutcome.Failure("Microphone is unavailable on this device.")
        }

        val targetSamples = ((SAMPLE_RATE * durationMs) / 1000L).toInt().coerceAtLeast(SAMPLE_RATE / 2)
        val pcmBuffer = ShortArray(targetSamples)
        var recorder: AudioRecord? = null

        try {
            recorder = AudioRecord(
                AUDIO_SOURCE,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_ENCODING,
                maxOf(minBuf * 2, FRAME_SIZE * 4)
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext VoiceCaptureOutcome.Failure("Could not access microphone. Please try again.")
            }

            recorder.startRecording()
            var readTotal = 0
            val chunk = ShortArray(1024)
            val deadline = System.currentTimeMillis() + durationMs + 600L

            while (readTotal < targetSamples && System.currentTimeMillis() < deadline) {
                val toRead = minOf(chunk.size, targetSamples - readTotal)
                val count = recorder.read(chunk, 0, toRead)
                if (count > 0) {
                    System.arraycopy(chunk, 0, pcmBuffer, readTotal, count)
                    readTotal += count
                } else {
                    break
                }
            }

            if (readTotal < SAMPLE_RATE / 4) {
                return@withContext VoiceCaptureOutcome.Failure("Voice sample was too short. Please speak clearly.")
            }

            val trimmed = if (readTotal == pcmBuffer.size) pcmBuffer else pcmBuffer.copyOf(readTotal)
            val vector = extractFromPcm16(trimmed)
                ?: return@withContext VoiceCaptureOutcome.Failure("Voice sounded too quiet. Please speak closer to the mic.")

            VoiceCaptureOutcome.Success(vector)
        } catch (se: SecurityException) {
            Log.w(TAG, "Microphone permission denied during voice capture", se)
            VoiceCaptureOutcome.Failure("Please allow microphone permission in Settings.")
        } catch (e: Exception) {
            Log.w(TAG, "Voice capture failed", e)
            VoiceCaptureOutcome.Failure("Could not capture voice sample. Please try again.")
        } finally {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    /**
     * Converts raw little-endian 16-bit PCM bytes (such as from RecognitionListener.onBufferReceived)
     * into a normalized MFCC vector using the exact same preprocessing pipeline as enrollment.
     */
    fun extractFromPcmBytes(bytes: ByteArray): FloatArray? {
        if (bytes.size < FRAME_SIZE * 6) return null
        val sampleCount = bytes.size / 2
        val shorts = ShortArray(sampleCount) { i ->
            val low = bytes[i * 2].toInt() and 0xFF
            val high = bytes[i * 2 + 1].toInt()
            ((high shl 8) or low).toShort()
        }
        return extractFromPcm16(shorts)
    }

    /**
     * Extracts an L2-normalized 13-dim MFCC vector after:
     * 1. DC-offset removal
     * 2. Leading & trailing silence trimming
     * 3. RMS amplitude normalization (distance & volume consistency)
     * 4. Pre-emphasis filtering & internal silence frame gating
     */
    fun extractFromPcm16(samples: ShortArray): FloatArray? {
        if (samples.size < FRAME_SIZE * 4) return null

        // 1. Convert to [-1, 1] and remove DC offset.
        val raw = DoubleArray(samples.size)
        var mean = 0.0
        for (i in samples.indices) {
            val v = samples[i] / 32768.0
            raw[i] = v
            mean += v
        }
        mean /= samples.size
        for (i in raw.indices) {
            raw[i] -= mean
        }

        // 2. Trim leading and trailing silence using frame RMS.
        val trimmed = trimLeadingTrailingSilence(raw) ?: return null
        if (trimmed.size < FRAME_SIZE * 3) return null

        // 3. Normalize overall RMS loudness so soft/far vs loud/close speech align closely.
        var totalSq = 0.0
        for (v in trimmed) totalSq += v * v
        val overallRms = sqrt(totalSq / trimmed.size)
        if (overallRms < MIN_ACTIVE_RMS * 0.5) return null
        val gain = (TARGET_RMS / overallRms).coerceIn(0.2, 12.0)

        // 4. Pre-emphasis filter (0.97) on the normalized signal.
        val signal = DoubleArray(trimmed.size)
        var prev = 0.0
        for (i in trimmed.indices) {
            val cur = (trimmed[i] * gain).coerceIn(-1.0, 1.0)
            signal[i] = cur - 0.97 * prev
            prev = cur
        }

        // Per-frame RMS so internal quiet pause frames are skipped.
        val frameRmsList = ArrayList<Pair<Int, Double>>()
        var maxRms = 0.0
        var pos = 0
        while (pos + FRAME_SIZE <= signal.size) {
            var sumSq = 0.0
            for (i in 0 until FRAME_SIZE) {
                val v = signal[pos + i]
                sumSq += v * v
            }
            val rms = sqrt(sumSq / FRAME_SIZE)
            if (rms > maxRms) maxRms = rms
            frameRmsList.add(pos to rms)
            pos += FRAME_HOP
        }

        if (maxRms < 0.015) return null
        val energyThreshold = maxOf(0.010, maxRms * 0.16)

        val mfccSum = DoubleArray(NUM_MFCC)
        var voicedFrames = 0
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val melEnergies = DoubleArray(NUM_MEL_FILTERS)

        for ((start, rms) in frameRmsList) {
            if (rms < energyThreshold) continue
            real.fill(0.0)
            imag.fill(0.0)
            for (i in 0 until FRAME_SIZE) {
                real[i] = signal[start + i] * hammingWindow[i]
            }

            fft(real, imag)

            val specBins = FFT_SIZE / 2 + 1
            val power = DoubleArray(specBins) { k ->
                val re = real[k]
                val im = imag[k]
                (re * re + im * im) / FFT_SIZE
            }

            for (m in 0 until NUM_MEL_FILTERS) {
                var e = 0.0
                val filter = melFilterbank[m]
                for (k in 0 until specBins) {
                    e += power[k] * filter[k]
                }
                melEnergies[m] = ln(maxOf(e, 1e-10))
            }

            // DCT-II producing MFCC coefficients 1..NUM_MFCC (skipping C0 loudness for volume invariance).
            for (c in 1..NUM_MFCC) {
                var sum = 0.0
                for (m in 0 until NUM_MEL_FILTERS) {
                    sum += melEnergies[m] * cos(PI * c * (m + 0.5) / NUM_MEL_FILTERS)
                }
                mfccSum[c - 1] += sum
            }
            voicedFrames += 1
        }

        if (voicedFrames < 4) return null

        val avg = FloatArray(NUM_MFCC) { i -> (mfccSum[i] / voicedFrames).toFloat() }
        return l2Normalize(avg)
    }

    private fun trimLeadingTrailingSilence(raw: DoubleArray): DoubleArray? {
        if (raw.size < FRAME_SIZE * 2) return null
        val frameStarts = ArrayList<Int>()
        val frameRms = ArrayList<Double>()
        var maxRms = 0.0
        var pos = 0
        while (pos + FRAME_SIZE <= raw.size) {
            var sumSq = 0.0
            for (i in 0 until FRAME_SIZE) {
                val v = raw[pos + i]
                sumSq += v * v
            }
            val rms = sqrt(sumSq / FRAME_SIZE)
            if (rms > maxRms) maxRms = rms
            frameStarts.add(pos)
            frameRms.add(rms)
            pos += FRAME_HOP
        }
        if (maxRms < MIN_ACTIVE_RMS) return null

        val gate = maxOf(MIN_ACTIVE_RMS, maxRms * 0.14)
        val firstActive = frameRms.indexOfFirst { it >= gate }
        val lastActive = frameRms.indexOfLast { it >= gate }
        if (firstActive < 0 || lastActive < firstActive) return null

        val startFrame = (firstActive - SILENCE_PAD_FRAMES).coerceAtLeast(0)
        val endFrame = (lastActive + SILENCE_PAD_FRAMES).coerceAtMost(frameStarts.lastIndex)
        val startSample = frameStarts[startFrame]
        val endSample = (frameStarts[endFrame] + FRAME_SIZE).coerceAtMost(raw.size)
        return raw.copyOfRange(startSample, endSample)
    }

    fun averageCentroid(vectors: List<FloatArray>): FloatArray {
        val dim = vectors.firstOrNull()?.size ?: NUM_MFCC
        val sum = FloatArray(dim)
        for (vec in vectors) {
            for (i in 0 until minOf(dim, vec.size)) {
                sum[i] += vec[i]
            }
        }
        return l2Normalize(sum)
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-8) (dot / denom).toFloat() else 0f
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq)
        if (norm < 1e-8) return vec
        return FloatArray(vec.size) { i -> (vec[i] / norm).toFloat() }
    }

    private fun buildMelFilterbank(): Array<DoubleArray> {
        val lowFreq = 80.0
        val highFreq = (SAMPLE_RATE / 2).toDouble()
        val lowMel = hzToMel(lowFreq)
        val highMel = hzToMel(highFreq)
        val numPoints = NUM_MEL_FILTERS + 2
        val melPoints = DoubleArray(numPoints) { i ->
            lowMel + (highMel - lowMel) * i / (numPoints - 1)
        }
        val bins = IntArray(numPoints) { i ->
            val hz = melToHz(melPoints[i])
            (((FFT_SIZE + 1) * hz) / SAMPLE_RATE).toInt().coerceIn(0, FFT_SIZE / 2)
        }

        val specBins = FFT_SIZE / 2 + 1
        return Array(NUM_MEL_FILTERS) { m ->
            val filter = DoubleArray(specBins)
            val left = bins[m]
            val center = bins[m + 1]
            val right = bins[m + 2]
            if (center > left) {
                for (k in left until center) {
                    filter[k] = (k - left).toDouble() / (center - left)
                }
            }
            if (right > center) {
                for (k in center..right) {
                    filter[k] = (right - k).toDouble() / (right - center)
                }
            }
            filter
        }
    }

    private fun hzToMel(hz: Double): Double = 2595.0 * kotlin.math.log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0)

    // In-place radix-2 Cooley-Tukey FFT.
    private fun fft(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wlenRe = cos(angle)
            val wlenIm = sin(angle)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + len / 2] * wRe - imag[i + k + len / 2] * wIm
                    val vIm = real[i + k + len / 2] * wIm + imag[i + k + len / 2] * wRe
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + len / 2] = uRe - vRe
                    imag[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    val nextWIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                    wIm = nextWIm
                }
                i += len
            }
            len = len shl 1
        }
    }
}
