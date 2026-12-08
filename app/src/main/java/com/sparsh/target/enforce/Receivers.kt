package com.sparsh.target.enforce

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.sparsh.target.widget.TargetWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Fired by AlarmManager at each rung of the daily ladder. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                runCatching { EnforcementEngine.run(context, alert = true) }
                runCatching { TargetWidget().updateAll(context) }
                EnforcementScheduler.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Alarms are wiped on reboot / time change / app update: rebuild everything. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                DailyEnforcementWorker.enqueue(context)
                EnforcementScheduler.scheduleNext(context)
                runCatching { EnforcementEngine.run(context, alert = false) }
                runCatching { TargetWidget().updateAll(context) }
            } finally {
                pending.finish()
            }
        }
    }
}
