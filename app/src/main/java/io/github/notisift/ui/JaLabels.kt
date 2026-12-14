package io.github.notisift.ui

import io.github.notisift.engine.Action
import io.github.notisift.engine.AppMode
import io.github.notisift.engine.Assistant
import io.github.notisift.engine.Category
import io.github.notisift.engine.ChatMode
import io.github.notisift.engine.GroupChoice
import io.github.notisift.engine.Proposal
import io.github.notisift.engine.Source
import io.github.notisift.engine.Tier

fun Tier.jaLabel(): String = when (this) {
    Tier.IMPORTANT -> "重要"
    Tier.LATER -> "あとで"
    Tier.JUNK -> "不要"
}

fun Action.jaLabel(): String = when (this) {
    Action.KEEP -> "表示"
    Action.BUNDLE -> "あとで"
    Action.SILENCE -> "不要（静か）"
    Action.BLOCK -> "不要"
}

fun Category.jaLabel(): String = when (this) {
    Category.PERSONAL -> "人・メッセージ"
    Category.SECURITY -> "認証コード・セキュリティ"
    Category.FINANCE -> "お金・請求"
    Category.CALLS_ALERTS -> "通話・アラーム"
    Category.ORDERS -> "注文・配送"
    Category.WORK -> "仕事"
    Category.SCHOOL -> "学校"
    Category.HOME -> "スマートホーム・車"
    Category.MARKETS -> "株・暗号資産"
    Category.TRAVEL -> "旅行・移動"
    Category.HEALTH -> "健康・フィットネス"
    Category.SOCIAL -> "SNS"
    Category.NEWS -> "ニュース・天気"
    Category.MEDIA -> "動画・音楽"
    Category.PROMOTION -> "セール・広告"
    Category.SYSTEM -> "システム・更新"
    Category.GAMES -> "ゲーム"
    Category.OTHER -> "その他"
}

fun AppMode.jaLabel(): String = when (this) {
    AppMode.UNMANAGED -> "管理しない"
    AppMode.ALWAYS_KEEP -> "常に重要"
    AppMode.AUTO -> "AIにおまかせ"
    AppMode.BUNDLE -> "常にあとで"
    AppMode.SILENCE -> "常に不要（静か）"
    AppMode.BLOCK -> "常に不要"
}

fun GroupChoice.jaLabel(): String = when (this) {
    GroupChoice.AI -> "🤖 AI"
    GroupChoice.IMPORTANT -> "⭐ 重要"
    GroupChoice.LATER -> "🕓 あとで"
    GroupChoice.JUNK -> "🗑️ 不要"
}

fun ChatMode.jaLabel(): String = when (this) {
    ChatMode.ALWAYS -> "常に上部に表示"
    ChatMode.MENTIONS -> "メンション時のみ"
    ChatMode.MUTE -> "ミュート（あとで）"
}

fun Source.jaLabel(): String = when (this) {
    Source.PROTECTED -> "保護対象"
    Source.OTP -> "認証コード検出"
    Source.KEYWORD -> "キーワードルール"
    Source.APP_POLICY -> "アプリ設定"
    Source.DUPLICATE -> "重複・連投抑制"
    Source.CORRECTION -> "あなたの修正"
    Source.CACHE -> "学習済み"
    Source.MODEL -> "AI判定"
    Source.HEURISTIC -> "端末内ルール"
    Source.FALLBACK -> "判定保留（表示）"
    Source.INBOX -> "受信箱（重要以外）"
    Source.GROUP -> "グループ設定"
    Source.CHAT -> "チャット設定"
    Source.SMART_GROUP -> "スマートグループ"
    Source.RESCUED -> "AIが重要へ移動"
}

fun laterPresetJaLabel(value: String, fallback: String): String = when (value) {
    "" -> "届いたらすぐ"
    "9,18" -> "9時・18時"
    "8,13,19" -> "8時・13時・19時"
    "19" -> "19時のみ"
    else -> fallback
}

fun Proposal.jaDescription(): String = when (this) {
    is Proposal.App -> "$label → ${mode.jaLabel()}"
    is Proposal.Chat -> "「$chat」($appLabel) → ${mode.jaLabel()}"
    is Proposal.Keyword -> "「${rule.keyword}」を含む → ${rule.action.jaLabel()}"
    is Proposal.Group -> "${category.emoji} ${category.jaLabel()} → ${choice.tier?.jaLabel() ?: choice.id}"
}

fun translateAssistantText(text: String): String = when {
    text == "Nothing in your notifications matches that." -> "該当する通知は見つかりませんでした。"
    text == "Here's what matches:" -> "該当する通知はこちらです："
    text == "Something went wrong. Try again in a moment." -> "エラーが発生しました。少し時間を置いてもう一度お試しください。"
    text == Assistant.HINT -> "例：「楽天をあとで」「荷物は届いた？」のように入力してみてください。"
    text == Assistant.OFFLINE_HINT -> "AI未設定時は、質問による通知検索や「Mute アプリ名」などの簡易コマンドが使えます。"
    text.startsWith("Couldn't find ") -> "該当するアプリやチャットが見つかりませんでした。例：「楽天をあとで」「荷物は届いた？」"
    else -> text
}
