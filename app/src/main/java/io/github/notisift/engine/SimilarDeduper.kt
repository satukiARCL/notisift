package io.github.notisift.engine

/**
 * Enhanced duplicate and burst suppression with Japanese-friendly character bigram Jaccard similarity.
 */
class SimilarDeduper {
    enum class MatchKind { NONE, EXACT_REMOVED, SIMILAR_REMOVED, BURST_SAME_TEMPLATE }

    data class MatchResult(
        val kind: MatchKind,
        val action: Action,
        val reason: String,
    )

    private data class RecentItem(
        val packageName: String,
        val contentKey: String,
        val templateKey: String,
        val normalizedBody: String,
        val removed: Boolean,
        val postedAt: Long,
    )

    private val items = ArrayDeque<RecentItem>()

    @Synchronized
    fun check(n: NotificationInput, now: Long): MatchResult {
        prune(now)
        val normBody = normalizeText("${n.title} ${n.text}")
        val template = n.templateKey

        val exactRemoved = items.any {
            it.removed && it.contentKey == n.contentKey && now - it.postedAt < FUZZY_WINDOW_MS
        }
        if (exactRemoved) {
            return MatchResult(MatchKind.EXACT_REMOVED, Action.BLOCK, "Repeat of a removed notification")
        }

        val similarRemoved = items.any { item ->
            if (!item.removed || item.packageName != n.packageName || now - item.postedAt >= FUZZY_WINDOW_MS) {
                return@any false
            }
            if (template.isNotBlank() && item.templateKey == template) return@any true
            normBody.length >= MIN_SIMILARITY_LEN &&
                item.normalizedBody.length >= MIN_SIMILARITY_LEN &&
                bigramSimilarity(normBody, item.normalizedBody) >= SIMILARITY_THRESHOLD
        }
        if (similarRemoved) {
            return MatchResult(MatchKind.SIMILAR_REMOVED, Action.BLOCK, "Similar repeat suppressed")
        }

        if (template.isNotBlank()) {
            val recentSameTemplateCount = items.count {
                it.packageName == n.packageName &&
                    it.templateKey == template &&
                    now - it.postedAt < BURST_WINDOW_MS
            }
            if (recentSameTemplateCount >= BURST_THRESHOLD) {
                return MatchResult(MatchKind.BURST_SAME_TEMPLATE, Action.BUNDLE, "Grouped repetitive notifications")
            }
        }

        return MatchResult(MatchKind.NONE, Action.KEEP, "")
    }

    @Synchronized
    fun record(n: NotificationInput, action: Action, now: Long) {
        prune(now)
        val item = RecentItem(
            packageName = n.packageName,
            contentKey = n.contentKey,
            templateKey = n.templateKey,
            normalizedBody = normalizeText("${n.title} ${n.text}"),
            removed = action != Action.KEEP,
            postedAt = now,
        )
        items.addLast(item)
        while (items.size > MAX_ITEMS) {
            items.removeFirst()
        }
    }

    private fun prune(now: Long) {
        while (items.isNotEmpty() && now - items.first().postedAt >= FUZZY_WINDOW_MS) {
            items.removeFirst()
        }
    }

    companion object {
        const val FUZZY_WINDOW_MS = 60 * 60 * 1000L
        const val BURST_WINDOW_MS = 15 * 60 * 1000L
        const val SIMILARITY_THRESHOLD = 0.72
        const val MIN_SIMILARITY_LEN = 6
        const val BURST_THRESHOLD = 2
        private const val MAX_ITEMS = 256

        private val digits = Regex("\\d+")
        private val spaceAndSymbols = Regex("[\\s\\p{Punct}、。・！？「」『』（）()【】\\[\\]]+")

        fun normalizeText(raw: String): String = raw.lowercase()
            .replace(digits, "#")
            .replace(spaceAndSymbols, "")
            .trim()

        fun bigrams(s: String): Set<String> {
            if (s.length < 2) return emptySet()
            return (0 until s.length - 1).mapTo(HashSet(s.length)) { i -> s.substring(i, i + 2) }
        }

        fun bigramSimilarity(a: String, b: String): Double {
            val na = normalizeText(a)
            val nb = normalizeText(b)
            if (na.isEmpty() && nb.isEmpty()) return 1.0
            if (na.length < 2 || nb.length < 2) return if (na == nb) 1.0 else 0.0
            val ba = bigrams(na)
            val bb = bigrams(nb)
            val intersection = ba.count { it in bb }
            val union = ba.size + bb.size - intersection
            return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
        }
    }
}
