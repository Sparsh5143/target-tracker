package com.sparsh.target.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparsh.target.data.EntryType
import com.sparsh.target.domain.Fmt
import com.sparsh.target.domain.Money
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val gap = Arrangement.spacedBy(10.dp)

@Composable
fun StatusChip(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 0.dp),
    )
}

// ───────────────────────────── TODAY ─────────────────────────────

@Composable
fun TodayScreen(ui: UiState, vm: MainViewModel) {
    val d = ui.dash
    val snap = ui.snap
    val heads = snap.heads.associate { it.id to it.name }
    val todays = snap.entries.filter { it.dayEpoch == snap.today }
    val ctx = LocalContext.current

    LazyColumn(verticalArrangement = gap, contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Panel(border = if (d.todayClosed) Border else Coral) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label("TODAY · ${Fmt.date(snap.today)}")
                    if (d.todayClosed) StatusChip("DAY CLOSED", Emerald) else StatusChip("DAY OPEN", Coral)
                }
                Text(
                    Money.signed(d.todayNetPaise), fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    color = if (d.todayNetPaise >= 0) Emerald else Coral,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Rev ${Money.inr(d.todayRevenue)}", color = Emerald, fontSize = 12.sp)
                    Text("Exp ${Money.inr(d.todayExpense)}", color = Coral, fontSize = 12.sp)
                    Text("Loss ${Money.inr(d.todayLoss)}", color = Coral, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Btn("+ Quick Log", { vm.quickLog = QuickTarget(snap.today) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (d.todayClosed) {
                    Btn("Reopen today", { vm.reopenDay(snap.today) }, Modifier.fillMaxWidth(), color = Slate, outlined = true)
                } else if (d.todayPending > 0) {
                    Btn(
                        "Classify ${d.todayPending} capture(s) to close", { vm.tab = Tab.INBOX },
                        Modifier.fillMaxWidth(), color = Coral, outlined = true,
                    )
                } else if (d.todayEntryCount == 0) {
                    Btn("Zero-Activity Day", { vm.closeDay(snap.today, true) }, Modifier.fillMaxWidth(), color = Slate, outlined = true)
                } else {
                    Btn("Close Day", { vm.closeDay(snap.today, false) }, Modifier.fillMaxWidth(), color = Emerald)
                }
            }
        }
        item {
            Panel(border = if (vm.listenerOn) Border else Coral) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("AUTO-CAPTURE")
                        Text(
                            if (vm.listenerOn) "Notification access ON · parsing locally" else "Notification access OFF — payments are NOT being captured",
                            fontSize = 13.sp, color = if (vm.listenerOn) Emerald else Coral,
                        )
                    }
                    if (!vm.listenerOn) {
                        Spacer(Modifier.width(8.dp))
                        Btn("Enable", { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, color = Coral)
                    }
                }
                if (snap.pending.isNotEmpty()) {
                    TextButton(onClick = { vm.tab = Tab.INBOX }) { Text("${snap.pending.size} unclassified capture(s) →", color = Coral) }
                }
            }
        }
        item { Label("TODAY'S ENTRIES") }
        if (todays.isEmpty()) {
            item { Text("Nothing logged yet today.", color = Slate, fontSize = 13.sp) }
        } else {
            item {
                Panel {
                    todays.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(color = Border)
                        EntryRow(e, heads[e.headId] ?: "Unknown") { vm.quickLog = QuickTarget(e.dayEpoch, e) }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── LEDGER ─────────────────────────────

@Composable
fun LedgerScreen(ui: UiState, vm: MainViewModel) {
    val snap = ui.snap
    val heads = snap.heads.associate { it.id to it.name }
    val byDay = snap.entries.groupBy { it.dayEpoch }
    val days: List<Long> = (byDay.keys + ui.dash.unclosedDays + snap.today).distinct().sortedDescending()

    LazyColumn(verticalArrangement = gap, contentPadding = PaddingValues(bottom = 16.dp)) {
        items(days, key = { it }) { day ->
            val list = byDay[day].orEmpty()
            val closed = day in snap.closedDays
            val net = list.sumOf { if (it.type == EntryType.REVENUE) it.amountPaise else -it.amountPaise }
            Panel(border = if (closed || day == snap.today) Border else Coral) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.dateFull(day), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(Money.signed(net), color = if (net >= 0) Emerald else Coral, fontWeight = FontWeight.Bold)
                    }
                    if (closed) {
                        TextButton(onClick = { vm.reopenDay(day) }) { Text("CLOSED · reopen", color = Emerald, fontSize = 11.sp) }
                    } else {
                        TextButton(onClick = { vm.closingDay = day }) { Text("OPEN · resolve", color = Coral, fontSize = 11.sp) }
                    }
                }
                list.forEachIndexed { i, e ->
                    if (i == 0) HorizontalDivider(color = Border)
                    EntryRow(e, heads[e.headId] ?: "Unknown") { vm.quickLog = QuickTarget(e.dayEpoch, e) }
                }
            }
        }
    }
}

// ───────────────────────────── INBOX ─────────────────────────────

private val timeFmt = DateTimeFormatter.ofPattern("dd MMM, h:mm a", Locale.ENGLISH)

@Composable
fun InboxScreen(ui: UiState, vm: MainViewModel) {
    val pending = ui.snap.pending
    val activeHeads = ui.snap.heads.filter { !it.archived }
    LazyColumn(verticalArrangement = gap, contentPadding = PaddingValues(bottom = 16.dp)) {
        item { Label("${pending.size} UNCLASSIFIED CAPTURE(S)", if (pending.isEmpty()) Slate else Coral) }
        if (pending.isEmpty()) item { Text("Nothing waiting. Captured payments appear here until you classify them.", color = Slate, fontSize = 13.sp) }
        items(pending, key = { it.id }) { c ->
            var headId by remember(c.id) { mutableStateOf<Long?>(null) }
            var menu by remember(c.id) { mutableStateOf(false) }
            val color = typeColor(c.direction)
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        (if (c.direction == EntryType.REVENUE) "+" else "-") + Money.inrExact(c.amountPaise),
                        color = color, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    )
                    Text(
                        Instant.ofEpochMilli(c.capturedAt).atZone(ZoneId.systemDefault()).format(timeFmt),
                        color = Slate, fontSize = 12.sp,
                    )
                }
                Text(c.merchant, fontWeight = FontWeight.SemiBold)
                Text(c.rawText, color = Slate, fontSize = 12.sp, maxLines = 3)
                Box {
                    TextButton(onClick = { menu = true }) {
                        Text("Head: " + (activeHeads.firstOrNull { it.id == headId }?.name ?: "Auto (last used / Misc)"), color = Ink)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Auto (last used / Misc)") }, onClick = { headId = null; menu = false })
                        activeHeads.forEach { h ->
                            DropdownMenuItem(text = { Text(h.name) }, onClick = { headId = h.id; menu = false })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Btn("Revenue", { vm.resolveCapture(c.id, EntryType.REVENUE, headId) }, Modifier.weight(1f), color = Emerald)
                    Btn("Expense", { vm.resolveCapture(c.id, EntryType.EXPENSE, headId) }, Modifier.weight(1f), color = Coral)
                    Btn("Loss", { vm.resolveCapture(c.id, EntryType.LOSS, headId) }, Modifier.weight(1f), color = Coral, outlined = true)
                }
                Btn("Ignore", { vm.ignoreCapture(c.id) }, Modifier.fillMaxWidth(), color = Slate, outlined = true)
            }
        }
    }
}

