package com.sparsh.target.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparsh.target.data.EntryEntity
import com.sparsh.target.data.EntryType
import com.sparsh.target.data.EntrySource
import com.sparsh.target.domain.Dashboard
import com.sparsh.target.domain.Fmt
import com.sparsh.target.domain.Money

/** Pinned above every tab. */
@Composable
fun CommandDashboard(d: Dashboard) {
    val ahead = d.deltaPerDayPaise >= 0
    val deltaColor = if (ahead) Emerald else Coral
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Label("DAYS LEFT")
                Text("${d.daysLeft}", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("${d.weeksLeft} wk ${d.extraDays} d", fontSize = 12.sp, color = Slate)
            }
            Column(horizontalAlignment = Alignment.End) {
                Label("REQUIRED / DAY")
                Text(Money.inr(d.rdrrPaise), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(4.dp))
                Label("AVG NET / DAY")
                Text(
                    Money.inr(d.avgDailyNetPaise), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    color = if (d.avgDailyNetPaise >= 0) Emerald else Coral,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "${Money.inr(d.netPaise)} / ${Money.inr(d.targetPaise)} — ${Money.pct(d.percent)}",
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (d.netPaise >= 0) Ink else Coral,
        )
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (d.percent / 100.0).coerceIn(0.0, 1.0).toFloat() },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Emerald,
            trackColor = Border,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(6.dp))
        Text(Money.perDayDelta(d.deltaPerDayPaise), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = deltaColor)
    }
}

/** Red banner listing previous days that were never closed. */
@Composable
fun LockBanner(unclosed: List<Long>, onOpen: (Long) -> Unit) {
    if (unclosed.isEmpty()) return
    Panel(border = Coral) {
        Text(
            "${unclosed.size} UNCLOSED DAY${if (unclosed.size == 1) "" else "S"} — RESOLVE THEM",
            color = Coral, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(0.dp)) {
            items(unclosed.reversed()) { day ->
                OutlinedButton(
                    onClick = { onOpen(day) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Coral),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Coral),
                ) { Text(Fmt.date(day), fontSize = 13.sp) }
            }
        }
    }
}

@Composable
fun EntryRow(e: EntryEntity, headName: String, onClick: (() -> Unit)?) {
    val c = typeColor(e.type)
    val sign = if (e.type == EntryType.REVENUE) "+" else "-"
    val mod = if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier
    Row(
        mod.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(headName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Ink)
            val sub = listOf(
                e.type.name.lowercase().replaceFirstChar { it.uppercase() },
                if (e.source == EntrySource.NOTIFICATION) "auto" else "",
                e.merchant,
                e.note,
            ).filter { it.isNotBlank() }.joinToString(" · ")
            Text(sub, fontSize = 12.sp, color = Slate, maxLines = 1)
        }
        Text(
            sign + Money.inrExact(e.amountPaise), color = c, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        )
    }
}
