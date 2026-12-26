package com.paisapulse.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.paisapulse.app.data.utils.SmsParser

private fun enqueueTransaction(
    context: Context,
    text: String,
    source: String
) {
    if (text.isBlank()) {
        Log.w("PaisaPulse", "Not queueing blank message")
        return
    }

    val input = Data.Builder()
        .putString(Worker.KEY_TEXT, text)
        .putString(Worker.KEY_SOURCE, source)
        .build()

    val request = OneTimeWorkRequestBuilder<Worker>()
        .setInputData(input)
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        )
        .build()

    val id = java.security.MessageDigest
        .getInstance("SHA-256")
        .digest("$source|$text".toByteArray())
        .joinToString("") { "%02x".format(it) }

    Log.i(
        "PaisaPulse",
        "Queueing work source=$source chars=${text.length} workId=${id.take(12)}"
    )

    WorkManager.getInstance(context)
        .enqueueUniqueWork(
            "capture-$id",
            ExistingWorkPolicy.KEEP,
            request
        )

    SmsStatusStore.set(context, "Transaction SMS queued for processing")
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("PaisaPulse", "SMS RECEIVER TRIGGERED action=${intent.action}")

        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            Log.w("PaisaPulse", "Ignored unexpected broadcast action")
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        Log.i("PaisaPulse", "SMS parts received=${messages.size}")

        val fullMessage = messages.joinToString(separator = "") {
            it.displayMessageBody.orEmpty()
        }

        if (fullMessage.isBlank()) {
            Log.w("PaisaPulse", "Received SMS body was blank")
            SmsStatusStore.set(context, "SMS received with an empty message")
            return
        }

        val isTransaction = SmsParser.isLikelyTransaction(fullMessage)
        Log.i(
            "PaisaPulse",
            "Transaction filter result=$isTransaction chars=${fullMessage.length}"
        )

        if (!isTransaction) {
            Log.i("PaisaPulse", "SMS rejected by local transaction filter")
            SmsStatusStore.set(
                context,
                "SMS received but it didn’t match the transaction filter"
            )
            return
        }

        Log.i("PaisaPulse", "Enqueuing transaction SMS")
        enqueueTransaction(context, fullMessage, "sms")
    }
}

class PaisaPulseNotificationListener : NotificationListenerService() {
    private val allowedPackages = setOf(
        "com.phonepe.app",
        "com.google.android.apps.nbu.paisa.user",
        "net.one97.paytm",
        "com.application.zomato",
        "in.swiggy.android",
        "com.ubercab",
        "com.olacabs.customer"
    )

    override fun onNotificationPosted(notification: StatusBarNotification) {
        if (notification.packageName !in allowedPackages) {
            return
        }

        val extras = notification.notification.extras

        val title = extras.getCharSequence("android.title")
            ?.toString()
            .orEmpty()

        val text = extras.getCharSequence("android.text")
            ?.toString()
            .orEmpty()

        val combined = "$title $text".trim()

        if (!isFinancialNotification(combined)) {
            return
        }

        Log.i(
            "PaisaPulse",
            "Queueing financial notification source=notification chars=${combined.length}"
        )

        enqueueTransaction(
            applicationContext,
            combined,
            "notification"
        )
    }

    private fun isFinancialNotification(text: String): Boolean {
        val normalized = text.lowercase()

        val financialTerms = listOf(
            "paid",
            "debited",
            "spent",
            "payment successful",
            "transaction successful",
            "sent",
            "received"
        )

        val otpTerms = listOf(
            "otp",
            "verification code",
            "one time password"
        )

        return financialTerms.any { normalized.contains(it) } &&
                otpTerms.none { normalized.contains(it) }
    }
}