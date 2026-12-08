package com.sparsh.target.enforce

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sparsh.target.TargetApp
import java.time.ZonedDateTime

/**
 * Daily ladder of exact alarms: 08:00 (backlog), cutoff-60 (reminder), cutoff (persistent),
 * then every 30 min until midnight. Each firing re-plans the next one.
 */
object EnforcementScheduler {
    private const val REQ = 7001

    fun ladderMinutes(cutoff: Int): List<Int> {
        val s = sortedSetOf(8 * 60, cutoff)
        if (cutoff - 60 >= 0) s.add(cutoff - 60)
        var m = cutoff + 30
        while (m < 24 * 60) {
            s.add(m)
            m += 30
        }
        return s.toList()
    }

    fun nextTrigger(now: ZonedDateTime, cutoff: Int): ZonedDateTime {
        val minutes = ladderMinutes(cutoff)
        for (offset in 0L..1L) {
            val day = now.toLocalDate().plusDays(offset)
            for (m in minutes) {
                val t = day.atStartOfDay(now.zone).plusMinutes(m.toLong())
                if (t.isAfter(now.plusSeconds(1))) return t
            }
        }
        return now.plusHours(1)
    }

    suspend fun scheduleNext(ctx: Context) {
        val app = ctx.applicationContext as TargetApp
        val cutoff = app.repo.getSettings().cutoffMinutes
        val at = nextTrigger(ZonedDateTime.now(), cutoff).toInstant().toEpochMilli()
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, REQ, Intent(ctx, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val exactOk = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exactOk) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}
