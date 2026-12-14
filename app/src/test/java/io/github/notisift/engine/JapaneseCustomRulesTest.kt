package io.github.notisift.engine

import io.github.notisift.llm.DecisionModel
import io.github.notisift.llm.DecisionRequest
import io.github.notisift.llm.DecisionResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class JpFakeStore : EngineStore {
    val modes = mutableMapOf<String, AppMode>()
    val cache = mutableMapOf<String, Verdict>()
    override suspend fun appMode(packageName: String) = modes[packageName]
    override suspend fun appInstructions(packageName: String) = ""
    override suspend fun appCategory(packageName: String) = ""
    override suspend fun cached(templateKey: String) = cache[templateKey]
    override suspend fun remember(templateKey: String, verdict: Verdict) {
        cache[templateKey] = verdict.copy(source = Source.CACHE)
    }
}

private class JpFakeModel(var reply: List<DecisionResult>) : DecisionModel {
    override val id = "jp-fake"
    var calls = 0
    override suspend fun decide(request: DecisionRequest) = decideAll(listOf(request)).single()
    override suspend fun decideAll(requests: List<DecisionRequest>): List<DecisionResult> {
        calls++
        return requests.indices.map { reply.getOrNull(it) ?: DecisionResult.none("no answer") }
    }
}

class JapaneseCustomRulesTest {
    private fun note(
        pkg: String = "com.example",
        label: String = "App",
        title: String = "",
        text: String = "",
        isMessagingStyle: Boolean = false,
        androidCategory: String? = null,
        key: String = "k1",
    ) = NotificationInput(
        key = key,
        packageName = pkg,
        appLabel = label,
        title = title,
        text = text,
        isMessagingStyle = isMessagingStyle,
        androidCategory = androidCategory,
    )

    @Test fun `detects Japanese OTP and security alerts`() {
        assertTrue(LocalRules.isCode(note(title = "認証コード", text = "認証コードは482913です")))
        assertTrue(LocalRules.isCode(note(title = "PayPay", text = "918273 を入力してください（ワンタイムパスワード）")))
        assertFalse(LocalRules.isCode(note(title = "セール", text = "最大50%オフクーポン")))
    }

    @Test fun `identifies Japanese official and store senders as business not personal chat`() {
        val trial = note(pkg = "com.beeper.android", title = "TRIAL 宮崎恒久店", text = "お買得品満載のチラシ", isMessagingStyle = true)
        val lineNews = note(pkg = "com.beeper.android", title = "LINE NEWS", text = "速報ニュース", isMessagingStyle = true)
        val seven = note(pkg = "com.beeper.android", title = "セブン‐イレブン・ジャパン", text = "ドリンク無料券", isMessagingStyle = true)
        val person = note(pkg = "com.beeper.android", title = "くろーば: きよぽん i", text = "今日はしゃぶしゃぶ", isMessagingStyle = true)

        assertTrue(LocalRules.fromBusiness(trial))
        assertTrue(LocalRules.fromBusiness(lineNews))
        assertTrue(LocalRules.fromBusiness(seven))
        assertFalse(LocalRules.fromBusiness(person))
        assertTrue(LocalRules.isConversation(person))
        assertFalse(LocalRules.isConversation(trial))
    }

    @Test fun `heuristics classify Japanese promo finance and media notifications`() {
        val paypayPromo = note(pkg = "jp.ne.paypay.android.app", title = "最大10%戻ってくる！", text = "クーポンを獲得しよう")
        val eneosBill = note(pkg = "com.google.android.gm", title = "ENEOSカード", text = "次回お支払い予定金額のご案内")
        val nico = note(pkg = "jp.nicovideo.android", title = "動画投稿", text = "新着動画を投稿しました")

        assertEquals(Category.PROMOTION, Heuristics.category(paypayPromo))
        assertEquals(Category.FINANCE, Heuristics.category(eneosBill))
        assertTrue(Heuristics.isMoneyMovement(eneosBill))
        assertEquals(Category.MEDIA, Heuristics.category(nico))
    }

    @Test fun `similar deduper computes Japanese bigram similarity and throttles bursts`() {
        val sim = SimilarDeduper.bigramSimilarity(
            "映画ゴジラ ダーツライブキャンペーン開催中 12月14日",
            "映画ゴジラ ダーツライブキャンペーン開催中 12月15日",
        )
        assertTrue("Expected high similarity but was $sim", sim >= SimilarDeduper.SIMILARITY_THRESHOLD)

        val deduper = SimilarDeduper()
        val t0 = 1_000_000L
        val first = note(pkg = "jp.nicovideo.android", title = "動画投稿", text = "テスト動画1を投稿しました", key = "k1")
        val second = note(pkg = "jp.nicovideo.android", title = "動画投稿", text = "テスト動画2を投稿しました", key = "k2")
        val third = note(pkg = "jp.nicovideo.android", title = "動画投稿", text = "テスト動画3を投稿しました", key = "k3")

        deduper.record(first, Action.KEEP, t0)
        deduper.record(second, Action.KEEP, t0 + 60_000L)
        val match = deduper.check(third, t0 + 120_000L)
        assertEquals(SimilarDeduper.MatchKind.BURST_SAME_TEMPLATE, match.kind)
        assertEquals(Action.BUNDLE, match.action)
    }

    @Test fun `allowAiForAll sends chats to AI while keeping calls and alarms protected`() = runTest {
        val chatPromo = note(
            pkg = "com.beeper.android",
            label = "Beeper",
            title = "友達",
            text = "キャンペーン共有",
            isMessagingStyle = true,
            androidCategory = "msg",
        )
        val callAlert = note(
            pkg = "com.android.dialer",
            label = "Phone",
            title = "着信中",
            text = "山田",
            androidCategory = "call",
        )

        val defaultModel = JpFakeModel(listOf(DecisionResult("block", 0.95), DecisionResult("promotion", 0.9)))
        val defaultEngine = DecisionEngine(JpFakeStore(), { defaultModel })
        assertEquals(Action.KEEP, defaultEngine.decide(chatPromo, EngineSettings(allowAiForAll = false))?.action)
        assertEquals(0, defaultModel.calls)

        val expandedModel = JpFakeModel(listOf(DecisionResult("block", 0.95), DecisionResult("promotion", 0.9)))
        val expandedEngine = DecisionEngine(JpFakeStore(), { expandedModel })
        val aiSettings = EngineSettings(allowAiForAll = true, fuzzyDedupe = true)
        assertEquals(Action.BLOCK, expandedEngine.decide(chatPromo, aiSettings)?.action)
        assertEquals(1, expandedModel.calls)
        assertEquals(Action.KEEP, expandedEngine.decide(callAlert, aiSettings)?.action)
        assertEquals(1, expandedModel.calls)
    }
}
