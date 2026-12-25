package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconKey: String,
    val colorHex: Long
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["transactionDateTime"]),
        Index(value = ["fingerprint"]),
        Index(value = ["categoryId"]),
        Index(value = ["status"]),
        Index(value = ["transactionId"]),
        Index(value = ["upiReferenceNumber"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    val recipientName: String = TransactionDefaults.UNKNOWN_RECIPIENT,
    val recipientUpiId: String? = null,
    val recipientPhone: String? = null,
    val merchantName: String? = null,
    val transactionId: String = TransactionDefaults.NOT_AVAILABLE,
    val upiReferenceNumber: String? = null,
    val paymentMethod: String = TransactionDefaults.DEFAULT_PAYMENT_METHOD,
    val categoryId: String = TransactionDefaults.DEFAULT_CATEGORY_ID,
    val note: String? = null,
    val transactionDateTime: Long,
    val transactionType: String = TransactionType.UNKNOWN.name,
    val status: String = TransactionStatus.NEEDS_REVIEW.name,
    val source: String = TransactionSource.MANUAL.name,
    val fingerprint: String,
    val createdAt: Long,
    val updatedAt: Long
) {
    val hasMissingRecipient: Boolean
        get() = recipientName.isBlank() || recipientName.equals(TransactionDefaults.UNKNOWN_RECIPIENT, ignoreCase = true)

    val hasMissingTransactionId: Boolean
        get() = transactionId.isBlank() || transactionId.equals(TransactionDefaults.NOT_AVAILABLE, ignoreCase = true)

    val typeEnum: TransactionType
        get() = TransactionType.fromString(transactionType)

    val statusEnum: TransactionStatus
        get() = TransactionStatus.fromString(status)

    val sourceEnum: TransactionSource
        get() = TransactionSource.fromString(source)
}

object DefaultCategories {
    val list: List<CategoryEntity> = listOf(
        CategoryEntity("groceries", "Groceries", "shopping_basket", 0xFF1B8A5A),
        CategoryEntity("food", "Food & Dining", "restaurant", 0xFFD96B27),
        CategoryEntity("transport", "Transport", "directions_car", 0xFF2B6CB0),
        CategoryEntity("bills", "Bills & Utilities", "receipt_long", 0xFF6B46C1),
        CategoryEntity("shopping", "Shopping", "shopping_bag", 0xFFB83280),
        CategoryEntity("transfer", "Transfer", "swap_horiz", 0xFF0B6E7D),
        CategoryEntity("health", "Health", "local_hospital", 0xFFC53030),
        CategoryEntity("entertainment", "Entertainment", "movie", 0xFFB7791F),
        CategoryEntity("salary", "Income", "account_balance_wallet", 0xFF0F766E),
        CategoryEntity("other", "Other", "category", 0xFF52606D)
    )

    fun byId(id: String): CategoryEntity =
        list.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: list.last()
}
