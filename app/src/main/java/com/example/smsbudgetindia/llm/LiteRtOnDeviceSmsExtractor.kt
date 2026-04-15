package com.example.smsbudgetindia.llm

import android.content.Context
import com.example.smsbudgetindia.BuildConfig
import com.example.smsbudgetindia.data.BudgetCategory
import com.example.smsbudgetindia.data.ClassificationSource
import com.example.smsbudgetindia.data.IndianSmsParser
import com.example.smsbudgetindia.data.ParsedTransaction
import com.example.smsbudgetindia.data.SmsMessage
import com.example.smsbudgetindia.data.TransactionDirection
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class LiteRtConfig(
    val modelPath: String,
    val backend: String,
)

class LiteRtOnDeviceSmsExtractor private constructor(
    private val appContext: Context,
    private val config: LiteRtConfig,
    private val parser: IndianSmsParser,
) {
    private val engineMutex = Mutex()
    private var engine: Engine? = null

    fun isReady(): Boolean {
        return File(config.modelPath).exists()
    }

    fun shouldInspect(
        message: SmsMessage,
        heuristicResult: ParsedTransaction?,
    ): Boolean {
        return isReady() && (heuristicResult != null || parser.looksPotentiallyFinancial(message.body))
    }

    suspend fun classify(
        message: SmsMessage,
        heuristicResult: ParsedTransaction?,
    ): ParsedTransaction? {
        if (!isReady()) {
            return heuristicResult
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val responseText = engineMutex.withLock {
                    val inferenceEngine = ensureEngine()
                    inferenceEngine.createConversation().use { conversation ->
                        extractResponseText(
                            conversation.sendMessage(buildPrompt(message, heuristicResult)),
                        )
                    }
                }

                parseResponse(message, heuristicResult, responseText)
            }.getOrElse {
                heuristicResult?.copy(classificationSource = ClassificationSource.LLM_FALLBACK)
            }
        }
    }

    private fun ensureEngine(): Engine {
        engine?.let { return it }

        val backend = when (config.backend.uppercase()) {
            "GPU" -> Backend.GPU()
            "NPU" -> Backend.NPU(nativeLibraryDir = appContext.applicationInfo.nativeLibraryDir)
            else -> Backend.CPU()
        }
        return Engine(
            EngineConfig(
                modelPath = config.modelPath,
                backend = backend,
                cacheDir = appContext.cacheDir.path,
            ),
        ).also { createdEngine ->
            createdEngine.initialize()
            engine = createdEngine
        }
    }

    private fun buildPrompt(
        message: SmsMessage,
        heuristicResult: ParsedTransaction?,
    ): String {
        return buildString {
            appendLine("You are an adaptive parser for Indian bank, card, and UPI SMS.")
            appendLine("Bank templates change over time, so infer fields from raw text rather than fixed templates.")
            appendLine("Return only JSON with keys:")
            appendLine("is_financial, direction, amount, bank_name, account_hint, merchant, category, confidence")
            appendLine("Rules:")
            appendLine("- If not a transaction alert, return {\"is_financial\": false}.")
            appendLine("- account_hint must be the last 4 digits only when available.")
            appendLine("- account_hint may appear as XX1234, *1234, ending 1234, ending with 1234, or last 4 digits 1234.")
            appendLine("- amount must be the transaction amount, not available balance.")
            appendLine("- Prefer the sender institution when bank_name in the body is ambiguous.")
            appendLine("- bank_name should be canonical like SBI, HDFC Bank, ICICI Bank, Axis Bank when possible.")
            appendLine("- Keep different banks and different account hints separate. Do not merge SBI and HDFC notifications.")
            appendLine("- category must be one of FOOD, BILLS, TRANSPORT, HEALTH, SHOPPING, ENTERTAINMENT, TRANSFER, CASH, INCOME, OTHER.")
            appendLine("Sender: ${message.sender}")
            appendLine("SMS: ${message.body}")
            heuristicResult?.let { fallback ->
                appendLine("Fallback hints:")
                appendLine("direction=${fallback.direction}")
                appendLine("amount=${fallback.amount}")
                appendLine("bank=${fallback.bankName}")
                appendLine("account=${fallback.accountHint.orEmpty()}")
                appendLine("category=${fallback.category.name}")
            }
        }
    }

    private fun parseResponse(
        message: SmsMessage,
        heuristicResult: ParsedTransaction?,
        responseText: String,
    ): ParsedTransaction? {
        val json = extractJsonObject(responseText)
        if (!json.optBoolean("is_financial", true)) {
            return null
        }

        val amount = json.optDouble("amount", -1.0)
            .takeIf { it > 0.0 }
            ?: heuristicResult?.amount
            ?: return null
        val direction = TransactionDirection.fromValue(json.optString("direction"))
            ?: heuristicResult?.direction
            ?: return null
        val merchant = json.optString("merchant")
            .takeIf { it.isNotBlank() }
            ?: heuristicResult?.merchant
            ?: parser.inferMerchant(message.body)
        val bankName = json.optString("bank_name")
            .takeIf { it.isNotBlank() }
            ?: heuristicResult?.bankName
            ?: parser.inferBankName(message.sender, message.body)
        val accountHint = json.optString("account_hint")
            .takeIf { it.isNotBlank() }
            ?: heuristicResult?.accountHint
            ?: parser.extractAccountHint(message.body)
        val category = json.optString("category")
            .takeIf { it.isNotBlank() }
            ?.let(BudgetCategory::fromValue)
            ?: heuristicResult?.category
            ?: parser.inferCategoryForMessage(message.body, merchant, direction)

        return parser.buildTransaction(
            message = message,
            amount = amount,
            direction = direction,
            category = category,
            merchant = merchant,
            bankName = bankName,
            accountHint = accountHint,
            source = ClassificationSource.LLM,
        )
    }

    private fun extractResponseText(message: Message): String {
        return message.contents.contents
            .mapNotNull { content ->
                (content as? Content.Text)?.text?.takeIf { it.isNotBlank() }
            }
            .joinToString(separator = "\n")
            .ifBlank { message.toString() }
    }

    private fun extractJsonObject(responseText: String): JSONObject {
        val cleaned = responseText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        require(start >= 0 && end > start) {
            "LiteRT response did not contain a JSON object."
        }

        return JSONObject(cleaned.substring(start, end + 1))
    }

    companion object {
        fun fromBuildConfig(
            context: Context,
            parser: IndianSmsParser,
        ): LiteRtOnDeviceSmsExtractor {
            val configuredPath = BuildConfig.LITERT_MODEL_PATH.trim()
            val modelPath = configuredPath.ifBlank {
                File(
                    context.getExternalFilesDir(null),
                    "models/qwen3-0.6b.litertlm",
                ).absolutePath
            }

            return LiteRtOnDeviceSmsExtractor(
                appContext = context.applicationContext,
                config = LiteRtConfig(
                    modelPath = modelPath,
                    backend = BuildConfig.LITERT_BACKEND.trim().ifBlank { "CPU" },
                ),
                parser = parser,
            )
        }
    }
}
