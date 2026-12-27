package com.sonora.player.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.pow

fun nextAlarmTime(
    hour: Int,
    minute: Int,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val current = Instant.ofEpochMilli(now).atZone(zone)
    var next =
        ZonedDateTime.of(
            current.year,
            current.monthValue,
            current.dayOfMonth,
            hour.coerceIn(0, 23),
            minute.coerceIn(0, 59),
            0,
            0,
            zone,
        )
    if (!next.isAfter(current)) next = next.plusDays(1)
    return next.toInstant().toEpochMilli()
}

fun gradualAlarmVolume(elapsedMs: Long, rampMs: Long): Float {
    if (rampMs <= 0) return 1f
    val progress = (elapsedMs.coerceAtLeast(0L).toDouble() / rampMs.toDouble()).coerceIn(0.0, 1.0)
    // Perceived loudness grows more evenly when the squared curve is used.
    return (0.02 + 0.98 * progress.pow(2)).toFloat().coerceIn(0f, 1f)
}
