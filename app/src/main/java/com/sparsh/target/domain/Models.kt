package com.sparsh.target.domain

import com.sparsh.target.data.DayStatusEntity
import com.sparsh.target.data.EntryEntity
import com.sparsh.target.data.HeadEntity
import com.sparsh.target.data.PendingCaptureEntity
import com.sparsh.target.data.SettingsEntity

/** Everything the pure-math layer needs. */
data class LedgerSnapshot(
    val settings: SettingsEntity,
    val heads: List<HeadEntity>,
    val entries: List<EntryEntity>,
    val closedDays: Set<Long>,
    val pending: List<PendingCaptureEntity>,
    val today: Long,
)

data class BackupData(
    val settings: SettingsEntity,
    val heads: List<HeadEntity>,
    val entries: List<EntryEntity>,
    val days: List<DayStatusEntity>,
    val pending: List<PendingCaptureEntity>,
)

enum class CloseResult { OK, FUTURE, PENDING_CAPTURES, HAS_ENTRIES, NO_ENTRIES }

data class Dashboard(
    val netPaise: Long,
    val targetPaise: Long,
    val percent: Double,
    val daysLeft: Long,
    val weeksLeft: Long,
    val extraDays: Long,
    /** Required Daily Run Rate. */
    val rdrrPaise: Long,
    val avgDailyNetPaise: Long,
    /** avg - rdrr. Positive = ahead of required pace. */
    val deltaPerDayPaise: Long,
    val todayNetPaise: Long,
    val todayRevenue: Long,
    val todayExpense: Long,
    val todayLoss: Long,
    val todayEntryCount: Int,
    val todayPending: Int,
    val todayClosed: Boolean,
    val unclosedDays: List<Long>,
)

data class HeadEconomics(
    val headId: Long,
    val name: String,
    val revenue: Long,
    val expense: Long,
    val loss: Long,
    val net: Long,
    /** Net / Revenue * 100, null when the head has no revenue. */
    val marginPct: Double?,
)

data class CutRow(val name: String, val expense: Long, val pctOfRevenue: Double?)

data class VelocityWarning(
    val name: String,
    val last14Cost: Long,
    val prev14Cost: Long,
    /** Percent growth; POSITIVE_INFINITY when there was no spend in the prior window. */
    val costGrowthPct: Double,
    val revenueGrowthPct: Double,
)

data class Pace(
    val avg7Paise: Long,
    val avg30Paise: Long,
    val projected7Paise: Long,
    val projected30Paise: Long,
    val totalDays: Long,
)

data class Analytics(
    val heads: List<HeadEconomics>,
    val topCuts: List<CutRow>,
    val velocity: List<VelocityWarning>,
    val totalLossPaise: Long,
    val lossPctOfTarget: Double,
    val totalRevenuePaise: Long,
    val pace: Pace,
)
