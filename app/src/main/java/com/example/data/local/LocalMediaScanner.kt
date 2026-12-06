package com.example.data.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalMediaScanner(private val context: Context) {

    fun hasMediaPermissions(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun scanDeviceMedia(): List<MediaTrack> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaTrack>()
        val hasAudio = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Throwable) {
            false
        }
        val hasVideo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Throwable) {
            false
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

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)

                if (idCol < 0) return emptyList()

                while (cursor.moveToNext() && list.size < 60) {
                    val id = cursor.getLong(idCol)
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Unknown Audio" else "Unknown Audio"
                    val artistRaw = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val artist = artistRaw?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Artist"
                    val album = if (albumCol >= 0) cursor.getString(albumCol) ?: "Device Audio" else "Device Audio"
                    val duration = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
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
        } catch (se: SecurityException) {
            Log.w("LocalMediaScanner", "Audio permission denied during query", se)
            return emptyList()
        } catch (t: Throwable) {
            Log.w("LocalMediaScanner", "Failed querying local audio files", t)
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

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Video.Media.ARTIST)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)

                if (idCol < 0) return emptyList()

                while (cursor.moveToNext() && list.size < 40) {
                    val id = cursor.getLong(idCol)
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Device Video" else "Device Video"
                    val artistRaw = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val artist = artistRaw?.takeIf { it.isNotBlank() } ?: "Local Video"
                    val duration = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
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
        } catch (se: SecurityException) {
            Log.w("LocalMediaScanner", "Video permission denied during query", se)
            return emptyList()
        } catch (t: Throwable) {
            Log.w("LocalMediaScanner", "Failed querying local video files", t)
        }
        return list
    }
}
