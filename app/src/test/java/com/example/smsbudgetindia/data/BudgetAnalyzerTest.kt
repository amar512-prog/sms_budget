package com.example.smsbudgetindia.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BudgetAnalyzerTest {
    @Test
    fun `builds monthly totals and separate account summaries`() {
        val summary = BudgetAnalyzer.summarize(
            transactions = listOf(
                ParsedTransaction(
                    id = 1L,
                    sender = "VK-HDFCBK",
                    amount = 540.0,
                    direction = TransactionDirection.DEBIT,
                    category = BudgetCategory.FOOD,
                    merchant = "SWIGGY",
                    accountHint = "1234",
                    bankName = "HDFC Bank",
                    accountKey = "hdfc bank::1234",
                    accountDisplayName = "HDFC Bank • 1234",
                    occurredAtMillis = 1776078443607,
                    rawBody = "debit",
                ),
                ParsedTransaction(
                    id = 2L,
                    sender = "VK-SBIINB",
                    amount = 950.0,
                    direction = TransactionDirection.DEBIT,
                    category = BudgetCategory.TRANSPORT,
                    merchant = "IRCTC",
                    accountHint = "7788",
                    bankName = "SBI",
                    accountKey = "sbi::7788",
                    accountDisplayName = "SBI • 7788",
                    occurredAtMillis = 1776078443608,
                    rawBody = "debit",
                ),
                ParsedTransaction(
                    id = 3L,
                    sender = "VK-HDFCBK",
                    amount = 85000.0,
                    direction = TransactionDirection.CREDIT,
                    category = BudgetCategory.INCOME,
                    merchant = "SALARY",
                    accountHint = "1234",
                    bankName = "HDFC Bank",
                    accountKey = "hdfc bank::1234",
                    accountDisplayName = "HDFC Bank • 1234",
                    occurredAtMillis = 1776078444663,
                    rawBody = "credit",
                ),
                ParsedTransaction(
                    id = 4L,
                    sender = "VK-HDFCBK",
                    amount = 70000.0,
                    direction = TransactionDirection.CREDIT,
                    category = BudgetCategory.INCOME,
                    merchant = "SALARY",
                    accountHint = "1234",
                    bankName = "HDFC Bank",
                    accountKey = "hdfc bank::1234",
                    accountDisplayName = "HDFC Bank • 1234",
                    occurredAtMillis = 1773390044663,
                    rawBody = "march credit",
                ),
            ),
            plannedIncome = 90000.0,
            now = LocalDate.of(2026, 4, 13),
        )

        assertEquals(1490.0, summary.monthlyExpenses, 0.01)
        assertEquals(85000.0, summary.monthlyIncome, 0.01)
        assertEquals(2, summary.trackedAccounts.size)
        assertEquals("HDFC Bank • 1234", summary.trackedAccounts.first().accountDisplayName)
        assertEquals("2026-04", summary.monthlyCashflows.first().monthKey)
        assertEquals(2, summary.monthlyCashflows.size)
    }
}
