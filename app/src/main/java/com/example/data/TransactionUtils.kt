package com.example.data

import java.security.MessageDigest
import java.util.Locale

/**
 * Normalizes transaction fields, applies safe fallbacks ("Unknown Recipient", "Not Available"),
 * keeps transactionId and upiReferenceNumber strictly separate, and computes deterministic
 * fingerprints without inventing missing data.
 */
object TransactionUtils {

    fun cleanOptional(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("null", ignoreCase = true) || trimmed.equals("n/a", ignoreCase = true)) return null
        return trimmed
    }

    fun normalizeRecipientName(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) {
            TransactionDefaults.UNKNOWN_RECIPIENT
        } else {
            trimmed
        }
    }

    fun normalizeTransactionId(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true) || trimmed.equals("n/a", ignoreCase = true)) {
            TransactionDefaults.NOT_AVAILABLE
        } else {
            trimmed
        }
    }

    fun normalizePaymentMethod(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) TransactionDefaults.DEFAULT_PAYMENT_METHOD else trimmed
    }

    /**
     * Parses any positive rupee amount string (e.g., "10", "₹5,000.50", "0.50") to exact paise.
     * No minimum floor is enforced — any amount > 0 paise is accepted.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val match = Regex("""^(\d+)(?:\.(\d{1,2}))?$""").matchEntire(cleaned) ?: return null
        val rupees = match.groupValues[1].toLongOrNull() ?: return null
        val fracStr = match.groupValues[2]
        val paisePart = when (fracStr.length) {
            0 -> 0L
            1 -> fracStr.toLong() * 10L
            2 -> fracStr.toLong()
            else -> return null
        }
        return try {
            val total = Math.addExact(Math.multiplyExact(rupees, 100L), paisePart)
            if (total > 0L) total else null
        } catch (_: ArithmeticException) {
            null
        }
    }

    /**
     * Formats exact paise using Indian numbering system (e.g., 500000 -> "₹5,000", 1050 -> "₹10.50").
     */
    fun formatPaise(amountPaise: Long, includeSymbol: Boolean = true): String {
        val negative = amountPaise < 0
        val absPaise = kotlin.math.abs(amountPaise)
        val rupees = absPaise / 100L
        val paise = absPaise % 100L
        val formattedRupees = formatIndianInteger(rupees)
        val body = if (paise == 0L) {
            formattedRupees
        } else {
            "$formattedRupees.${String.format(Locale.US, "%02d", paise)}"
        }
        val sign = if (negative) "-" else ""
        val symbol = if (includeSymbol) "₹" else ""
        return "$sign$symbol$body"
    }

    fun formatPaiseForInput(amountPaise: Long): String {
        val rupees = amountPaise / 100L
        val paise = amountPaise % 100L
        return if (paise == 0L) {
            rupees.toString()
        } else {
            "$rupees.${String.format(Locale.US, "%02d", paise)}"
        }
    }

    private fun formatIndianInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.substring(str.length - 3)
        val rest = str.substring(0, str.length - 3)
        val sb = StringBuilder()
        var count = 0
        for (i in rest.length - 1 downTo 0) {
            sb.append(rest[i])
            count++
            if (count == 2 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().append(',').append(lastThree).toString()
    }

    /**
     * Builds a deterministic SHA-256 fingerprint:
     * - When transactionId is available, anchor on it + amount + type.
     * - Else when upiReferenceNumber (RRN) is available, anchor on RRN + amount + type.
     * - For SMS/NOTIFICATION without IDs, bucket timestamp to 5-minute window to catch duplicate notifications.
     * - For MANUAL/IMPORTED without IDs, include exact timestamp millis so distinct same-amount entries remain allowed.
     */
    fun computeFingerprint(
        amountPaise: Long,
        recipientName: String,
        transactionId: String,
        upiReferenceNumber: String?,
        transactionDateTime: Long,
        transactionType: String,
        source: String,
        note: String? = null
    ): String {
        val normTxnId = normalizeTransactionId(transactionId)
        val normRrn = cleanOptional(upiReferenceNumber)
        val normRecipient = normalizeRecipientName(recipientName).lowercase(Locale.ROOT)
        val normType = TransactionType.fromString(transactionType).name
        val normSource = TransactionSource.fromString(source).name

        val key = when {
            normTxnId != TransactionDefaults.NOT_AVAILABLE -> {
                "TXN|${normTxnId.uppercase(Locale.ROOT)}|$amountPaise|$normType"
            }
            normRrn != null -> {
                "RRN|${normRrn.uppercase(Locale.ROOT)}|$amountPaise|$normType"
            }
            normSource == TransactionSource.SMS.name || normSource == TransactionSource.NOTIFICATION.name -> {
                val fiveMinBucket = transactionDateTime / (5L * 60L * 1000L)
                "MSG|$normSource|$amountPaise|$normRecipient|$normType|$fiveMinBucket"
            }
            else -> {
                val notePart = note?.trim()?.lowercase(Locale.ROOT).orEmpty()
                "MAN|$normSource|$amountPaise|$normRecipient|$normType|$transactionDateTime|$notePart"
            }
        }
        return sha256Hex(key).take(24)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
