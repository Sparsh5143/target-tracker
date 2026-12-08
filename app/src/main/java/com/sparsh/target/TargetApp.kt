package com.sparsh.target

import android.app.Application
import androidx.glance.appwidget.updateAll
import com.sparsh.target.data.AppDatabase
import com.sparsh.target.data.LedgerRepository
import com.sparsh.target.data.RoomLedgerRepository
import com.sparsh.target.enforce.DailyEnforcementWorker
import com.sparsh.target.enforce.EnforcementEngine
import com.sparsh.target.enforce.EnforcementScheduler
import com.sparsh.target.capture.Notifier
import com.sparsh.target.widget.TargetWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TargetApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var repo: LedgerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
        repo = RoomLedgerRepository(AppDatabase.build(this)) { onLedgerChanged() }
        DailyEnforcementWorker.enqueue(this)
        appScope.launch { runCatching { EnforcementScheduler.scheduleNext(this@TargetApp) } }
    }

    /** Any write: refresh widget, re-evaluate enforcement notifications, re-plan alarms (cutoff may have changed). */
    private fun onLedgerChanged() {
        appScope.launch {
            runCatching { TargetWidget().updateAll(this@TargetApp) }
            runCatching { EnforcementEngine.run(this@TargetApp, alert = false) }
            runCatching { EnforcementScheduler.scheduleNext(this@TargetApp) }
        }
    }
}
