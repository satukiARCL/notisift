package io.github.notisift.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.notisift.R
import io.github.notisift.data.Entry
import io.github.notisift.data.HomeVariant
import io.github.notisift.engine.BusyChat
import io.github.notisift.engine.Category
import io.github.notisift.engine.ChatMode
import io.github.notisift.engine.Tier

/** Clear all on more than this many asks first: Undo is easy to miss, and Cleared is a tab away. */
private const val CONFIRM_CLEAR_OVER = 50

/**
 * Home: everything NotiSift moved out of the shade, and nothing that is still in it. Each notification
 * lives in exactly one place, so important ones are not listed here again. Cleared ones wait in Cleared.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, modifier: Modifier, tier: String, onTier: (String) -> Unit, selectedCategory: String?, onCategory: (String?) -> Unit, onAddAiKey: () -> Unit,
    searchOpen: Boolean, onSearchOpen: (Boolean) -> Unit, scrollToTop: Int,
) {
    LaunchedEffect(tier) { vm.showHome(tier) }
    val view by vm.home.collectAsState()
    val entries by vm.homeEntries.collectAsState()
    val counts by vm.openCounts.collectAsState()
    val clearedCount by vm.clearedCount.collectAsState()
    val shown = view.tier
    val groups = remember(entries, shown) { if (shown == null) emptyMap() else entries.groupBy { Category.fromId(it.category) }.toSortedMap(compareBy { it.ordinal }) }
    val selected = selectedCategory?.let(Category::fromId)?.takeIf { it in groups }
    val visible = remember(entries, groups, selected) { if (selected != null) groups.getValue(selected) else entries }
    val settings by vm.settings.collectAsState()
    val byDay = settings?.groupByDay == true
    val compact = settings?.compactHome ?: true
    val stats by vm.homeStats.collectAsState()
    val variant = HomeVariant.of(compact)
    // The swipe hint teaches once: compact Home drops it after a visit where something was done. Decided when Home
    // opens, so it never vanishes under the user's finger mid-visit.
    var hintSeen by rememberSaveable(variant) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(stats.isNotEmpty(), variant) { if (hintSeen == null && stats.isNotEmpty()) hintSeen = (stats[variant]?.acted ?: 0) > 0 }
    val showHint = !compact || hintSeen == false
    val activity = LocalActivity.current
    LifecycleResumeEffect(Unit) {
        vm.homeVisit()
        onPauseOrDispose { if (activity?.isChangingConfigurations != true) vm.homeLeave() }
    }
    val busy by vm.busyChats.collectAsState()
    var busyDismissed by rememberSaveable { mutableStateOf(false) }
    val quieted by vm.quietedGroups.collectAsState()
    var quietedSeen by rememberSaveable { mutableStateOf(false) }
    val ignored by vm.ignoredGroups.collectAsState()
    val movedUp by vm.movedUp.collectAsState()
    var confirmClear by remember { mutableStateOf<Tier?>(null) }
    var confirmRestore by remember { mutableStateOf<List<Entry>?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTop) { if (scrollToTop > 0) listState.animateScrollToItem(0) }
    // The search field sits at the top of the list, so bring it into view when search opens.
    LaunchedEffect(searchOpen) { if (searchOpen) listState.scrollToItem(0) }
    val policies by vm.policies.collectAsState()
    // Offered once the apps are set up, never during the first-run steps, and gone for good after "Not now".
    val offerAi = settings?.let { !it.aiTipDismissed && !it.stopped && it.aiEnabled } == true && policies.isNotEmpty() && vm.cloudProvider() == null
    val nothingYet = counts.values.sum() == 0 && clearedCount == 0 && !view.searching
    val sections = remember(visible, view, byDay) { homeSections(visible, view, byDay) }
    val wide = isWide()
    val tierTotal = shown?.let { counts[it] } ?: 0
    val endSearch = { vm.searchHome(""); onSearchOpen(false) }
    val onRestore: (List<Entry>) -> Unit = { list -> if (list.size > CONFIRM_CLEAR_OVER) confirmRestore = list else vm.restore(list) }

    val header: LazyListScope.() -> Unit = {
        item(key = "status") { Box(Modifier.tourTarget("status")) { StatusCard(vm, compact) } }
        if (settings?.stopped == false && !view.searching) item(key = "ask") { AskCard(vm) }
        if (movedUp.isNotEmpty()) item(key = "moved-up") {
            MovedUpCard(movedUp, onUndo = { vm.moveBackDown(movedUp) }, onOk = { vm.dismissMovedUp(movedUp) })
        }
        // Tiers scroll on their own row so big counts and large text never squeeze them; Clear all sits below.
        // Compact Home pins them, so switching tiers never means scrolling back up.
        val tierBar: @Composable () -> Unit = {
            TierBar(
                selected = shown.takeIf { !view.searching }, cleared = view.cleared, counts = counts, clearedCount = clearedCount, pinned = compact,
                onTier = { endSearch(); onTier(it) }, modifier = Modifier.padding(top = if (compact) 0.dp else 4.dp).tourTarget("tiers"),
            )
        }
        if (compact) stickyHeader(key = "tiers") { tierBar() } else item(key = "tiers") { tierBar() }
        if (searchOpen) item(key = "search") {
            // Opening search means typing next, so the field takes focus and the keyboard comes up.
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                view.search, vm::searchHome, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                label = { Text("アプリ名・送信者・本文で検索") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
            )
        }
        if (nothingYet && settings?.stopped == false) item(key = "sample") { SampleInbox() }
        if (offerAi) item(key = "ai") {
            val notNow = { vm.updateSettings { it.copy(aiTipDismissed = true) } }
            if (compact) AiKeyBanner(onAddKey = onAddAiKey, onNotNow = notNow) else AiKeyCard(onAddKey = onAddAiKey, onNotNow = notNow)
        }
        if (quieted.isNotEmpty() && !quietedSeen) item(key = "quieted") {
            QuietedGroupsCard(quieted, onKeep = { vm.keepGroupsOnTop(quieted) }, onOk = { quietedSeen = true })
        }
        if (ignored.isNotEmpty()) item(key = "ignored") {
            IgnoredGroupsCard(ignored, onMentions = { vm.setChatModes(ignored, ChatMode.MENTIONS) }, onNotNow = { vm.skipIgnored(ignored) })
        }
        if (busy.isNotEmpty() && !busyDismissed) item(key = "busy") { BusyChatsCard(busy, onMentions = { vm.setChatModes(busy, ChatMode.MENTIONS) }, onLater = { busyDismissed = true }) }
        if (shown != null && entries.isNotEmpty()) item(key = "clear-all") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Compact: one "By day" switch-chip instead of a two-chip choice.
                if (compact) {
                    FilterChip(selected = byDay, onClick = { vm.setGroupByDay(!byDay) }, label = { Text(stringResource(R.string.home_by_day)) })
                } else {
                    FilterChip(selected = !byDay, onClick = { vm.setGroupByDay(false) }, label = { Text("グループ別") })
                    FilterChip(selected = byDay, onClick = { vm.setGroupByDay(true) }, label = { Text("日付別") })
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { if (tierTotal > CONFIRM_CLEAR_OVER) confirmClear = shown else vm.clearAll(shown) }) { Text("すべて削除 (${tierTotal}件)") }
            }
        }
        if (entries.isEmpty() && !nothingYet) item(key = "empty") {
            Text(emptyText(view, settings?.retentionDays ?: 14), Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!wide && groups.size > 1) item(key = "cats") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = selected == null, onClick = { onCategory(null) }, label = { Text("すべて") }) }
                items(groups.keys.toList()) { c ->
                    FilterChip(selected = selected == c, onClick = { onCategory(c.id) }, label = { Text("${c.emoji()} ${c.jaLabel()} ${groups.getValue(c).size}") })
                }
            }
        }
    }
    val footer: LazyListScope.() -> Unit = {
        // The query hit its limit, so there may be more: load the next page instead of hiding it.
        if (entries.size >= view.limit) item(key = "more") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("最新 ${entries.size} 件を表示中", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = vm::showMore) { Text("もっと見る") }
            }
        }
    }

    confirmClear?.let { t ->
        AlertDialog(
            onDismissRequest = { confirmClear = null },
            title = { Text("「${t.jaLabel()}」の ${counts[t] ?: 0} 件をすべて削除しますか？") },
            text = { Text("「削除済み」タブに移動し、${settings?.retentionDays ?: 14} 日間はいつでも復元できます。") },
            confirmButton = { TextButton(onClick = { vm.clearAll(t); confirmClear = null }) { Text("すべて削除") } },
            dismissButton = { TextButton(onClick = { confirmClear = null }) { Text("キャンセル") } },
        )
    }

    confirmRestore?.let { list ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("${list.size} 件の通知を復元しますか？") },
            text = { Text("ホームに戻り、「重要」の通知は通知欄の上部にも再表示されます。") },
            confirmButton = { TextButton(onClick = { vm.restore(list); confirmRestore = null }) { Text("復元") } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("キャンセル") } },
        )
    }

    if (wide && groups.isNotEmpty()) {
        Row(modifier) {
            LazyColumn(Modifier.width(280.dp).fillMaxHeight()) {
                item { CategoryRow(null, entries.size, selected == null) { onCategory(null) } }
                items(groups.keys.toList()) { c -> CategoryRow(c, groups.getValue(c).size, selected == c) { onCategory(c.id) } }
            }
            EntryList(vm, sections, view.cleared, showHint, Modifier.weight(1f), listState, onRestore, header, footer)
        }
    } else {
        EntryList(vm, sections, view.cleared, showHint, modifier, listState, onRestore, header, footer)
    }
}

private fun emptyText(view: HomeView, retentionDays: Int): String = when {
    view.searching -> "「${view.search.trim()}」に一致する通知はありません。"
    view.cleared -> "削除済みの通知はありません。削除またはスワイプした通知は、ここから $retentionDays 日間復元できます。"
    view.tier == Tier.IMPORTANT -> "現在「重要」な通知はありません。チャットや認証コード、大切な連絡は通知欄の上部に残ります。"
    view.tier == Tier.JUNK -> "「不要」な通知はありません。繰り返しの広告やスパムは通知欄の代わりにここに格納されます。"
    else -> "すべて確認済みです。プロモーション・ニュース・更新通知などは通知欄の代わりにここで静かに待機します。"
}

/** A titled run of entries on Home: one group, one calendar day, one tier of search results, or one day of clearing. */
private data class Section(val key: String, val title: String, val entries: List<Entry>, val byGroup: Boolean)

