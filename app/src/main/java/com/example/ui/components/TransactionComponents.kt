package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CategoryEntity
import com.example.data.DefaultCategories
import com.example.data.TransactionEntity
import com.example.data.TransactionStatus
import com.example.data.TransactionType
import com.example.data.TransactionUtils
import com.example.ui.theme.CreditColorDark
import com.example.ui.theme.CreditColorLight
import com.example.ui.theme.DebitColorDark
import com.example.ui.theme.DebitColorLight
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusCompletedBg
import com.example.ui.theme.StatusCompletedDarkBg
import com.example.ui.theme.StatusCompletedDarkText
import com.example.ui.theme.StatusCompletedText
import com.example.ui.theme.StatusFailedBg
import com.example.ui.theme.StatusFailedDarkBg
import com.example.ui.theme.StatusFailedDarkText
import com.example.ui.theme.StatusFailedText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingDarkBg
import com.example.ui.theme.StatusPendingDarkText
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusReviewBg
import com.example.ui.theme.StatusReviewDarkBg
import com.example.ui.theme.StatusReviewDarkText
import com.example.ui.theme.StatusReviewText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val cardDateFormat = SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.US)

fun categoryIcon(iconKey: String): ImageVector = when (iconKey) {
    "shopping_basket" -> Icons.Outlined.ShoppingBasket
    "restaurant" -> Icons.Outlined.Restaurant
    "directions_car" -> Icons.Outlined.DirectionsCar
    "receipt_long" -> Icons.Outlined.ReceiptLong
    "shopping_bag" -> Icons.Outlined.ShoppingBag
    "swap_horiz" -> Icons.Outlined.SwapHoriz
    "local_hospital" -> Icons.Outlined.LocalHospital
    "movie" -> Icons.Outlined.Movie
    "account_balance_wallet" -> Icons.Outlined.AccountBalanceWallet
    else -> Icons.Outlined.Category
}

@Composable
fun statusColors(status: TransactionStatus): Pair<Color, Color> {
    val dark = isSystemInDarkTheme()
    return when (status) {
        TransactionStatus.COMPLETED -> if (dark) StatusCompletedDarkBg to StatusCompletedDarkText else StatusCompletedBg to StatusCompletedText
        TransactionStatus.PENDING -> if (dark) StatusPendingDarkBg to StatusPendingDarkText else StatusPendingBg to StatusPendingText
        TransactionStatus.FAILED -> if (dark) StatusFailedDarkBg to StatusFailedDarkText else StatusFailedBg to StatusFailedText
        TransactionStatus.NEEDS_REVIEW -> if (dark) StatusReviewDarkBg to StatusReviewDarkText else StatusReviewBg to StatusReviewText
    }
}

fun statusIcon(status: TransactionStatus): ImageVector = when (status) {
    TransactionStatus.COMPLETED -> Icons.Rounded.CheckCircle
    TransactionStatus.PENDING -> Icons.Outlined.Schedule
    TransactionStatus.FAILED -> Icons.Outlined.ErrorOutline
    TransactionStatus.NEEDS_REVIEW -> Icons.Outlined.WarningAmber
}

@Composable
fun StatusBadge(
    status: TransactionStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = statusColors(status)
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = statusIcon(status),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionHistoryCard(
    transaction: TransactionEntity,
    category: CategoryEntity = DefaultCategories.byId(transaction.categoryId),
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = isSystemInDarkTheme()
    val catColor = Color(category.colorHex)
    val amountColor = when {
        transaction.statusEnum == TransactionStatus.FAILED -> if (dark) StatusFailedDarkText else StatusFailedText
        transaction.statusEnum == TransactionStatus.PENDING -> if (dark) StatusPendingDarkText else StatusPendingText
        transaction.statusEnum == TransactionStatus.NEEDS_REVIEW -> if (dark) StatusReviewDarkText else StatusReviewText
        transaction.typeEnum == TransactionType.CREDIT -> if (dark) CreditColorDark else CreditColorLight
        else -> if (dark) DebitColorDark else DebitColorLight
    }
    val prefix = when (transaction.typeEnum) {
        TransactionType.DEBIT -> "-"
        TransactionType.CREDIT -> "+"
        TransactionType.UNKNOWN -> ""
    }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("transaction_card_${transaction.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(catColor.copy(alpha = if (dark) 0.24f else 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(category.iconKey),
                        contentDescription = category.name,
                        tint = if (dark) catColor.copy(alpha = 0.95f) else catColor,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transaction.recipientName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (transaction.hasMissingRecipient) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = cardDateFormat.format(Date(transaction.transactionDateTime)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$prefix${TransactionUtils.formatPaise(transaction.amountPaise)}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = amountColor,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    StatusBadge(status = transaction.statusEnum)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category, Payment Method, Source chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetaPill(label = category.name, dotColor = catColor)
                MetaPill(label = transaction.paymentMethod)
                MetaPill(label = transaction.sourceEnum.label)
                if (transaction.hasMissingTransactionId) {
                    MetaPill(
                        label = "No Txn ID",
                        tint = if (dark) StatusReviewDarkText else StatusReviewText,
                        bg = if (dark) StatusReviewDarkBg else StatusReviewBg
                    )
                }
            }

            if (!transaction.note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = transaction.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MetaPill(
    label: String,
    dotColor: Color? = null,
    bg: Color = MaterialTheme.colorScheme.surfaceVariant,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1
            )
        }
    }
}
