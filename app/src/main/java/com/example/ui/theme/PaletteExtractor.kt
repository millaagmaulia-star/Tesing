package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DynamicPaletteColors(
    val vibrant: Color = DefaultVibrantAccent,
    val darkMuted: Color = DefaultDarkMuted,
    val accentGlow: Color = DefaultSecondaryAccent
)

object PaletteExtractor {

    suspend fun extractForTrack(
        context: Context,
        track: MediaTrack?
    ): DynamicPaletteColors = withContext(Dispatchers.IO) {
        if (track == null) return@withContext DynamicPaletteColors()

        val bitmap: Bitmap? = loadBitmap(context, track)
        if (bitmap == null) {
            return@withContext DynamicPaletteColors()
        }

        val palette = withContext(Dispatchers.Default) {
            Palette.from(bitmap).maximumColorCount(16).generate()
        }

        val vibrantInt = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
        val darkMutedInt = palette.darkMutedSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
        val accentGlowInt = palette.lightVibrantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: vibrantInt

        DynamicPaletteColors(
            vibrant = vibrantInt?.let { Color(it) } ?: DefaultVibrantAccent,
            darkMuted = darkMutedInt?.let { Color(it) } ?: DefaultDarkMuted,
            accentGlow = accentGlowInt?.let { Color(it) } ?: DefaultSecondaryAccent
        )
    }

    private suspend fun loadBitmap(context: Context, track: MediaTrack): Bitmap? {
        if (!track.artworkUri.isNullOrBlank()) {
            runCatching {
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(Uri.parse(track.artworkUri))
                    .size(256, 256)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(request)
                if (result is SuccessResult) {
                    val drawable = result.drawable
                    if (drawable is android.graphics.drawable.BitmapDrawable) {
                        return drawable.bitmap
                    }
                }
            }
        }
        val resId = track.artworkResId ?: return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull()
    }
}
