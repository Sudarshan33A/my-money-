package com.example.data

import kotlinx.coroutines.flow.Flow

sealed class SaveResult {
    data class Success(val id: Long, val transaction: TransactionEntity) : SaveResult()
    data class DuplicateDetected(val existing: TransactionEntity) : SaveResult()
    data class ValidationError(val message: String) : SaveResult()
}

class TransactionRepository(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao
) {
    val allTransactions: Flow<List<TransactionEntity>> = transactionDao.observeAll()
    val allCategories: Flow<List<CategoryEntity>> = categoryDao.observeAll()

    fun observeTransaction(id: Long): Flow<TransactionEntity?> = transactionDao.observeById(id)

    suspend fun getTransaction(id: Long): TransactionEntity? = transactionDao.getById(id)

    suspend fun getAllTransactions(): List<TransactionEntity> = transactionDao.getAll()

    suspend fun ensureCategoriesSeeded() {
        categoryDao.insertAll(DefaultCategories.list)
    }

    suspend fun findDuplicate(fingerprint: String, excludeId: Long? = null): TransactionEntity? {
        val existing = transactionDao.findByFingerprint(fingerprint) ?: return null
        return if (excludeId != null && existing.id == excludeId) null else existing
    }

    suspend fun saveTransaction(
        raw: TransactionEntity,
        allowDuplicate: Boolean = false
    ): SaveResult {
        if (raw.amountPaise <= 0L) {
            return SaveResult.ValidationError("Amount must be greater than ₹0")
        }
        val now = System.currentTimeMillis()
        val normalizedRecipient = TransactionUtils.normalizeRecipientName(raw.recipientName)
        val normalizedTxnId = TransactionUtils.normalizeTransactionId(raw.transactionId)
        val normalizedRrn = TransactionUtils.cleanOptional(raw.upiReferenceNumber)
        val normalizedUpi = TransactionUtils.cleanOptional(raw.recipientUpiId)
        val normalizedPhone = TransactionUtils.cleanOptional(raw.recipientPhone)
        val normalizedMerchant = TransactionUtils.cleanOptional(raw.merchantName)
        val normalizedNote = TransactionUtils.cleanOptional(raw.note)
        val normalizedMethod = TransactionUtils.normalizePaymentMethod(raw.paymentMethod)
        val normalizedCategory = raw.categoryId.trim().ifEmpty { TransactionDefaults.DEFAULT_CATEGORY_ID }
        val normalizedType = TransactionType.fromString(raw.transactionType).name
        val normalizedStatus = TransactionStatus.fromString(raw.status).name
        val normalizedSource = TransactionSource.fromString(raw.source).name

        val fingerprint = TransactionUtils.computeFingerprint(
            amountPaise = raw.amountPaise,
            recipientName = normalizedRecipient,
            transactionId = normalizedTxnId,
            upiReferenceNumber = normalizedRrn,
            transactionDateTime = raw.transactionDateTime,
            transactionType = normalizedType,
            source = normalizedSource,
            note = normalizedNote
        )

        if (!allowDuplicate) {
            val duplicate = findDuplicate(fingerprint, excludeId = if (raw.id > 0) raw.id else null)
            if (duplicate != null) {
                return SaveResult.DuplicateDetected(duplicate)
            }
        }

        val entity = raw.copy(
            recipientName = normalizedRecipient,
            recipientUpiId = normalizedUpi,
            recipientPhone = normalizedPhone,
            merchantName = normalizedMerchant,
            transactionId = normalizedTxnId,
            upiReferenceNumber = normalizedRrn,
            paymentMethod = normalizedMethod,
            categoryId = normalizedCategory,
            note = normalizedNote,
            transactionType = normalizedType,
            status = normalizedStatus,
            source = normalizedSource,
            fingerprint = fingerprint,
            createdAt = if (raw.id == 0L) now else raw.createdAt,
            updatedAt = now
        )

        return if (entity.id == 0L) {
            val newId = transactionDao.insert(entity)
            SaveResult.Success(newId, entity.copy(id = newId))
        } else {
            transactionDao.update(entity)
            SaveResult.Success(entity.id, entity)
        }
    }

    suspend fun updateStatus(id: Long, newStatus: TransactionStatus) {
        val existing = transactionDao.getById(id) ?: return
        transactionDao.update(
            existing.copy(
                status = newStatus.name,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteTransaction(id: Long) {
        transactionDao.deleteById(id)
    }
}
