package com.example.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.EqualizerDefaults
import com.example.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Custom internal 16-bit PCM DSP AudioProcessor attached directly to Media3's DefaultAudioSink.
 * Combines a Biquad Low-Shelf Subwoofer Boost, 10-Band Biquad Peaking EQ, Pre-Amp Gain, and
 * Soft Limiter so audio never stops, mutes, or hard-clips when toggling EQ or presets.
 */
@UnstableApi
class EqualizerAudioProcessor : BaseAudioProcessor() {

    private class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    )

    private class ChannelFilterBank(totalFilters: Int) {
        val z1 = DoubleArray(totalFilters)
        val z2 = DoubleArray(totalFilters)

        fun reset() {
            z1.fill(0.0)
            z2.fill(0.0)
        }
    }

    private val bandCount = EqualizerDefaults.BAND_FREQUENCIES_HZ.size
    private val totalFilters = bandCount + 1 // 10 peaking bands + 1 subwoofer low-shelf

    @Volatile
    private var dspEnabled: Boolean = true

    @Volatile
    private var currentBandsDb: FloatArray = FloatArray(bandCount)

    @Volatile
    private var currentSubwooferPercent: Float = 20f

    @Volatile
    private var currentPreAmpDb: Float = 0f

    private val activeCoeffsRef = java.util.concurrent.atomic.AtomicReference<Array<BiquadCoeffs>>(emptyArray())

    @Volatile
    private var preAmpLinear: Double = 1.0

    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    private var channelBanks: Array<ChannelFilterBank> = emptyArray()

    private val _eqState = MutableStateFlow(EqualizerState())
    val eqState: StateFlow<EqualizerState> = _eqState.asStateFlow()

    init {
        recomputeCoefficients()
    }

    fun applyState(state: EqualizerState) {
        _eqState.value = state
        dspEnabled = state.isEnabled
        val bands = FloatArray(bandCount) { idx ->
            state.bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        currentBandsDb = bands
        currentSubwooferPercent = state.subwooferPercent.coerceIn(0f, 100f)
        currentPreAmpDb = state.preAmpDb.coerceIn(-12f, 12f)
        recomputeCoefficients()
    }

    fun setBandGainRealtime(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until bandCount) return
        val clamped = gainDb.coerceIn(-12f, 12f)
        currentBandsDb[bandIndex] = clamped
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val existing = activeCoeffsRef.get()
        if (existing.size == totalFilters) {
            val updated = existing.copyOf()
            updated[bandIndex + 1] = computePeakingEq(
                freqHz = EqualizerDefaults.BAND_FREQUENCIES_HZ[bandIndex].toDouble(),
                sampleRate = sr,
                gainDb = clamped.toDouble(),
                q = 1.41
            )
            activeCoeffsRef.set(updated)
        } else {
            recomputeCoefficients()
        }
    }

    fun setSubwooferRealtime(percent: Float) {
        val clamped = percent.coerceIn(0f, 100f)
        currentSubwooferPercent = clamped
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val existing = activeCoeffsRef.get()
        if (existing.size == totalFilters) {
            val updated = existing.copyOf()
            val subGainDb = (clamped / 100.0) * 10.5
            updated[0] = computeLowShelf(freqHz = 82.0, sampleRate = sr, gainDb = subGainDb, slope = 0.75)
            activeCoeffsRef.set(updated)
        } else {
            recomputeCoefficients()
        }
    }

    fun setPreAmpRealtime(preAmpDb: Float) {
        val clamped = preAmpDb.coerceIn(-12f, 12f)
        currentPreAmpDb = clamped
        preAmpLinear = 10.0.pow(clamped.toDouble() / 20.0)
    }

    private fun recomputeCoefficients() {
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val list = Array(totalFilters) { idx ->
            if (idx == 0) {
                val subGainDb = (currentSubwooferPercent / 100.0) * 10.5
                computeLowShelf(freqHz = 82.0, sampleRate = sr, gainDb = subGainDb, slope = 0.75)
            } else {
                val bandIdx = idx - 1
                val centerFreq = EqualizerDefaults.BAND_FREQUENCIES_HZ[bandIdx].toDouble()
                val gainDb = currentBandsDb[bandIdx].toDouble()
                computePeakingEq(freqHz = centerFreq, sampleRate = sr, gainDb = gainDb, q = 1.41)
            }
        }
        activeCoeffsRef.set(list)
        preAmpLinear = 10.0.pow(currentPreAmpDb.toDouble() / 20.0)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        channelBanks = Array(channelCount) { ChannelFilterBank(totalFilters) }
        recomputeCoefficients()
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        return outputAudioFormat != AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val outputBuffer = replaceOutputBuffer(remaining)

        val coeffs = activeCoeffsRef.get()
        if (!dspEnabled || channelBanks.size != channelCount || coeffs.size != totalFilters) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val banks = channelBanks
        val channels = channelCount
        val gain = preAmpLinear

        var channelIdx = 0
        while (inputBuffer.remaining() >= 2) {
            val rawSample = inputBuffer.short
            var x = rawSample / 32768.0
            val bank = banks[channelIdx]

            for (f in 0 until totalFilters) {
                val c = coeffs[f]
                val y = c.b0 * x + bank.z1[f]
                bank.z1[f] = c.b1 * x - c.a1 * y + bank.z2[f]
                bank.z2[f] = c.b2 * x - c.a2 * y
                // Guard against numerical instability on malformed streams
                if (!y.isFinite()) {
                    bank.reset()
                    x = rawSample / 32768.0
                    break
                }
                x = y
            }

            // Pre-amp + Soft Limiter (smooth saturation above 0.82 to prevent clipping/muting)
            var out = x * gain
            val absOut = abs(out)
            if (absOut > 0.82) {
                val sign = if (out >= 0.0) 1.0 else -1.0
                out = sign * (0.82 + 0.18 * tanh((absOut - 0.82) / 0.18))
            }
            val pcm = (out * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
            outputBuffer.putShort(pcm)

            channelIdx++
            if (channelIdx >= channels) {
                channelIdx = 0
            }
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    override fun onFlush() {
        channelBanks.forEach { it.reset() }
    }

    override fun onReset() {
        channelBanks = emptyArray()
    }

    private fun computePeakingEq(
        freqHz: Double,
        sampleRate: Double,
        gainDb: Double,
        q: Double
    ): BiquadCoeffs {
        if (abs(gainDb) < 0.05 || freqHz >= sampleRate * 0.48) {
            return BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0)
        }
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * freqHz / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha / a

        return BiquadCoeffs(
            b0 = b0 / a0,
            b1 = b1 / a0,
            b2 = b2 / a0,
            a1 = a1 / a0,
            a2 = a2 / a0
        )
    }

    private fun computeLowShelf(
        freqHz: Double,
        sampleRate: Double,
        gainDb: Double,
        slope: Double
    ): BiquadCoeffs {
        if (abs(gainDb) < 0.05 || freqHz >= sampleRate * 0.45) {
            return BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0)
        }
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * freqHz / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = (sinW / 2.0) * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
        val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
        val a2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha

        return BiquadCoeffs(
            b0 = b0 / a0,
            b1 = b1 / a0,
            b2 = b2 / a0,
            a1 = a1 / a0,
            a2 = a2 / a0
        )
    }
}
