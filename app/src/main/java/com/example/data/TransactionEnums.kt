package com.example.data

enum class TransactionType(val label: String) {
    DEBIT("Debit"),
    CREDIT("Credit"),
    UNKNOWN("Unknown");

    companion object {
        fun fromString(value: String?): TransactionType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

enum class TransactionStatus(val label: String) {
    COMPLETED("Completed"),
    PENDING("Pending"),
    FAILED("Failed"),
    NEEDS_REVIEW("Needs Review");

    companion object {
        fun fromString(value: String?): TransactionStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NEEDS_REVIEW
    }
}

enum class TransactionSource(val label: String) {
    MANUAL("Manual"),
    SMS("SMS"),
    NOTIFICATION("Notification"),
    IMPORTED("Imported");

    companion object {
        fun fromString(value: String?): TransactionSource =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MANUAL
    }
}

object TransactionDefaults {
    const val UNKNOWN_RECIPIENT = "Unknown Recipient"
    const val NOT_AVAILABLE = "Not Available"
    const val DEFAULT_CATEGORY_ID = "other"
    const val DEFAULT_PAYMENT_METHOD = "Unspecified"

    val PAYMENT_METHODS = listOf(
        "UPI",
        "Card",
        "Cash",
        "Bank Transfer",
        "Net Banking",
        "Wallet",
        "AutoPay",
        "Unspecified"
    )
}
