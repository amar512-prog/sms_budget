package com.example.smsbudgetindia.llm

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.example.smsbudgetindia.BuildConfig
import com.example.smsbudgetindia.data.LlmModelDownloadState
import java.io.File

class LiteRtModelDownloadManager private constructor(
    private val appContext: Context,
) {
    private val downloadManager = appContext.getSystemService(DownloadManager::class.java)
    private val preferences = appContext.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)

    fun getState(): LlmModelDownloadState {
        val autoDownloadEnabled = isAutoDownloadEnabled()
        val allowMeteredDownload = isMeteredDownloadEnabled()
        val modelFile = modelFile()
        if (modelFile.exists() && modelFile.length() > 0L) {
            clearActiveDownloadId()
            return LlmModelDownloadState(
                autoDownloadEnabled = autoDownloadEnabled,
                allowMeteredDownload = allowMeteredDownload,
                modelInstalled = true,
                statusMessage = "Local LiteRT model is installed and ready.",
            )
        }

        val activeDownloadId = activeDownloadId()
        if (activeDownloadId == null) {
            return LlmModelDownloadState(
                autoDownloadEnabled = autoDownloadEnabled,
                allowMeteredDownload = allowMeteredDownload,
                statusMessage = if (autoDownloadEnabled) {
                    if (allowMeteredDownload) {
                        "Auto-download is enabled and can use mobile data or Wi-Fi."
                    } else {
                        "Auto-download is enabled. The model will download over unmetered internet when available."
                    }
                } else {
                    "Model download is off. Turn on auto-download or download it manually."
                },
            )
        }

        val snapshot = queryDownload(activeDownloadId)
        if (snapshot == null) {
            clearActiveDownloadId()
            return LlmModelDownloadState(
                autoDownloadEnabled = autoDownloadEnabled,
                allowMeteredDownload = allowMeteredDownload,
                statusMessage = "Model download is ready to start.",
            )
        }

        return when (snapshot.status) {
            DownloadManager.STATUS_PENDING -> LlmModelDownloadState(
                autoDownloadEnabled = autoDownloadEnabled,
                allowMeteredDownload = allowMeteredDownload,
                isDownloading = true,
                statusMessage = "Model download is queued and waiting for network.",
            )
            DownloadManager.STATUS_RUNNING -> LlmModelDownloadState(
                autoDownloadEnabled = autoDownloadEnabled,
                allowMeteredDownload = allowMeteredDownload,
                isDownloading = true,
                progressPercent = snapshot.progressPercent,
                statusMessage = snapshot.progressPercent?.let { progress ->
                    "Downloading LiteRT model... $progress%"
                } ?: "Downloading LiteRT model...",
            )
            DownloadManager.STATUS_PAUSED -> LlmModelDownloadState(
                autoDownloadEnabled = autoDownloadEnabled,
                allowMeteredDownload = allowMeteredDownload,
                isDownloading = true,
                progressPercent = snapshot.progressPercent,
                statusMessage = "Download paused. ${pausedReasonLabel(snapshot.reason)}",
            )
            DownloadManager.STATUS_SUCCESSFUL -> {
                clearActiveDownloadId()
                LlmModelDownloadState(
                    autoDownloadEnabled = autoDownloadEnabled,
                    allowMeteredDownload = allowMeteredDownload,
                    modelInstalled = modelFile.exists() && modelFile.length() > 0L,
                    statusMessage = if (modelFile.exists() && modelFile.length() > 0L) {
                        "Local LiteRT model is installed and ready."
                    } else {
                        "Download completed, but the model file could not be found."
                    },
                )
            }
            else -> {
                clearActiveDownloadId()
                modelFile.takeIf { it.exists() && it.length() == 0L }?.delete()
                LlmModelDownloadState(
                    autoDownloadEnabled = autoDownloadEnabled,
                    allowMeteredDownload = allowMeteredDownload,
                    statusMessage = "Download failed. Tap Download model now to retry.",
                )
            }
        }
    }

    fun setAutoDownloadEnabled(enabled: Boolean) {
        preferences.edit()
            .putBoolean(keyAutoDownloadEnabled, enabled)
            .apply()
    }

    fun setAllowMeteredDownload(enabled: Boolean) {
        preferences.edit()
            .putBoolean(keyAllowMeteredDownload, enabled)
            .apply()
    }

    fun ensureModelDownload(force: Boolean = false): LlmModelDownloadState {
        if (!force && !isAutoDownloadEnabled()) {
            return getState()
        }

        val currentState = getState()
        if (currentState.modelInstalled || currentState.isDownloading) {
            return currentState
        }

        val destination = modelFile()
        destination.parentFile?.mkdirs()
        if (destination.exists() && destination.length() == 0L) {
            destination.delete()
        }

        val request = DownloadManager.Request(Uri.parse(BuildConfig.LITERT_MODEL_URL.trim()))
            .setTitle("Downloading LiteRT model")
            .setDescription("Qwen3-0.6B for on-device SMS parsing")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverRoaming(false)
            .setAllowedOverMetered(force || isMeteredDownloadEnabled())
            .setDestinationUri(Uri.fromFile(destination))

        val downloadId = downloadManager.enqueue(request)
        preferences.edit()
            .putLong(keyActiveDownloadId, downloadId)
            .apply()

        return getState()
    }

    fun restartDownloadIfNeeded(): LlmModelDownloadState {
        val downloadId = activeDownloadId() ?: return ensureModelDownload()
        downloadManager.remove(downloadId)
        clearActiveDownloadId()
        modelFile().takeIf { it.exists() && it.length() == 0L }?.delete()
        return ensureModelDownload()
    }

    fun reconcileDownload(downloadId: Long?) {
        if (downloadId == null || downloadId == activeDownloadId()) {
            getState()
        }
    }

    private fun isAutoDownloadEnabled(): Boolean {
        return preferences.getBoolean(keyAutoDownloadEnabled, false)
    }

    private fun isMeteredDownloadEnabled(): Boolean {
        return preferences.getBoolean(keyAllowMeteredDownload, false)
    }

    private fun activeDownloadId(): Long? {
        val downloadId = preferences.getLong(keyActiveDownloadId, missingDownloadId)
        return downloadId.takeUnless { it == missingDownloadId }
    }

    private fun clearActiveDownloadId() {
        preferences.edit()
            .remove(keyActiveDownloadId)
            .apply()
    }

    private fun queryDownload(downloadId: Long): DownloadSnapshot? {
        val query = DownloadManager.Query().setFilterById(downloadId)
        downloadManager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                return null
            }

            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val bytesDownloaded = cursor.getLong(
                cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
            )
            val totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val progressPercent = if (bytesDownloaded > 0L && totalBytes > 0L) {
                ((bytesDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
            } else {
                null
            }

            return DownloadSnapshot(
                status = status,
                reason = reason,
                progressPercent = progressPercent,
            )
        }

        return null
    }

    private fun pausedReasonLabel(reason: Int): String {
        return when (reason) {
            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for a network connection."
            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for unmetered internet."
            DownloadManager.PAUSED_WAITING_TO_RETRY -> "Android will retry automatically."
            else -> "Android paused the download."
        }
    }

    private fun modelFile(): File {
        val configuredPath = BuildConfig.LITERT_MODEL_PATH.trim()
        return if (configuredPath.isNotBlank()) {
            File(configuredPath)
        } else {
            File(
                appContext.getExternalFilesDir(null),
                "models/qwen3-0.6b.litertlm",
            )
        }
    }

    private data class DownloadSnapshot(
        val status: Int,
        val reason: Int,
        val progressPercent: Int?,
    )

    companion object {
        private const val preferenceName = "llm_model_download"
        private const val keyAutoDownloadEnabled = "auto_download_enabled"
        private const val keyAllowMeteredDownload = "allow_metered_download"
        private const val keyActiveDownloadId = "active_download_id"
        private const val missingDownloadId = -1L

        @Volatile
        private var instance: LiteRtModelDownloadManager? = null

        fun getInstance(context: Context): LiteRtModelDownloadManager {
            return instance ?: synchronized(this) {
                instance ?: LiteRtModelDownloadManager(context.applicationContext).also { manager ->
                    instance = manager
                }
            }
        }
    }
}
