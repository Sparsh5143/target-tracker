package com.sparsh.target.capture

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sparsh.target.R
import com.sparsh.target.data.EntryType
import com.sparsh.target.data.PendingCaptureEntity
import com.sparsh.target.domain.Money
import com.sparsh.target.ui.MainActivity

object Notifier {
    const val CH_CAPTURE = "captures"
    const val CH_REMINDER = "reminder"
    const val CH_ENFORCE = "enforce"
    const val CH_BACKLOG = "backlog"

    const val ACTION_CAPTURE = "com.sparsh.target.CAPTURE_ACTION"
    const val ACTION_CLOSE_DAY = "com.sparsh.target.CLOSE_DAY"
    const val EXTRA_ID = "id"
    const val EXTRA_KIND = "kind"
    const val EXTRA_DAY = "day"
    const val EXTRA_ZERO = "zero"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_CAPTURE, "Captured transactions", NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDER, "Closeout reminder", NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ENFORCE, "Unclosed day (persistent)", NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_BACKLOG, "Unclosed previous days", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    fun canPost(ctx: Context): Boolean = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    fun captureNotifId(captureId: Long): Int = 10_000 + (captureId % 100_000).toInt()

    fun openApp(ctx: Context, code: Int, quickLog: Boolean = false, tab: String? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (quickLog) i.putExtra(MainActivity.EXTRA_QUICK_LOG, true)
        if (tab != null) i.putExtra(MainActivity.EXTRA_TAB, tab)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun captureAction(ctx: Context, captureId: Long, kind: String, slot: Int): PendingIntent {
        val i = Intent(ctx, NotificationActionReceiver::class.java)
            .setAction(ACTION_CAPTURE)
            .putExtra(EXTRA_ID, captureId)
            .putExtra(EXTRA_KIND, kind)
        val code = ((captureId % 100_000).toInt() * 8) + slot
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun closeDayAction(ctx: Context, day: Long, zero: Boolean): PendingIntent {
        val i = Intent(ctx, NotificationActionReceiver::class.java)
            .setAction(ACTION_CLOSE_DAY)
            .putExtra(EXTRA_DAY, day)
            .putExtra(EXTRA_ZERO, zero)
        return PendingIntent.getBroadcast(
            ctx, if (zero) 41 else 42, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun postCapturePing(ctx: Context, c: PendingCaptureEntity) {
        if (!canPost(ctx)) return
        val verb = if (c.direction == EntryType.REVENUE) "Received" else "Spent"
        val title = "$verb ${Money.inrExact(c.amountPaise)} · ${c.merchant}"
        val n = NotificationCompat.Builder(ctx, CH_CAPTURE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText("Tap a button to log it. Head is auto-picked from this merchant's last entry.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(c.rawText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(ctx, 5000 + (c.id % 1000).toInt(), tab = "INBOX"))
            .addAction(0, "Log as Revenue", captureAction(ctx, c.id, "REVENUE", 0))
            .addAction(0, "Log as Expense", captureAction(ctx, c.id, "EXPENSE", 1))
            .addAction(0, "Log as Loss", captureAction(ctx, c.id, "LOSS", 2))
            .addAction(0, "Ignore", captureAction(ctx, c.id, "IGNORE", 3))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(captureNotifId(c.id), n) }
    }

    fun cancel(ctx: Context, id: Int) {
        NotificationManagerCompat.from(ctx).cancel(id)
    }
}
