package com.example.data.local

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.example.model.DownloadFormat
import com.example.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    private val appContext = context.applicationContext

    private val fallbackDir: File by lazy {
        File(appContext.filesDir, "offline_media").apply { mkdirs() }
    }

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    suspend fun downloadTrack(
        track: MediaTrack,
        format: DownloadFormat = DownloadFormat.AUDIO_M4A
    ): Result<OfflineTrackEntity> = withContext(Dispatchers.IO) {
        if (track.isLocalDeviceFile || track.isBundledOffline) {
            return@withContext Result.failure(IllegalArgumentException("Track sudah tersimpan di perangkat"))
        }

        val targetUrl = when (format) {
            DownloadFormat.VIDEO_MP4 -> track.videoStreamUrl?.takeIf { it.startsWith("http") }
                ?: track.audioStreamUrl
            DownloadFormat.AUDIO_M4A -> track.audioStreamUrl.takeIf { it.startsWith("http") }
                ?: track.videoStreamUrl.orEmpty()
        }

        if (!targetUrl.startsWith("http")) {
            return@withContext Result.failure(IllegalArgumentException("URL stream tidak valid untuk diunduh"))
        }

        val ext = when {
            format == DownloadFormat.VIDEO_MP4 -> "mp4"
            targetUrl.contains(".mp3", ignoreCase = true) -> "mp3"
            else -> "m4a"
        }
        val formatLabel = ext.uppercase()
        val safeTitle = track.title
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .take(48)
            .ifBlank { track.id }
        val fileName = "${safeTitle}_${track.id.takeLast(6)}.$ext"

        val pendingEntity = OfflineTrackEntity(
            trackId = track.id,
            localFilePath = "",
            fileSizeBytes = 0L,
            downloadedAtMs = System.currentTimeMillis(),
            title = track.title,
            artist = track.artist,
            artworkUri = track.artworkUri,
            formatLabel = formatLabel,
            status = "DOWNLOADING",
            systemDownloadId = -1L
        )
        offlineTrackDao.upsert(pendingEntity)
        _downloadProgress.update { it + (track.id to 0.03f) }

        val systemResult = trySystemDownloadManager(
            track = track,
            targetUrl = targetUrl,
            fileName = fileName,
            format = format,
            formatLabel = formatLabel
        )
        if (systemResult != null) {
            return@withContext systemResult
        }

        // Direct OkHttp fallback if system DownloadManager rejects URL or fails
        return@withContext downloadViaOkHttpFallback(track, targetUrl, ext, formatLabel)
    }

    private suspend fun trySystemDownloadManager(
        track: MediaTrack,
        targetUrl: String,
        fileName: String,
        format: DownloadFormat,
        formatLabel: String
    ): Result<OfflineTrackEntity>? {
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return null
        val subDir = if (format == DownloadFormat.VIDEO_MP4) {
            Environment.DIRECTORY_MOVIES
        } else {
            Environment.DIRECTORY_MUSIC
        }

        val downloadId = try {
            val request = DownloadManager.Request(Uri.parse(targetUrl)).apply {
                setTitle("${track.title} ($formatLabel)")
                setDescription("RASmusic • ${track.artist}")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                addRequestHeader(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                try {
                    setDestinationInExternalPublicDir(subDir, "RASmusic/$fileName")
                } catch (_: Throwable) {
                    setDestinationInExternalFilesDir(appContext, subDir, "RASmusic/$fileName")
                }
            }
            dm.enqueue(request)
        } catch (t: Throwable) {
            Log.w(TAG, "DownloadManager enqueue failed, using fallback", t)
            return null
        }

        offlineTrackDao.upsert(
            OfflineTrackEntity(
                trackId = track.id,
                localFilePath = "",
                fileSizeBytes = 0L,
                downloadedAtMs = System.currentTimeMillis(),
                title = track.title,
                artist = track.artist,
                artworkUri = track.artworkUri,
                formatLabel = formatLabel,
                status = "DOWNLOADING",
                systemDownloadId = downloadId
            )
        )

        var attempts = 0
        while (attempts < 600) {
            attempts++
            val query = DownloadManager.Query().setFilterById(downloadId)
            val cursor = runCatching { dm.query(query) }.getOrNull()
            if (cursor == null) {
                delay(500L)
                continue
            }
            var status = DownloadManager.STATUS_PENDING
            var downloadedBytes = 0L
            var totalBytes = -1L
            var localUriStr: String? = null

            cursor.use { c ->
                if (c.moveToFirst()) {
                    status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    downloadedBytes = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    totalBytes = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    localUriStr = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                } else {
                    status = DownloadManager.STATUS_FAILED
                }
            }

            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val resolvedPath = localUriStr.orEmpty()
                    val entity = OfflineTrackEntity(
                        trackId = track.id,
                        localFilePath = resolvedPath,
                        fileSizeBytes = totalBytes.coerceAtLeast(downloadedBytes).coerceAtLeast(0L),
                        downloadedAtMs = System.currentTimeMillis(),
                        title = track.title,
                        artist = track.artist,
                        artworkUri = track.artworkUri,
                        formatLabel = formatLabel,
                        status = "COMPLETED",
                        systemDownloadId = downloadId
                    )
                    offlineTrackDao.upsert(entity)
                    _downloadProgress.update { it - track.id }
                    return Result.success(entity)
                }
                DownloadManager.STATUS_FAILED -> {
                    Log.w(TAG, "DownloadManager reported failure for id=$downloadId, trying OkHttp fallback")
                    runCatching { dm.remove(downloadId) }
                    return null
                }
                else -> {
                    val progress = if (totalBytes > 0L) {
                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.96f)
                    } else {
                        0.15f
                    }
                    _downloadProgress.update { it + (track.id to progress) }
                    delay(500L)
                }
            }
        }
        return null
    }

    private suspend fun downloadViaOkHttpFallback(
        track: MediaTrack,
        targetUrl: String,
        ext: String,
        formatLabel: String
    ): Result<OfflineTrackEntity> {
        val destFile = File(fallbackDir, "${track.id}.$ext")
        val tempFile = File(fallbackDir, "${track.id}.$ext.part")

        return try {
            _downloadProgress.update { it + (track.id to 0.05f) }
            val request = Request.Builder()
                .url(targetUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download gagal: HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Respons unduhan kosong")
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
                downloadedAtMs = System.currentTimeMillis(),
                title = track.title,
                artist = track.artist,
                artworkUri = track.artworkUri,
                formatLabel = formatLabel,
                status = "COMPLETED",
                systemDownloadId = -1L
            )
            offlineTrackDao.upsert(entity)
            _downloadProgress.update { it - track.id }
            Result.success(entity)
        } catch (e: Exception) {
            tempFile.delete()
            offlineTrackDao.upsert(
                OfflineTrackEntity(
                    trackId = track.id,
                    localFilePath = "",
                    fileSizeBytes = 0L,
                    downloadedAtMs = System.currentTimeMillis(),
                    title = track.title,
                    artist = track.artist,
                    artworkUri = track.artworkUri,
                    formatLabel = formatLabel,
                    status = "FAILED",
                    systemDownloadId = -1L
                )
            )
            _downloadProgress.update { it - track.id }
            Result.failure(e)
        }
    }

    suspend fun removeOfflineTrack(trackId: String) = withContext(Dispatchers.IO) {
        val existing = offlineTrackDao.getById(trackId)
        if (existing != null) {
            if (existing.systemDownloadId > 0L) {
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                runCatching { dm?.remove(existing.systemDownloadId) }
            }
            if (existing.localFilePath.startsWith("file://")) {
                runCatching { Uri.parse(existing.localFilePath).path?.let { File(it).delete() } }
            } else if (existing.localFilePath.isNotBlank() && !existing.localFilePath.startsWith("content://")) {
                runCatching { File(existing.localFilePath).delete() }
            }
            offlineTrackDao.deleteById(trackId)
        }
    }

    companion object {
        private const val TAG = "OfflineDownloadMgr"
    }
}
