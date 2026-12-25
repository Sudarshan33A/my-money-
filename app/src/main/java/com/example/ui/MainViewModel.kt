package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CategoryEntity
import com.example.data.DefaultCategories
import com.example.data.SaveResult
import com.example.data.TransactionDefaults
import com.example.data.TransactionEntity
import com.example.data.TransactionRepository
import com.example.data.TransactionSource
import com.example.data.TransactionStatus
import com.example.data.TransactionType
import com.example.data.TransactionUtils
import com.example.parser.ParsedPayment
import com.example.parser.PaymentParser
import com.example.parser.PaymentTestScenarios
import com.example.pdf.PdfReportGenerator
import com.example.pdf.PdfReportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class TransactionFilter(val label: String) {
    ALL("All"),
    COMPLETED("Completed"),
    PENDING("Pending"),
    FAILED("Failed"),
    NEEDS_REVIEW("Needs Review"),
    MISSING_RECIPIENT("Missing Recipient"),
    MISSING_TXN_ID("Missing Txn ID")
}

sealed interface AppScreen {
    data object Home : AppScreen
    data class Details(val transactionId: Long) : AppScreen
    data class AddEdit(
        val editTransactionId: Long? = null,
        val prefill: TransactionEntity? = null,
        val prefillWarnings: List<String> = emptyList()
    ) : AppScreen
}

enum class HomeTab(val label: String) {
    HISTORY("History"),
    PARSE("Smart Parse"),
    REPORTS("Reports")
}

data class LedgerSummary(
    val totalDebitPaise: Long = 0L,
    val totalCreditPaise: Long = 0L,
    val totalCount: Int = 0,
    val needsReviewCount: Int = 0,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val missingRecipientCount: Int = 0,
    val missingTxnIdCount: Int = 0,
    val categoryBreakdown: List<CategoryTotal> = emptyList()
)

data class CategoryTotal(
    val category: CategoryEntity,
    val amountPaise: Long,
    val count: Int
)

data class MainUiState(
    val currentTab: HomeTab = HomeTab.HISTORY,
    val currentScreen: AppScreen = AppScreen.Home,
    val searchQuery: String = "",
    val activeFilter: TransactionFilter = TransactionFilter.ALL,
    val transactions: List<TransactionEntity> = emptyList(),
    val filteredTransactions: List<TransactionEntity> = emptyList(),
    val categories: List<CategoryEntity> = DefaultCategories.list,
    val summary: LedgerSummary = LedgerSummary(),
    val selectedTransaction: TransactionEntity? = null,
    val parserInput: String = "",
    val parserSource: TransactionSource = TransactionSource.SMS,
    val lastParsed: ParsedPayment? = null,
    val isExportingPdf: Boolean = false,
    val lastPdfResult: PdfReportResult? = null,
    val statusMessage: String? = null
)

