package com.example.data.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalMediaScanner(private val context: Context) {

    fun hasMediaPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun scanDeviceMedia(): List<MediaTrack> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaTrack>()
        val hasAudio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val hasVideo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

        if (hasAudio) {
            results += queryAudioFiles()
        }
        if (hasVideo) {
            results += queryVideoFiles()
        }
        results
    }

    private fun queryAudioFiles(): List<MediaTrack> {
        val list = mutableListOf<MediaTrack>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

                while (cursor.moveToNext() && list.size < 60) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "Unknown Audio"
                    val artist = cursor.getString(artistCol)?.takeIf { it != "<unknown>" } ?: "Local Artist"
                    val album = cursor.getString(albumCol) ?: "Device Audio"
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val albumId = cursor.getLong(albumIdCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val artUri = ContentUris.withAppendedId(
                        android.net.Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )
                    list += MediaTrack(
                        id = "local_audio_$id",
                        title = title,
                        artist = artist,
                        album = album,
                        genre = "Device Audio",
                        durationMs = duration,
                        artworkResId = R.drawable.img_album_midnight_ocean,
                        artworkUri = artUri.toString(),
                        audioStreamUrl = contentUri.toString(),
                        videoStreamUrl = null,
                        isLocalDeviceFile = true,
                        hasVideo = false,
                        shareUrl = contentUri.toString()
                    )
                }
            }
        }
        return list
    }

    private fun queryVideoFiles(): List<MediaTrack> {
        val list = mutableListOf<MediaTrack>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.ARTIST,
            MediaStore.Video.Media.DURATION
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext() && list.size < 40) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "Device Video"
                    val artist = cursor.getString(artistCol)?.takeIf { !it.isNullOrBlank() } ?: "Local Video"
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    list += MediaTrack(
                        id = "local_video_$id",
                        title = title,
                        artist = artist,
                        album = "Device Videos",
                        genre = "Music Video",
                        durationMs = duration,
                        artworkResId = R.drawable.img_album_neon_horizon,
                        artworkUri = contentUri.toString(),
                        audioStreamUrl = contentUri.toString(),
                        videoStreamUrl = contentUri.toString(),
                        isLocalDeviceFile = true,
                        hasVideo = true,
                        shareUrl = contentUri.toString()
                    )
                }
            }
        }
        return list
    }
}
