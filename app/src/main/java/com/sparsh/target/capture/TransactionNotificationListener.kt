package com.sparsh.target.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.sparsh.target.TargetApp
import com.sparsh.target.data.PendingCaptureEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * Reads payment/bank/merchant notifications on-device only. Nothing leaves the phone:
 * the app has no INTERNET permission.
 */
class TransactionNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        if (!SourceFilter.isFinancial(sbn.packageName)) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(" ") { it.toString() }.orEmpty()
        val body = listOf(big, lines, text).firstOrNull { it.isNotBlank() }.orEmpty()

        val parsed = TransactionParser.parse(title, body) ?: return
        val postedAt = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()
        val day = Instant.ofEpochMilli(postedAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val pkg = sbn.packageName
        val raw = listOf(title, body).filter { it.isNotBlank() }.joinToString(" — ")

        scope.launch {
            val app = applicationContext as TargetApp
            val capture = PendingCaptureEntity(
                amountPaise = parsed.amountPaise,
                direction = parsed.direction,
                merchant = parsed.merchant,
                sourcePackage = pkg,
                rawText = raw,
                capturedAt = postedAt,
                dayEpoch = day,
            )
            val id = app.repo.insertCapture(capture)
            if (id > 0) Notifier.postCapturePing(applicationContext, capture.copy(id = id))
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
