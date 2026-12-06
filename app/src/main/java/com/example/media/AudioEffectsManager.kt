package com.example.media

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AudioEffectsUiState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val presets: List<String> = emptyList(),
    val selectedPresetIndex: Int = 0,
    val bassBoostStrength: Int = 0, // 0..1000
    val statusNote: String = "Audio effects ready when playback starts"
)

class AudioEffectsManager {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var currentSessionId: Int = 0

    private val _state = MutableStateFlow(AudioEffectsUiState())
    val state: StateFlow<AudioEffectsUiState> = _state.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) {
            Log.w(TAG, "Ignoring invalid audioSessionId=$audioSessionId")
            return
        }
        if (audioSessionId == currentSessionId && equalizer != null) {
            return
        }
        release()
        currentSessionId = audioSessionId

        var eqAttached = false
        val presetNames = mutableListOf<String>()

        try {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            val numPresets = eq.numberOfPresets.toInt().coerceAtLeast(0)
            for (i in 0 until numPresets) {
                presetNames += eq.getPresetName(i.toShort())
            }
            eq.enabled = _state.value.isEnabled
            eqAttached = true
        } catch (t: Throwable) {
            Log.w(TAG, "Equalizer unavailable on this device for session $audioSessionId", t)
            runCatching { equalizer?.release() }
            equalizer = null
        }

        try {
            val bass = BassBoost(0, audioSessionId)
            bassBoost = bass
            if (bass.strengthSupported) {
                bass.setStrength(_state.value.bassBoostStrength.toShort())
            }
            bass.enabled = _state.value.isEnabled
        } catch (t: Throwable) {
            Log.w(TAG, "BassBoost unavailable on this device for session $audioSessionId", t)
            runCatching { bassBoost?.release() }
            bassBoost = null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    false, 0,
                    false, 0,
                    true
                ).build()
                val dp = DynamicsProcessing(0, audioSessionId, config)
                dp.enabled = _state.value.isEnabled
                dynamicsProcessing = dp
            } catch (t: Throwable) {
                Log.w(TAG, "DynamicsProcessing unavailable on this device for session $audioSessionId", t)
                runCatching { dynamicsProcessing?.release() }
                dynamicsProcessing = null
            }
        }

        _state.update {
            it.copy(
                isSupported = eqAttached || bassBoost != null || dynamicsProcessing != null,
                presets = presetNames,
                statusNote = if (eqAttached) "Hardware audio effects active" else "Device uses direct audio output"
            )
        }
    }

    fun setEffectsEnabled(enabled: Boolean) {
        try {
            equalizer?.enabled = enabled
        } catch (t: Throwable) {
            Log.w(TAG, "Failed toggling Equalizer", t)
        }
        try {
            bassBoost?.enabled = enabled
        } catch (t: Throwable) {
            Log.w(TAG, "Failed toggling BassBoost", t)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                dynamicsProcessing?.enabled = enabled
            } catch (t: Throwable) {
                Log.w(TAG, "Failed toggling DynamicsProcessing", t)
            }
        }
        _state.update { it.copy(isEnabled = enabled) }
    }

    fun selectPreset(index: Int) {
        try {
            val eq = equalizer ?: return
            if (index in 0 until eq.numberOfPresets.toInt()) {
                eq.usePreset(index.toShort())
                _state.update { it.copy(selectedPresetIndex = index) }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed applying EQ preset $index", t)
        }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        try {
            val bass = bassBoost
            if (bass != null && bass.strengthSupported) {
                bass.setStrength(clamped.toShort())
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed setting BassBoost strength", t)
        }
        _state.update { it.copy(bassBoostStrength = clamped) }
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        } finally {
            equalizer = null
        }
        try {
            bassBoost?.release()
        } catch (_: Throwable) {
        } finally {
            bassBoost = null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                dynamicsProcessing?.release()
            } catch (_: Throwable) {
            } finally {
                dynamicsProcessing = null
            }
        }
        currentSessionId = 0
    }

    companion object {
        private const val TAG = "AudioEffectsManager"
    }
}
