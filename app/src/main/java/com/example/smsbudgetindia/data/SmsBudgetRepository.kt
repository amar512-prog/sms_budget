package com.example.smsbudgetindia.data

import android.content.Context
import android.net.Uri
import com.example.smsbudgetindia.llm.LiteRtOnDeviceSmsExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

class SmsBudgetRepository private constructor(
    private val appContext: Context,
    private val parser: IndianSmsParser = IndianSmsParser(),
) {
    private val storageFile = File(appContext.filesDir, "tracked_transactions.json")
    private val storageMutex = Mutex()
    private val backupParser = SmsBackupXmlParser()
    private val llmClassifier = LiteRtOnDeviceSmsExtractor.fromBuildConfig(appContext, parser)
    private val _transactions = MutableStateFlow(loadPersistedTransactions())

    fun observeTransactions(): StateFlow<List<ParsedTransaction>> = _transactions.asStateFlow()

    fun isLlmEnabled(): Boolean = llmClassifier.isReady()

    suspend fun importBackupFile(
        uri: Uri,
        maxMessages: Int = 25000,
    ): ImportBackupResult {
        return withContext(Dispatchers.IO) {
            val messages = appContext.contentResolver.openInputStream(uri)?.use { inputStream ->
                backupParser.parse(inputStream, maxMessages = maxMessages)
            } ?: error("Unable to open the selected file.")

            val transactions = importMessages(messages, allowLlm = true)
            ImportBackupResult(
                importedMessageCount = messages.size,
                detectedTransactionCount = transactions.size,
            )
        }
    }

    suspend fun reprocessImportedTransactions(): List<ParsedTransaction> {
        return withContext(Dispatchers.IO) {
            val storedMessages = _transactions.value.map { transaction ->
                SmsMessage(
                    id = transaction.id,
                    sender = transaction.sender,
                    body = transaction.rawBody,
                    timestampMillis = transaction.occurredAtMillis,
                )
            }

            if (storedMessages.isEmpty()) {
                _transactions.value
            } else {
                importMessages(storedMessages, allowLlm = true)
            }
        }
    }

    suspend fun ingestIncomingMessages(
        messages: List<SmsMessage>,
        allowLlm: Boolean = true,
    ): List<ParsedTransaction> {
        return withContext(Dispatchers.IO) {
            importMessages(messages, allowLlm = allowLlm)
        }
    }

    private suspend fun importMessages(
        messages: List<SmsMessage>,
        allowLlm: Boolean,
    ): List<ParsedTransaction> {
        val normalizedMessages = SmsDeduplicator.uniqueMessages(messages)
        val existingTransactionsById = _transactions.value.associateBy { it.id }

        val refreshedTransactions = buildList {
            normalizedMessages
                .forEach { message ->
                    val existingTransaction = existingTransactionsById[message.id]
                    val normalizedExisting = existingTransaction?.let(::normalizeStoredTransaction)
                    if (shouldReclassify(message, existingTransaction, normalizedExisting, allowLlm)) {
                        classifyMessage(message, allowLlm)?.let(::add)
                    } else if (normalizedExisting != null) {
                        add(normalizedExisting)
                    }
                }
        }

        return storageMutex.withLock {
            val mergedTransactions = existingTransactionsById
                .toMutableMap()
                .apply {
                    refreshedTransactions.forEach { transaction ->
                        this[transaction.id] = transaction
                    }
                }
                .values
                .toList()
                .let(SmsDeduplicator::uniqueTransactions)

            persistTransactions(mergedTransactions)
            _transactions.value = mergedTransactions
            mergedTransactions
        }
    }

    private fun shouldReclassify(
        message: SmsMessage,
        existingTransaction: ParsedTransaction?,
        normalizedExisting: ParsedTransaction?,
        allowLlm: Boolean,
    ): Boolean {
        if (existingTransaction == null) {
            return true
        }

        if (allowLlm && llmClassifier.isReady() && existingTransaction.classificationSource != ClassificationSource.LLM) {
            return true
        }

        val heuristicSnapshot = parser.parse(message) ?: return false
        val baseline = normalizedExisting ?: existingTransaction
        if (baseline.classificationSource == ClassificationSource.LLM) {
            return false
        }

        return abs(baseline.amount - heuristicSnapshot.amount) > 0.009 ||
            baseline.direction != heuristicSnapshot.direction ||
            baseline.bankName != heuristicSnapshot.bankName ||
            baseline.accountHint != heuristicSnapshot.accountHint ||
            baseline.accountKey != heuristicSnapshot.accountKey
    }

    private suspend fun classifyMessage(
        message: SmsMessage,
        allowLlm: Boolean,
    ): ParsedTransaction? {
        if (parser.shouldIgnoreMessage(message.body)) {
            return null
        }

        val fallbackHeuristic = parser.parse(message)
        val llmResult = llmClassifier
            .takeIf { allowLlm }
            ?.takeIf { classifier -> classifier.shouldInspect(message, fallbackHeuristic) }
            ?.classify(message, fallbackHeuristic)

        return llmResult ?: fallbackHeuristic
    }

    private fun loadPersistedTransactions(): List<ParsedTransaction> {
        if (!storageFile.exists()) {
            return emptyList()
        }

        return runCatching {
            val raw = storageFile.readText()
            if (raw.isBlank()) {
                emptyList()
            } else {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        add(array.getJSONObject(index).toParsedTransaction())
                    }
                }
            }
        }.getOrDefault(emptyList())
            .sortedByDescending { it.occurredAtMillis }
    }

    private fun persistTransactions(transactions: List<ParsedTransaction>) {
        val array = JSONArray()
        transactions
            .sortedByDescending { it.occurredAtMillis }
            .forEach { transaction ->
                array.put(transaction.toJson())
            }
        storageFile.writeText(array.toString())
    }

    private fun ParsedTransaction.toJson(): JSONObject {
        return JSONObject()
            .put("id", id)
            .put("sender", sender)
            .put("amount", amount)
            .put("direction", direction.name)
            .put("category", category.name)
            .put("merchant", merchant)
            .put("accountHint", accountHint)
            .put("bankName", bankName)
            .put("accountKey", accountKey)
            .put("accountDisplayName", accountDisplayName)
            .put("occurredAtMillis", occurredAtMillis)
            .put("rawBody", rawBody)
            .put("classificationSource", classificationSource.name)
    }

    private fun JSONObject.toParsedTransaction(): ParsedTransaction {
        return ParsedTransaction(
            id = optLong("id"),
            sender = optString("sender"),
            amount = optDouble("amount"),
            direction = TransactionDirection.fromValue(optString("direction")) ?: TransactionDirection.DEBIT,
            category = BudgetCategory.fromValue(optString("category")),
            merchant = optString("merchant").takeIf { it.isNotBlank() },
            accountHint = optString("accountHint").takeIf { it.isNotBlank() },
            bankName = optString("bankName").ifBlank { "Unknown bank" },
            accountKey = optString("accountKey").ifBlank { "unknown" },
            accountDisplayName = optString("accountDisplayName").ifBlank { "Unknown bank" },
            occurredAtMillis = optLong("occurredAtMillis"),
            rawBody = optString("rawBody"),
            classificationSource = ClassificationSource.fromValue(optString("classificationSource")),
        )
    }

    private fun normalizeStoredTransaction(transaction: ParsedTransaction): ParsedTransaction {
        return parser.buildTransaction(
            message = SmsMessage(
                id = transaction.id,
                sender = transaction.sender,
                body = transaction.rawBody,
                timestampMillis = transaction.occurredAtMillis,
            ),
            amount = transaction.amount,
            direction = transaction.direction,
            category = transaction.category,
            merchant = transaction.merchant,
            bankName = transaction.bankName,
            accountHint = transaction.accountHint,
            source = transaction.classificationSource,
        )
    }

    data class ImportBackupResult(
        val importedMessageCount: Int,
        val detectedTransactionCount: Int,
    )

    companion object {
        @Volatile
        private var instance: SmsBudgetRepository? = null

        fun getInstance(context: Context): SmsBudgetRepository {
            return instance ?: synchronized(this) {
                instance ?: SmsBudgetRepository(context.applicationContext).also { repository ->
                    instance = repository
                }
            }
        }
    }
}
