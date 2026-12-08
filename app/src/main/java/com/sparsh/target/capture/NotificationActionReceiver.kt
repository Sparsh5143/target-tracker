package com.sparsh.target.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.sparsh.target.TargetApp
import com.sparsh.target.data.EntryType
import com.sparsh.target.domain.CloseResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles the one-tap buttons on capture pings and the Close Day / Zero-Activity buttons on enforcement pings. */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as TargetApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Notifier.ACTION_CAPTURE -> handleCapture(context, app, intent)
                    Notifier.ACTION_CLOSE_DAY -> handleClose(context, app, intent)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handleCapture(ctx: Context, app: TargetApp, intent: Intent) {
        val id = intent.getLongExtra(Notifier.EXTRA_ID, -1)
        if (id < 0) return
        when (val kind = intent.getStringExtra(Notifier.EXTRA_KIND)) {
            "IGNORE" -> app.repo.ignoreCapture(id)
            "REVENUE", "EXPENSE", "LOSS" -> app.repo.resolveCapture(id, EntryType.valueOf(kind), null)
        }
        Notifier.cancel(ctx, Notifier.captureNotifId(id))
    }

    private suspend fun handleClose(ctx: Context, app: TargetApp, intent: Intent) {
        val day = intent.getLongExtra(Notifier.EXTRA_DAY, Long.MIN_VALUE)
        if (day == Long.MIN_VALUE) return
        val zero = intent.getBooleanExtra(Notifier.EXTRA_ZERO, false)
        val msg = when (app.repo.closeDay(day, zero)) {
            CloseResult.OK -> if (zero) "Zero-Activity Day confirmed" else "Day closed"
            CloseResult.PENDING_CAPTURES -> "Classify pending captures first"
            CloseResult.HAS_ENTRIES -> "Entries exist: use Close Day"
            CloseResult.NO_ENTRIES -> "Nothing logged: use Zero-Activity Day"
            CloseResult.FUTURE -> "Cannot close a future day"
        }
        Handler(Looper.getMainLooper()).post { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    }
}
