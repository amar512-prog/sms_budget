package com.example.smsbudgetindia.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsBackupXmlParserTest {
    private val parser = SmsBackupXmlParser()

    @Test
    fun `parses sms backup xml entries`() {
        val xml = """
            <smses count="2">
              <sms _id="1" address="VK-HDFCBK" date="1713000000000" body="Rs.540 debited from A/c XX1234 via UPI to SWIGGY" />
              <sms _id="2" address="VK-SBIINB" date="1713000000500" body="INR 85000 credited to A/c XX7788 towards SALARY" />
            </smses>
        """.trimIndent()

        val messages = parser.parse(xml.byteInputStream())

        assertEquals(2, messages.size)
        assertEquals("VK-HDFCBK", messages[0].sender)
        assertEquals("Rs.540 debited from A/c XX1234 via UPI to SWIGGY", messages[0].body)
        assertEquals(1713000000000L, messages[0].timestampMillis)
        assertEquals(2L, messages[1].id)
    }
}
