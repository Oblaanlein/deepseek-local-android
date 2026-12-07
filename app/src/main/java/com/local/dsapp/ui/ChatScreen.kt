package com.local.dsapp.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.sp
import com.local.dsapp.R
import com.local.dsapp.data.Attachment
import com.local.dsapp.data.Msg

/**
 * 会话的浏览位置，只存在内存里：杀进程/清后台就没了，下次打开都在最底下。
 * key = 会话 id，value = (第一个可见条目的下标, 偏移)
 */
object ScrollMemo {
    private val map = HashMap<String, Pair<Int, Int>>()
    fun save(id: String, index: Int, offset: Int) { map[id] = index to offset }
    fun get(id: String): Pair<Int, Int>? = map[id]
    fun clear() = map.clear()
}

@Composable
fun ChatScreen(
    state: UiState,
    onMenu: () -> Unit,
    onNewChat: () -> Unit,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onToggleThinking: () -> Unit,
    onToggleSearch: () -> Unit,
    onRegenerate: (String) -> Unit,
    onEdit: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onSwitchBranch: (String, Int) -> Unit,
    onToast: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDeleteRound: (String) -> Unit,
    onDeleteRounds: (Collection<String>) -> Unit,
    onEditReply: (String, String) -> Unit,
    onShareAttachment: (String, Attachment) -> Unit,
    onToggleAttach: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onAddUri: (android.net.Uri, String?, String?, Boolean) -> Unit
) {
    val c = LocalDsColors.current
    // 长对话（几千条）下这两项每帧重算会明显掉帧，按会话缓存
    val chain = remember(state.active) { state.active?.visibleChain() ?: emptyList() }
    val siblingMap = remember(state.active) {
        val map = HashMap<String, List<Msg>>()
        state.active?.messages?.groupBy { it.parentId }?.forEach { (_, kids) ->
            kids.forEach { map[it.id] = kids }
        }
        map
    }
    val listState = rememberLazyListState()

    var turnsOpen by remember { mutableStateOf(false) }
    // 打开轮次栏时记下当前看到的位置，让面板自动定位到这一轮
    var turnsAnchor by remember { mutableStateOf(0) }
    var jumpTarget by remember { mutableStateOf<Int?>(null) }
    // 点图片/文件先预览，长按才出菜单；预览里可以下载或分享到别的对话
    var previewAtt by remember { mutableStateOf<Attachment?>(null) }
    var shareAtt by remember { mutableStateOf<Attachment?>(null) }

    val openTurns: () -> Unit = {
        turnsAnchor = listState.firstVisibleItemIndex
        turnsOpen = true
    }

    val scope = rememberCoroutineScope()
    LaunchedEffect(jumpTarget) {
        jumpTarget?.let { idx ->
            if (idx in chain.indices) {
                // 跨得远就直接瞬移，别一格一格滚（长对话从底部跳到顶部要滚很久）
                if (kotlin.math.abs(idx - listState.firstVisibleItemIndex) > 8) {
                    listState.scrollToItem(idx)
                } else {
                    listState.animateScrollToItem(idx)
                }
            }
            jumpTarget = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            TopBar(
                title = state.active?.title.orEmpty(),
                onTitleDoubleTap = { scope.launch { listState.scrollToItem(0) } },
                onMenu = onMenu,
                onTurns = openTurns,
                onNewChat = onNewChat
            )

            Box(
                Modifier
                    .weight(1f)
                    // 右滑唤出左边栏（历史），左滑唤出右边栏（轮次）
                    .pointerInput(Unit) {
                        var acc = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { acc = 0f },
                            onHorizontalDrag = { _, dragAmount -> acc += dragAmount },
                            onDragEnd = {
                                when {
                                    acc > 240f -> onMenu()
                                    acc < -240f -> openTurns()
                                }
                            }
                        )
                    }
            ) {
                if (chain.isEmpty()) {
                    HomeBody()
                } else {
                    MessageList(
                        state, chain, siblingMap, listState,
                        onRegenerate, onEdit, onSwitchBranch, onToast, onOpenUrl,
                        onEditReply = onEditReply,
                        onPreviewAttachment = { previewAtt = it }
                    )
                }
            }

            if (state.editingId != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceAlt)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "正在修改这条消息，发送后会作为新分支",
                        style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "取消",
                        style = DsType.label.copy(color = c.accent, fontSize = 12.5.sp),
                        modifier = Modifier
                            .clickable(onClick = onCancelEdit)
                            .padding(4.dp)
                    )
                }
            }

            InputCard(
                input = state.input,
                streaming = state.streaming,
                thinking = state.thinking,
                search = state.search,
                attachOpen = state.attachOpen,
                pending = state.pending,
                onInput = onInput,
                onSend = onSend,
                onStop = onStop,
                onToggleThinking = onToggleThinking,
                onToggleSearch = onToggleSearch,
                onToggleAttach = onToggleAttach,
                onRemoveAttachment = onRemoveAttachment,
                onAddUri = onAddUri,
                onToast = onToast,
                focusToken = state.inputFocusToken
            )
        }

        TurnsPanel(
            visible = turnsOpen,
            chain = chain,
            session = state.active,
            anchorIndex = turnsAnchor,
            onClose = { turnsOpen = false },
            onJump = { idx ->
                jumpTarget = idx
                turnsOpen = false
            },
            onEdit = { id ->
                turnsOpen = false
                onEdit(id)
            },
            onRegenerate = { id ->
                turnsOpen = false
                onRegenerate(id)
            },
            onDeleteRound = onDeleteRound,
            onDeleteRounds = onDeleteRounds
        )

        previewAtt?.let { a ->
            AttachmentPreviewDialog(
                attachment = a,
                onClose = { previewAtt = null },
                onShare = {
                    shareAtt = a
                    previewAtt = null
                },
                onToast = onToast
            )
        }

        shareAtt?.let { a ->
            SharePickerDialog(
                sessions = state.sessions,
                onDismiss = { shareAtt = null },
                onPick = { id ->
                    onShareAttachment(id, a)
                    shareAtt = null
                }
            )
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    onTitleDoubleTap: () -> Unit,
    onMenu: () -> Unit,
    onTurns: () -> Unit,
    onNewChat: () -> Unit
) {
    val c = LocalDsColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.padding(start = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onMenu
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                DsIcon(IconKind.Menu, size = 22.dp, tint = c.text, stroke = 1.9f)
            }
            // 轮次栏入口：菜单右边这个「目录」图标
            Box(
                Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTurns
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                DsIcon(IconKind.Turns, size = 21.dp, tint = c.text, stroke = 1.8f)
            }
        }

        // 标题占中间的剩余宽度，过长自动省略，永远不会压到两侧图标。
        // 双击这块区域回到对话最顶端（手势挂在外层 Box 上，命中区比文字本身大）
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onTitleDoubleTap() })
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                title,
                style = DsType.title.copy(color = c.text, fontSize = 16.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        Row(
            Modifier.padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .clickable { }
                    .padding(8.dp)
            ) {
                DsIcon(IconKind.SpeakerOff, size = 21.dp, tint = c.text, stroke = 1.6f)
            }
            Box(
                Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onNewChat)
                    .padding(8.dp)
            ) {
                DsIcon(IconKind.PlusCircle, size = 22.dp, tint = c.text, stroke = 1.6f)
            }
        }
    }
}

