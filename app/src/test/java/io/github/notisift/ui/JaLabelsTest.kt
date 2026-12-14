package io.github.notisift.ui

import io.github.notisift.engine.Action
import io.github.notisift.engine.AppMode
import io.github.notisift.engine.Assistant
import io.github.notisift.engine.Category
import io.github.notisift.engine.ChatMode
import io.github.notisift.engine.GroupChoice
import io.github.notisift.engine.KeywordRule
import io.github.notisift.engine.Proposal
import io.github.notisift.engine.Source
import io.github.notisift.engine.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class JaLabelsTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun `all enum labels map to non-blank Japanese strings`() {
        Tier.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
        Action.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
        Category.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
        AppMode.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
        GroupChoice.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
        ChatMode.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
        Source.entries.forEach { assertTrue(it.jaLabel().isNotBlank()) }
    }

    @Test fun `dayLabel and drawerDays format Japanese dates for Japanese locale`() {
        val now = at(2026, 12, 14, 18)
        assertEquals("今日", dayLabel(at(2026, 12, 14, 9), now, zone, Locale.JAPANESE))
        assertEquals("昨日", dayLabel(at(2026, 12, 13, 23), now, zone, Locale.JAPANESE))

        val items = (0..7).map { at(2026, 12, 14 - it, 10) }
        val rows = drawerDays(items, { it }, now, maxRows = 4, zone = zone, locale = Locale.JAPANESE)
        assertEquals("今日", rows.first().title)
        assertEquals("昨日", rows[1].title)
        assertEquals("それ以前", rows.last().title)
    }

    @Test fun `assistant helper translates fixed texts and proposals`() {
        assertEquals("該当する通知は見つかりませんでした。", translateAssistantText("Nothing in your notifications matches that."))
        assertEquals("該当する通知はこちらです：", translateAssistantText("Here's what matches:"))
        assertTrue(translateAssistantText(Assistant.HINT).contains("楽天"))

        val p = Proposal.Keyword(KeywordRule("セール", Action.BUNDLE))
        assertEquals("「セール」を含む → あとで", p.jaDescription())
    }
}
