package com.local.dsapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.dsapp.ui.ChatScreen
import com.local.dsapp.ui.ChatViewModel
import com.local.dsapp.ui.DsIcon
import com.local.dsapp.ui.DsTheme
import com.local.dsapp.ui.DsType
import com.local.dsapp.ui.HistoryDrawer
import com.local.dsapp.ui.IconKind
import com.local.dsapp.ui.LocalDsColors
import com.local.dsapp.ui.SettingsScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val vm: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DsTheme(dark = isSystemInDarkTheme()) { Root(vm) }
        }
        handleJump(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleJump(intent)
    }

    /** 从收藏夹跳过来：打开会话并定位到那条回答 */
    private fun handleJump(i: Intent?) {
        val sid = i?.getStringExtra("sessionId") ?: return
        val mid = i.getStringExtra("msgId")
        if (mid != null) vm.openSessionAt(sid, mid) else vm.openSession(sid)
        // 消费掉，避免旋转屏幕等场景重复触发
        i.removeExtra("sessionId")
        i.removeExtra("msgId")
    }
}

@Composable
private fun Root(vm: ChatViewModel) {
    val state by vm.state.collectAsState()
    val c = LocalDsColors.current
    val context = LocalContext.current

    val openUrl: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    BackHandler(enabled = state.drawerOpen || state.settingsOpen || state.editingId != null) {
        when {
            state.selecting -> vm.cancelSelecting()
            state.drawerOpen -> vm.openDrawer(false)
            state.settingsOpen -> vm.openSettings(false)
            state.editingId != null -> vm.cancelEdit()
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        if (state.settingsOpen) {
            SettingsScreen(
                state = state,
                onBack = { vm.openSettings(false) },
                onSaveKey = vm::saveApiKey,
                onVerify = { cb -> vm.verifyKey(cb) },
                onModel = vm::setModel,
                onAutoCollapse = vm::setAutoCollapse,
                onShowUsage = vm::setShowUsage,
                onVoice = vm::setVoice,
                onAutoCollapseLong = vm::setAutoCollapseLong,
                onScrollBarStyle = vm::setScrollBarStyle,
                onRatingMax = vm::setRatingMax,
                onRatingDefault = vm::setRatingDefault,
                onRefreshBalance = vm::refreshBalance,
                onExport = { vm.exportZip() },
                onImport = { uri -> vm.pickImport(uri) },
                onToast = { msg -> vm.toast(msg) }
            )
        } else {
            ChatScreen(
                state = state,
                onMenu = { vm.openDrawer(true) },
                onNewChat = vm::newChat,
                onInput = vm::setInput,
                onSend = vm::send,
                onStop = vm::stop,
                onToggleThinking = vm::toggleThinking,
                onToggleSearch = vm::toggleSearch,
                onRegenerate = { id -> vm.regenerate(id) },
                onEdit = { id -> vm.beginEdit(id) },
                onCancelEdit = { vm.cancelEdit() },
                onSwitchBranch = { id, delta -> vm.switchBranch(id, delta) },
                onToast = { msg -> vm.toast(msg) },
                onOpenUrl = openUrl,
                onDeleteRound = { id -> vm.deleteRound(id) },
                onDeleteRounds = { ids -> vm.deleteRounds(ids) },
                onEditReply = { id, text -> vm.editAssistantText(id, text) },
                onShareAttachment = { id, a -> vm.shareAttachmentTo(id, a) },
                onToggleFavorite = { id -> vm.toggleFavorite(id) },
                onSetRating = { id, stars -> vm.setRating(id, stars) },
                onJumpConsumed = { vm.consumeJump() },
                scrollBarStyle = state.scrollBarStyle,
                onToggleAttach = { vm.toggleAttach() },
                onRemoveAttachment = { id -> vm.removeAttachment(id) },
                onAddUri = { uri, name, mime, isImage -> vm.addAttachment(uri, name, mime, isImage) }
            )
        }

        HistoryDrawer(
            visible = state.drawerOpen,
            sessions = state.sessions,
            activeId = state.active?.id,
            selecting = state.selecting,
            selectedIds = state.selectedIds,
            onClose = { vm.openDrawer(false) },
            onOpen = vm::openSession,
            onDelete = vm::deleteSession,
            onRename = { id, title -> vm.renameSession(id, title) },
            onPin = { id -> vm.togglePin(id) },
            onStartSelecting = { id -> vm.startSelecting(id) },
            onToggleSelected = { id -> vm.toggleSelected(id) },
            onCancelSelecting = { vm.cancelSelecting() },
            onDeleteSelected = { vm.deleteSelected() },
            onPinSelected = { vm.pinSelected() },
            onNewChat = vm::newChat,
            onSettings = {
                vm.openDrawer(false)
                vm.openSettings(true)
            },
            onFavorites = {
                vm.openDrawer(false)
                context.startActivity(Intent(context, FavoritesActivity::class.java))
            }
        )

        // toast：保留最后一次的文案，否则淡出动画期间 toast 已置空，会闪出一个空气泡
        val toast = state.toast
        var lastToast by remember { mutableStateOf("") }
        LaunchedEffect(toast) {
            if (toast != null) lastToast = toast
        }
        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Text(
                lastToast,
                style = DsType.label.copy(color = c.bg, fontSize = 13.sp),
                modifier = Modifier
                    .padding(bottom = 120.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.text.copy(alpha = 0.9f))
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
        // 导入进度：模态弹窗，不可点掉（解析期间别让用户乱点）
        if (state.importing) {
            ImportProgressDialog(done = state.importDone, total = state.importTotal)
        } else if (state.importCandidates.isNotEmpty()) {
            ImportPickerDialog(
                candidates = state.importCandidates,
                selected = state.importSelected,
                onToggle = vm::toggleImportSelected,
                onSelectAll = vm::selectAllImport,
                onConfirm = vm::confirmImport,
                onCancel = vm::cancelImport
            )
        }

        LaunchedEffect(toast) {
            if (toast != null) {
                delay(1800)
                vm.clearToast()
            }
        }
    }
}

/**
 * 导入二级菜单：列出备份里的对话，勾选后只导入选中的那些。
 * 列表来自 chat_session_index.json，不解析会话本体，几十 MB 的包也能秒开。
 */
@Composable
private fun ImportPickerDialog(
    candidates: List<com.local.dsapp.data.Backup.Entry>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val c = LocalDsColors.current
    val all = selected.size == candidates.size
    val dateFmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.surface)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("选择要导入的对话", style = DsType.title.copy(color = c.text, fontSize = 16.5.sp))
                    Text(
                        "共 ${candidates.size} 个，已选 ${selected.size} 个",
                        style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp)
                    )
                }
                Text(
                    if (all) "全不选" else "全选",
                    style = DsType.body.copy(color = c.accent, fontSize = 14.sp),
                    modifier = Modifier
                        .clickable { onSelectAll(!all) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .height(1.dp)
                    .background(c.divider)
            )

            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(candidates, key = { it.id }) { e ->
                    val checked = e.id in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(e.id) }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(21.dp)
                                .clip(CircleShape)
                                .background(if (checked) c.accent else Color.Transparent)
                                .border(1.4.dp, if (checked) c.accent else c.pillBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) DsIcon(IconKind.Check, size = 13.dp, tint = Color.White, stroke = 2.2f)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                e.title.ifBlank { "新对话" },
                                style = DsType.body.copy(color = c.text, fontSize = 14.5.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${e.messageCount} 条消息 · ${dateFmt.format(java.util.Date(e.updatedAt))}",
                                style = DsType.label.copy(color = c.textTertiary, fontSize = 11.5.sp)
                            )
                        }
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.divider)
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCancel) {
                    Text("取消", style = DsType.body.copy(color = c.textSecondary, fontSize = 14.5.sp))
                }
                TextButton(onClick = onConfirm, enabled = selected.isNotEmpty()) {
                    Text(
                        if (selected.isEmpty()) "导入" else "导入 ${selected.size} 个",
                        style = DsType.body.copy(
                            color = if (selected.isEmpty()) c.textTertiary else c.accent,
                            fontSize = 14.5.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportProgressDialog(done: Int, total: Int) {
    val c = LocalDsColors.current
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Column(
            Modifier
                .width(240.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.surface)
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(34.dp),
                color = c.accent,
                strokeWidth = 3.dp
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "正在导入聊天记录",
                style = DsType.body.copy(color = c.text, fontSize = 15.sp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (total > 0) "$done / $total 个对话" else "正在读取文件…",
                style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp)
            )
            if (total > 0) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { done.toFloat() / total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = c.accent,
                    trackColor = c.divider
                )
            }
        }
    }
}
