package io.github.notisift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.notisift.engine.Tier

/** Made-up examples: what a new user's notifications will turn into, before any real ones have arrived. */
private val samples = listOf(
    Tier.IMPORTANT to listOf("たかし：今夜19時で大丈夫？", "認証コードは 48••• です", "荷物が本日20時までに配達予定です"),
    Tier.LATER to listOf("今週のニュースまとめ", "利用明細：1,420円のお支払い", "玄関カメラ：動きを検知しました"),
    Tier.JUNK to listOf("48時間限定：全品40%オフ", "知り合いかも", "前回の注文を評価してください"),
)

/** Shown on Home until the first real notification is sorted, so the first minute isn't an empty screen. */
@Composable
fun SampleInbox() {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("仕分けイメージ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "これはサンプルです。実際の通知が届くとここに仕分けられて表示されます。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            samples.forEach { (tier, lines) ->
                Text("${tier.emoji} ${tier.jaLabel()}：${tierHint(tier)}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                lines.forEach { line ->
                    Row(Modifier.padding(start = 8.dp)) {
                        Text("· $line", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun tierHint(tier: Tier) = when (tier) {
    Tier.IMPORTANT -> "通知欄の上部に表示"
    Tier.LATER -> "グループごとに1行で待機"
    Tier.JUNK -> "通知欄から隠してここに保存"
}