@Composable
private fun HomeBody() {
    val c = LocalDsColors.current
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Image(
            painterResource(R.drawable.whale),
            contentDescription = null,
            modifier = Modifier.size(62.dp)
        )
        Spacer(Modifier.height(22.dp))
        Text(
            "嗨！今天想聊些什么？",
            style = DsType.body.copy(
                color = c.text,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        Spacer(Modifier.weight(1.06f))
    }
}

@Composable
private fun MessageList(
    state: UiState,
    chain: List<Msg>,
    siblingMap: Map<String, List<Msg>>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onRegenerate: (String) -> Unit,
    onEdit: (String) -> Unit,
    onSwitchBranch: (String, Int) -> Unit,
    onToast: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onEditReply: (String, String) -> Unit,
    onPreviewAttachment: (Attachment) -> Unit
) {
    val c = LocalDsColors.current
    val scope = rememberCoroutineScope()
    val lastLen = chain.lastOrNull()?.let { it.plainText.length + it.thinkingText.length } ?: 0
    val sessionId = state.active?.id

    // 跟随模式：只有「用户自己停在底部」时才自动滚。
    // 手指一碰屏幕立刻退出跟随（流式输出期间也能自由上下翻），滚回底部才恢复。
    var follow by remember { mutableStateOf(true) }
    var atBottom by remember { mutableStateOf(true) }
    val dragged by listState.interactionSource.collectIsDraggedAsState()

    fun atBottomNow(): Boolean {
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return true
        return last.index == info.totalItemsCount - 1 &&
            last.offset + last.size <= info.viewportEndOffset + 8
    }

    LaunchedEffect(dragged) {
        follow = if (dragged) false else atBottomNow()
    }

    LaunchedEffect(listState) {
        snapshotFlow { atBottomNow() }.collect { atBottom = it }
    }

    // 惯性滑动停下后如果已经到底，恢复跟随
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && atBottomNow()) follow = true
        }
    }

    fun toBottom() {
        scope.launch {
            if (chain.isEmpty()) return@launch
            listState.scrollToItem(chain.lastIndex)
            var guard = 0
            while (listState.canScrollForward && guard++ < 40) listState.scrollBy(8_000f)
            follow = true
        }
    }

    // 会话切换：先把上一条的浏览位置记下来（只存内存），再恢复这一条的
    DisposableEffect(sessionId) {
        onDispose {
            sessionId?.let { ScrollMemo.save(it, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
        }
    }

    LaunchedEffect(sessionId) {
        if (sessionId == null) return@LaunchedEffect
        // 等新数据完成一次测量，否则 scrollToItem 会被旧内容的高度带偏
        withFrameNanos { }
        withFrameNanos { }
        val saved = ScrollMemo.get(sessionId)
        if (saved != null && saved.first in chain.indices) {
            listState.scrollToItem(saved.first, saved.second)
            follow = false
        } else {
            listState.scrollToItem(chain.lastIndex.coerceAtLeast(0))
            listState.scrollBy(20_000f)
            follow = true
        }
    }

    var lastSize by remember { mutableStateOf(0) }
    // 刚切过会话时不要按「新增消息」逻辑自动滚，位置由上面的 ScrollMemo 决定
    var lastSession by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(chain.size, lastLen, sessionId) {
        if (lastSession != sessionId) {
            lastSession = sessionId
            return@LaunchedEffect
        }
        // 只在「流式输出中」或「新增了消息」时自动滚；
        // 切换分支（条数不变、非流式）不滚，否则会突然跳一下
        val grew = chain.size != lastSize
        lastSize = chain.size
        if (chain.isEmpty() || !follow) return@LaunchedEffect
        if (!grew && !state.streaming) return@LaunchedEffect
        listState.scrollToItem(chain.lastIndex)
        // scrollToItem 会把最后一条对齐到顶部；再滚一大截由框架钳到底，才是真正贴底
        listState.scrollBy(20_000f)
    }

    val density = androidx.compose.ui.platform.LocalDensity.current.density

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        items(chain, key = { it.id }) { msg ->
            MessageItem(
                msg = msg,
                siblings = siblingMap[msg.id] ?: listOf(msg),
                autoCollapseThinking = state.autoCollapse,
                showUsage = state.showUsage,
                streaming = state.streaming,
                onRegenerate = { onRegenerate(msg.id) },
                onEdit = { onEdit(msg.id) },
                onSwitchBranch = { delta ->
                    val idx = chain.indexOfFirst { it.id == msg.id }
                    // 切换前把视口锚点记下来：回答长短不同，光按「溢出量」补滚会把视口一路推到底
                    val anchorIndex = listState.firstVisibleItemIndex
                    val anchorOffset = listState.firstVisibleItemScrollOffset
                    onSwitchBranch(msg.id, delta)
                    if (idx >= 0) {
                        scope.launch {
                            withFrameNanos { }
                            // 先把视口恢复到切换前的位置
                            if (listState.firstVisibleItemIndex != anchorIndex ||
                                listState.firstVisibleItemScrollOffset != anchorOffset
                            ) {
                                listState.scrollToItem(anchorIndex, anchorOffset)
                            }
                            withFrameNanos { }
                            val info = listState.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.index == idx }
                                ?: return@launch
                            val overflow =
                                (item.offset + item.size - info.viewportEndOffset).toFloat()
                            // 只把「刚掉到屏幕下方一点」的分页按钮拉回来；
                            // 回答比屏幕还高时绝不整段滚到底（那样第二次切换就跑到最末尾了）
                            if (overflow in 1f..(160f * density)) {
                                listState.scrollBy(overflow)
                            }
                        }
                    }
                },
                onToast = onToast,
                onOpenUrl = onOpenUrl,
                apiKey = state.apiKey,
                voice = state.voice,
                autoCollapseLong = state.autoCollapseLong,
                onEditReply = onEditReply,
                onPreviewAttachment = onPreviewAttachment
            )
        }
    }

        // 右下角「回到底部」：官方也有这个圆形下箭头。
        // 只在用户自己翻上去了（脱离跟随）且不在底部时出现，跟随中不显示，避免流式输出时闪烁
        if (!atBottom && !follow && chain.isNotEmpty()) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 8.dp)
                    .size(38.dp)
                    .shadow(3.dp, CircleShape)
                    .background(c.surface, CircleShape)
                    .border(1.dp, c.divider, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { toBottom() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                DsIcon(IconKind.ChevronDown, size = 19.dp, tint = c.text, stroke = 1.9f)
            }
        }
    }
}
