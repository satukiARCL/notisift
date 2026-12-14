package io.github.notisift.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DigestScheduleTest {
    private val zone = ZoneId.of("Asia/Tokyo")

    private fun ms(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun `isQuietHour handles overnight and daytime ranges`() {
        assertTrue(DigestSchedule.isQuietHour(23, 23, 7))
        assertTrue(DigestSchedule.isQuietHour(0, 23, 7))
        assertTrue(DigestSchedule.isQuietHour(6, 23, 7))
        assertFalse(DigestSchedule.isQuietHour(7, 23, 7))
        assertFalse(DigestSchedule.isQuietHour(22, 23, 7))

        assertTrue(DigestSchedule.isQuietHour(2, 1, 6))
        assertFalse(DigestSchedule.isQuietHour(6, 1, 6))
        assertFalse(DigestSchedule.isQuietHour(23, 0, 0))
    }

    @Test fun `nextDigestTime defers candidates inside quiet hours to quietEnd`() {
        assertNull(DigestSchedule.nextDigestTime(ms(2026, 12, 14, 15), 0L, 0, 23, 7, zone))

        val dayNext = DigestSchedule.nextDigestTime(
            nowMs = ms(2026, 12, 14, 15, 0),
            lastDigestMs = ms(2026, 12, 14, 14, 0),
            intervalHours = 2,
            quietStart = 23,
            quietEnd = 7,
            zone = zone,
        )
        assertEquals(ms(2026, 12, 14, 16, 0), dayNext)

        val nightDeferred = DigestSchedule.nextDigestTime(
            nowMs = ms(2026, 12, 14, 22, 30),
            lastDigestMs = ms(2026, 12, 14, 21, 30),
            intervalHours = 2,
            quietStart = 23,
            quietEnd = 7,
            zone = zone,
        )
        assertEquals(ms(2026, 12, 15, 7, 0), nightDeferred)
    }

    @Test fun `shouldRunAutoDigest checks interval, count, and quiet hours`() {
        val last = ms(2026, 12, 14, 12, 0)
        assertFalse(DigestSchedule.shouldRunAutoDigest(ms(2026, 12, 14, 13, 30), last, 10, 2, 5, 23, 7, zone))
        assertFalse(DigestSchedule.shouldRunAutoDigest(ms(2026, 12, 14, 14, 5), last, 4, 2, 5, 23, 7, zone))
        assertFalse(DigestSchedule.shouldRunAutoDigest(ms(2026, 12, 14, 23, 5), last, 10, 2, 5, 23, 7, zone))
        assertTrue(DigestSchedule.shouldRunAutoDigest(ms(2026, 12, 14, 14, 5), last, 5, 2, 5, 23, 7, zone))
    }
}
