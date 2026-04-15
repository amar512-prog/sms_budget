package com.example.smsbudgetindia.data

enum class TransactionDirection {
    DEBIT,
    CREDIT;

    companion object {
        fun fromValue(value: String?): TransactionDirection? {
            return entries.firstOrNull { direction ->
                direction.name.equals(value?.trim(), ignoreCase = true)
            }
        }
    }
}

enum class BudgetGroup {
    ESSENTIALS,
    DISCRETIONARY,
    INCOME,
    OTHER,
}

enum class BudgetCategory(val label: String, val group: BudgetGroup) {
    FOOD("Food", BudgetGroup.ESSENTIALS),
    BILLS("Bills", BudgetGroup.ESSENTIALS),
    TRANSPORT("Transport", BudgetGroup.ESSENTIALS),
    HEALTH("Health", BudgetGroup.ESSENTIALS),
    SHOPPING("Shopping", BudgetGroup.DISCRETIONARY),
    ENTERTAINMENT("Entertainment", BudgetGroup.DISCRETIONARY),
    TRANSFER("Transfers", BudgetGroup.OTHER),
    CASH("Cash / ATM", BudgetGroup.OTHER),
    INCOME("Income", BudgetGroup.INCOME),
    OTHER("Other", BudgetGroup.OTHER);

    companion object {
        fun fromValue(value: String?): BudgetCategory {
            val normalizedValue = value?.trim().orEmpty()
            return entries.firstOrNull { category ->
                category.name.equals(normalizedValue, ignoreCase = true) ||
                    category.label.equals(normalizedValue, ignoreCase = true)
            } ?: OTHER
        }
    }
}

enum class ClassificationSource {
    RULES,
    LLM,
    LLM_FALLBACK;

    companion object {
        fun fromValue(value: String?): ClassificationSource {
            return entries.firstOrNull { source ->
                source.name.equals(value?.trim(), ignoreCase = true)
            } ?: RULES
        }
    }
}

data class SmsMessage(
    val id: Long,
    val sender: String,
    val body: String,
    val timestampMillis: Long,
)

data class ParsedTransaction(
    val id: Long,
    val sender: String,
    val amount: Double,
    val direction: TransactionDirection,
    val category: BudgetCategory,
    val merchant: String?,
    val accountHint: String?,
    val bankName: String = "Unknown bank",
    val accountKey: String = "unknown",
    val accountDisplayName: String = "Unknown bank",
    val occurredAtMillis: Long,
    val rawBody: String,
    val classificationSource: ClassificationSource = ClassificationSource.RULES,
)

data class CategorySpend(
    val category: BudgetCategory,
    val amount: Double,
)

data class FinancialAccountSummary(
    val accountKey: String,
    val accountDisplayName: String,
    val bankName: String,
    val accountHint: String?,
    val expenses: Double,
    val income: Double,
    val transactionCount: Int,
)

data class MonthlyCashflow(
    val monthKey: String,
    val monthLabel: String,
    val expenses: Double,
    val income: Double,
)

data class BudgetInsight(
    val title: String,
    val description: String,
)

data class LlmModelDownloadState(
    val autoDownloadEnabled: Boolean = false,
    val allowMeteredDownload: Boolean = false,
    val modelInstalled: Boolean = false,
    val isDownloading: Boolean = false,
    val progressPercent: Int? = null,
    val statusMessage: String = "Model not installed.",
)

data class BudgetSummary(
    val monthLabel: String,
    val transactionCount: Int,
    val monthlyExpenses: Double,
    val monthlyIncome: Double,
    val analysisIncome: Double,
    val savingsRoom: Double,
    val netCashflow: Double,
    val trackedAccounts: List<FinancialAccountSummary>,
    val monthlyCashflows: List<MonthlyCashflow>,
    val categorySpends: List<CategorySpend>,
    val recentTransactions: List<ParsedTransaction>,
    val insights: List<BudgetInsight>,
)

data class BudgetUiState(
    val isLoading: Boolean = false,
    val monthlyIncomeInput: String = "",
    val transactions: List<ParsedTransaction> = emptyList(),
    val summary: BudgetSummary? = null,
    val errorMessage: String? = null,
    val importSummaryMessage: String? = null,
    val realtimeSmsAvailable: Boolean = false,
    val smsPermissionsGranted: Boolean = false,
    val llmEnabled: Boolean = false,
    val llmModelDownloadState: LlmModelDownloadState = LlmModelDownloadState(),
)
