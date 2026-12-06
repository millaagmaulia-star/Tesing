package com.example.data.local

import android.content.Context
import com.example.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class OfflineDownloadManager(
    private val context: Context,
    private val offlineTrackDao: OfflineTrackDao,
    private val client: OkHttpClient = OkHttpClient()
) {
    private val offlineDir: File by lazy {
        File(context.applicationContext.filesDir, "offline_media").apply { mkdirs() }
    }

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    suspend fun downloadTrack(track: MediaTrack): Result<OfflineTrackEntity> = withContext(Dispatchers.IO) {
        if (track.isLocalDeviceFile || track.isBundledOffline) {
            return@withContext Result.failure(IllegalArgumentException("Track is already stored locally"))
        }
        val targetUrl = track.videoStreamUrl ?: track.audioStreamUrl
        if (!targetUrl.startsWith("http")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid stream URL for download"))
        }

        val ext = if (targetUrl.contains(".mp3", ignoreCase = true)) "mp3" else "mp4"
        val destFile = File(offlineDir, "${track.id}.$ext")
        val tempFile = File(offlineDir, "${track.id}.$ext.part")

        return@withContext try {
            _downloadProgress.update { it + (track.id to 0.02f) }
            val request = Request.Builder().url(targetUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty download response")
                val totalBytes = body.contentLength().coerceAtLeast(1L)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesCopied = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            bytesCopied += read
                            val progress = (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.98f)
                            _downloadProgress.update { it + (track.id to progress) }
                        }
                        output.flush()
                    }
                }
            }
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            val entity = OfflineTrackEntity(
                trackId = track.id,
                localFilePath = destFile.absolutePath,
                fileSizeBytes = destFile.length(),
                downloadedAtMs = System.currentTimeMillis()
            )
            offlineTrackDao.upsert(entity)
            _downloadProgress.update { it - track.id }
            Result.success(entity)
        } catch (e: Exception) {
            tempFile.delete()
            _downloadProgress.update { it - track.id }
            Result.failure(e)
        }
    }

    suspend fun removeOfflineTrack(trackId: String) = withContext(Dispatchers.IO) {
        val existing = offlineTrackDao.getById(trackId)
        if (existing != null) {
            runCatching { File(existing.localFilePath).delete() }
            offlineTrackDao.deleteById(trackId)
        }
    }
}
