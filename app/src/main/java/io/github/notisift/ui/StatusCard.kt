package io.github.notisift.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.notisift.R

/**
 * The one thing the user needs to know: is my shade being cleaned, and what do I do if not. [compact] shrinks the
 * all-is-well state to one line; every state that needs the user keeps the full card.
 */
@Composable
fun StatusCard(vm: MainViewModel, compact: Boolean = false) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val connected by vm.listenerConnected.collectAsState()
    val removed by vm.todayRemoved.collectAsState()
    val inShade by vm.shadeCount.collectAsState()
    val policies by vm.policies.collectAsState()
    val scan by vm.scan.collectAsState()
    var access by remember { mutableStateOf(vm.hasAccess()) }
    var healthy by remember { mutableStateOf(vm.drawerHealthy()) }
    var skippedSetup by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { access = vm.hasAccess(); healthy = vm.drawerHealthy(); vm.refreshShadeCount(); onPauseOrDispose { } }
    val s = settings ?: return

    // Posting rows is only needed once sorting starts, so the permission is asked for then, not at first launch.
    val askPost = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.setActive(true) }
    val turnOn: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askPost.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.setActive(true)
        }
    }
    val where = vm.cloudProvider()?.let { "$it で判定中" } ?: "端末内ルールで判定中（AIキーは設定から追加できます）"

    when {
        !access || !connected -> Status(
            Icons.Outlined.Warning, if (!access) "ステップ 1/3 · 通知アクセスを許可" else "あと少しで完了です",
            if (!access) "通知欄を整理するため、NotiSift に通知へのアクセスを許可してください。移動した通知もすべてアプリ内に残ります。"
            else "Android がまだ NotiSift を起動していません。設定リストで一度オフにしてから再度オンにしてください。",
            MaterialTheme.colorScheme.errorContainer,
        ) {
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
                Text("アクセスを許可")
            }
        }
        s.stopped -> Status(
            Icons.Outlined.PauseCircle, "一時停止中",
            "NotiSift は現在通知の読み取り・整理を停止しています。データは外部へ送信されません。",
            MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Button(onClick = { vm.setStopped(false) }) { Text("整理を再開") }
        }
        // First run: nothing scanned yet. One tap gets every app a sensible choice before anything moves.
        s.observe && policies.isEmpty() && !skippedSetup -> Status(
            Icons.Outlined.AutoAwesome, "ステップ 2/3 · アプリ設定",
            if (scan.running) scan.message ?: "インストール済みアプリを確認中…"
            else "端末内のアプリを確認し、それぞれに適した初期方針を設定します。あとから「アプリ」タブでいつでも変更できます。",
            MaterialTheme.colorScheme.tertiaryContainer,
        ) {
            if (scan.running) {
                LinearProgressIndicator(
                    progress = { if (scan.total > 0) scan.done.toFloat() / scan.total else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Button(onClick = { vm.setupApps() }) { Text("アプリを自動設定") }
                TextButton(onClick = { skippedSetup = true }) { Text("スキップ") }
            }
        }
        s.observe -> Status(
            Icons.Outlined.PauseCircle, "ステップ 3/3 · プレビュー",
            "まだ実際の通知は動かしません。下の仕分け結果を確認し、問題なければ整理を開始してください（$where）。",
            MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Button(onClick = turnOn) { Text("整理を開始") }
            TextButton(onClick = { vm.setStopped(true) }) { Text("一時停止") }
        }
        !healthy -> Status(
            Icons.Outlined.Warning, "通知設定の確認が必要",
            "Android 側で NotiSift 自身の通知がオフになっているため、移動した通知が通知欄に表示されません。通知をオンにしてください。",
            MaterialTheme.colorScheme.errorContainer,
        ) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Android 設定で修正") }
            TextButton(onClick = { vm.setActive(false) }) { Text("プレビューのみ") }
        }
        compact -> CompactStatus(
            onTop = inShade, movedToday = removed,
            where = vm.cloudProvider()?.let { stringResource(R.string.home_status_where_ai, it) } ?: stringResource(R.string.home_status_where_rules),
            onClean = { vm.cleanNow() },
            more = listOf(stringResource(R.string.home_preview_only) to { vm.setActive(false) }, stringResource(R.string.home_turn_off) to { vm.setStopped(true) }),
        )
        else -> Status(
            Icons.Outlined.CheckCircle, "整理中",
            "⭐ 重要 $inShade 件 · 本日 $removed 件を移動済み · $where",
            MaterialTheme.colorScheme.primaryContainer,
        ) {
            FilledTonalButton(onClick = { vm.cleanNow() }) { Text("今すぐ再整理") }
            // One everyday action; pausing is rarer, so it waits behind ⋯ (the Quick Settings tile does it too).
            MoreMenu(listOf("プレビューのみ" to { vm.setActive(false) }, "一時停止" to { vm.setStopped(true) }))
        }
    }
}

@Composable
private fun Status(icon: ImageVector, title: String, body: String, color: androidx.compose.ui.graphics.Color, actions: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            // Wraps onto a second line in narrow panes (the Fold's two-pane Home) instead of squeezing buttons.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { actions() }
        }
    }
}

@Composable
internal fun MoreMenu(items: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.home_more_choices)) }
    DropdownMenu(open, onDismissRequest = { open = false }) {
        items.forEach { (label, action) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() }) }
    }
}
