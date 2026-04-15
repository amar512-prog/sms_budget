package com.example.smsbudgetindia.data

class IndianSmsParser {
    private val ignoredHints = listOf(
        "otp",
        "one time password",
        "cvv",
        "credit limit",
        "bill generated",
        "bill due",
        "statement",
        "reward point",
        "loan offer",
        "emi due",
        "minimum due",
    )

    private val debitHints = listOf(
        "debited",
        "spent",
        "paid",
        "purchase",
        "purchased",
        "sent",
        "withdrawn",
        "withdrawal",
        "dr ",
        "payment of",
    )

    private val creditHints = listOf(
        "credited",
        "received",
        "deposited",
        "refund",
        "refunded",
        "cashback",
        "salary",
        "interest",
        "cr ",
    )

    private val amountPatterns = listOf(
        Regex("""(?:rs\.?|inr|mrp|₹)\s*([0-9][0-9,]*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE),
        Regex("""([0-9][0-9,]*(?:\.\d{1,2})?)\s*(?:rs\.?|inr|₹)""", RegexOption.IGNORE_CASE),
    )

    private val merchantPatterns = listOf(
        Regex("""\bto\s+([A-Za-z0-9][A-Za-z0-9 .&@_/-]{2,50})""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+([A-Za-z0-9][A-Za-z0-9 .&@_/-]{2,50})""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+([A-Za-z0-9][A-Za-z0-9 .&@_/-]{2,50})""", RegexOption.IGNORE_CASE),
    )

    private val accountPatterns = listOf(
        Regex(
            """(?:a/c|acct|account|card|debit card|credit card)\s*(?:no\.?|number|ending|end|ending with|ending in|last)?\s*[:\-]?\s*(?:[xX*]+\s*)?([0-9]{4,6})\b""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """(?:ending(?:\s+with|\s+in)?|last\s*(?:4|four)?\s*digits?)\s*[:\-]?\s*(?:[xX*]+\s*)?([0-9]{4,6})\b""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """(?:xx|x|[*]{2,})\s*([0-9]{4,6})\b""",
            RegexOption.IGNORE_CASE,
        ),
    )

    private val cardKeyword = Regex("""\bcard\b""", RegexOption.IGNORE_CASE)
    private val accountKeyword = Regex("""\b(a/c|acct|account)\b""", RegexOption.IGNORE_CASE)
    private val upiKeyword = Regex("""\bupi\b""", RegexOption.IGNORE_CASE)

    private val bankHints = linkedMapOf(
        "hdfcbk" to "HDFC Bank",
        "hdfc bank" to "HDFC Bank",
        "hdfc" to "HDFC Bank",
        "sbiinb" to "SBI",
        "atmsbi" to "SBI",
        "sbibnk" to "SBI",
        "state bank of india" to "SBI",
        "sbi" to "SBI",
        "icicib" to "ICICI Bank",
        "icici bank" to "ICICI Bank",
        "icici" to "ICICI Bank",
        "axisbk" to "Axis Bank",
        "axis bank" to "Axis Bank",
        "axis" to "Axis Bank",
        "kotak" to "Kotak Mahindra Bank",
        "yesbank" to "YES Bank",
        "indusind" to "IndusInd Bank",
        "federal" to "Federal Bank",
        "canara" to "Canara Bank",
        "bob" to "Bank of Baroda",
        "bank of baroda" to "Bank of Baroda",
    )

    fun parse(message: SmsMessage): ParsedTransaction? {
        val normalizedBody = message.body.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        val lowercase = normalizedBody.lowercase()

        if (shouldIgnoreMessage(normalizedBody)) {
            return null
        }

        val amount = extractAmount(normalizedBody) ?: return null
        val direction = inferDirection(lowercase) ?: return null
        val merchant = inferMerchant(normalizedBody)
        val accountHint = extractAccountHint(normalizedBody)
        val bankName = inferBankName(message.sender, normalizedBody)
        val category = inferCategoryForMessage(normalizedBody, merchant, direction)

        return buildTransaction(
            message = message.copy(body = normalizedBody),
            amount = amount,
            direction = direction,
            category = category,
            merchant = merchant,
            bankName = bankName,
            accountHint = accountHint,
            source = ClassificationSource.RULES,
        )
    }

    fun shouldIgnoreMessage(body: String): Boolean {
        val normalized = body.lowercase()
        return ignoredHints.any(normalized::contains)
    }

    fun looksPotentiallyFinancial(body: String): Boolean {
        if (shouldIgnoreMessage(body)) {
            return false
        }

        val normalized = body.lowercase()
        val financialHints = listOf(
            "₹",
            "inr",
            "rs",
            "debited",
            "credited",
            "upi",
            "imps",
            "neft",
            "rtgs",
            "account",
            "a/c",
            "card",
            "spent",
            "received",
        )

        return amountPatterns.any { it.containsMatchIn(body) } &&
            financialHints.any(normalized::contains)
    }

    private fun extractAmount(body: String): Double? {
        return amountPatterns
            .firstNotNullOfOrNull { pattern ->
                pattern.find(body)?.groupValues?.getOrNull(1)?.toDoubleAmount()
            }
            ?.takeIf { it > 0.0 }
    }

    private fun inferDirection(lowercase: String): TransactionDirection? {
        val debitMatch = debitHints.any(lowercase::contains)
        val creditMatch = creditHints.any(lowercase::contains)

        return when {
            debitMatch && !creditMatch -> TransactionDirection.DEBIT
            creditMatch && !debitMatch -> TransactionDirection.CREDIT
            lowercase.contains("upi") && lowercase.contains("to ") -> TransactionDirection.DEBIT
            lowercase.contains("upi") && lowercase.contains("from ") -> TransactionDirection.CREDIT
            lowercase.startsWith("dr") -> TransactionDirection.DEBIT
            lowercase.startsWith("cr") -> TransactionDirection.CREDIT
            else -> null
        }
    }

    fun inferMerchant(body: String): String? {
        return merchantPatterns.firstNotNullOfOrNull { pattern ->
            val raw = pattern.find(body)?.groupValues?.getOrNull(1) ?: return@firstNotNullOfOrNull null
            cleanEntity(raw)
        }
    }

    fun extractAccountHint(body: String): String? {
        val rawValue = accountPatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(body)?.groupValues?.getOrNull(1)
        }
        return normalizeAccountHint(rawValue)
    }

    fun normalizeAccountHint(rawValue: String?): String? {
        val normalized = rawValue
            ?.replace(Regex("""[^0-9xX*]"""), "")
            ?.trim()
            .orEmpty()

        val digits = normalized.filter(Char::isDigit)
        return when {
            digits.length >= 4 -> digits.takeLast(4)
            normalized.isNotBlank() -> normalized.takeLast(4).uppercase()
            else -> null
        }
    }

    fun inferBankName(sender: String, body: String): String? {
        senderSearchTerms(sender).forEach { candidate ->
            bankHints.entries.firstOrNull { (hint, _) ->
                candidate.contains(hint)
            }?.value?.let { return it }
        }

        val bodyLowercase = body.lowercase()
        return bankHints.entries.firstOrNull { (hint, _) ->
            bodyLowercase.contains(hint)
        }?.value ?: senderFingerprint(sender)
    }

    private fun canonicalizeBankName(value: String?): String? {
        val normalizedValue = value
            ?.trim()
            ?.replace(Regex("""\s+"""), " ")
            .orEmpty()
        if (normalizedValue.isBlank()) {
            return null
        }

        val lowerValue = normalizedValue.lowercase()
        val hintedBank = bankHints.entries.firstOrNull { (hint, _) ->
            lowerValue.contains(hint)
        }?.value

        return hintedBank
            ?: normalizedValue.takeUnless { candidate ->
                candidate.equals("linked bank", ignoreCase = true) ||
                    candidate.equals("unknown bank", ignoreCase = true) ||
                    candidate.none(Char::isLetter)
            }
    }

    fun inferCategoryForMessage(
        body: String,
        merchant: String?,
        direction: TransactionDirection,
    ): BudgetCategory {
        if (direction == TransactionDirection.CREDIT) {
            return BudgetCategory.INCOME
        }

        val combined = buildString {
            append(body.lowercase())
            merchant?.let {
                append(' ')
                append(it.lowercase())
            }
        }

        return when {
            combined.containsAny("swiggy", "zomato", "zepto", "blinkit", "instamart", "restaurant", "cafe", "eat") -> BudgetCategory.FOOD
            combined.containsAny("electricity", "broadband", "recharge", "mobile", "gas", "insurance", "rent", "emi", "utility") -> BudgetCategory.BILLS
            combined.containsAny("uber", "ola", "metro", "irctc", "petrol", "diesel", "fuel", "rapido") -> BudgetCategory.TRANSPORT
            combined.containsAny("hospital", "pharmacy", "apollo", "medplus", "clinic") -> BudgetCategory.HEALTH
            combined.containsAny("amazon", "flipkart", "myntra", "ajio", "meesho", "mall") -> BudgetCategory.SHOPPING
            combined.containsAny("netflix", "spotify", "bookmyshow", "hotstar", "prime video", "movie", "gaming") -> BudgetCategory.ENTERTAINMENT
            combined.containsAny("atm", "cash withdrawal", "cash wd", "withdrawn") -> BudgetCategory.CASH
            combined.containsAny("upi", "imps", "neft", "rtgs", "phonepe", "paytm", "gpay", "google pay", "transfer") -> BudgetCategory.TRANSFER
            else -> BudgetCategory.OTHER
        }
    }

    fun buildTransaction(
        message: SmsMessage,
        amount: Double,
        direction: TransactionDirection,
        category: BudgetCategory,
        merchant: String?,
        bankName: String?,
        accountHint: String?,
        source: ClassificationSource,
    ): ParsedTransaction {
        val resolvedBankName = canonicalizeBankName(bankName)
            ?: canonicalizeBankName(inferBankName(message.sender, message.body))
        val normalizedAccountHint = normalizeAccountHint(accountHint) ?: extractAccountHint(message.body)
        val instrumentType = inferInstrumentType(message.body)
        val senderFingerprint = senderFingerprint(message.sender)
        val accountDisplayName = when {
            resolvedBankName != null && normalizedAccountHint != null -> "$resolvedBankName • $normalizedAccountHint"
            resolvedBankName != null && instrumentType != null -> "$resolvedBankName ${instrumentTypeDisplayName(instrumentType)}"
            normalizedAccountHint != null -> "Account • $normalizedAccountHint"
            resolvedBankName != null -> resolvedBankName
            else -> "Unidentified account"
        }
        val accountKey = when {
            resolvedBankName != null && normalizedAccountHint != null -> "${resolvedBankName.lowercase()}::$normalizedAccountHint"
            normalizedAccountHint != null -> "account::$normalizedAccountHint"
            resolvedBankName != null -> buildString {
                append(resolvedBankName.lowercase())
                instrumentType?.let {
                    append("::")
                    append(it)
                }
                senderFingerprint?.let {
                    append("::")
                    append(it.lowercase())
                }
            }
            senderFingerprint != null -> "sender::${senderFingerprint.lowercase()}"
            else -> "unknown::${message.id}"
        }

        return ParsedTransaction(
            id = message.id,
            sender = message.sender,
            amount = amount,
            direction = direction,
            category = category,
            merchant = merchant,
            accountHint = normalizedAccountHint,
            bankName = resolvedBankName ?: "Unknown bank",
            accountKey = accountKey,
            accountDisplayName = accountDisplayName,
            occurredAtMillis = message.timestampMillis,
            rawBody = message.body,
            classificationSource = source,
        )
    }

    private fun cleanEntity(raw: String): String? {
        val cleaned = raw
            .split(
                Regex(
                    """\b(on|ref|utr|bal|avl|available|info|id|txn|txnid|ifsc|acct|account|a/c|date)\b""",
                    RegexOption.IGNORE_CASE,
                ),
            )
            .first()
            .trim(' ', '.', ',', ':', ';', '-', '/')
            .replace(Regex("""\s+"""), " ")

        return cleaned.takeIf { it.length >= 3 }
    }

    private fun inferInstrumentType(body: String): String? {
        return when {
            cardKeyword.containsMatchIn(body) -> "card"
            accountKeyword.containsMatchIn(body) -> "account"
            upiKeyword.containsMatchIn(body) -> "upi"
            else -> null
        }
    }

    private fun instrumentTypeDisplayName(instrumentType: String): String {
        return when (instrumentType) {
            "card" -> "Card"
            "upi" -> "UPI"
            else -> "Account"
        }
    }

    private fun senderSearchTerms(sender: String): List<String> {
        val trimmed = sender.trim()
        if (trimmed.isBlank()) {
            return emptyList()
        }

        val withoutRoute = trimmed
            .substringAfter('-', trimmed)
            .substringAfter('_', trimmed)

        return listOf(
            trimmed.lowercase(),
            withoutRoute.lowercase(),
            withoutRoute.lowercase().replace(Regex("""[^a-z0-9]"""), " "),
        ).distinct()
    }

    private fun senderFingerprint(sender: String): String? {
        val trimmed = sender.trim()
        if (trimmed.isBlank()) {
            return null
        }

        val normalized = trimmed
            .substringAfter('-', trimmed)
            .substringAfter('_', trimmed)
            .filter(Char::isLetterOrDigit)
            .uppercase()

        return normalized.takeIf { candidate ->
            candidate.isNotBlank() && candidate.any(Char::isLetter)
        }
    }

    private fun String.toDoubleAmount(): Double? {
        return replace(",", "").toDoubleOrNull()
    }

    private fun String.containsAny(vararg values: String): Boolean {
        return values.any(::contains)
    }
}
