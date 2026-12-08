package com.sparsh.target.enforce

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sparsh.target.R
import com.sparsh.target.TargetApp
import com.sparsh.target.capture.Notifier
import com.sparsh.target.domain.Fmt
import com.sparsh.target.domain.Metrics
import com.sparsh.target.domain.Money
import java.time.LocalTime

/** Decides, from current ledger state and wall-clock time, which enforcement notifications should be on screen. */
object EnforcementEngine {
    const val ID_TODAY = 2001
    const val ID_BACKLOG = 2002

    /** @param alert true when triggered by an alarm (sound/heads-up again); false for silent state refreshes. */
    suspend fun run(ctx: Context, alert: Boolean) {
        if (!Notifier.canPost(ctx)) return
        val app = ctx.applicationContext as TargetApp
        val snap = app.repo.snapshot()
        val d = Metrics.dashboard(snap)
        val nm = NotificationManagerCompat.from(ctx)
        val now = LocalTime.now()
        val minute = now.hour * 60 + now.minute
        val cutoff = snap.settings.cutoffMinutes
        val today = snap.today

        val trackingToday = today >= snap.settings.startEpoch && today <= snap.settings.endEpoch + 30
        if (d.todayClosed || !trackingToday || minute < cutoff - 60) {
            nm.cancel(ID_TODAY)
        } else {
            val gap = Money.perDayDelta(d.deltaPerDayPaise)
            val atOrPast = minute >= cutoff
            val title: String
            val channel: String
            if (atOrPast) {
                val late = minute - cutoff
                title = if (late < 5) "TODAY IS NOT CLOSED" else "STILL UNCLOSED — $late min past ${Fmt.minutes(cutoff)}"
                channel = Notifier.CH_ENFORCE
            } else {
                title = "Day closes at ${Fmt.minutes(cutoff)} — ${cutoff - minute} min left"
                channel = Notifier.CH_REMINDER
            }
            val body = "Unclassified captures: ${d.todayPending} · Net today ${Money.signed(d.todayNetPaise)} · $gap"

            val b = NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setOnlyAlertOnce(!alert)
                .setOngoing(atOrPast)
                .setAutoCancel(!atOrPast)
                .setContentIntent(Notifier.openApp(ctx, 6001))
                .addAction(0, "+ Quick Log", Notifier.openApp(ctx, 6002, quickLog = true))
            when {
                d.todayPending > 0 ->
                    b.addAction(0, "Classify captures", Notifier.openApp(ctx, 6003, tab = "INBOX"))
                d.todayEntryCount == 0 ->
                    b.addAction(0, "Zero-Activity Day", Notifier.closeDayAction(ctx, today, zero = true))
                else ->
                    b.addAction(0, "Close Day", Notifier.closeDayAction(ctx, today, zero = false))
            }
            runCatching { nm.notify(ID_TODAY, b.build()) }
        }

        if (d.unclosedDays.isEmpty()) {
            nm.cancel(ID_BACKLOG)
        } else {
            val list = d.unclosedDays.takeLast(5).joinToString(", ") { Fmt.date(it) }
            val extra = if (d.unclosedDays.size > 5) " +${d.unclosedDays.size - 5} older" else ""
            val n = NotificationCompat.Builder(ctx, Notifier.CH_BACKLOG)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("${d.unclosedDays.size} unclosed day(s)")
                .setContentText("$list$extra — open the app and resolve them")
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(Notifier.openApp(ctx, 6004))
                .build()
            runCatching { nm.notify(ID_BACKLOG, n) }
        }
    }
}
