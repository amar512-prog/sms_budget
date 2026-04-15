package com.example.smsbudgetindia.data

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import javax.xml.parsers.SAXParserFactory

class SmsBackupXmlParser {
    fun parse(
        inputStream: InputStream,
        maxMessages: Int = 25000,
    ): List<SmsMessage> {
        val messages = mutableListOf<SmsMessage>()
        var fallbackIndex = 0L

        val handler = object : DefaultHandler() {
            override fun startElement(
                uri: String?,
                localName: String?,
                qName: String?,
                attributes: Attributes,
            ) {
                val elementName = localName?.takeIf { it.isNotBlank() } ?: qName.orEmpty()
                if (elementName != "sms" || messages.size >= maxMessages) {
                    return
                }

                val body = attributes.getValue("body").orEmpty().trim()
                if (body.isBlank()) {
                    return
                }

                val sender = attributes.getValue("address").orEmpty().trim()
                val timestampMillis = attributes.getValue("date")?.toLongOrNull() ?: 0L
                val id = attributes.getValue("_id")?.toLongOrNull()
                    ?: stableMessageId(
                        sender = sender,
                        body = body,
                        timestampMillis = timestampMillis,
                        fallbackIndex = fallbackIndex++,
                    )

                messages += SmsMessage(
                    id = id,
                    sender = sender,
                    body = body,
                    timestampMillis = timestampMillis,
                )
            }
        }

        SAXParserFactory.newInstance()
            .newSAXParser()
            .parse(inputStream, handler)

        require(messages.isNotEmpty()) {
            "No <sms> entries were found. Import a standard SMS backup XML file."
        }

        return messages
    }

    private fun stableMessageId(
        sender: String,
        body: String,
        timestampMillis: Long,
        fallbackIndex: Long,
    ): Long {
        val seed = "$timestampMillis|$sender|$body|$fallbackIndex"
        return seed.fold(1125899906842597L) { acc, char ->
            (acc * 1315423911L) xor char.code.toLong()
        }
    }
}
