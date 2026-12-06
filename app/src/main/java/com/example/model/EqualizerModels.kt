package com.example.model

data class EqPreset(
    val id: String,
    val name: String,
    val bandGainsDb: List<Float>, // 10 bands: -12f..+12f
    val subwooferPercent: Float = 0f, // 0f..100f
    val preAmpDb: Float = 0f, // -12f..+12f
    val isBuiltIn: Boolean = false
)

data class EqualizerState(
    val isEnabled: Boolean = true,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val subwooferPercent: Float = 20f,
    val preAmpDb: Float = 0f,
    val activePresetId: String = "preset_flat",
    val activePresetName: String = "Flat",
    val savedPresets: List<EqPreset> = emptyList()
)

object EqualizerDefaults {
    val BAND_FREQUENCIES_HZ = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    val BAND_LABELS = listOf(
        "31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz"
    )

    val BUILT_IN_PRESETS = listOf(
        EqPreset(
            id = "preset_flat",
            name = "Flat",
            bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            subwooferPercent = 0f,
            preAmpDb = 0f,
            isBuiltIn = true
        ),
        EqPreset(
            id = "preset_bass_boost",
            name = "Bass Boost",
            bandGainsDb = listOf(7.5f, 6.5f, 5.0f, 2.5f, 0.5f, 0f, 0.5f, 1.5f, 2.5f, 3.0f),
            subwooferPercent = 65f,
            preAmpDb = -1.5f,
            isBuiltIn = true
        ),
        EqPreset(
            id = "preset_rock",
            name = "Rock",
            bandGainsDb = listOf(5.0f, 4.0f, 2.5f, 1.0f, -1.5f, -0.5f, 2.0f, 4.0f, 5.5f, 6.0f),
            subwooferPercent = 35f,
            preAmpDb = -1.0f,
            isBuiltIn = true
        ),
        EqPreset(
            id = "preset_pop",
            name = "Pop",
            bandGainsDb = listOf(-1.0f, 1.5f, 3.5f, 4.5f, 3.0f, 0.5f, -1.0f, 1.5f, 3.0f, 3.5f),
            subwooferPercent = 25f,
            preAmpDb = 0f,
            isBuiltIn = true
        )
    )
}
