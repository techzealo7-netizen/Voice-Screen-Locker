package com.voicelocker.app.ota.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.voicelocker.app.ota.OtaManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Background WorkManager worker that runs periodically to fetch and apply silent OTA updates.
 * Runs completely in the background without user interaction or interruption.
 */
class OtaSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Log.d(TAG, "Starting periodic Silent OTA sync...")
        return@withContext try {
            val updated = OtaManager.checkForUpdatesInternal(applicationContext)
            Log.d(TAG, "Silent OTA sync completed. Update applied: $updated")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Error during Silent OTA sync", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "OTA_WORKER"
    }
}
