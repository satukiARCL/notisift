package io.github.notisift.ui

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.style.TextOverflow
import io.github.notisift.engine.ChatRules
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import io.github.notisift.BuildConfig
import io.github.notisift.R
import io.github.notisift.data.AppSettings
import io.github.notisift.data.HomeStats
import io.github.notisift.data.HomeVariant
import io.github.notisift.engine.Action
import io.github.notisift.engine.AppMode
import io.github.notisift.engine.Category
import io.github.notisift.engine.CategoryChoices
import io.github.notisift.engine.DigestSchedule
import io.github.notisift.engine.GroupChoice
import io.github.notisift.engine.DecisionEngine
import io.github.notisift.engine.KeywordRule
import io.github.notisift.engine.LaterSchedule
import io.github.notisift.engine.Tier
import io.github.notisift.llm.NanoStatus
import io.github.notisift.llm.ProviderDetector
import io.github.notisift.llm.ProviderKind

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier) {
    val saved by vm.settings.collectAsState()
    val s = saved ?: return
    var advanced by remember { mutableStateOf(vm.takeAiSetupRequest()) }
    val suggestions by vm.ruleSuggestions.collectAsState()
    val groups by vm.groups.collectAsState()
    val policies by vm.policies.collectAsState()
    val onPhoneSummaries = s.onDeviceAi && vm.onPhoneAi.collectAsState().value == NanoStatus.READY
    val fixed = policies.filter { AppMode.fromId(it.mode).let { m -> m != null && m != AppMode.AUTO && m != AppMode.UNMANAGED } }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("あなたのルール") {
            Text(
                "ここで設定したルールは AI の判定より常に優先されます。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val rules = KeywordRule.parse(s.keywordRules)
            rules.forEachIndexed { i, r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("「${r.keyword}」を含む", Modifier.weight(1f))
                    Text("→ ${Tier.of(r.action).let { "${it.emoji} ${choiceLabel(it)}" }}", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { vm.updateSettings { it.copy(keywordRules = KeywordRule.format(rules.filterIndexed { j, _ -> j != i })) } }) { Text("削除") }
                }
            }
            AddChoice { rule -> vm.updateSettings { it.copy(keywordRules = KeywordRule.format(rules.filter { r -> r.keyword != rule.keyword } + rule)) } }
            ChatChoices(vm, s)
        }

        Section("グループ設定") {
            Text(
                "通知の種別ごとに扱いを選べます。🤖 にすると AI が1通ずつ判定します。使わないアプリ種別のグループは自動で隠れます。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val choices = CategoryChoices.parse(s.categoryChoices)
            groups.forEach { (c, count) -> GroupRow(c, count, choices[c] ?: GroupChoice.AI) { vm.setGroupChoice(c, it) } }
            HorizontalDivider()
            SwitchRow(
                "スマートグループチャット", "グループチャットの宣伝投稿・転送・通知過多を「あとで」に待機させ、自分宛てのメンションと1対1トークは上部に残します",
                s.smartGroups,
            ) { on -> vm.updateSettings { it.copy(smartGroups = on) } }
            LaterTimes(s.laterTimes) { times -> vm.updateSettings { it.copy(laterTimes = times) } }
            SwitchRow(
                "待機グループの AI 1行要約",
                if (onPhoneSummaries) "アプリを開いている間は端末内AIが要約します。オンにするとバックグラウンド時も ${vm.cloudProvider() ?: "AIキー"} で要約します"
                else if (vm.cloudProvider() == null) "詳細設定で AI キーを設定すると、グループごとに1行の要約を表示します"
                else "待機中の通知を ${vm.cloudProvider()} へ送り、グループごとの1行要約を表示します",
                s.aiSummaries,
            ) { on -> vm.updateSettings { it.copy(aiSummaries = on) } }
            OnPhoneAiRow(vm, s.onDeviceAi)
            HorizontalDivider()
            AiDigestControls(vm, s)
            SwitchRow(
                "全通知を AI 判定・要約対象にする",
                "通話・アラーム・進行中等を除き、チャット（Beeper等）・金融・メールも AI が1通ずつ判定＆日本語要約します",
                s.allowAiForAll,
            ) { on -> vm.updateSettings { it.copy(allowAiForAll = on) } }
            SwitchRow(
                "類似・連投通知の自動統合（日本語対応）",
                "同じ内容の再通知を60分抑制し、連続投稿や類似通知を自動でまとめます",
                s.fuzzyDedupe,
            ) { on -> vm.updateSettings { it.copy(fuzzyDedupe = on) } }
        }

        if (suggestions.isNotEmpty()) Section("ルール化の提案") {
            Text(
                "AI が毎回同じように判定しているアプリです。固定ルールにすると AI を使わず即座に仕分けられます。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            suggestions.take(8).forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.appLabel, fontWeight = FontWeight.SemiBold)
                        Text("${r.tier.emoji} ${choiceLabel(r.tier)} · ${r.times}回連続", style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton(onClick = { vm.acceptRule(r) }) { Text("ルール化") }
                }
            }
        }

        if (fixed.isNotEmpty()) Section("アプリごとの固定ルール") {
            fixed.forEach { p ->
                val mode = AppMode.fromId(p.mode) ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.label, Modifier.weight(1f))
                    Text(appRuleLabel(mode), fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { vm.setMode(p.packageName, p.label, AppMode.AUTO) }) { Text("削除") }
                }
            }
        }

        Section("データの引き継ぎ") { BackupChoices(vm) }

        Section("詳細設定") {
            TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "詳細設定を閉じる" else "詳細設定を開く") }
            if (advanced) AdvancedSettings(vm, s)
        }

        Text(
            "すべてのデータはこの端末内にのみ保存され、OS バックアップから除外されます。クラウド AI 利用時は対象通知のタイトル・本文が AI プロバイダへ送信されます（通話・アラーム・進行中通知は端末内保護）。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One group with its 🤖 / ⭐ / 🕓 / 🗑️ choice. Protected groups only offer 🤖 and ⭐. */
@Composable
private fun GroupRow(c: Category, count: Int, choice: GroupChoice, onPick: (GroupChoice) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${c.emoji}  ${c.jaLabel()}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(if (c.protected) "🔒 非表示にしない" else "2週間で ${count}件", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val options = GroupChoice.entries.filter { CategoryChoices.allowed(c, it) }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, o ->
                SegmentedButton(
                    selected = choice == o, onClick = { onPick(o) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size), icon = {},
                ) { Text(groupChoiceLabel(o), style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            }
        }
    }
}

private fun groupChoiceLabel(o: GroupChoice) = o.jaLabel()

private fun appRuleLabel(mode: AppMode) = when (mode) {
    AppMode.ALWAYS_KEEP -> "${Tier.IMPORTANT.emoji} 重要"
    AppMode.BUNDLE -> "${Tier.LATER.emoji} あとで"
    AppMode.SILENCE, AppMode.BLOCK -> "${Tier.JUNK.emoji} 不要"
    AppMode.AUTO, AppMode.UNMANAGED -> mode.jaLabel()
}

private fun choiceLabel(tier: Tier) = tier.jaLabel()

/** "When it says ___ → Important / Later / Junk", one tap to add. */
/** Names for @mentions, and the chats the user gave a choice to (set from a message card on Home). */
@Composable
private fun ChatChoices(vm: MainViewModel, s: AppSettings) {
    var names by remember(s.myNames) { mutableStateOf(s.myNames) }
    OutlinedTextField(
        names, { names = it }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("メンション時に検出するあなたの名前") }, placeholder = { Text("例: 岩永, 山田太郎") },
        supportingText = { Text("「メンション時のみ」設定のチャットで使います。複数ある場合はカンマ区切りで入力してください。") },
        trailingIcon = { if (names != s.myNames) TextButton(onClick = { vm.updateSettings { it.copy(myNames = names) } }) { Text("保存") } },
    )
    val chats = ChatRules.rows(s.chatRules)
    if (chats.isEmpty()) {
        Text(
            "ヒント：ホーム画面でチャット通知を開くと「常に上部」「メンション時のみ」「ミュート」を設定できます。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    chats.forEach { c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("💬 ${c.chat}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("→ ${c.mode.jaLabel()}", fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { vm.updateSettings { it.copy(chatRules = ChatRules.format(chats - c)) } }) { Text("削除") }
        }
    }
}

