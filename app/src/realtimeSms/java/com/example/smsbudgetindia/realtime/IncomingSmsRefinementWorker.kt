package com.example.smsbudgetindia.realtime

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.smsbudgetindia.data.SmsBudgetRepository
import com.example.smsbudgetindia.data.SmsMessage

class IncomingSmsRefinementWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val message = inputData.toSmsMessage() ?: return Result.failure()

        return runCatching {
            Log.i(TAG, "Refining queued SMS ${message.id}")
            SmsBudgetRepository.getInstance(applicationContext)
                .ingestIncomingMessages(listOf(message), allowLlm = true)
            Log.i(TAG, "Finished refinement SMS ${message.id}")
            Result.success()
        }.getOrElse { throwable ->
            Log.e(TAG, "Failed refinement SMS ${message.id}", throwable)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "IncomingSmsRefine"
        private const val UNIQUE_WORK_NAME = "incoming-sms-llm-refinement"

        fun enqueue(
            context: Context,
            message: SmsMessage,
        ) {
            val request = OneTimeWorkRequestBuilder<IncomingSmsRefinementWorker>()
                .setInputData(message.toWorkData())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    request,
                )
        }
    }
}
