package com.sparsh.target.domain

import com.sparsh.target.data.EntryEntity
import com.sparsh.target.data.EntryType

/** Pure math. No Android, no Room: only entities in, numbers out. */
object Metrics {

    private fun signed(e: EntryEntity): Long =
        if (e.type == EntryType.REVENUE) e.amountPaise else -e.amountPaise

    fun dashboard(s: LedgerSnapshot): Dashboard {
        val st = s.settings
        val today = s.today

        var net = 0L
        var tRev = 0L
        var tExp = 0L
        var tLoss = 0L
        var tCount = 0
        for (e in s.entries) {
            net += signed(e)
            if (e.dayEpoch == today) {
                tCount++
                when (e.type) {
                    EntryType.REVENUE -> tRev += e.amountPaise
                    EntryType.EXPENSE -> tExp += e.amountPaise
                    EntryType.LOSS -> tLoss += e.amountPaise
                }
            }
        }

        val daysLeft = (st.endEpoch - today).coerceAtLeast(0)
        val elapsed = (today - st.startEpoch + 1).coerceAtLeast(1)
        val avg = net / elapsed
        val remaining = (st.targetPaise - net).coerceAtLeast(0)
        val rdrr = if (daysLeft > 0) remaining / daysLeft else remaining
        val percent = if (st.targetPaise > 0) net * 100.0 / st.targetPaise else 0.0

        val firstTracked = maxOf(st.startEpoch, today - 400)
        val unclosed = if (today > firstTracked) {
            (firstTracked until today).filter { it !in s.closedDays }
        } else {
            emptyList()
        }

        return Dashboard(
            netPaise = net,
            targetPaise = st.targetPaise,
            percent = percent,
            daysLeft = daysLeft,
            weeksLeft = daysLeft / 7,
            extraDays = daysLeft % 7,
            rdrrPaise = rdrr,
            avgDailyNetPaise = avg,
            deltaPerDayPaise = avg - rdrr,
            todayNetPaise = tRev - tExp - tLoss,
            todayRevenue = tRev,
            todayExpense = tExp,
            todayLoss = tLoss,
            todayEntryCount = tCount,
            todayPending = s.pending.count { it.dayEpoch == today },
            todayClosed = today in s.closedDays,
            unclosedDays = unclosed,
        )
    }

    private class Acc {
        var r = 0L
        var e = 0L
        var l = 0L
    }

    private fun growthPct(prev: Long, last: Long): Double = when {
        prev == 0L && last > 0L -> Double.POSITIVE_INFINITY
        prev == 0L -> 0.0
        else -> (last - prev) * 100.0 / prev
    }

    fun analytics(s: LedgerSnapshot): Analytics {
        val st = s.settings
        val today = s.today
        val names = s.heads.associate { it.id to it.name }

        val acc = LinkedHashMap<Long, Acc>()
        var totalRev = 0L
        var totalLoss = 0L
        for (e in s.entries) {
            val a = acc.getOrPut(e.headId) { Acc() }
            when (e.type) {
                EntryType.REVENUE -> { a.r += e.amountPaise; totalRev += e.amountPaise }
                EntryType.EXPENSE -> a.e += e.amountPaise
                EntryType.LOSS -> { a.l += e.amountPaise; totalLoss += e.amountPaise }
            }
        }

        val economics = acc.map { (id, a) ->
            val net = a.r - a.e - a.l
            HeadEconomics(
                headId = id,
                name = names[id] ?: "Unknown",
                revenue = a.r,
                expense = a.e,
                loss = a.l,
                net = net,
                marginPct = if (a.r > 0) net * 100.0 / a.r else null,
            )
        }
        val ranked = economics.filter { it.marginPct != null }.sortedByDescending { it.marginPct } +
            economics.filter { it.marginPct == null }.sortedBy { it.net }

        val topCuts = economics.filter { it.expense > 0 }
            .sortedByDescending { it.expense }
            .take(3)
            .map { CutRow(it.name, it.expense, if (totalRev > 0) it.expense * 100.0 / totalRev else null) }

        // 14-day velocity: cost = expense + loss, compared with the prior 14 days.
        val lastRange = (today - 13)..today
        val prevRange = (today - 27)..(today - 14)
        var revLast = 0L
        var revPrev = 0L
        val costLast = HashMap<Long, Long>()
        val costPrev = HashMap<Long, Long>()
        for (e in s.entries) {
            val d = e.dayEpoch
            val inLast = d in lastRange
            val inPrev = d in prevRange
            if (!inLast && !inPrev) continue
            if (e.type == EntryType.REVENUE) {
                if (inLast) revLast += e.amountPaise else revPrev += e.amountPaise
            } else {
                val m = if (inLast) costLast else costPrev
                m[e.headId] = (m[e.headId] ?: 0L) + e.amountPaise
            }
        }
        val revGrowth = growthPct(revPrev, revLast)
        val velocity = costLast.entries
            .mapNotNull { (id, last) ->
                val prev = costPrev[id] ?: 0L
                val g = growthPct(prev, last)
                if (last > prev && g > revGrowth) {
                    VelocityWarning(names[id] ?: "Unknown", last, prev, g, revGrowth)
                } else {
                    null
                }
            }
            .sortedByDescending { it.last14Cost }

        // Pace projection from rolling averages.
        val elapsed = (today - st.startEpoch + 1).coerceAtLeast(1)
        val net = s.entries.sumOf { signed(it) }
        val daysLeft = (st.endEpoch - today).coerceAtLeast(0)
        fun rolling(n: Long): Long {
            val from = today - n + 1
            val sum = s.entries.filter { it.dayEpoch in from..today }.sumOf { signed(it) }
            return sum / minOf(n, elapsed)
        }
        val a7 = rolling(7)
        val a30 = rolling(30)

        return Analytics(
            heads = ranked,
            topCuts = topCuts,
            velocity = velocity,
            totalLossPaise = totalLoss,
            lossPctOfTarget = if (st.targetPaise > 0) totalLoss * 100.0 / st.targetPaise else 0.0,
            totalRevenuePaise = totalRev,
            pace = Pace(
                avg7Paise = a7,
                avg30Paise = a30,
                projected7Paise = net + a7 * daysLeft,
                projected30Paise = net + a30 * daysLeft,
                totalDays = (st.endEpoch - st.startEpoch).coerceAtLeast(1),
            ),
        )
    }
}
