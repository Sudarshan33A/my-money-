package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DefaultCategories
import com.example.data.TransactionEntity
import com.example.data.TransactionUtils
import com.example.ui.LedgerSummary
import com.example.ui.MainUiState
import com.example.ui.TransactionFilter
import com.example.ui.components.TransactionHistoryCard
import com.example.ui.theme.JetBrainsMono

@Composable
fun HistoryScreen(
    state: MainUiState,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (TransactionFilter) -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onAddClick: () -> Unit,
    onLoadScenarios: () -> Unit,
    onExportPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val categoryMap = state.categories.associateBy { it.id }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("history_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Executive summary hero card
        item(key = "hero") {
            SummaryHeroCard(
                summary = state.summary,
                isExportingPdf = state.isExportingPdf,
                onExportPdf = onExportPdf,
                onReviewClick = { onFilterSelect(TransactionFilter.NEEDS_REVIEW) }
            )
        }

        // Search input
        item(key = "search") {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input"),
                placeholder = {
                    Text(
                        text = "Search recipient, UPI ID, Txn ID, RRN, ₹amount, note…",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search transactions"
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChange("") },
                            modifier = Modifier.testTag("clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
        }

        // Filter chips including Missing Recipient & Missing Txn ID
        item(key = "filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(TransactionFilter.entries) { filter ->
                    val count = when (filter) {
                        TransactionFilter.ALL -> state.summary.totalCount
                        TransactionFilter.COMPLETED -> state.transactions.count { it.status == "COMPLETED" }
                        TransactionFilter.PENDING -> state.summary.pendingCount
                        TransactionFilter.FAILED -> state.summary.failedCount
                        TransactionFilter.NEEDS_REVIEW -> state.summary.needsReviewCount
                        TransactionFilter.MISSING_RECIPIENT -> state.summary.missingRecipientCount
                        TransactionFilter.MISSING_TXN_ID -> state.summary.missingTxnIdCount
                    }
                    val selected = state.activeFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onFilterSelect(filter) },
                        modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                        label = {
                            Text(
                                text = if (count > 0 && filter != TransactionFilter.ALL) {
                                    "${filter.label} ($count)"
                                } else {
                                    filter.label
                                },
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }
            }
        }

        // Section count header
        if (state.filteredTransactions.isNotEmpty()) {
            item(key = "count_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, start = 2.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.filteredTransactions.size} transaction${if (state.filteredTransactions.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.activeFilter != TransactionFilter.ALL || state.searchQuery.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    onSearchChange("")
                                    onFilterSelect(TransactionFilter.ALL)
                                }
                                .testTag("reset_filters_button"),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Empty state or transaction cards
        if (state.filteredTransactions.isEmpty()) {
            item(key = "empty") {
                EmptyHistoryState(
                    hasAnyTransactions = state.transactions.isNotEmpty(),
                    onAddClick = onAddClick,
                    onLoadScenarios = onLoadScenarios,
                    onResetFilters = {
                        onSearchChange("")
                        onFilterSelect(TransactionFilter.ALL)
                    }
                )
            }
        } else {
            items(
                items = state.filteredTransactions,
                key = { it.id }
            ) { tx ->
                TransactionHistoryCard(
                    transaction = tx,
                    category = categoryMap[tx.categoryId] ?: DefaultCategories.byId(tx.categoryId),
                    onClick = { onTransactionClick(tx) }
                )
            }
        }
    }
}

@Composable
private fun SummaryHeroCard(
    summary: LedgerSummary,
    isExportingPdf: Boolean,
    onExportPdf: () -> Unit,
    onReviewClick: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0A4231),
            Color(0xFF0D5B44),
            Color(0xFF176B59)
        )
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "TOTAL SPENT",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB7DDCF),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = TransactionUtils.formatPaise(summary.totalDebitPaise),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = JetBrainsMono,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }

                    Surface(
                        onClick = onExportPdf,
                        enabled = !isExportingPdf && summary.totalCount > 0,
                        modifier = Modifier.testTag("hero_export_pdf_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = "Export PDF report",
                                tint = Color(0xFFF3D999),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isExportingPdf) "Exporting…" else "PDF",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroStatPill(
                        icon = Icons.Outlined.ArrowUpward,
                        label = "Received",
                        value = TransactionUtils.formatPaise(summary.totalCreditPaise),
                        tint = Color(0xFF91EBC7),
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatPill(
                        icon = Icons.Outlined.ArrowDownward,
                        label = "Recorded",
                        value = "${summary.totalCount} txns",
                        tint = Color(0xFFF3D999),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (summary.needsReviewCount > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        onClick = onReviewClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("needs_review_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFE5A448).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFFF5CF8C).copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFFBE1AE),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${summary.needsReviewCount} ambiguous alert${if (summary.needsReviewCount == 1) "" else "s"} marked Needs Review — tap to inspect",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFF3DA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.1f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB7DDCF)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyHistoryState(
    hasAnyTransactions: Boolean,
    onAddClick: () -> Unit,
    onLoadScenarios: () -> Unit,
    onResetFilters: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (hasAnyTransactions) "No matching transactions" else "Track every rupee cleanly",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAnyTransactions) {
                    "Try clearing your search or switching filters to view other payments."
                } else {
                    "Record ₹10, ₹20, ₹50, ₹100, ₹500, ₹5,000, or any payment amount with full IDs and direction-safe SMS parsing."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            if (hasAnyTransactions) {
                OutlinedButton(
                    onClick = onResetFilters,
                    modifier = Modifier.testTag("empty_reset_filters_button")
                ) {
                    Text("Clear Search & Filters")
                }
            } else {
                Button(
                    onClick = onAddClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_add_payment_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Payment")
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onLoadScenarios,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_load_scenarios_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlaylistAddCheck,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load 10 Test Scenarios")
                }
            }
        }
    }
}