private fun homeSections(visible: List<Entry>, view: HomeView, byDay: Boolean): List<Section> {
    val now = System.currentTimeMillis()
    return when {
        view.searching -> visible.groupBy { Tier.of(it.action) }.toSortedMap(compareBy { it.ordinal })
            .map { (t, list) -> Section("s-${t.id}", "${t.emoji}  ${t.jaLabel()}", list, byGroup = false) }
        view.cleared -> {
            // Cleared before 0.1.2 recorded when: those have no clearing day, so they share one last section.
            val (dated, undated) = visible.partition { it.dismissedAt > 0 }
            byDay(dated, Entry::dismissedAt, now)
                .map { Section("c-${it.day}", "削除済み: ${it.title}", it.items, byGroup = false) } +
                listOfNotNull(undated.takeIf { it.isNotEmpty() }?.let { Section("c-earlier", "それ以前の削除済み", it, byGroup = false) })
        }
        byDay -> byDay(visible, Entry::postedAt, now).map { Section("d-${it.day}", it.title, it.items, byGroup = true) }
        else -> visible.groupBy { Category.fromId(it.category) }.toSortedMap(compareBy { it.ordinal })
            .map { (c, list) -> Section("h-${c.id}", "${c.emoji()}  ${c.jaLabel()}", list, byGroup = false) }
    }
}

