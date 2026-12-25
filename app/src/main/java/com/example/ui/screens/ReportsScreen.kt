package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.TransactionUtils
import com.example.pdf.PdfReportResult
import com.example.ui.MainUiState
import com.example.ui.TransactionFilter
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusCompletedBg
import com.example.ui.theme.StatusCompletedText
import com.example.ui.theme.StatusFailedBg
import com.example.ui.theme.StatusFailedText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusReviewBg
import com.example.ui.theme.StatusReviewText

@Composable
fun ReportsScreen(
    state: MainUiState,
    onExportAllPdf: () -> Unit,
    onExportFilteredPdf: () -> Unit,
    onSharePdf: (PdfReportResult) -> Unit,
    onOpenFilter: (TransactionFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = state.summary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("reports_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Multi-page PDF export card
        item(key = "pdf_export") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Multi-Page PDF Report",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Includes all fields with wrapped, non-truncated long Transaction IDs & RRNs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = onExportAllPdf,
                        enabled = !state.isExportingPdf && state.transactions.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_all_pdf_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (state.isExportingPdf) "Generating PDF…"
                            else "Export All (${state.transactions.size} Transactions)"
                        )
                    }

                    if (state.activeFilter != TransactionFilter.ALL || state.searchQuery.isNotBlank()) {
                        OutlinedButton(
                            onClick = onExportFilteredPdf,
                            enabled = !state.isExportingPdf && state.filteredTransactions.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_filtered_pdf_button")
                        ) {
                            Text("Export Current Filter (${state.filteredTransactions.size} Items)")
                        }
                    }

                    if (state.lastPdfResult != null) {
                        val res = state.lastPdfResult
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = StatusCompletedBg
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Last PDF Ready",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StatusCompletedText
                                    )
                                    Text(
                                        text = "${res.pageCount} page${if (res.pageCount == 1) "" else "s"} • ${res.transactionCount} transactions",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusCompletedText.copy(alpha = 0.85f)
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onSharePdf(res) },
                                    modifier = Modifier.testTag("share_last_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Data Quality & Missing Fields Audit
        item(key = "data_audit") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FactCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Data Quality & Review Audit",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuditTile(
                            label = "Needs Review",
                            count = summary.needsReviewCount,
                            bg = StatusReviewBg,
                            fg = StatusReviewText,
                            onClick = { onOpenFilter(TransactionFilter.NEEDS_REVIEW) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audit_needs_review")
                        )
                        AuditTile(
                            label = "Pending",
                            count = summary.pendingCount,
                            bg = StatusPendingBg,
                            fg = StatusPendingText,
                            onClick = { onOpenFilter(TransactionFilter.PENDING) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audit_pending")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuditTile(
                            label = "Missing Recipient",
                            count = summary.missingRecipientCount,
                            bg = StatusReviewBg,
                            fg = StatusReviewText,
                            onClick = { onOpenFilter(TransactionFilter.MISSING_RECIPIENT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audit_missing_recipient")
                        )
                        AuditTile(
                            label = "Missing Txn ID",
                            count = summary.missingTxnIdCount,
                            bg = StatusFailedBg,
                            fg = StatusFailedText,
                            onClick = { onOpenFilter(TransactionFilter.MISSING_TXN_ID) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audit_missing_txn_id")
                        )
                    }
                }
            }
        }

        // Category spending breakdown
        item(key = "category_breakdown") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Spending by Category",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (summary.categoryBreakdown.isEmpty()) {
                        Text(
                            text = "No completed or pending debit transactions yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxAmount = summary.categoryBreakdown.maxOf { it.amountPaise }.coerceAtLeast(1L)
                        summary.categoryBreakdown.forEach { item ->
                            val fraction = (item.amountPaise.toFloat() / maxAmount.toFloat()).coerceIn(0.04f, 1f)
                            val color = Color(item.category.colorHex)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.category.name} (${item.count})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = TransactionUtils.formatPaise(item.amountPaise),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(color)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditTile(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMono,
                    fontFeatureSettings = "tnum"
                ),
                color = fg
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg.copy(alpha = 0.9f)
            )
        }
    }
}
