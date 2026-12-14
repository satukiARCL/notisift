package io.github.notisift.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure scheduling logic for periodic Japanese AI digest notifications.
 */
object DigestSchedule {
    val INTERVAL_PRESETS = listOf(
        0 to "オフ",
        1 to "1時間ごと",
        2 to "2時間ごと",
        3 to "3時間ごと",
    )

    val MIN_COUNT_PRESETS = listOf(3, 5, 10)

    const val HOUR_MS = 3_600_000L

    fun isQuietHour(hour: Int, quietStart: Int, quietEnd: Int): Boolean {
        if (quietStart == quietEnd) return false
        return if (quietStart > quietEnd) {
            hour >= quietStart || hour < quietEnd
        } else {
            hour in quietStart until quietEnd
        }
    }

    fun nextDigestTime(
        nowMs: Long,
        lastDigestMs: Long,
        intervalHours: Int,
        quietStart: Int,
        quietEnd: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        if (intervalHours <= 0) return null
        val intervalMs = intervalHours * HOUR_MS
        val candidateMs = if (lastDigestMs > 0L) {
            maxOf(nowMs + 60_000L, lastDigestMs + intervalMs)
        } else {
            nowMs + intervalMs
        }
        val zdt = Instant.ofEpochMilli(candidateMs).atZone(zone)
        if (!isQuietHour(zdt.hour, quietStart, quietEnd)) {
            return candidateMs
        }
        val localDate: LocalDate = zdt.toLocalDate()
        val wakeDate = if (quietStart > quietEnd && zdt.hour >= quietStart) {
            localDate.plusDays(1)
        } else {
            localDate
        }
        return wakeDate.atTime(quietEnd, 0).atZone(zone).toInstant().toEpochMilli()
    }

    fun shouldRunAutoDigest(
        nowMs: Long,
        lastDigestMs: Long,
        unreadCount: Int,
        intervalHours: Int,
        minCount: Int,
        quietStart: Int,
        quietEnd: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (intervalHours <= 0) return false
        if (unreadCount < minCount) return false
        val hour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        if (isQuietHour(hour, quietStart, quietEnd)) return false
        if (lastDigestMs > 0L && nowMs - lastDigestMs < intervalHours * HOUR_MS) return false
        return true
    }
}
