package com.example.parser

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.MyMoneyApplication
import com.example.data.TransactionSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Optional local-only NotificationListenerService that reads payment notifications without
 * requiring broad SMS permissions. Parsed items keep strict direction safety: ambiguous,
 * pending, failed, and collect-request alerts are never auto-marked COMPLETED.
 */
class PaymentNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val allowedPackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM
        "in.amazon.mShop.android.shopping",       // Amazon Pay
        "com.dreamplug.androidapp",               // CRED
        "com.whatsapp",                           // WhatsApp Pay
        "com.google.android.apps.messaging",      // Messages (bank SMS notification)
        "com.samsung.android.messaging",          // Samsung Messages
        "com.android.mms"                         // Default SMS notification
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg !in allowedPackages && !pkg.contains("bank", ignoreCase = true) && !pkg.contains("upi", ignoreCase = true)) {
            return
        }
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val body = listOfNotNull(bigText, text)
            .firstOrNull { it.isNotBlank() }
            ?: return

        // Quick filter so non-payment notifications are ignored immediately
        val hasCurrencyOrBankCue = Regex("""(₹|INR|Rs\.?|debited|credited|UPI|Txn|RRN)""", RegexOption.IGNORE_CASE)
            .containsMatchIn("$title $body")
        if (!hasCurrencyOrBankCue) return

        val source = if (pkg.contains("messaging") || pkg.contains("mms")) {
            TransactionSource.SMS
        } else {
            TransactionSource.NOTIFICATION
        }

        val parsed = PaymentParser.parse(
            rawMessage = body,
            source = source,
            timestampMillis = sbn.postTime,
            title = title
        )
        val draft = parsed.toDraftEntity() ?: return

        val app = applicationContext as? MyMoneyApplication ?: return
        serviceScope.launch {
            // Duplicate-safe insert; never overwrite user edits
            app.repository.saveTransaction(draft, allowDuplicate = false)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, PaymentNotificationListenerService::class.java)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == target }
        }
    }
}
