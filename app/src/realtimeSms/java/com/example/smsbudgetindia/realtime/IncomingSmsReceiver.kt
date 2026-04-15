package com.example.smsbudgetindia.realtime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.smsbudgetindia.data.SmsMessage

class IncomingSmsReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "IncomingSmsReceiver"
    }

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            return
        }

        Log.i(TAG, "Received SMS broadcast")

        try {
            val groupedMessages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                .groupBy { sms ->
                    "${sms.originatingAddress.orEmpty()}|${sms.timestampMillis}"
                }
                .values
                .mapIndexedNotNull { index, parts ->
                    val first = parts.firstOrNull() ?: return@mapIndexedNotNull null
                    val body = parts.joinToString(separator = "") { it.messageBody.orEmpty() }.trim()
                    if (body.isBlank()) {
                        return@mapIndexedNotNull null
                    }

                    SmsMessage(
                        id = stableIncomingId(
                            sender = first.originatingAddress.orEmpty(),
                            body = body,
                            timestampMillis = first.timestampMillis,
                            index = index.toLong(),
                        ),
                        sender = first.originatingAddress.orEmpty(),
                        body = body,
                        timestampMillis = first.timestampMillis,
                    )
                }

            Log.i(TAG, "Parsed ${groupedMessages.size} incoming message group(s)")

            if (groupedMessages.isNotEmpty()) {
                groupedMessages.forEach { message ->
                    IncomingSmsProcessingWorker.enqueue(context.applicationContext, message)
                }
                Log.i(TAG, "Enqueued ${groupedMessages.size} incoming message group(s)")
            }
        } catch (throwable: Throwable) {
            Log.e(TAG, "Failed to enqueue incoming SMS", throwable)
        }
    }

    private fun stableIncomingId(
        sender: String,
        body: String,
        timestampMillis: Long,
        index: Long,
    ): Long {
        val seed = "$timestampMillis|$sender|$body|$index"
        return seed.fold(1469598103934665603L) { acc, char ->
            (acc xor char.code.toLong()) * 1099511628211L
        }
    }
}