// ───────────────────────────── LEAKS ─────────────────────────────

@Composable
private fun Cell(text: String, w: Dp, color: Color = Ink, bold: Boolean = false, end: Boolean = true) {
    Text(
        text, Modifier.width(w).padding(vertical = 6.dp), color = color, fontSize = 12.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (end) TextAlign.End else TextAlign.Start, maxLines = 1,
    )
}

@Composable
fun LeaksScreen(ui: UiState) {
    val a = ui.analytics
    val d = ui.dash
    LazyColumn(verticalArrangement = gap, contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Panel {
                Label("UNIT ECONOMICS BY HEAD (RANKED BY NET MARGIN)")
                Spacer(Modifier.height(6.dp))
                if (a.heads.isEmpty()) {
                    Text("No entries yet.", color = Slate, fontSize = 13.sp)
                } else {
                    Column(Modifier.horizontalScroll(rememberScrollState())) {
                        Row {
                            Cell("Head", 130.dp, Slate, true, false)
                            Cell("Revenue", 96.dp, Slate, true)
                            Cell("Expense", 96.dp, Slate, true)
                            Cell("Loss", 96.dp, Slate, true)
                            Cell("Net", 100.dp, Slate, true)
                            Cell("Margin", 72.dp, Slate, true)
                        }
                        HorizontalDivider(color = Border)
                        a.heads.forEach { h ->
                            Row {
                                Cell(h.name, 130.dp, Ink, true, false)
                                Cell(Money.inr(h.revenue), 96.dp, Emerald)
                                Cell(Money.inr(h.expense), 96.dp, Coral)
                                Cell(Money.inr(h.loss), 96.dp, Coral)
                                Cell(Money.inr(h.net), 100.dp, if (h.net >= 0) Emerald else Coral, true)
                                Cell(h.marginPct?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—", 72.dp,
                                    if ((h.marginPct ?: -1.0) >= 0) Emerald else Coral)
                            }
                        }
                    }
                }
            }
        }
        item {
            Panel {
                Label("WHERE TO CUT — TOP 3 EXPENSE HEADS")
                Spacer(Modifier.height(6.dp))
                if (a.topCuts.isEmpty()) Text("No expenses logged.", color = Slate, fontSize = 13.sp)
                a.topCuts.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(c.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            Money.inr(c.expense) + "  " + (c.pctOfRevenue?.let { Money.pct(it) + " of rev" } ?: "no revenue"),
                            color = Coral, fontSize = 13.sp,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Label("14-DAY VELOCITY WARNINGS")
                if (a.velocity.isEmpty()) {
                    Text("No head is outgrowing revenue.", color = Emerald, fontSize = 13.sp)
                }
                a.velocity.forEach { v ->
                    val growth = if (v.costGrowthPct.isInfinite()) "new spend" else String.format(Locale.US, "%+.0f%%", v.costGrowthPct)
                    val rev = if (v.revenueGrowthPct.isInfinite()) "new" else String.format(Locale.US, "%+.0f%%", v.revenueGrowthPct)
                    Text(
                        "▲ ${v.name}: cost $growth (${Money.inr(v.prev14Cost)} → ${Money.inr(v.last14Cost)}) vs revenue $rev",
                        color = Coral, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = Border)
                Spacer(Modifier.height(8.dp))
                Label("TOTAL AVOIDABLE LOSSES")
                Text(Money.inr(a.totalLossPaise), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Coral)
                Text("${Money.pct(a.lossPctOfTarget)} of the ${Money.inr(d.targetPaise)} target", color = Slate, fontSize = 13.sp)
            }
        }
        item {
            Panel {
                Label("PACE PROJECTION — ${a.pace.totalDays}-DAY WINDOW")
                Spacer(Modifier.height(6.dp))
                PaceRow("7-day avg", a.pace.avg7Paise, a.pace.projected7Paise, d.targetPaise)
                PaceRow("30-day avg", a.pace.avg30Paise, a.pace.projected30Paise, d.targetPaise)
                Spacer(Modifier.height(4.dp))
                Text("Projection = net so far + rolling average × days left.", color = Slate, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PaceRow(label: String, avg: Long, projected: Long, target: Long) {
    val ok = projected >= target
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("$label: ${Money.inr(avg)}/day", fontSize = 13.sp, color = Slate)
        Text(
            "Projected ${Money.inr(projected)}  (${if (ok) "+" else "-"}${Money.inr(kotlin.math.abs(projected - target))} vs target)",
            fontWeight = FontWeight.Bold, color = if (ok) Emerald else Coral, fontSize = 14.sp,
        )
    }
}
