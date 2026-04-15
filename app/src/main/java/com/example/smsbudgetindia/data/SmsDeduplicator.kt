package com.example.smsbudgetindia.data

object SmsDeduplicator {
    fun uniqueMessages(messages: List<SmsMessage>): List<SmsMessage> {
        return messages
            .sortedByDescending { it.timestampMillis }
            .distinctBy(::messageKey)
    }

    fun uniqueTransactions(transactions: List<ParsedTransaction>): List<ParsedTransaction> {
        return transactions
            .sortedByDescending { it.occurredAtMillis }
            .distinctBy(::transactionKey)
    }

    private fun messageKey(message: SmsMessage): String {
        val minuteBucket = message.timestampMillis / 60_000L
        return buildString {
            append(message.sender.normalizedSender())
            append('|')
            append(minuteBucket)
            append('|')
            append(message.body.normalizedBody())
        }
    }

    private fun transactionKey(transaction: ParsedTransaction): String {
        val normalizedBody = transaction.rawBody.normalizedBody()
        return if (normalizedBody.isNotBlank()) {
            buildString {
                append(transaction.sender.normalizedSender())
                append('|')
                append(transaction.occurredAtMillis / 60_000L)
                append('|')
                append(normalizedBody)
            }
        } else {
            buildString {
                append(transaction.direction.name)
                append('|')
                append("%.2f".format(transaction.amount))
                append('|')
                append(transaction.bankName.lowercase())
                append('|')
                append(transaction.accountHint.orEmpty())
                append('|')
                append(transaction.merchant.orEmpty().lowercase())
                append('|')
                append(transaction.occurredAtMillis / 60_000L)
            }
        }
    }

    private fun String.normalizedSender(): String {
        return trim()
            .lowercase()
            .replace(Regex("""\s+"""), "")
    }

    private fun String.normalizedBody(): String {
        return trim()
            .lowercase()
            .replace(Regex("""\s+"""), " ")
    }
}
