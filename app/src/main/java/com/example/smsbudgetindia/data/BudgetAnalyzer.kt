package com.example.smsbudgetindia.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

object BudgetAnalyzer {
    fun summarize(
        transactions: List<ParsedTransaction>,
        plannedIncome: Double?,
        now: LocalDate = LocalDate.now(ZoneId.systemDefault()),
    ): BudgetSummary {
        val zoneId = ZoneId.systemDefault()
        val monthlyTransactions = transactions
            .filter { transaction ->
                val transactionDate = Instant.ofEpochMilli(transaction.occurredAtMillis)
                    .atZone(zoneId)
                    .toLocalDate()

                transactionDate.year == now.year &&
                    transactionDate.month == now.month
            }
            .sortedByDescending { it.occurredAtMillis }

        val monthlyExpenses = monthlyTransactions
            .filter { it.direction == TransactionDirection.DEBIT }
            .sumOf { it.amount }

        val monthlyIncome = monthlyTransactions
            .filter { it.direction == TransactionDirection.CREDIT }
            .sumOf { it.amount }

        val incomeForAnalysis = plannedIncome
            ?.takeIf { it > 0.0 }
            ?: monthlyIncome

        val savingsRoom = (incomeForAnalysis - monthlyExpenses).coerceAtLeast(0.0)
        val netCashflow = monthlyIncome - monthlyExpenses
        val categorySpends = monthlyTransactions
            .filter { it.direction == TransactionDirection.DEBIT }
            .groupBy { it.category }
            .map { (category, entries) ->
                CategorySpend(
                    category = category,
                    amount = entries.sumOf { it.amount },
                )
            }
            .sortedByDescending { it.amount }
        val trackedAccounts = monthlyTransactions
            .groupBy { it.accountKey }
            .map { (_, entries) ->
                val first = entries.first()
                FinancialAccountSummary(
                    accountKey = first.accountKey,
                    accountDisplayName = first.accountDisplayName,
                    bankName = first.bankName,
                    accountHint = first.accountHint,
                    expenses = entries
                        .filter { it.direction == TransactionDirection.DEBIT }
                        .sumOf { it.amount },
                    income = entries
                        .filter { it.direction == TransactionDirection.CREDIT }
                        .sumOf { it.amount },
                    transactionCount = entries.size,
                )
            }
            .sortedByDescending { it.expenses + it.income }
        val monthlyCashflows = transactions
            .groupBy { transaction ->
                val date = Instant.ofEpochMilli(transaction.occurredAtMillis)
                    .atZone(zoneId)
                    .toLocalDate()
                YearMonth.of(date.year, date.month)
            }
            .map { (yearMonth, entries) ->
                MonthlyCashflow(
                    monthKey = yearMonth.toString(),
                    monthLabel = "${yearMonth.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${yearMonth.year}",
                    expenses = entries
                        .filter { it.direction == TransactionDirection.DEBIT }
                        .sumOf { it.amount },
                    income = entries
                        .filter { it.direction == TransactionDirection.CREDIT }
                        .sumOf { it.amount },
                )
            }
            .sortedByDescending { it.monthKey }
            .take(6)

        return BudgetSummary(
            monthLabel = now.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
            transactionCount = monthlyTransactions.size,
            monthlyExpenses = monthlyExpenses,
            monthlyIncome = monthlyIncome,
            analysisIncome = incomeForAnalysis,
            savingsRoom = savingsRoom,
            netCashflow = netCashflow,
            trackedAccounts = trackedAccounts,
            monthlyCashflows = monthlyCashflows,
            categorySpends = categorySpends,
            recentTransactions = monthlyTransactions.take(12),
            insights = buildInsights(
                monthlyExpenses = monthlyExpenses,
                monthlyIncome = monthlyIncome,
                incomeForAnalysis = incomeForAnalysis,
                categorySpends = categorySpends,
                trackedAccounts = trackedAccounts,
                transactions = monthlyTransactions,
            ),
        )
    }