class MainViewModel(
    private val repository: TransactionRepository
) : ViewModel() {

    private val _currentTab = MutableStateFlow(HomeTab.HISTORY)
    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    private val _searchQuery = MutableStateFlow("")
    private val _activeFilter = MutableStateFlow(TransactionFilter.ALL)
    private val _parserInput = MutableStateFlow("")
    private val _parserSource = MutableStateFlow(TransactionSource.SMS)
    private val _lastParsed = MutableStateFlow<ParsedPayment?>(null)
    private val _isExportingPdf = MutableStateFlow(false)
    private val _lastPdfResult = MutableStateFlow<PdfReportResult?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private val _selectedId = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            repository.ensureCategoriesSeeded()
        }
    }

    val uiState: StateFlow<MainUiState> = combine(
        repository.allTransactions,
        repository.allCategories,
        _currentTab,
        _currentScreen,
        _searchQuery,
        _activeFilter,
        _selectedId,
        _parserInput,
        _parserSource,
        _lastParsed,
        _isExportingPdf,
        _lastPdfResult,
        _statusMessage
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val allTx = args[0] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val dbCategories = args[1] as List<CategoryEntity>
        val tab = args[2] as HomeTab
        val screen = args[3] as AppScreen
        val query = args[4] as String
        val filter = args[5] as TransactionFilter
        val selectedId = args[6] as Long?
        val parserInput = args[7] as String
        val parserSource = args[8] as TransactionSource
        val lastParsed = args[9] as ParsedPayment?
        val isExporting = args[10] as Boolean
        val lastPdf = args[11] as PdfReportResult?
        val message = args[12] as String?

        val categories = dbCategories.ifEmpty { DefaultCategories.list }
        val filtered = filterTransactions(allTx, categories, query, filter)
        val summary = computeSummary(allTx, categories)
        val selected = selectedId?.let { id -> allTx.firstOrNull { it.id == id } }

        MainUiState(
            currentTab = tab,
            currentScreen = screen,
            searchQuery = query,
            activeFilter = filter,
            transactions = allTx,
            filteredTransactions = filtered,
            categories = categories,
            summary = summary,
            selectedTransaction = selected,
            parserInput = parserInput,
            parserSource = parserSource,
            lastParsed = lastParsed,
            isExportingPdf = isExporting,
            lastPdfResult = lastPdf,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    fun selectTab(tab: HomeTab) {
        _currentTab.value = tab
        _currentScreen.value = AppScreen.Home
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: TransactionFilter) {
        _activeFilter.value = filter
    }

    fun openDetails(transactionId: Long) {
        _selectedId.value = transactionId
        _currentScreen.value = AppScreen.Details(transactionId)
    }

    fun openAddPayment(prefill: TransactionEntity? = null, warnings: List<String> = emptyList()) {
        _currentScreen.value = AppScreen.AddEdit(
            editTransactionId = null,
            prefill = prefill,
            prefillWarnings = warnings
        )
    }

    fun openEditPayment(transaction: TransactionEntity) {
        _currentScreen.value = AppScreen.AddEdit(
            editTransactionId = transaction.id,
            prefill = transaction,
            prefillWarnings = emptyList()
        )
    }

    fun navigateBack() {
        when (val screen = _currentScreen.value) {
            is AppScreen.AddEdit -> {
                if (screen.editTransactionId != null) {
                    _selectedId.value = screen.editTransactionId
                    _currentScreen.value = AppScreen.Details(screen.editTransactionId)
                } else {
                    _currentScreen.value = AppScreen.Home
                }
            }
            is AppScreen.Details -> {
                _currentScreen.value = AppScreen.Home
                _selectedId.value = null
            }
            AppScreen.Home -> Unit
        }
    }

    fun updateParserInput(text: String) {
        _parserInput.value = text
    }

    fun updateParserSource(source: TransactionSource) {
        _parserSource.value = source
    }

    fun parseCurrentInput() {
        val text = _parserInput.value
        if (text.isBlank()) {
            _statusMessage.value = "Paste an SMS or notification text first."
            return
        }
        val parsed = PaymentParser.parse(
            rawMessage = text,
            source = _parserSource.value
        )
        _lastParsed.value = parsed
    }

    fun loadScenarioIntoParser(rawText: String, source: TransactionSource) {
        _parserInput.value = rawText
        _parserSource.value = source
        _lastParsed.value = PaymentParser.parse(rawMessage = rawText, source = source)
    }

    fun reviewParsedInAddScreen() {
        val parsed = _lastParsed.value ?: return
        val draft = parsed.toDraftEntity()
        if (draft == null) {
            val fallback = TransactionEntity(
                amountPaise = 0L,
                recipientName = parsed.recipientName,
                recipientUpiId = parsed.recipientUpiId,
                recipientPhone = parsed.recipientPhone,
                merchantName = parsed.merchantName,
                transactionId = parsed.transactionId,
                upiReferenceNumber = parsed.upiReferenceNumber,
                paymentMethod = parsed.paymentMethod,
                categoryId = parsed.suggestedCategoryId,
                note = parsed.note,
                transactionDateTime = parsed.transactionDateTime,
                transactionType = parsed.transactionType.name,
                status = parsed.status.name,
                source = parsed.source.name,
                fingerprint = "",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            openAddPayment(prefill = fallback, warnings = parsed.warnings)
        } else {
            openAddPayment(prefill = draft, warnings = parsed.warnings)
        }
    }

    fun importAllTestScenarios() {
        viewModelScope.launch {
            var added = 0
            var skipped = 0
            val baseTime = System.currentTimeMillis()
            PaymentTestScenarios.all.forEachIndexed { idx, scenario ->
                val ts = baseTime - ((PaymentTestScenarios.all.size - idx) * 60_000L * 18L)
                val parsed = PaymentParser.parse(
                    rawMessage = scenario.rawMessage,
                    source = scenario.source,
                    timestampMillis = ts
                )
                val draft = parsed.toDraftEntity() ?: return@forEachIndexed
                when (repository.saveTransaction(draft, allowDuplicate = false)) {
                    is SaveResult.Success -> added++
                    is SaveResult.DuplicateDetected -> skipped++
                    is SaveResult.ValidationError -> Unit
                }
            }
            _statusMessage.value = if (added > 0) {
                "Loaded $added scenario transactions" + if (skipped > 0) " ($skipped already saved)." else "."
            } else {
                "All 10 scenario transactions are already in your ledger."
            }
        }
    }

    fun saveTransaction(
        entity: TransactionEntity,
        allowDuplicate: Boolean = false,
        onResult: (SaveResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.saveTransaction(entity, allowDuplicate = allowDuplicate)
            if (result is SaveResult.Success) {
                _statusMessage.value = if (entity.id == 0L) {
                    "Saved ${TransactionUtils.formatPaise(result.transaction.amountPaise)} payment."
                } else {
                    "Updated payment details."
                }
                _selectedId.value = result.id
                _currentScreen.value = AppScreen.Details(result.id)
            }
            onResult(result)
        }
    }

    fun updateTransactionStatus(id: Long, status: TransactionStatus) {
        viewModelScope.launch {
            repository.updateStatus(id, status)
            _statusMessage.value = "Status updated to ${status.label}."
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            _statusMessage.value = "Transaction deleted."
            _selectedId.value = null
            _currentScreen.value = AppScreen.Home
        }
    }

    fun exportPdfReport(context: Context, onlyFiltered: Boolean, onReady: (PdfReportResult) -> Unit) {
        val state = uiState.value
        val sourceList = if (onlyFiltered) state.filteredTransactions else state.transactions
        val filterDesc = if (onlyFiltered) {
            buildList {
                add(state.activeFilter.label)
                if (state.searchQuery.isNotBlank()) add("Search: \"${state.searchQuery.trim()}\"")
            }.joinToString(" • ")
        } else {
            "All Transactions"
        }

        _isExportingPdf.value = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    PdfReportGenerator.generateReport(
                        context = context,
                        transactions = sourceList,
                        filterDescription = filterDesc
                    )
                }
                _lastPdfResult.value = result
                _statusMessage.value = "PDF ready (${result.pageCount} page${if (result.pageCount == 1) "" else "s"}, ${result.transactionCount} items)."
                onReady(result)
            } catch (e: Exception) {
                _statusMessage.value = "PDF export failed: ${e.message ?: "Unknown error"}"
            } finally {
                _isExportingPdf.value = false
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    companion object {
        fun filterTransactions(
            all: List<TransactionEntity>,
            categories: List<CategoryEntity>,
            query: String,
            filter: TransactionFilter
        ): List<TransactionEntity> {
            val catNames = categories.associateBy({ it.id }, { it.name.lowercase(Locale.ROOT) })
            val q = query.trim().lowercase(Locale.ROOT)
            val qDigits = q.replace("₹", "").replace(",", "").replace("rs.", "").replace("rs", "").trim()

            return all.filter { tx ->
                val matchesFilter = when (filter) {
                    TransactionFilter.ALL -> true
                    TransactionFilter.COMPLETED -> tx.statusEnum == TransactionStatus.COMPLETED
                    TransactionFilter.PENDING -> tx.statusEnum == TransactionStatus.PENDING
                    TransactionFilter.FAILED -> tx.statusEnum == TransactionStatus.FAILED
                    TransactionFilter.NEEDS_REVIEW -> tx.statusEnum == TransactionStatus.NEEDS_REVIEW
                    TransactionFilter.MISSING_RECIPIENT -> tx.hasMissingRecipient
                    TransactionFilter.MISSING_TXN_ID -> tx.hasMissingTransactionId
                }
                if (!matchesFilter) return@filter false
                if (q.isEmpty()) return@filter true

                val catName = catNames[tx.categoryId].orEmpty()
                val amountFormatted = TransactionUtils.formatPaise(tx.amountPaise, includeSymbol = false)
                    .replace(",", "")
                    .lowercase(Locale.ROOT)
                val amountWithCommas = TransactionUtils.formatPaise(tx.amountPaise, includeSymbol = true)
                    .lowercase(Locale.ROOT)

                tx.recipientName.lowercase(Locale.ROOT).contains(q) ||
                    tx.recipientUpiId.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    tx.recipientPhone.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    tx.merchantName.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    tx.transactionId.lowercase(Locale.ROOT).contains(q) ||
                    tx.upiReferenceNumber.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    tx.paymentMethod.lowercase(Locale.ROOT).contains(q) ||
                    tx.note.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    tx.categoryId.lowercase(Locale.ROOT).contains(q) ||
                    catName.contains(q) ||
                    amountWithCommas.contains(q) ||
                    (qDigits.isNotEmpty() && amountFormatted.contains(qDigits)) ||
                    tx.status.lowercase(Locale.ROOT).contains(q) ||
                    tx.source.lowercase(Locale.ROOT).contains(q)
            }
        }

        fun computeSummary(
            all: List<TransactionEntity>,
            categories: List<CategoryEntity>
        ): LedgerSummary {
            val catMap = categories.associateBy { it.id }
            val debit = all.filter { it.typeEnum == TransactionType.DEBIT && it.statusEnum != TransactionStatus.FAILED }
                .sumOf { it.amountPaise }
            val credit = all.filter { it.typeEnum == TransactionType.CREDIT && it.statusEnum != TransactionStatus.FAILED }
                .sumOf { it.amountPaise }

            val breakdown = all
                .filter { it.typeEnum == TransactionType.DEBIT && it.statusEnum != TransactionStatus.FAILED }
                .groupBy { it.categoryId }
                .map { (catId, list) ->
                    CategoryTotal(
                        category = catMap[catId] ?: DefaultCategories.byId(catId),
                        amountPaise = list.sumOf { it.amountPaise },
                        count = list.size
                    )
                }
                .sortedByDescending { it.amountPaise }

            return LedgerSummary(
                totalDebitPaise = debit,
                totalCreditPaise = credit,
                totalCount = all.size,
                needsReviewCount = all.count { it.statusEnum == TransactionStatus.NEEDS_REVIEW },
                pendingCount = all.count { it.statusEnum == TransactionStatus.PENDING },
                failedCount = all.count { it.statusEnum == TransactionStatus.FAILED },
                missingRecipientCount = all.count { it.hasMissingRecipient },
                missingTxnIdCount = all.count { it.hasMissingTransactionId },
                categoryBreakdown = breakdown
            )
        }

        fun factory(repository: TransactionRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(repository) as T
                }
            }
    }
}
