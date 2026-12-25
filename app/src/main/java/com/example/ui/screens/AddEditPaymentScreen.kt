package com.example.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.CategoryEntity
import com.example.data.SaveResult
import com.example.data.TransactionDefaults
import com.example.data.TransactionEntity
import com.example.data.TransactionSource
import com.example.data.TransactionStatus
import com.example.data.TransactionType
import com.example.data.TransactionUtils
import com.example.parser.PaymentParser
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusReviewBg
import com.example.ui.theme.StatusReviewText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val formDateTimeFormat = SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.US)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditPaymentScreen(
    editTransactionId: Long?,
    prefill: TransactionEntity?,
    initialWarnings: List<String>,
    categories: List<CategoryEntity>,
    onBack: () -> Unit,
    onSave: (TransactionEntity, Boolean, (SaveResult) -> Unit) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isEditing = editTransactionId != null

    var amountText by remember(prefill) {
        mutableStateOf(
            if (prefill != null && prefill.amountPaise > 0L) {
                TransactionUtils.formatPaiseForInput(prefill.amountPaise)
            } else ""
        )
    }
    var recipientName by remember(prefill) {
        mutableStateOf(
            prefill?.recipientName
                ?.takeUnless { it.equals(TransactionDefaults.UNKNOWN_RECIPIENT, ignoreCase = true) }
                .orEmpty()
        )
    }
    var recipientUpiId by remember(prefill) { mutableStateOf(prefill?.recipientUpiId.orEmpty()) }
    var recipientPhone by remember(prefill) { mutableStateOf(prefill?.recipientPhone.orEmpty()) }
    var merchantName by remember(prefill) { mutableStateOf(prefill?.merchantName.orEmpty()) }
    var transactionId by remember(prefill) {
        mutableStateOf(
            prefill?.transactionId
                ?.takeUnless { it.equals(TransactionDefaults.NOT_AVAILABLE, ignoreCase = true) }
                .orEmpty()
        )
    }
    var upiReferenceNumber by remember(prefill) { mutableStateOf(prefill?.upiReferenceNumber.orEmpty()) }
    var paymentMethod by remember(prefill) {
        mutableStateOf(prefill?.paymentMethod ?: "UPI")
    }
    var categoryId by remember(prefill) {
        mutableStateOf(prefill?.categoryId ?: TransactionDefaults.DEFAULT_CATEGORY_ID)
    }
    var note by remember(prefill) { mutableStateOf(prefill?.note.orEmpty()) }
    var dateTimeMillis by remember(prefill) {
        mutableLongStateOf(prefill?.transactionDateTime ?: System.currentTimeMillis())
    }
    var transactionType by remember(prefill) {
        mutableStateOf(prefill?.typeEnum ?: TransactionType.DEBIT)
    }
    var status by remember(prefill) {
        mutableStateOf(prefill?.statusEnum ?: TransactionStatus.COMPLETED)
    }
    var source by remember(prefill) {
        mutableStateOf(prefill?.sourceEnum ?: TransactionSource.MANUAL)
    }

    var warnings by remember(initialWarnings) { mutableStateOf(initialWarnings) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var duplicateMatch by remember { mutableStateOf<TransactionEntity?>(null) }
    var pendingSaveEntity by remember { mutableStateOf<TransactionEntity?>(null) }

    var showPrefillBox by remember { mutableStateOf(false) }
    var rawPasteText by remember { mutableStateOf("") }
    var pasteSource by remember { mutableStateOf(TransactionSource.SMS) }

    fun buildCandidate(): TransactionEntity? {
        val paise = TransactionUtils.parseRupeesToPaise(amountText)
        if (paise == null || paise <= 0L) {
            errorText = "Enter a valid positive Amount (e.g., 10, 20, 50, 100.50, 5000)."
            return null
        }
        errorText = null
        val now = System.currentTimeMillis()
        val normRecipient = TransactionUtils.normalizeRecipientName(recipientName)
        val normTxnId = TransactionUtils.normalizeTransactionId(transactionId)
        val normRrn = TransactionUtils.cleanOptional(upiReferenceNumber)
        return TransactionEntity(
            id = editTransactionId ?: 0L,
            amountPaise = paise,
            recipientName = normRecipient,
            recipientUpiId = TransactionUtils.cleanOptional(recipientUpiId),
            recipientPhone = TransactionUtils.cleanOptional(recipientPhone),
            merchantName = TransactionUtils.cleanOptional(merchantName),
            transactionId = normTxnId,
            upiReferenceNumber = normRrn,
            paymentMethod = TransactionUtils.normalizePaymentMethod(paymentMethod),
            categoryId = categoryId,
            note = TransactionUtils.cleanOptional(note),
            transactionDateTime = dateTimeMillis,
            transactionType = transactionType.name,
            status = status.name,
            source = source.name,
            fingerprint = TransactionUtils.computeFingerprint(
                amountPaise = paise,
                recipientName = normRecipient,
                transactionId = normTxnId,
                upiReferenceNumber = normRrn,
                transactionDateTime = dateTimeMillis,
                transactionType = transactionType.name,
                source = source.name,
                note = TransactionUtils.cleanOptional(note)
            ),
            createdAt = if (isEditing && prefill != null) prefill.createdAt else now,
            updatedAt = now
        )
    }

    fun pickDateTime() {
        val cal = Calendar.getInstance().apply { timeInMillis = dateTimeMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        cal.set(Calendar.MINUTE, minute)
                        dateTimeMillis = cal.timeInMillis
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    false
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditing) "Edit Payment" else "Add Payment") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("add_edit_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Optional SMS / Notification prefill expander
            if (!isEditing) {
                item {
                    Surface(
                        onClick = { showPrefillBox = !showPrefillBox },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("toggle_prefill_button"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Prefill from SMS / Notification",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Icon(
                                    imageVector = if (showPrefillBox) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = if (showPrefillBox) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            AnimatedVisibility(visible = showPrefillBox) {
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(TransactionSource.SMS, TransactionSource.NOTIFICATION).forEach { src ->
                                            FilterChip(
                                                selected = pasteSource == src,
                                                onClick = { pasteSource = src },
                                                label = { Text(src.label) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = rawPasteText,
                                        onValueChange = { rawPasteText = it },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("prefill_sms_input"),
                                        placeholder = { Text("Paste bank SMS or UPI notification text…") },
                                        minLines = 2,
                                        maxLines = 4
                                    )
                                    Button(
                                        onClick = {
                                            val parsed = PaymentParser.parse(rawPasteText, source = pasteSource)
                                            parsed.amountPaise?.let {
                                                amountText = TransactionUtils.formatPaiseForInput(it)
                                            }
                                            recipientName = parsed.recipientName
                                                .takeUnless { it == TransactionDefaults.UNKNOWN_RECIPIENT }
                                                .orEmpty()
                                            recipientUpiId = parsed.recipientUpiId.orEmpty()
                                            recipientPhone = parsed.recipientPhone.orEmpty()
                                            merchantName = parsed.merchantName.orEmpty()
                                            transactionId = parsed.transactionId
                                                .takeUnless { it == TransactionDefaults.NOT_AVAILABLE }
                                                .orEmpty()
                                            upiReferenceNumber = parsed.upiReferenceNumber.orEmpty()
                                            paymentMethod = parsed.paymentMethod
                                            categoryId = parsed.suggestedCategoryId
                                            note = parsed.note.orEmpty()
                                            transactionType = parsed.transactionType
                                            status = parsed.status
                                            source = parsed.source
                                            warnings = parsed.warnings
                                            errorText = null
                                            showPrefillBox = false
                                        },
                                        enabled = rawPasteText.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("apply_prefill_button")
                                    ) {
                                        Text("Extract & Prefill Fields")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Parser safety warnings banner
            if (warnings.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = StatusReviewBg,
                        border = BorderStroke(1.dp, StatusReviewText.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = StatusReviewText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Please review before saving",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StatusReviewText
                                )
                            }
                            warnings.forEach { w ->
                                Text(
                                    text = "• $w",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusReviewText
                                )
                            }
                        }
                    }
                }
            }

            // Mandatory Amount section (no minimum floor!)
            item {
                SectionCard(title = "Amount (Required — No Minimum Floor)") {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            errorText = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("amount_input"),
                        label = { Text("Amount (₹) *") },
                        placeholder = { Text("e.g., 10, 20, 50, 100.50, 5000") },
                        prefix = {
                            Text(
                                text = "₹ ",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        isError = errorText != null,
                        supportingText = {
                            Text(errorText ?: "Only Amount is mandatory. Blank recipient or Txn ID use safe fallbacks.")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("10", "20", "50", "100", "500", "5000").forEach { preset ->
                            FilterChip(
                                selected = amountText == preset,
                                onClick = {
                                    amountText = preset
                                    errorText = null
                                },
                                modifier = Modifier.testTag("quick_amount_$preset"),
                                label = { Text("₹$preset", fontFamily = JetBrainsMono) }
                            )
                        }
                    }
                }
            }

            // Type & Status
            item {
                SectionCard(title = "Direction & Status") {
                    Text("Transaction Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransactionType.entries.forEach { t ->
                            FilterChip(
                                selected = transactionType == t,
                                onClick = { transactionType = t },
                                label = { Text(t.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TransactionStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }
            }

            // Recipient Details (all optional!)
            item {
                SectionCard(title = "Recipient Details (Optional)") {
                    OutlinedTextField(
                        value = recipientName,
                        onValueChange = { recipientName = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recipient_input"),
                        label = { Text("Recipient Name") },
                        placeholder = { Text("Defaults to \"Unknown Recipient\"") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = recipientUpiId,
                        onValueChange = { recipientUpiId = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_id_input"),
                        label = { Text("Recipient UPI ID") },
                        placeholder = { Text("example@okaxis") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = recipientPhone,
                        onValueChange = { recipientPhone = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Recipient Phone") },
                        placeholder = { Text("10-digit mobile number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                    OutlinedTextField(
                        value = merchantName,
                        onValueChange = { merchantName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Merchant Name") },
                        singleLine = true
                    )
                }
            }

            // Separate Identifiers (CRITICAL requirement)
            item {
                SectionCard(title = "Payment Identifiers (Optional, Kept Separate)") {
                    OutlinedTextField(
                        value = transactionId,
                        onValueChange = { transactionId = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("txn_id_input"),
                        label = { Text("Transaction ID") },
                        placeholder = { Text("Defaults to \"Not Available\"") },
                        supportingText = { Text("Long IDs supported without truncation.") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono)
                    )
                    OutlinedTextField(
                        value = upiReferenceNumber,
                        onValueChange = { upiReferenceNumber = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rrn_input"),
                        label = { Text("UPI Reference Number (RRN)") },
                        placeholder = { Text("12-digit RRN (separate from Txn ID)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono)
                    )
                }
            }

            // Method, Category, Date/Time, Note, Source
            item {
                SectionCard(title = "Classification & Notes") {
                    Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TransactionDefaults.PAYMENT_METHODS.forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = { Text(method) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = categoryId == cat.id,
                                onClick = { categoryId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { pickDateTime() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_datetime_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(formDateTimeFormat.format(Date(dateTimeMillis)))
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_input"),
                        label = { Text("Note") },
                        placeholder = { Text("Optional context, receipt info, or reminder") },
                        minLines = 2,
                        maxLines = 4
                    )

                    Text(
                        text = "Source: ${source.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Save button
            item {
                Button(
                    onClick = {
                        val entity = buildCandidate() ?: return@Button
                        onSave(entity, false) { result ->
                            when (result) {
                                is SaveResult.DuplicateDetected -> {
                                    duplicateMatch = result.existing
                                    pendingSaveEntity = entity
                                }
                                is SaveResult.ValidationError -> errorText = result.message
                                is SaveResult.Success -> Unit
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_payment_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isEditing) "Save Changes" else "Save Payment")
                }
            }
        }
    }

    if (duplicateMatch != null && pendingSaveEntity != null) {
        val dup = duplicateMatch!!
        AlertDialog(
            onDismissRequest = {
                duplicateMatch = null
                pendingSaveEntity = null
            },
            title = { Text("Possible duplicate found") },
            text = {
                Text(
                    "A matching payment (${TransactionUtils.formatPaise(dup.amountPaise)} to ${dup.recipientName}, Txn ID: ${dup.transactionId}) already exists. Save this as a separate record?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toSave = pendingSaveEntity!!
                        duplicateMatch = null
                        pendingSaveEntity = null
                        onSave(toSave, true) {}
                    },
                    modifier = Modifier.testTag("confirm_save_duplicate_button")
                ) {
                    Text("Save Anyway")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        duplicateMatch = null
                        pendingSaveEntity = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