    private fun buildInsights(
        monthlyExpenses: Double,
        monthlyIncome: Double,
        incomeForAnalysis: Double,
        categorySpends: List<CategorySpend>,
        trackedAccounts: List<FinancialAccountSummary>,
        transactions: List<ParsedTransaction>,
    ): List<BudgetInsight> {
        if (transactions.isEmpty()) {
            return listOf(
                BudgetInsight(
                    title = "No imported transaction SMS yet",
                    description = "Import an SMS backup XML file and the app will look for bank, card, and UPI alerts from that backup.",
                ),
            )
        }

        val insights = mutableListOf<BudgetInsight>()

        if (incomeForAnalysis <= 0.0) {
            insights += BudgetInsight(
                title = "Add your monthly take-home income",
                description = "The SMS scan found spending, but a manual income value will make the budget advice more useful.",
            )
        } else {
            val essentialsSpend = categorySpends
                .filter { it.category.group == BudgetGroup.ESSENTIALS }
                .sumOf { it.amount }
            val discretionarySpend = categorySpends
                .filter { it.category.group == BudgetGroup.DISCRETIONARY }
                .sumOf { it.amount }
            val essentialsShare = essentialsSpend / incomeForAnalysis
            val discretionaryShare = discretionarySpend / incomeForAnalysis
            val savingsShare = ((incomeForAnalysis - monthlyExpenses) / incomeForAnalysis).coerceAtLeast(0.0)

            if (essentialsShare > 0.55) {
                insights += BudgetInsight(
                    title = "Essentials are above 55% of income",
                    description = "Bills, food, transport, and health costs are taking a large share of this month's cash flow.",
                )
            }

            if (discretionaryShare > 0.30) {
                insights += BudgetInsight(
                    title = "Lifestyle spend is running hot",
                    description = "Shopping and entertainment together are above a 30% rule-of-thumb cap for many households.",
                )
            }

            if (savingsShare < 0.20) {
                insights += BudgetInsight(
                    title = "Savings room is below 20%",
                    description = "This month is trending under a simple 50/30/20-style savings target.",
                )
            } else {
                insights += BudgetInsight(
                    title = "Savings trend looks healthy",
                    description = "Current spending still leaves at least 20% of income available for savings or investing.",
                )
            }
        }

        if (monthlyIncome > 0.0 && monthlyExpenses > monthlyIncome) {
            insights += BudgetInsight(
                title = "Tracked spend is above tracked income",
                description = "Across all accounts, this month's detected outflow is already ahead of detected income.",
            )
        }

        val upiSpend = transactions
            .filter {
                it.direction == TransactionDirection.DEBIT &&
                    (it.category == BudgetCategory.TRANSFER ||
                        it.sender.contains("UPI", ignoreCase = true) ||
                        it.rawBody.contains("upi", ignoreCase = true))
            }
            .sumOf { it.amount }

        if (incomeForAnalysis > 0.0 && upiSpend / incomeForAnalysis > 0.35) {
            insights += BudgetInsight(
                title = "UPI is driving a big share of spend",
                description = "Convenient daily payments can hide budget drift. A recurring cap for UPI outflow may help.",
            )
        }

        categorySpends.firstOrNull()?.let { topCategory ->
            insights += BudgetInsight(
                title = "${topCategory.category.label} is your biggest category",
                description = "It accounts for ${((topCategory.amount / monthlyExpenses.coerceAtLeast(1.0)) * 100).toInt()}% of tracked spending this month.",
            )
        }

        if (trackedAccounts.size > 1) {
            trackedAccounts.maxByOrNull { it.expenses }?.let { topAccount ->
                insights += BudgetInsight(
                    title = "${topAccount.accountDisplayName} has the highest outflow",
                    description = "This account is carrying ${topAccount.transactionCount} tracked transaction notifications this month.",
                )
            }
        }

        return insights.take(4)
    }
}
