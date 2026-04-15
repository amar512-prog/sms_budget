package com.example.smsbudgetindia.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsDeduplicatorTest {
    @Test
    fun `deduplicates repeated salary sms by sender body and minute`() {
        val transactions = SmsDeduplicator.uniqueTransactions(
            listOf(
                ParsedTransaction(
                    id = 1L,
                    sender = "VK-HDFCBK",
                    amount = 85000.0,
                    direction = TransactionDirection.CREDIT,
                    category = BudgetCategory.INCOME,
                    merchant = "SALARY",
                    accountHint = "1234",
                    bankName = "HDFC Bank",
                    accountKey = "hdfc bank::1234",
                    accountDisplayName = "HDFC Bank • 1234",
                    occurredAtMillis = 1713000000000L,
                    rawBody = "INR 85000 credited to A/c XX1234 towards SALARY",
                ),
                ParsedTransaction(
                    id = 99L,
                    sender = "VK-HDFCBK",
                    amount = 85000.0,
                    direction = TransactionDirection.CREDIT,
                    category = BudgetCategory.INCOME,
                    merchant = "SALARY",
                    accountHint = "1234",
                    bankName = "HDFC Bank",
                    accountKey = "hdfc bank::1234",
                    accountDisplayName = "HDFC Bank • 1234",
                    occurredAtMillis = 1713000005000L,
                    rawBody = "INR 85000 credited to A/c XX1234 towards SALARY",
                ),
            ),
        )

        assertEquals(1, transactions.size)
        assertEquals(99L, transactions.first().id)
    }
}
