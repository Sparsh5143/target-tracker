package com.sparsh.target.enforce

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sparsh.target.widget.TargetWidget
import java.util.concurrent.TimeUnit

/**
 * Hourly safety net underneath the exact alarms: re-plans the alarm if the OS dropped it,
 * and silently re-asserts any notification that should be on screen.
 */
class DailyEnforcementWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        EnforcementScheduler.scheduleNext(applicationContext)
        EnforcementEngine.run(applicationContext, alert = false)
        runCatching { TargetWidget().updateAll(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val NAME = "daily_enforcement"

        fun enqueue(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<DailyEnforcementWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
