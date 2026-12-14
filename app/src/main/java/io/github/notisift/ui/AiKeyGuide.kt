package io.github.notisift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.content.ClipboardManager
import io.github.notisift.llm.ProviderDetector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Where to get a key for each hosted provider. Free tiers first: they're enough for one phone. */
private val keyPages = listOf(
    "Gemini（無料枠あり）" to "https://aistudio.google.com/apikey",
    "Groq（無料枠あり）" to "https://console.groq.com/keys",
    "Perplexity" to "https://www.perplexity.ai/account/api/keys",
    "OpenAI" to "https://platform.openai.com/api-keys",
    "Anthropic" to "https://console.anthropic.com/settings/keys",
    "OpenRouter" to "https://openrouter.ai/keys",
)

/**
 * How to add a model: one-tap OpenRouter sign-in (no copying), or a provider's key page, after which a key left on
 * the clipboard is offered back. The clipboard is only read after the user went to fetch a key here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiKeySteps(vm: MainViewModel, onUseKey: (String) -> Unit) {
    val links = LocalUriHandler.current
    val context = LocalContext.current
    val connecting by vm.connecting.collectAsState()
    var fetching by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(fetching) {
        if (fetching) {
            val text = runCatching {
                context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
            }.getOrNull()
            copied = text?.takeIf { it.length in 20..300 && ' ' !in it && ProviderDetector.fromKey(it) != null }
        }
        onPauseOrDispose { }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("一番手軽な方法：OpenRouter にサインインすると、コピー不要で専用キーを自動取得できます（Claude / GPT / Gemini / Perplexity 等に対応）。", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { vm.connectOpenRouter() }, enabled = !connecting) { Text(if (connecting) "OpenRouter 待機中…" else "OpenRouter と連携") }
        Text("または各プロバイダのキー発行ページ（ブラウザが開きます）でキーを取得してコピーしてください：", style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            keyPages.forEach { (name, url) -> AssistChip(onClick = { fetching = true; runCatching { links.openUri(url) } }, label = { Text(name) }) }
        }
        copied?.let { key ->
            Button(onClick = { onUseKey(key); copied = null; fetching = false }) { Text("コピーしたキーを貼り付け (${key.take(7)}…)") }
        }
        Text("下の「API キー」欄に貼り付けると、プロバイダが自動判定されます。", style = MaterialTheme.typography.bodyMedium)
        Text("その後「保存してテスト」をタップし、緑色の成功メッセージが出れば完了です。", style = MaterialTheme.typography.bodyMedium)
        Text(
            "「AI」設定のアプリからの通知タイトルと本文が選択したAIへ送信されます（ローカル Ollama / LM Studio を使う場合はキー不要です）。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Home's one-time offer to add a model, shown once the apps are set up and no model is configured. */
@Composable
fun AiKeyCard(onAddKey: () -> Unit, onNotNow: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🤖 AIキーを設定してさらに賢く整理（任意）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "現在は端末内ルールのみで整理しています。Gemini などの無料 API キーを設定すると、1通ごとの本文を読んで精度高く仕分け＆日本語ダイジェスト要約を行えます。",
                style = MaterialTheme.typography.bodyMedium,
            )
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAddKey) { Text("キーを設定") }
                TextButton(onClick = onNotNow) { Text("あとで") }
            }
        }
    }
}
