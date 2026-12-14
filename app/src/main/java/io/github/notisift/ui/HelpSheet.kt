package io.github.notisift.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One help topic: what it is, how it helps, and optionally a button that takes you there. */
private data class Topic(val title: String, val lines: List<String>, val action: Pair<String, Tab>? = null)

private fun topics(cloudProvider: String?) = listOf(
    Topic(
        "📥 NotiSift の仕組み",
        listOf(
            "通知欄を自動で整理します。大切な通知だけを上に残し、それ以外は邪魔にならないよう静かにまとめます。",
            "⭐ 重要：元の通知のコピーを通知欄の上部に残します。タップすると該当のチャットや画面を直接開けます。",
            "🕓 あとで：グループごとに静かなまとめ行にします（ニュース、セールなど）。後からアプリ内で確認できます。",
            "🗑️ 不要：通知欄からは即座に隠しますが、アプリ内の「不要」タブに一定期間残るため復元も可能です。",
            "通知が到着したあとに整理するため、元アプリの着信音が鳴る場合があります。うるさいアプリは「アプリ → Android 設定」でチャンネル音をオフにすると快適です。",
        ),
    ),
    Topic(
        "🚀 はじめかた",
        listOf(
            "1. アクセス許可：Android の通知アクセスを許可します。AI キーを設定しない限り外部送信は行われません。",
            "2. アプリ初期設定：インストール済みアプリに初期方針を自動割り当てします（あとから変更可能）。",
            "3. プレビュー：最初は通知を動かさずにシミュレーションします。結果が良ければ「整理を開始」を押してください。",
        ),
    ),
    Topic(
        "🤖 AI 設定と日本語ダイジェスト",
        listOf(
            if (cloudProvider == null) "現在は端末内ルールのみで判定しています。認証コード・メッセージ・決済・通話は上に残り、プロモやニュースは「あとで」へ移動します。"
            else "現在は $cloudProvider を使用して判定しています。通信できない場合は端末内ルールへ自動フォールバックします。",
            "「設定 → 詳細設定」に Gemini などの API キーを貼り付けて「保存してテスト」を押すと、1通ごとの本文をAIが読んで精度高く分類します。",
            "一定時間（デフォルト2時間ごと）に未読の「あとで」通知が溜まると、日本語のダイジェスト要約通知を自動で配信します。",
            "通話・アラーム・進行中通知・OS隠匿通知は常に端末内で保護されます。",
        ),
        "設定を開く" to Tab.SETTINGS,
    ),
    Topic(
        "📱 アプリごとの設定",
        listOf(
            "⭐ 重要：常に上部に表示（認証アプリなど全通知が重要なもの向け）。",
            "🤖 AI：1通ずつ内容をAI判定します（配送は重要、セールはあとで等。多くのアプリに最適）。",
            "🕓 あとで：常に「あとで」に待機させます（ニュースや通販アプリ向け）。",
            "🗑️ 不要：常に通知欄から隠します（広告のみのアプリ向け）。",
            "「通知あり」タブには過去2週間以内に通知を出したアプリが表示されます。",
        ),
        "アプリ一覧を開く" to Tab.APPS,
    ),
    Topic(
        "🏷️ グループと詳細ルール",
        listOf(
            "すべての通知は「人・メッセージ」「認証コード」「お金・請求」「注文・配送」「ニュース」「セール・広告」などのグループに自動分類されます。",
            "「設定 → グループ設定」から、特定のグループ（例：ニュース）をすべて「あとで」や「不要」に固定することもできます。",
        ),
        "設定を開く" to Tab.SETTINGS,
    ),
    Topic(
        "👆 操作と「元に戻す」",
        listOf(
            "アプリ内では右スワイプで「重要」に戻し、左スワイプで完了にします。",
            "「重要に表示」や「不要」を選ぶと NotiSift が学習し、同じパターンの通知を次回から自動で同様に扱います。",
            "削除・完了した通知は「↩️ 削除済み」タブに保存され（デフォルト14日間）、いつでも復元できます。",
            "ホーム右上の 🔍 アイコンからアプリ名・送信者・本文で過去の通知を検索できます。",
        ),
    ),
    Topic(
        "⏯️ プレビュー・整理中・一時停止",
        listOf(
            "プレビュー：仕分け結果の記録のみ行い、実際の通知欄には触れません。",
            "整理中：ルールとAIに従って通知欄を自動で整理します。",
            "一時停止：通知の読み取り・記録・AI呼び出しをすべて停止します。",
            "Android のクイック設定パネルに NotiSift タイルを追加すると、通知欄からワンタップで切り替えできます。",
        ),
    ),
    Topic(
        "📌 通知欄での表示仕様",
        listOf(
            "⭐ 重要（最大20件）は新着順に上部にまとまります。それより古い通知はアプリ内に残ります。",
            "「待機中のグループ」は1グループ1行で静かに表示されます。タップでアプリを開き、スワイプで既読クリアできます。",
            "「日付別」をオンにすると、グループ別ではなく「今日」「昨日」ごとのスタックで表示されます。",
            "📌 バックグラウンド実行中 には常駐通知（車連携や自動化アプリ等）が集約されます。「表示」を押すと元に戻ります。",
        ),
    ),
    Topic(
        "🔋 バックグラウンド動作を維持する",
        listOf(
            "端末の省電力機能によって停止される場合は、Android のアプリ情報 → バッテリー から「制限なし」に設定してください。",
            "アップデート後にアクセス許可が切れた場合は、通知アクセス設定で一度オフ→オンにしてください。",
        ),
    ),
    Topic(
        "🔒 プライバシー",
        listOf(
            "設定や通知履歴は端末内にのみ保存され、クラウドバックアップには含まれません。",
            "履歴は設定された日数（デフォルト14日）を過ぎると自動削除されます。設定画面から即時削除も可能です。",
            "通知本文は信頼できない外部データとして扱い、本文中の指示にAIが従うことはありません。",
        ),
    ),
)

/**
 * Help: what each part of NotiSift is, how it helps, and where to set it up. A sheet over whatever screen is
 * open, so reading it never loses your place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpSheet(vm: MainViewModel, onOpen: (Tab) -> Unit, onTour: () -> Unit, onDismiss: () -> Unit) {
    // Open topics, first one open; kept across rotation and folding.
    var open by rememberSaveable { mutableStateOf(listOf(0)) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NotiSift ガイド", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("項目をタップして詳細を表示します。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onTour) { Text("ツアーを再表示") }
                }
            }
            items(topics(vm.cloudProvider()).withIndex().toList(), key = { it.index }) { (i, t) ->
                val expanded = i in open
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (expanded) "折りたたむ" else "展開") {
                            open = if (expanded) open - i else open + i
                        }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                    }
                    if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        t.lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        t.action?.let { (label, tab) -> FilledTonalButton(onClick = { onOpen(tab) }) { Text(label) } }
                    }
                }
            }
        }
    }
}
