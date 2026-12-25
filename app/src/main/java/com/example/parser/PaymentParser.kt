package com.example.parser

import com.example.data.TransactionDefaults
import com.example.data.TransactionEntity
import com.example.data.TransactionSource
import com.example.data.TransactionStatus
import com.example.data.TransactionType
import com.example.data.TransactionUtils
import java.util.Locale

data class ParsedPayment(
    val rawText: String,
    val amountPaise: Long?,
    val recipientName: String,
    val recipientUpiId: String?,
    val recipientPhone: String?,
    val merchantName: String?,
    val transactionId: String,
    val upiReferenceNumber: String?,
    val paymentMethod: String,
    val suggestedCategoryId: String,
    val note: String?,
    val transactionDateTime: Long,
    val transactionType: TransactionType,
    val status: TransactionStatus,
    val source: TransactionSource,
    val isAmbiguous: Boolean,
    val warnings: List<String>,
    val fingerprint: String?
) {
    fun toDraftEntity(): TransactionEntity? {
        val paise = amountPaise ?: return null
        val now = System.currentTimeMillis()
        val fp = fingerprint ?: TransactionUtils.computeFingerprint(
            amountPaise = paise,
            recipientName = recipientName,
            transactionId = transactionId,
            upiReferenceNumber = upiReferenceNumber,
            transactionDateTime = transactionDateTime,
            transactionType = transactionType.name,
            source = source.name,
            note = note
        )
        return TransactionEntity(
            id = 0L,
            amountPaise = paise,
            recipientName = TransactionUtils.normalizeRecipientName(recipientName),
            recipientUpiId = TransactionUtils.cleanOptional(recipientUpiId),
            recipientPhone = TransactionUtils.cleanOptional(recipientPhone),
            merchantName = TransactionUtils.cleanOptional(merchantName),
            transactionId = TransactionUtils.normalizeTransactionId(transactionId),
            upiReferenceNumber = TransactionUtils.cleanOptional(upiReferenceNumber),
            paymentMethod = TransactionUtils.normalizePaymentMethod(paymentMethod),
            categoryId = suggestedCategoryId,
            note = TransactionUtils.cleanOptional(note),
            transactionDateTime = transactionDateTime,
            transactionType = transactionType.name,
            status = status.name,
            source = source.name,
            fingerprint = fp,
            createdAt = now,
            updatedAt = now
        )
    }
}

/**
 * Direction-safe SMS and notification parser for Indian payments (UPI, bank SMS, cards, wallets).
 *
 * Strict guarantees:
 * 1. Never auto-marks ambiguous, collect-request, OTP, pending, or failed alerts as COMPLETED.
 * 2. Never invents missing fields — uses "Unknown Recipient" / "Not Available" / null.
 * 3. Keeps Transaction ID and UPI Reference Number (RRN) strictly separate.
 * 4. Accepts any positive amount with zero minimum floor (₹1, ₹10, ₹20, ₹50, ₹100, ₹500, ₹5,000, etc.).
 */
object PaymentParser {

