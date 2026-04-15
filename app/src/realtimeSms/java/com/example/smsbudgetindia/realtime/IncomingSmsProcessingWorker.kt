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

class IncomingSmsProcessingWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val message = inputData.toSmsMessage() ?: return Result.failure()

        return runCatching {
            Log.i(TAG, "Processing queued SMS ${message.id}")
            val repository = SmsBudgetRepository.getInstance(applicationContext)
            repository.ingestIncomingMessages(listOf(message), allowLlm = false)
            if (repository.isLlmEnabled()) {
                IncomingSmsRefinementWorker.enqueue(applicationContext, message)
                Log.i(TAG, "Scheduled LLM refinement for ${message.id}")
            }
            Log.i(TAG, "Finished queued SMS ${message.id}")
            Result.success()
        }.getOrElse { throwable ->
            Log.e(TAG, "Failed queued SMS ${message.id}", throwable)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "IncomingSmsWorker"
        private const val UNIQUE_WORK_NAME = "incoming-sms-processing"

        fun enqueue(
            context: Context,
            message: SmsMessage,
        ) {
            val request = OneTimeWorkRequestBuilder<IncomingSmsProcessingWorker>()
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

internal fun androidx.work.Data.toSmsMessage(): SmsMessage? {
    val id = getLong("sms_id", Long.MIN_VALUE)
    val body = getString("body").orEmpty()
    if (id == Long.MIN_VALUE || body.isBlank()) {
        return null
    }

    return SmsMessage(
        id = id,
        sender = getString("sender").orEmpty(),
        body = body,
        timestampMillis = getLong("timestamp_millis", 0L),
    )
}

internal fun SmsMessage.toWorkData(): androidx.work.Data {
    return androidx.work.workDataOf(
        "sms_id" to id,
        "sender" to sender,
        "body" to body,
        "timestamp_millis" to timestampMillis,
    )
}
