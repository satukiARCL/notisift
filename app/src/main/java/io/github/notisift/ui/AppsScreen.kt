package io.github.notisift.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.notisift.data.Policy
import io.github.notisift.engine.AppMode
import io.github.notisift.engine.Category
import io.github.notisift.scan.Suggestion

/** [active] holds apps that posted recently, so the default list is the handful that actually notify. */
private enum class AppFilter(val label: String, val matches: (Policy, Set<String>) -> Boolean) {
    ACTIVE("通知あり", { p, active -> p.packageName in active }),
    PENDING("提案あり", { p, _ -> p.mode.isBlank() && p.suggestedMode.isNotBlank() && p.suggestedMode != AppMode.UNMANAGED.id }),
    MANAGED("設定済み", { p, _ -> AppMode.fromId(p.mode)?.let { m -> m != AppMode.UNMANAGED } == true }),
    ALL("すべて", { _, _ -> true }),
}

@Composable
fun AppsScreen(vm: MainViewModel, modifier: Modifier) {
    val scan by vm.scan.collectAsState()
    val policies by vm.policies.collectAsState()
    val active by vm.activeApps.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ACTIVE) }
    var editing by remember { mutableStateOf<Policy?>(null) }
    val shown = remember(policies, active, query, filter) {
        policies.filter { filter.matches(it, active) }.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
    }
    val pending = policies.filter { AppFilter.PENDING.matches(it, active) }
    // "Use all" never blocks or silences an app (see applySuggestions), so those wait for one tap each.
    val (needsTap, bulk) = pending.partition { AppMode.fromId(it.suggestedMode).let { m -> m == AppMode.BLOCK || m == AppMode.SILENCE } }
    // A finished scan jumps to what it suggested, so the button visibly did something even when little changed.
    var wasScanning by remember { mutableStateOf(false) }
    LaunchedEffect(scan.running) {
        if (wasScanning && !scan.running && pending.isNotEmpty()) filter = AppFilter.PENDING
        wasScanning = scan.running
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 340.dp),
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("アプリごとの方針設定", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "⭐ 重要：常に通知欄の上部に表示 · 🤖 AI：1通ずつAIが判定 · 🕓 あとで：NotiSift内で静かに待機 · 🗑️ 不要：通知欄から自動非表示。\n" +
                            "新しいアプリは「AI」で開始します。スキャンすると全アプリの推奨設定を提案します（適用するまで変更されません）。" +
                            (vm.cloudProvider()?.let { "AIオン時はアプリ名と一部のタイトルを $it に送信して判定します。" }
                                ?: "端末内ルールで判定します。"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { vm.scanDevice() }, enabled = !scan.running) {
                            Icon(Icons.Outlined.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(if (scan.running) "スキャン中…" else "全アプリの推奨設定を診断")
                        }
                        if (bulk.isNotEmpty() && !scan.running) {
                            FilledTonalButton(onClick = { vm.applySuggestions(bulk.map(::toSuggestion)) }) { Text("まとめて適用 (${bulk.size})") }
                        }
                    }
                    if (scan.running && scan.total > 0) LinearProgressIndicator(progress = { scan.done.toFloat() / scan.total }, modifier = Modifier.fillMaxWidth())
                    scan.message?.let { message ->
                        val after = when {
                            scan.running -> ""
                            pending.isEmpty() -> " · すべてのアプリに設定済み"
                            else -> " · ${pending.size} 件の未適用提案あり"
                        }
                        Text(message + after, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (needsTap.isNotEmpty() && !scan.running) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "🗑️ ${needsTap.size} 件のアプリが「不要」候補です。誤非表示を防ぐため各カードの「適用」をタップして確定してください。",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(onClick = { filter = AppFilter.PENDING }) { Text("確認") }
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("アプリを検索") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppFilter.entries) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text("${f.label} ${policies.count { f.matches(it, active) }}") })
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    when {
                        policies.isEmpty() -> "スキャンを実行してアプリ一覧を取得してください。"
                        filter == AppFilter.ACTIVE && query.isBlank() -> "過去2週間以内に通知を出したアプリはありません。「すべて」タブで全アプリを確認できます。"
                        else -> "一致するアプリがありません。"
                    },
                    Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(shown, key = { it.packageName }) { p -> AppCard(vm, p, onEdit = { editing = p }) }
    }

    editing?.let { p -> InstructionsDialog(p, onDismiss = { editing = null }, onSave = { vm.setInstructions(p.packageName, p.label, it); editing = null }) }
}

private fun toSuggestion(p: Policy) = Suggestion(
    p.packageName, p.label, AppMode.fromId(p.suggestedMode) ?: AppMode.AUTO, Category.fromId(p.suggestedCategory), p.suggestionReason, true,
)

/** The four choices, in the same words as the rest of the app. */
private enum class AppChoice(val label: String, val mode: AppMode, val explain: String) {
    IMPORTANT("⭐ 重要", AppMode.ALWAYS_KEEP, "常に通知欄の上部に表示します。"),
    SMART("🤖 AI", AppMode.AUTO, "1通ごとにAIが仕分けます（例：配送通知は重要、セール広告はあとで）。"),
    LATER("🕓 あとで", AppMode.BUNDLE, "常にNotiSift内で静かに待機させます。"),
    JUNK("🗑️ 不要", AppMode.BLOCK, "常に通知欄から隠します（「不要」タブから後で確認可）。"),
    ;

    companion object {
        fun of(mode: AppMode?): AppChoice? = when (mode) {
            null, AppMode.AUTO -> SMART
            AppMode.ALWAYS_KEEP -> IMPORTANT
            AppMode.BUNDLE -> LATER
            AppMode.SILENCE, AppMode.BLOCK -> JUNK
            AppMode.UNMANAGED -> null
        }
    }
}

@Composable
private fun AppCard(vm: MainViewModel, p: Policy, onEdit: () -> Unit) {
    val context = LocalContext.current
    val mode = AppMode.fromId(p.mode)
    val choice = AppChoice.of(mode)
    val suggested = AppChoice.of(AppMode.fromId(p.suggestedMode))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(p.packageName)
                Text(p.label, Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AppChoice.entries.forEachIndexed { i, c ->
                    SegmentedButton(
                        selected = choice == c,
                        onClick = { vm.setMode(p.packageName, p.label, c.mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, AppChoice.entries.size),
                        icon = {},
                    ) { Text(c.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
            Text(
                choice?.explain ?: "管理対象外：このアプリの通知には触れません。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (suggested != null && suggested != choice) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("推奨: ${suggested.label}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    TextButton(onClick = { vm.setMode(p.packageName, p.label, suggested.mode) }) { Text("適用") }
                }
            }
            Row {
                TextButton(onClick = onEdit) { Text(if (p.instructions.isBlank()) "AIへの個別指示を追加" else "AIへの個別指示を編集") }
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, p.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Android 設定") }
            }
        }
    }
}

@Composable
private fun InstructionsDialog(p: Policy, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(p.instructions) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${p.label} に関する AI への指示") },
        text = {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth(), minLines = 4,
                placeholder = { Text("例：注文や配送の通知は重要に残し、セールやおすすめ商品の通知は不要にして。") },
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}
