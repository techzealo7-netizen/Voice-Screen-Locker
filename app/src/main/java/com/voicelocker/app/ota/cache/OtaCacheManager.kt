package com.voicelocker.app.ota.cache

import android.content.Context
import android.util.Log
import com.voicelocker.app.ota.model.OtaBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Handles offline persistence, atomic file operations, asset caching, and automatic rollback storage.
 */
class OtaCacheManager(private val context: Context) {

    private val otaDir: File by lazy {
        File(context.filesDir, "ota").apply { if (!exists()) mkdirs() }
    }

    private val assetsDir: File by lazy {
        File(otaDir, "assets").apply { if (!exists()) mkdirs() }
    }

    private val activeFile: File by lazy { File(otaDir, "active_ota.json") }
    private val rollbackFile: File by lazy { File(otaDir, "rollback_ota.json") }

    /**
     * Atomically stores the new validated bundle as active, rotating the current active to rollback.
     */
    @Synchronized
    fun saveActiveBundle(rawJson: String): Boolean {
        return try {
            // 1. If active file exists, rotate to rollback
            if (activeFile.exists() && activeFile.length() > 0) {
                try {
                    activeFile.copyTo(rollbackFile, overwrite = true)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to rotate active to rollback file", e)
                }
            }

            // 2. Write new bundle atomically via temp file
            val tempFile = File(otaDir, "temp_ota_${System.currentTimeMillis()}.tmp")
            tempFile.writeText(rawJson, Charsets.UTF_8)
            if (tempFile.renameTo(activeFile)) {
                Log.d(TAG, "Successfully cached active OTA bundle")
                true
            } else {
                tempFile.copyTo(activeFile, overwrite = true)
                tempFile.delete()
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving active OTA bundle", e)
            false
        }
    }

    /**
     * Loads the currently active cached bundle, or null if not yet cached or corrupt.
     */
    @Synchronized
    fun loadActiveBundle(): OtaBundle? {
        return try {
            if (!activeFile.exists()) return null
            val json = activeFile.readText(Charsets.UTF_8)
            if (json.isBlank()) return null
            OtaBundle.fromJson(json)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse active OTA bundle, initiating rollback check", e)
            null
        }
    }

    /**
     * Loads the rollback bundle, or null if none available.
     */
    @Synchronized
    fun loadRollbackBundle(): OtaBundle? {
        return try {
            if (!rollbackFile.exists()) return null
            val json = rollbackFile.readText(Charsets.UTF_8)
            if (json.isBlank()) return null
            OtaBundle.fromJson(json)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse rollback OTA bundle", e)
            null
        }
    }

    /**
     * Executes automatic rollback: Restores rollbackFile to activeFile.
     */
    @Synchronized
    fun performRollback(): OtaBundle {
        Log.w(TAG, "⚠️ Executing automatic rollback to last known good bundle")
        try {
            if (rollbackFile.exists() && rollbackFile.length() > 0) {
                val rollbackJson = rollbackFile.readText(Charsets.UTF_8)
                val rollbackBundle = OtaBundle.fromJson(rollbackJson)
                rollbackFile.copyTo(activeFile, overwrite = true)
                return rollbackBundle
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed restoring rollback file", e)
        }

        // Fallback to bundled compile-time defaults
        activeFile.delete()
        val defaultBundle = OtaBundle.createDefault()
        try {
            activeFile.writeText(defaultBundle.toJson(), Charsets.UTF_8)
        } catch (_: Exception) {}
        return defaultBundle
    }

    /**
     * Downloads and caches remote theme assets (e.g. wallpapers) in local app internal storage.
     */
    suspend fun downloadAsset(remoteUrl: String, filename: String): File? = withContext(Dispatchers.IO) {
        val targetFile = File(assetsDir, filename)
        if (targetFile.exists() && targetFile.length() > 0) {
            return@withContext targetFile
        }

        var connection: HttpURLConnection? = null
        val tempFile = File(assetsDir, "$filename.${System.nanoTime()}.tmp")
        try {
            val url = URL(remoteUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true

            val code = connection.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "Asset download HTTP $code for $remoteUrl")
                return@withContext null
            }

            val contentType = connection.contentType ?: ""
            if (!contentType.startsWith("image/", ignoreCase = true) && !remoteUrl.contains(".webp") && !remoteUrl.contains(".jpg") && !remoteUrl.contains(".png")) {
                Log.w(TAG, "Rejected non-image asset download: $remoteUrl, type: $contentType")
                return@withContext null
            }

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                tempFile.delete()
                return@withContext null
            }

            if (tempFile.renameTo(targetFile)) {
                Log.d(TAG, "Successfully downloaded and cached asset: $filename")
                targetFile
            } else {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
                targetFile
            }
        } catch (e: Exception) {
            tempFile.delete()
            Log.e(TAG, "Failed downloading asset from $remoteUrl", e)
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun getAssetFile(filename: String): File? {
        val file = File(assetsDir, filename)
        return if (file.exists() && file.length() > 0) file else null
    }

    companion object {
        private const val TAG = "OTA_CACHE"

        fun cacheFilenameForUrl(remoteUrl: String, prefix: String = "theme"): String {
            val ext = remoteUrl.substringBefore('?').substringAfterLast('.', "")
                .lowercase()
                .takeIf { it in setOf("png", "jpg", "jpeg", "webp") }
                ?: "img"
            val hash = remoteUrl.hashCode().toUInt().toString(16)
            return "${prefix}_${hash}.$ext"
        }
    }
}
