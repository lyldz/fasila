package com.lyldz.fasila.ui

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Format {

    private val trLocale = Locale("tr", "TR")
    private val hmFmt = DateTimeFormatter.ofPattern("HH:mm", trLocale)
    private val shortDateHmFmt = DateTimeFormatter.ofPattern("d MMM HH:mm", trLocale)
    private val fullDateFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", trLocale)

    private val monthsTr = listOf(
        "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
        "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
    )

    fun clockHms(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(trLocale, "%02d:%02d:%02d", h, m, s)
    }

    fun compactHmFromMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return when {
            h > 0 && m > 0 -> "${h}s ${m}dk"
            h > 0 -> "${h}s"
            else -> "${m}dk"
        }
    }

    fun compactHmFromMs(ms: Long): String = compactHmFromMinutes((ms.coerceAtLeast(0L) / 60_000L).toInt())

    fun timeOnly(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(hmFmt)

    fun relativeDateTime(
        epochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val target = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val time = target.format(hmFmt)
        return when (target.toLocalDate()) {
            today -> "Bugün $time"
            today.minusDays(1) -> "Dün $time"
            today.plusDays(1) -> "Yarın $time"
            else -> target.format(shortDateHmFmt)
        }
    }

    fun fullDate(date: LocalDate): String = date.format(fullDateFmt)

    fun monthTitle(ym: YearMonth): String = "${monthsTr[ym.monthValue - 1]} ${ym.year}"
}