@Composable
private fun AddChoice(onAdd: (KeywordRule) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            text, { text = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("通知に次の文字を含む場合…") }, placeholder = { Text("例: タイムセール, 配達予定, ご請求") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Action.KEEP to Tier.IMPORTANT, Action.BUNDLE to Tier.LATER, Action.BLOCK to Tier.JUNK).forEach { (action, tier) ->
                FilledTonalButton(
                    onClick = { onAdd(KeywordRule(text.trim().lowercase(), action)); text = "" },
                    enabled = text.isNotBlank(),
                ) { Text("${tier.emoji} ${choiceLabel(tier)}") }
            }
        }
    }
}

@Composable
private fun AdvancedSettings(vm: MainViewModel, s: AppSettings) {
    val connection by vm.connection.collectAsState()
    var draft by remember { mutableStateOf(s) }
    LaunchedEffect(s) { draft = s }
    var showKey by remember { mutableStateOf(false) }
    val resolved = ProviderDetector.resolve(draft.provider, draft.apiKey, draft.baseUrl, draft.model, BuildConfig.ENV_API_KEY_NAME)

    SwitchRow("NotiSift で通知欄を整理して置き換える", "重要な通知だけを NotiSift のスタックに再表示し、それ以外で通知欄が散らからないようにします", s.replaceShade) { on -> vm.updateSettings { it.copy(replaceShade = on) } }
    SwitchRow("重要な通知のみ上部に残す（受信箱モード）", "AI が重要と判断できなかった通知はすべて「あとで」に待機させます", s.inboxMode) { on -> vm.updateSettings { it.copy(inboxMode = on) } }
    SwitchRow("待機グループを通知欄に表示", "静かなまとめ行（セール・23件、ニュース・12件…）を通知欄に表示します", s.digest) { on -> vm.updateSettings { it.copy(digest = on) } }
    SwitchRow("新規アプリを自動で整理する", "未設定のアプリも1通ずつ自動判定の対象にします", s.manageUnlistedApps) { on -> vm.updateSettings { it.copy(manageUnlistedApps = on) } }
    SwitchRow(stringResource(R.string.settings_compact_home), stringResource(R.string.settings_compact_home_sub), s.compactHome) { on -> vm.updateSettings { it.copy(compactHome = on) } }
    HomeStatsLine(vm)

    HorizontalDivider()
    Text("AI 設定", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    SwitchRow("AI を使用する", "オフにすると端末内ルールのみで判定します", draft.aiEnabled) { draft = draft.copy(aiEnabled = it) }
    OutlinedTextField(draft.rules, { draft = draft.copy(rules = it) }, Modifier.fillMaxWidth().heightIn(min = 96.dp), label = { Text("AI への仕分け方針プロンプト") })
    ProviderPicker(draft.provider, resolved.kind) { id ->
        val kind = ProviderKind.fromId(id)
        draft = draft.copy(provider = id, baseUrl = if (kind != null) "" else draft.baseUrl, model = if (kind != null) "" else draft.model)
    }
    // No key yet: say how to get one right where it goes.
    if (draft.apiKey.isBlank() && resolved.kind.needsKey) AiKeySteps(vm) { key -> draft = draft.copy(apiKey = key, provider = "", baseUrl = "", model = "") }
    OutlinedTextField(
        draft.apiKey, { draft = draft.copy(apiKey = it.trim()) }, Modifier.fillMaxWidth(), label = { Text("API キー") }, singleLine = true,
        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "隠す" else "表示") } },
        supportingText = { if (BuildConfig.ENV_API_KEY.isNotBlank()) Text(".env の ${BuildConfig.ENV_API_KEY_NAME} から初期設定されています") },
    )
    OutlinedTextField(
        draft.baseUrl, { draft = draft.copy(baseUrl = it.trim()) }, Modifier.fillMaxWidth(), label = { Text("ベース URL") }, singleLine = true,
        placeholder = { Text(resolved.kind.defaultBaseUrl.ifBlank { "https://your-server/v1" }) },
        supportingText = { Text("http:// はローカル IP（例：http://192.168.0.10:11434/v1）のみ許可されます") },
    )
    ModelField(draft.model, resolved.kind.defaultModel, connection.models.ifEmpty { resolved.kind.suggestedModels }, onChange = { draft = draft.copy(model = it) }, onRefresh = { vm.fetchModels(draft) })
    Text("使用中: ${resolved.kind.label} · ${draft.model.ifBlank { resolved.model.ifBlank { "自動選択" } }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        "判定の厳格さ：AIの確信度が ${(draft.threshold * 100).toInt()}% 以上で「不要」、" +
            "${((draft.threshold - DecisionEngine.BUNDLE_MARGIN) * 100).toInt()}% 以上で「重要」として残します。",
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(draft.threshold.toFloat(), { draft = draft.copy(threshold = it.toDouble()) }, valueRange = AppSettings.THRESHOLD_RANGE.start.toFloat()..AppSettings.THRESHOLD_RANGE.endInclusive.toFloat(), steps = 8)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = {
            vm.updateSettings { it.copy(rules = draft.rules, threshold = draft.threshold, aiEnabled = draft.aiEnabled) }
            vm.testConnection(draft)
        }, enabled = !connection.testing) { Text("保存してテスト") }
        if (connection.testing) CircularProgressIndicator(Modifier.padding(4.dp))
    }
    connection.result?.let {
        Text(it, color = if (connection.ok == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }

    HorizontalDivider()
    Text("履歴の保持期間：${s.retentionDays} 日間", style = MaterialTheme.typography.bodyMedium)
    Text(
        "NotiSift が移動した通知はこの日数だけアプリ内に保存され、その後削除されます。通知欄の表示行は1日で消えます。",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Slider(s.retentionDays.toFloat(), { d -> vm.updateSettings { it.copy(retentionDays = d.toInt()) } }, valueRange = AppSettings.RETENTION_DAYS.first.toFloat()..AppSettings.RETENTION_DAYS.last.toFloat())
    OutlinedButton(onClick = { vm.forgetLearned() }) { Text("学習済みキャッシュをリセット") }
    OutlinedButton(onClick = { vm.deleteHistory() }) { Text("通知履歴をすべて削除") }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/** When waiting rows show up in the drawer: as they arrive, or only at set hours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LaterTimes(current: String, onChange: (String) -> Unit) {
    Text("🕓 「あとで」を通知欄にまとめる時刻", style = MaterialTheme.typography.bodyLarge)
    Text("アプリ内の「あとで」タブには常にすべて表示されます。ここでは通知欄に出すタイミングのみ設定します。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LaterSchedule.PRESETS.forEach { (value, label) ->
            FilterChip(selected = current == value, onClick = { onChange(value) }, label = { Text(laterPresetJaLabel(value, label)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiDigestControls(vm: MainViewModel, s: AppSettings) {
    val digestStatus by vm.digestStatus.collectAsState()
    val quietOn = s.digestQuietStartHour != s.digestQuietEndHour
    Text("✨ AI 日本語ダイジェスト", style = MaterialTheme.typography.bodyLarge)
    Text(
        "未読の Later 通知が一定件数以上溜まると、指定間隔で日本語の要約通知を配信します。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DigestSchedule.INTERVAL_PRESETS.forEach { (hours, label) ->
            FilterChip(
                selected = s.digestIntervalHours == hours,
                onClick = { vm.updateSettings { it.copy(digestIntervalHours = hours) } },
                label = { Text(label) },
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DigestSchedule.MIN_COUNT_PRESETS.forEach { minCount ->
            FilterChip(
                selected = s.digestMinCount == minCount,
                onClick = { vm.updateSettings { it.copy(digestMinCount = minCount) } },
                label = { Text("最小 ${minCount}件") },
            )
        }
    }
    SwitchRow(
        "夜間おやすみ時間帯（23:00〜07:00）",
        if (quietOn) "深夜帯はダイジェスト配信を翌朝7時まで待機します" else "24時間いつでも間隔ごとに配信します",
        quietOn,
    ) { on ->
        vm.updateSettings {
            if (on) it.copy(digestQuietStartHour = 23, digestQuietEndHour = 7)
            else it.copy(digestQuietStartHour = 0, digestQuietEndHour = 0)
        }
    }
    FilledTonalButton(onClick = { vm.runDigestNow() }) {
        Text("✨ 今すぐ日本語ダイジェストを作成")
    }
    digestStatus?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** How each Home layout is doing on this phone, so a switch back is an informed one. Nothing here is sent anywhere. */
@Composable
private fun HomeStatsLine(vm: MainViewModel) {
    val stats by vm.homeStats.collectAsState()
    val compact = stats[HomeVariant.COMPACT] ?: HomeStats()
    val classic = stats[HomeVariant.CLASSIC] ?: HomeStats()
    Text(
        stringResource(
            R.string.settings_home_stats,
            pluralStringResource(R.plurals.home_visits, compact.visits, compact.visits), compact.actedPercent,
            pluralStringResource(R.plurals.home_visits, classic.visits, classic.visits), classic.actedPercent,
        ),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The phone's own AI: on by default where the phone has it; elsewhere it says so and nothing changes. */
@Composable
private fun OnPhoneAiRow(vm: MainViewModel, on: Boolean) {
    val status by vm.onPhoneAi.collectAsState()
    val learned by vm.learnedOnPhone.collectAsState()
    val subtitle = when {
        !on -> "オフ：要約や判定は設定した AI キーまたは端末内ルールを使用します"
        status == NanoStatus.READY -> "準備完了：アプリを開いている間、端末内 AI がグループ要約と学習を行います。" +
            if (learned > 0) "これまで ${learned} 種類の通知を学習しました" else ""
        status == NanoStatus.DOWNLOADING -> "端末内 AI をダウンロード中です（Wi-Fi と充電を推奨）"
        status == NanoStatus.CHECKING -> "対応状況を確認中…"
        else -> "この端末は未対応です。設定した AI キーまたは端末内ルールを使用します"
    }
    SwitchRow("端末内 AI (Gemini Nano)", subtitle, on) { v -> vm.setOnPhoneAi(v) }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row flips the switch, so the label is a 48dp target too and TalkBack reads it as one switch.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun ProviderPicker(selected: String, detected: ProviderKind, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(ProviderKind.fromId(selected)?.label ?: "自動判定 (${detected.label})")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("キー / URL から自動判定") }, onClick = { open = false; onPick("") })
            ProviderKind.entries.forEach { k -> DropdownMenuItem(text = { Text(k.label) }, onClick = { open = false; onPick(k.id) }) }
        }
    }
}

@Composable
private fun ModelField(value: String, default: String, options: List<String>, onChange: (String) -> Unit, onRefresh: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        OutlinedTextField(
            value, onChange, Modifier.fillMaxWidth(), label = { Text("モデル") }, singleLine = true,
            placeholder = { Text(default.ifBlank { "軽量モデルを自動選択" }) },
            trailingIcon = { TextButton(onClick = { open = true }) { Text("一覧") } },
        )
        Box {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("↻ プロバイダから取得") }, onClick = { open = false; onRefresh() })
                options.take(60).forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { open = false; onChange(m) }) }
            }
        }
    }
}

/** Export and import of what NotiSift learned, through Android's file picker (Drive, Downloads, USB…). */
@Composable
private fun BackupChoices(vm: MainViewModel) {
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::exportBackup) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importBackup) }
    Text(
        "アプリごとの方針、修正履歴、キーワード・チャットルール、グループ設定をファイルに書き出して別の端末へ移行できます。" +
            "API キーと通知履歴はエクスポートに含まれません。",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { save.launch("notisift-backup-${java.time.LocalDate.now()}.json") }) { Text("エクスポート") }
        OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("インポート") }
    }
}