    private val AMOUNT_REGEX = Regex(
        """(?:₹|INR|Rs\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val AMOUNT_AFTER_VERB_REGEX = Regex(
        """(?:debited|credited|paid|sent|received|amount|txn|payment)\s+(?:of\s+|for\s+|by\s+)?(?:₹|INR|Rs\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Strictly explicit Transaction ID labels (supports very long IDs up to 64 chars)
    private val TRANSACTION_ID_REGEX = Regex(
        """\b(?:Transaction|Txn|Trx|Payment|Order|UTR)\s*(?:ID|No\.?|Number|#)\s*[:\-]?\s*([A-Za-z0-9][A-Za-z0-9\-_]{5,63})""",
        RegexOption.IGNORE_CASE
    )

    // Strictly explicit UPI Reference Number / RRN labels (never matched by "Txn ID")
    private val RRN_REGEX = Regex(
        """\b(?:UPI\s*Ref(?:erence)?(?:\s*No\.?|\s*Number|\s*ID)?|RRN|Ref\s*(?:No\.?|Number|#))\s*[:\-]?\s*([A-Za-z0-9]{8,22})""",
        RegexOption.IGNORE_CASE
    )

    private val UPI_ID_REGEX = Regex(
        """\b([a-zA-Z0-9._\-+]{2,64}@[a-zA-Z][a-zA-Z0-9]{1,31})\b"""
    )

    private val PHONE_LABELED_REGEX = Regex(
        """\b(?:mob(?:ile)?|ph(?:one)?|tel|contact)\s*[:\-]?\s*(?:\+91[\-\s]?)?([6-9]\d{9})\b""",
        RegexOption.IGNORE_CASE
    )
    private val PHONE_STANDALONE_REGEX = Regex(
        """(?<![\dA-Za-z])(?:\+91[\-\s]?)?([6-9]\d{9})(?![\dA-Za-z])"""
    )

    private val RECIPIENT_PATTERNS = listOf(
        Regex("""\b(?:paid|sent|transferred|debited)\s+(?:(?:₹|INR|Rs\.?)\s*[0-9,.]+\s+)?to\s+([A-Za-z0-9][A-Za-z0-9 .&'()\-]{1,48}?)(?=\s+(?:on|via|using|from|for|at|with|by|ref|rrn|upi\s*ref|txn|transaction|utr|avl|bal|if\s+not|is\s+pending|pending|failed|note)|\s*[.,;\n(]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:received|credited)\s+(?:(?:₹|INR|Rs\.?)\s*[0-9,.]+\s+)?from\s+([A-Za-z0-9][A-Za-z0-9 .&'()\-]{1,48}?)(?=\s+(?:on|via|using|to|for|at|with|by|ref|rrn|upi\s*ref|txn|transaction|utr|avl|bal|note)|\s*[.,;\n(]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bmerchant\s*[:\-]\s*([A-Za-z0-9][A-Za-z0-9 .&'()\-]{1,48}?)(?=\s*[.,;\n|]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:spent|used)\s+at\s+([A-Za-z0-9][A-Za-z0-9 .&'()\-]{1,48}?)(?=\s+(?:on|via|using|ref|txn|avl|bal)|\s*[.,;\n]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bto\s+VPA\s+[a-zA-Z0-9._\-+]+@[a-zA-Z0-9]+\s*\(([^)]{2,48})\)""", RegexOption.IGNORE_CASE),
        Regex("""\bInfo\s*[:\-]\s*([^.;\n]{2,48})""", RegexOption.IGNORE_CASE)
    )

    private val DEBIT_KEYWORDS = Regex(
        """\b(debited|paid|sent|spent|withdrawn|charged|deducted|transferred\s+to|payment\s+(?:of|made|to|done)|purchase)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CREDIT_KEYWORDS = Regex(
        """\b(credited|received|deposited|refund(?:ed)?|cashback|reversal\s+credited)\b""",
        RegexOption.IGNORE_CASE
    )
    private val FAILED_KEYWORDS = Regex(
        """\b(failed|declined|unsuccessful|rejected|could\s+not\s+be\s+completed|not\s+completed|bounced|reversed\s+due\s+to\s+failure)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PENDING_KEYWORDS = Regex(
        """\b(pending|processing|awaiting|in\s+progress|initiated|yet\s+to\s+be\s+confirmed|under\s+process)\b""",
        RegexOption.IGNORE_CASE
    )
    private val COLLECT_OR_REQUEST_KEYWORDS = Regex(
        """\b(collect\s+request|has\s+requested|requested\s+(?:money|payment|₹|rs|inr)|approve\s+(?:the\s+)?request|autopay\s+reminder|due\s+on|bill\s+generated|mandate\s+notification|otp\b|one[\-\s]time\s+password|verification\s+code|cashback\s+offer|up\s+to\s+(?:₹|rs))\b""",
        RegexOption.IGNORE_CASE
    )
    private val AMBIGUOUS_KEYWORDS = Regex(
        """\b(transaction\s+alert|upi\s+alert|transaction\s+update|payment\s+update|activity\s+on\s+account|alert\s*:)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SUCCESS_CONFIRMATION_KEYWORDS = Regex(
        """\b(debited|credited|paid|sent|received|completed|successful(?:ly)?|deposited|refunded)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_UPI_EMAIL_TLDS = setOf("com", "in", "co", "org", "net", "io", "edu", "gov", "info")

    fun parse(
        rawMessage: String,
        source: TransactionSource = TransactionSource.SMS,
        timestampMillis: Long = System.currentTimeMillis(),
        title: String? = null
    ): ParsedPayment {
        val combined = listOfNotNull(title?.trim()?.takeIf { it.isNotEmpty() }, rawMessage.trim())
            .joinToString(" | ")
        val warnings = mutableListOf<String>()

        if (combined.isBlank()) {
            return ParsedPayment(
                rawText = rawMessage,
                amountPaise = null,
                recipientName = TransactionDefaults.UNKNOWN_RECIPIENT,
                recipientUpiId = null,
                recipientPhone = null,
                merchantName = null,
                transactionId = TransactionDefaults.NOT_AVAILABLE,
                upiReferenceNumber = null,
                paymentMethod = TransactionDefaults.DEFAULT_PAYMENT_METHOD,
                suggestedCategoryId = TransactionDefaults.DEFAULT_CATEGORY_ID,
                note = null,
                transactionDateTime = timestampMillis,
                transactionType = TransactionType.UNKNOWN,
                status = TransactionStatus.NEEDS_REVIEW,
                source = source,
                isAmbiguous = true,
                warnings = listOf("Empty message — enter Amount manually."),
                fingerprint = null
            )
        }

        // 1. Amount (no minimum floor)
        val amountMatch = AMOUNT_AFTER_VERB_REGEX.find(combined) ?: AMOUNT_REGEX.find(combined)
        val amountPaise = amountMatch?.groupValues?.get(1)?.let { TransactionUtils.parseRupeesToPaise(it) }
        if (amountPaise == null) {
            warnings += "Could not detect payment amount."
        }

        // 2. Transaction ID and UPI Reference Number (RRN) — STRICTLY SEPARATE
        val txnIdRaw = TRANSACTION_ID_REGEX.find(combined)?.groupValues?.get(1)?.trim()
        val rrnRaw = extractSeparateRrn(combined, txnIdRaw)

        val transactionId = TransactionUtils.normalizeTransactionId(txnIdRaw)
        val upiReferenceNumber = TransactionUtils.cleanOptional(rrnRaw)

        if (transactionId == TransactionDefaults.NOT_AVAILABLE) {
            warnings += "Transaction ID missing — kept as \"Not Available\"."
        }
        if (upiReferenceNumber == null) {
            warnings += "UPI Reference (RRN) not present in message."
        }

        // 3. Recipient UPI ID (exclude normal email addresses)
        val recipientUpiId = UPI_ID_REGEX.findAll(combined)
            .map { it.groupValues[1] }
            .firstOrNull { candidate ->
                val handle = candidate.substringAfter('@').lowercase(Locale.ROOT)
                handle !in NON_UPI_EMAIL_TLDS && !handle.contains('.')
            }

        // 4. Phone number (never pull digits from TxnID or RRN)
        val phoneLabeled = PHONE_LABELED_REGEX.find(combined)?.groupValues?.get(1)
        val recipientPhone = phoneLabeled ?: PHONE_STANDALONE_REGEX.findAll(combined)
            .map { it.groupValues[1] }
            .firstOrNull { candidate ->
                (txnIdRaw == null || !txnIdRaw.contains(candidate)) &&
                    (rrnRaw == null || !rrnRaw.contains(candidate))
            }

        // 5. Direction & Status safety evaluation
        val hasDebit = DEBIT_KEYWORDS.containsMatchIn(combined)
        val hasCredit = CREDIT_KEYWORDS.containsMatchIn(combined)
        val hasFailed = FAILED_KEYWORDS.containsMatchIn(combined)
        val hasPending = PENDING_KEYWORDS.containsMatchIn(combined)
        val hasCollectOrPromo = COLLECT_OR_REQUEST_KEYWORDS.containsMatchIn(combined)
        val hasAmbiguousBanner = AMBIGUOUS_KEYWORDS.containsMatchIn(combined)
        val hasSuccessVerb = SUCCESS_CONFIRMATION_KEYWORDS.containsMatchIn(combined)

        val isDirectionConflict = hasDebit && hasCredit
        val isAmbiguous = isDirectionConflict ||
            (!hasDebit && !hasCredit) ||
            hasCollectOrPromo ||
            (hasAmbiguousBanner && !hasSuccessVerb)

        val transactionType = when {
            hasCollectOrPromo -> TransactionType.UNKNOWN
            isDirectionConflict -> TransactionType.UNKNOWN
            hasDebit -> TransactionType.DEBIT
            hasCredit -> TransactionType.CREDIT
            else -> TransactionType.UNKNOWN
        }

        val status = when {
            hasFailed -> {
                warnings += "Failed/declined payment detected."
                TransactionStatus.FAILED
            }
            hasPending -> {
                warnings += "Pending/processing status detected — verify before marking Completed."
                TransactionStatus.PENDING
            }
            hasCollectOrPromo -> {
                warnings += "Collect request / OTP / promo detected — never auto-marked Completed."
                TransactionStatus.NEEDS_REVIEW
            }
            isDirectionConflict -> {
                warnings += "Conflicting debit & credit wording — marked Needs Review."
                TransactionStatus.NEEDS_REVIEW
            }
            transactionType == TransactionType.UNKNOWN -> {
                warnings += "Ambiguous payment direction — marked Needs Review."
                TransactionStatus.NEEDS_REVIEW
            }
            amountPaise == null -> {
                TransactionStatus.NEEDS_REVIEW
            }
            !hasSuccessVerb -> {
                warnings += "Missing completion confirmation — marked Needs Review."
                TransactionStatus.NEEDS_REVIEW
            }
            else -> TransactionStatus.COMPLETED
        }

        // 6. Recipient & Merchant extraction (never invent!)
        val extractedName = extractRecipientName(combined, recipientUpiId)
        val merchantName = extractMerchantName(combined, extractedName)
        val recipientName = when {
            extractedName != null -> extractedName
            merchantName != null -> merchantName
            else -> {
                warnings += "Recipient name missing — defaulted to \"Unknown Recipient\"."
                TransactionDefaults.UNKNOWN_RECIPIENT
            }
        }

        // 7. Payment method (only from explicit keywords)
        val paymentMethod = detectPaymentMethod(combined, recipientUpiId, upiReferenceNumber)

        // 8. Category suggestion from text cues
        val suggestedCategoryId = suggestCategory(combined, transactionType)

        // 9. Fingerprint (if amount found)
        val fingerprint = amountPaise?.let { paise ->
            TransactionUtils.computeFingerprint(
                amountPaise = paise,
                recipientName = recipientName,
                transactionId = transactionId,
                upiReferenceNumber = upiReferenceNumber,
                transactionDateTime = timestampMillis,
                transactionType = transactionType.name,
                source = source.name,
                note = null
            )
        }

        val note = extractOptionalNote(rawMessage)

        return ParsedPayment(
            rawText = rawMessage.trim(),
            amountPaise = amountPaise,
            recipientName = recipientName,
            recipientUpiId = recipientUpiId,
            recipientPhone = recipientPhone,
            merchantName = merchantName,
            transactionId = transactionId,
            upiReferenceNumber = upiReferenceNumber,
            paymentMethod = paymentMethod,
            suggestedCategoryId = suggestedCategoryId,
            note = note,
            transactionDateTime = timestampMillis,
            transactionType = transactionType,
            status = status,
            source = source,
            isAmbiguous = isAmbiguous,
            warnings = warnings,
            fingerprint = fingerprint
        )
    }

    private fun extractSeparateRrn(text: String, txnId: String?): String? {
        for (match in RRN_REGEX.findAll(text)) {
            val candidate = match.groupValues[1].trim()
            if (txnId != null && candidate.equals(txnId, ignoreCase = true)) {
                continue
            }
            return candidate
        }
        return null
    }

    private fun extractRecipientName(text: String, upiId: String?): String? {
        for (pattern in RECIPIENT_PATTERNS) {
            val raw = pattern.find(text)?.groupValues?.get(1)?.trim() ?: continue
            val cleaned = cleanRecipientCandidate(raw, upiId)
            if (cleaned != null) return cleaned
        }
        return null
    }

    private fun cleanRecipientCandidate(raw: String, upiId: String?): String? {
        var value = raw
            .replace(Regex("""^(?:VPA|UPI|Mr\.?|Mrs\.?|Ms\.?|M/s\.?)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:on|via|using|from|ref|rrn|txn|upi|date|bal|avl)\b.*$""", RegexOption.IGNORE_CASE), "")
            .trim(' ', '-', ':', '.', ',', '|')
        if (upiId != null && value.equals(upiId, ignoreCase = true)) {
            return null
        }
        if (value.contains("@")) {
            return null
        }
        val lowered = value.lowercase(Locale.ROOT)
        val banned = setOf(
            "upi", "bank", "a/c", "ac", "account", "card", "wallet",
            "your", "you", "unknown", "merchant", "rs", "inr", "sms",
            "alert", "app", "phone", "mobile"
        )
        if (value.length < 2 || lowered in banned || value.all { it.isDigit() || it == 'X' || it == 'x' || it == '*' }) {
            return null
        }
        return value
    }

    private fun extractMerchantName(text: String, extractedRecipient: String?): String? {
        val explicitMerchant = Regex(
            """\b(?:merchant|store|at)\s*[:\-]?\s+([A-Za-z0-9][A-Za-z0-9 .&'()\-]{2,40}?)(?=\s+(?:on|via|using|ref|rrn|txn|avl|bal|for)|\s*[.,;\n|]|$)""",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.get(1)?.let { cleanRecipientCandidate(it, null) }
        if (explicitMerchant != null) return explicitMerchant
        if (extractedRecipient != null && Regex("""\b(mart|store|cafe|coffee|stall|foods?|pharmacy|motors|traders|enterprises|swiggy|zomato|amazon|flipkart|uber|ola|rapido|dmart|blinkit|zepto|apollo|restaurant|hotel|bakers?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(extractedRecipient)) {
            return extractedRecipient
        }
        return null
    }

    private fun detectPaymentMethod(text: String, upiId: String?, rrn: String?): String = when {
        Regex("""\b(upi|gpay|google\s*pay|phonepe|paytm\s*upi|bhim|cred\s*upi|vpa)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) || upiId != null || rrn != null -> "UPI"
        Regex("""\b(autopay|e\-?mandate|standing\s+instruction)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "AutoPay"
        Regex("""\b(credit\s*card|debit\s*card|card\s+ending|pos|visa|mastercard|rupay)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Card"
        Regex("""\b(neft|rtgs|imps|bank\s+transfer)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Bank Transfer"
        Regex("""\b(net\s*banking|internet\s+banking)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Net Banking"
        Regex("""\b(wallet|amazon\s*pay|paytm\s*wallet|mobikwik|freecharge)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Wallet"
        Regex("""\bcash\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Cash"
        else -> TransactionDefaults.DEFAULT_PAYMENT_METHOD
    }

    private fun suggestCategory(text: String, type: TransactionType): String {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            type == TransactionType.CREDIT && Regex("""\b(salary|payroll|refund|cashback|interest|dividend)\b""").containsMatchIn(lower) -> "salary"
            Regex("""\b(chai|tea|coffee|cafe|swiggy|zomato|restaurant|food|baker|tiffin|hotel|biryani|pizza)\b""").containsMatchIn(lower) -> "food"
            Regex("""\b(dmart|grocer|supermarket|kirana|blinkit|zepto|bigbasket|milk|vegetable|fruit)\b""").containsMatchIn(lower) -> "groceries"
            Regex("""\b(uber|ola|rapido|auto|metro|bus|train|irctc|fuel|petrol|diesel|parking|toll|fastag)\b""").containsMatchIn(lower) -> "transport"
            Regex("""\b(electricity|bescom|mseb|bill|recharge|airtel|jio|vi|broadband|wifi|gas|water|rent|dth)\b""").containsMatchIn(lower) -> "bills"
            Regex("""\b(amazon|flipkart|myntra|ajio|nykaa|mall|shopping|store|cloth)\b""").containsMatchIn(lower) -> "shopping"
            Regex("""\b(apollo|pharmacy|medplus|hospital|clinic|doctor|health|medical|lab)\b""").containsMatchIn(lower) -> "health"
            Regex("""\b(movie|bookmyshow|netflix|hotstar|spotify|prime|game|cinema)\b""").containsMatchIn(lower) -> "entertainment"
            Regex("""\b(neft|rtgs|imps|transfer|sent to)\b""").containsMatchIn(lower) -> "transfer"
            else -> TransactionDefaults.DEFAULT_CATEGORY_ID
        }
    }

    private fun extractOptionalNote(rawMessage: String): String? {
        val explicitNote = Regex(
            """\b(?:note|remark|memo|for)\s*[:\-]\s*([^.;\n]{2,80})""",
            RegexOption.IGNORE_CASE
        ).find(rawMessage)?.groupValues?.get(1)?.trim()
        return TransactionUtils.cleanOptional(explicitNote)
    }
}