@Composable
private fun CategoryRow(category: Category?, count: Int, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(category?.let { "${it.emoji()}  ${it.jaLabel()}" } ?: "すべて") },
        trailingContent = { Text("$count") },
        colors = ListItemDefaults.colors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun EntryList(
    vm: MainViewModel, sections: List<Section>, cleared: Boolean, showHint: Boolean, modifier: Modifier, listState: LazyListState,
    onRestore: (List<Entry>) -> Unit, header: LazyListScope.() -> Unit, footer: LazyListScope.() -> Unit,
) {
    // Tap a header to fold it away, like a stack in the drawer.
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    var opened by remember { mutableStateOf(emptySet<String>()) }
    LazyColumn(modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        header()
        if (sections.isNotEmpty() && (showHint || cleared)) item(key = "hint") {
            Text(
                if (cleared) "右へスワイプまたは「復元」で元に戻せます" else "右へスワイプで重要に表示 · 左へスワイプで完了",
                Modifier.tourTarget("swipe"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        sections.forEach { section ->
            val list = section.entries
            val folded = section.key in collapsed
            item(key = section.key) {
                SectionHeader("${section.title} · ${list.size}件", folded, onToggle = { collapsed = if (folded) collapsed - section.key else collapsed + section.key }) {
                    if (cleared) TextButton(onClick = { onRestore(list) }) { Text("復元") }
                    else TextButton(onClick = { vm.clearTier(list) }) { Text("クリア") }
                }
            }
            if (folded) return@forEach
            if (!section.byGroup) {
                items(list, key = { it.id }) { e -> SwipeableEntry(vm, e, cleared, clockTime = false) }
                return@forEach
            }
            // By day, each day opens into its groups first, like the drawer's day row; tap a group to see its notifications.
            biggestFirst(list) { Category.fromId(it.category) }.forEach { (category, items) ->
                val sub = "${section.key}/${category.id}"
                val open = sub in opened
                item(key = sub) {
                    DayGroupRow(category, items, open, onToggle = { opened = if (open) opened - sub else opened + sub }, onClear = { vm.clearTier(items) })
                }
                if (open) items(items, key = { it.id }) { e -> SwipeableEntry(vm, e, cleared = false, clockTime = true) }
            }
        }
        footer()
    }
}

/** A foldable header that tells TalkBack whether it's open and what a tap does. */
@Composable
private fun SectionHeader(title: String, folded: Boolean, onToggle: () -> Unit, action: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = if (folded) "展開" else "折りたたむ", onClick = onToggle)
            .semantics { stateDescription = if (folded) "折りたたみ済み" else "展開中" }
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (folded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess, null)
        Text(title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        action()
    }
}

/** One group inside a day: "📰 News, weather & sports · 54 · inshorts, Google News +2". Closed until tapped. */
@Composable
private fun DayGroupRow(category: Category, items: List<Entry>, open: Boolean, onToggle: () -> Unit, onClear: () -> Unit) {
    val apps = items.map { it.appLabel }.distinct()
    Card(
        Modifier.fillMaxWidth().padding(start = 12.dp)
            .clickable(onClickLabel = if (open) "折りたたむ" else "展開", onClick = onToggle)
            .semantics { stateDescription = if (open) "展開中" else "折りたたみ済み" },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 10.dp)) {
                Text("${category.emoji()}  ${category.jaLabel()} · ${items.size}件", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(apps.take(3).joinToString(", ") + if (apps.size > 3) " 他${apps.size - 3}件" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onClear) { Text("クリア") }
        }
    }
}

/** Offers, never applies: busy group chats that flooded the top today, with one tap to quiet them all. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusyChatsCard(busy: List<BusyChat>, onMentions: () -> Unit, onLater: () -> Unit) {
    val total = busy.sumOf { it.count }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("💬 通知が多いグループチャット", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "${if (busy.size == 1) "このグループ" else "これら ${busy.size} 件のグループ"}から今日 $total 件のメッセージが届きました。" +
                    "自分へのメンションや返信だけ上部に表示し、残りは「あとで」にまとめますか？",
                style = MaterialTheme.typography.bodyMedium,
            )
            busy.take(4).forEach { Text("· ${it.chat} (${it.appLabel}) · ${it.count}件", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (busy.size > 4) Text("· 他 ${busy.size - 4} 件", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = onMentions) { Text("メンション時のみ") }
                TextButton(onClick = onLater) { Text("あとで") }
            }
        }
    }
}

/** Says what Smart group chats did today, so nothing disappears silently, with one tap to undo it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuietedGroupsCard(groups: List<BusyChat>, onKeep: () -> Unit, onOk: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🤫 ${groups.size} 件のグループチャットを静かに整理しました", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "宣伝投稿や転送、通知が多いチャットを「あとで」に移動しました。あなた宛てのメンションは引き続き上部に表示されます（設定 → あなたのルール で名前を登録できます）。1対1のチャットは静かにしません。",
                style = MaterialTheme.typography.bodyMedium,
            )
            ChatList(groups)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onKeep) { Text("常に上部に残す") }
                androidx.compose.material3.Button(onClick = onOk) { Text("OK") }
            }
        }
    }
}

/** Learned from what you do: groups with lots of messages this week and none of them opened. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IgnoredGroupsCard(groups: List<BusyChat>, onMentions: () -> Unit, onNotNow: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🧠 ほとんど開かれていないグループ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "${if (groups.size == 1) "このグループ" else "これら ${groups.size} 件のグループ"}は今週多くの通知が届いていますが一度も開かれていません。" +
                    "メンションされた時だけ上部に表示しますか？",
                style = MaterialTheme.typography.bodyMedium,
            )
            ChatList(groups)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = onMentions) { Text("メンション時のみ") }
                TextButton(onClick = onNotNow) { Text("あとで") }
            }
        }
    }
}

@Composable
private fun ChatList(groups: List<BusyChat>) {
    groups.take(4).forEach { Text("· ${it.chat} (${it.appLabel}) · ${it.count}件", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    if (groups.size > 4) Text("· 他 ${groups.size - 4} 件", style = MaterialTheme.typography.bodySmall)
}
