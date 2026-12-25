package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DefaultCategories
import com.example.data.TransactionSource
import com.example.data.TransactionUtils
import com.example.parser.ParsedPayment
import com.example.parser.PaymentNotificationListenerService
import com.example.parser.PaymentTestScenarios
import com.example.ui.MainUiState
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusCompletedBg
import com.example.ui.theme.StatusCompletedText
import com.example.ui.theme.StatusReviewBg
import com.example.ui.theme.StatusReviewText

@Composable
fun SmartParseScreen(
    state: MainUiState,
    onInputChange: (String) -> Unit,
    onSourceChange: (TransactionSource) -> Unit,
    onParseClick: () -> Unit,
    onReviewAndSave: () -> Unit,
    onLoadScenario: (String, TransactionSource) -> Unit,
    onImportAllScenarios: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listenerEnabled = remember(state.currentTab) {
        PaymentNotificationListenerService.isNotificationAccessEnabled(context)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("smart_parse_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Direction-safety intro card
        item(key = "intro") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Direction-Safe Parser",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Parses SMS & notifications on-device. Ambiguous alerts, collect requests, pending, and failed payments are never auto-marked Completed. Transaction ID and UPI Reference (RRN) stay strictly separate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Optional Notification Listener status (Play-compliant, no READ_SMS)
        item(key = "listener_status") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (listenerEnabled) Icons.Outlined.CheckCircle else Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = if (listenerEnabled) StatusCompletedText else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (listenerEnabled) "Live Notification Reader Active" else "Optional Live Notification Reader",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (listenerEnabled) {
                                "Reads payment notifications locally into My Money."
                            } else {
                                "Grant Notification Access to capture UPI alerts automatically without SMS permission."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        modifier = Modifier.testTag("open_notification_settings_button")
                    ) {
                        Text(if (listenerEnabled) "Manage" else "Enable")
                    }
                }
            }
        }

        // Interactive paste & parse box
        item(key = "parser_box") {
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
                        text = "Paste Payment SMS or Notification",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TransactionSource.SMS, TransactionSource.NOTIFICATION).forEach { src ->
                            FilterChip(
                                selected = state.parserSource == src,
                                onClick = { onSourceChange(src) },
                                modifier = Modifier.testTag("parser_source_${src.name.lowercase()}"),
                                label = { Text(src.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.parserInput,
                        onValueChange = onInputChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parser_message_input"),
                        placeholder = {
                            Text("e.g., INR 50.00 debited paid to Sharma Bakery. Txn ID: TXN123456. UPI Ref: 435599887766.")
                        },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp)
                    )

                    Button(
                        onClick = onParseClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("parse_message_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyze Message")
                    }
                }
            }
        }

        // Parsed preview
        if (state.lastParsed != null) {
            item(key = "parsed_result") {
                ParsedPreviewCard(
                    parsed = state.lastParsed,
                    onReviewAndSave = onReviewAndSave
                )
            }
        }

        // All 10 test scenarios header
        item(key = "scenarios_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "10 Built-In Test Scenarios",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tap any card to parse & inspect, or load all into your ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onImportAllScenarios,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("load_all_scenarios_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlaylistAddCheck,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Load All 10 Scenarios to Ledger")
            }
        }

        items(
            items = PaymentTestScenarios.all,
            key = { it.number }
        ) { scenario ->
            Card(
                onClick = { onLoadScenario(scenario.rawMessage, scenario.source) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scenario_card_${scenario.number}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${scenario.number}. ${scenario.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = scenario.source.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = scenario.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = scenario.rawMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
private fun ParsedPreviewCard(
    parsed: ParsedPayment,
    onReviewAndSave: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parsed_preview_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Extracted Preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                StatusBadge(status = parsed.status)
            }

            if (parsed.warnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusReviewBg
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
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
                                text = "Safety Check",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusReviewText
                            )
                        }
                        parsed.warnings.forEach { w ->
                            Text(
                                text = "• $w",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusReviewText
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusCompletedBg
                ) {
                    Text(
                        text = "Clear direction and all core identifiers detected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusCompletedText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ParsedRow(
                "Amount",
                parsed.amountPaise?.let { "${TransactionUtils.formatPaise(it)} ($it paise)" } ?: "Not found — enter manually",
                mono = true
            )
            ParsedRow("Direction", parsed.transactionType.label)
            ParsedRow("Recipient", parsed.recipientName)
            ParsedRow("Transaction ID", parsed.transactionId, mono = true)
            ParsedRow("UPI Reference (RRN)", parsed.upiReferenceNumber ?: "Not provided", mono = true)
            ParsedRow("UPI ID", parsed.recipientUpiId ?: "Not provided", mono = true)
            ParsedRow("Phone", parsed.recipientPhone ?: "Not provided", mono = true)
            ParsedRow("Merchant", parsed.merchantName ?: "Not provided")
            ParsedRow("Payment Method", parsed.paymentMethod)
            ParsedRow("Category", DefaultCategories.byId(parsed.suggestedCategoryId).name)
            ParsedRow("Note", parsed.note ?: "None")
            ParsedRow("Fingerprint", parsed.fingerprint ?: "Pending amount", mono = true)

            Button(
                onClick = onReviewAndSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("review_and_save_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Review & Edit Before Save")
            }
        }
    }
}

@Composable
private fun ParsedRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(126.dp)
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
            },
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
