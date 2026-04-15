package com.example.smsbudgetindia.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IndianSmsParserTest {
    private val parser = IndianSmsParser()

    @Test
    fun `parses a UPI debit message`() {
        val parsed = parser.parse(
            SmsMessage(
                id = 1L,
                sender = "VK-HDFCBK",
                body = "Rs.540 debited from A/c XX1234 on 13-04-2026 via UPI to SWIGGY. Avl bal: Rs.24000",
                timestampMillis = 1713000000000L,
            ),
        )

        requireNotNull(parsed)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals(540.0, parsed.amount, 0.01)
        assertEquals(BudgetCategory.FOOD, parsed.category)
        assertEquals("SWIGGY", parsed.merchant)
        assertEquals("HDFC Bank", parsed.bankName)
        assertEquals("1234", parsed.accountHint)
        assertEquals("HDFC Bank • 1234", parsed.accountDisplayName)
    }

    @Test
    fun `parses a salary credit message`() {
        val parsed = parser.parse(
            SmsMessage(
                id = 2L,
                sender = "VK-ICICIB",
                body = "INR 85000 credited to A/c XX3421 on 01-04-2026 towards SALARY. Avl Bal INR 101245",
                timestampMillis = 1711920000000L,
            ),
        )

        requireNotNull(parsed)
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
        assertEquals(BudgetCategory.INCOME, parsed.category)
        assertEquals(85000.0, parsed.amount, 0.01)
        assertEquals("ICICI Bank", parsed.bankName)
        assertEquals("3421", parsed.accountHint)
    }

    @Test
    fun `ignores otp messages`() {
        val parsed = parser.parse(
            SmsMessage(
                id = 3L,
                sender = "AD-OTP",
                body = "Your OTP for transaction of Rs 500 is 114422. Do not share it with anyone.",
                timestampMillis = 1711920000000L,
            ),
        )

        assertNull(parsed)
    }

    @Test
    fun `keeps separate account identities for different banks`() {
        val hdfc = parser.parse(
            SmsMessage(
                id = 4L,
                sender = "VK-HDFCBK",
                body = "Rs.1200 debited from A/c XX1234 via UPI to AMAZON",
                timestampMillis = 1713000000000L,
            ),
        )
        val sbi = parser.parse(
            SmsMessage(
                id = 5L,
                sender = "VK-SBIINB",
                body = "Rs.950 debited from A/c XX7788 via UPI to IRCTC",
                timestampMillis = 1713000000000L,
            ),
        )

        requireNotNull(hdfc)
        requireNotNull(sbi)
        assertEquals("HDFC Bank • 1234", hdfc.accountDisplayName)
        assertEquals("SBI • 7788", sbi.accountDisplayName)
    }

    @Test
    fun `falls back to generic account label for numeric sender`() {
        val parsed = parser.parse(
            SmsMessage(
                id = 6L,
                sender = "55555",
                body = "INR 92000 credited to A/c XX1234 on 13-04-2026 towards SALARY. Avl Bal INR 131245",
                timestampMillis = 1713000000000L,
            ),
        )

        requireNotNull(parsed)
        assertEquals("Account • 1234", parsed.accountDisplayName)
        assertEquals("account::1234", parsed.accountKey)
    }

    @Test
    fun `extracts account hint from ending format`() {
        val parsed = parser.parse(
            SmsMessage(
                id = 7L,
                sender = "VK-SBIINB",
                body = "Rs 950 debited from account ending 9012 via UPI to IRCTC on 13-04-2026. Avl bal Rs 12000",
                timestampMillis = 1713000000000L,
            ),
        )

        requireNotNull(parsed)
        assertEquals("9012", parsed.accountHint)
        assertEquals("SBI • 9012", parsed.accountDisplayName)
    }

    @Test
    fun `distinguishes card alerts when digits are missing`() {
        val accountAlert = parser.parse(
            SmsMessage(
                id = 8L,
                sender = "VK-HDFCBK",
                body = "Rs.1200 debited from account via UPI to AMAZON on 13-04-2026",
                timestampMillis = 1713000000000L,
            ),
        )
        val cardAlert = parser.parse(
            SmsMessage(
                id = 9L,
                sender = "VK-HDFCCRD",
                body = "Rs.1200 spent on your card at AMAZON on 13-04-2026",
                timestampMillis = 1713000000001L,
            ),
        )

        requireNotNull(accountAlert)
        requireNotNull(cardAlert)
        assertEquals("HDFC Bank Account", accountAlert.accountDisplayName)
        assertEquals("HDFC Bank Card", cardAlert.accountDisplayName)
        assertNotEquals(accountAlert.accountKey, cardAlert.accountKey)
    }
}
