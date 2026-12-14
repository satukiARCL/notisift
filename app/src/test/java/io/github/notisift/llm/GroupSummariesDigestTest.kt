package io.github.notisift.llm

import io.github.notisift.data.Entry
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSummariesDigestTest {
    private val sampleEntries = listOf(
        Entry(
            id = 1,
            key = "k1",
            packageName = "jp.ne.paypay.android.app",
            appLabel = "PayPay",
            channelId = "Default",
            title = "最大10%戻ってくる",
            text = "クーポンを獲得しよう",
            postedAt = 1000L,
            category = "promotion",
            action = "bundle",
            source = "MODEL",
            confidence = 0.9,
            reason = "promo",
            templateKey = "t1",
            applied = true,
        ),
        Entry(
            id = 2,
            key = "k2",
            packageName = "jp.nicovideo.android",
            appLabel = "ニコニコ",
            channelId = "general",
            title = "動画投稿",
            text = "新着動画が投稿されました",
            postedAt = 2000L,
            category = "media",
            action = "bundle",
            source = "MODEL",
            confidence = 0.9,
            reason = "media",
            templateKey = "t2",
            applied = true,
        ),
    )

    @Test fun `digestRequest includes Japanese instructions and entries`() {
        val req = GroupSummaries.digestRequest(sampleEntries)
        assertEquals("japanese_digest", req.schemaName)
        assertTrue(req.system.contains("日本語"))
        assertTrue(req.user.contains("PayPay"))
        assertTrue(req.user.contains("ニコニコ"))
    }

    @Test fun `parseDigest extracts headline and bullets and rejects missing headline`() {
        val valid = buildJsonObject {
            put("headline", "プロモ1件と動画通知1件が待機中")
            put("bullets", JsonArray(listOf(JsonPrimitive("PayPay: 最大10%還元クーポン"), JsonPrimitive("ニコニコ: 新着動画1件"))))
        }
        val parsed = GroupSummaries.parseDigest(valid)
        assertNotNull(parsed)
        assertEquals("プロモ1件と動画通知1件が待機中", parsed?.headline)
        assertEquals(listOf("PayPay: 最大10%還元クーポン", "ニコニコ: 新着動画1件"), parsed?.bullets)

        val invalid = buildJsonObject { put("bullets", JsonArray(listOf(JsonPrimitive("only bullets")))) }
        assertNull(GroupSummaries.parseDigest(invalid))
    }
}
