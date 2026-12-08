package com.sparsh.target.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Indian (en-IN) digit grouping: 3,00,00,000. Amounts are paise. */
object Money {
    private fun group(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val head = s.dropLast(3)
        val tail = s.takeLast(3)
        val grouped = head.reversed().chunked(2).joinToString(",").reversed()
        return "$grouped,$tail"
    }

    private fun rupees(paise: Long): Long = (abs(paise) + 50) / 100

    /** Whole rupees, e.g. ₹42,50,000 or -₹1,200. */
    fun inr(paise: Long): String {
        val r = rupees(paise)
        val sign = if (paise < 0 && r != 0L) "-" else ""
        return "$sign₹${group(r)}"
    }

    /** Shows .xx only when there are paise, e.g. ₹1,250.50. */
    fun inrExact(paise: Long): String {
        val a = abs(paise)
        val frac = a % 100
        val sign = if (paise < 0) "-" else ""
        val base = "$sign₹${group(a / 100)}"
        return if (frac == 0L) base else base + "." + frac.toString().padStart(2, '0')
    }

    /** Always carries a sign: +₹18,400 / -₹32,000. */
    fun signed(paise: Long): String {
        val r = rupees(paise)
        val sign = if (paise < 0 && r != 0L) "-" else "+"
        return "$sign₹${group(r)}"
    }

    fun pct(p: Double): String = String.format(Locale.US, "%.2f%%", p)

    fun perDayDelta(deltaPaise: Long): String =
        if (deltaPaise >= 0) "${signed(deltaPaise)}/day ahead" else "${signed(deltaPaise)}/day behind"
}

object Fmt {
    private val dayFmt = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val dayFullFmt = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun date(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayFmt)
    fun dateFull(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayFullFmt)
    fun minutes(minuteOfDay: Int): String = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(timeFmt)
}
