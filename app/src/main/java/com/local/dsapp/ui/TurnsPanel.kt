package com.local.dsapp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.dsapp.data.Msg
import com.local.dsapp.data.Session
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** 一轮的预计算摘要，避免每行重复遍历消息树 */
private data class Round(
    val chainIndex: Int,
    val question: Msg,
    val answer: Msg?,
    val qBranch: String?,
    val aBranch: String?
)

/**
 * 右侧「对话轮次」栏：列出每一轮提问。
 * 点一条跳转；右侧「…」里可以修改这一轮、重新生成回答、删除这一轮。
 * 有多个分支时，在问题下面显示「问题 2/3」「回答 1/2」这样的标记。
 *
 * 打开时自动定位到当前正看着的那一轮；右上角「多选」可以批量删轮次。
 */
@Composable
fun TurnsPanel(
    visible: Boolean,
    chain: List<Msg>,
    session: Session?,
    anchorIndex: Int,
    scrollBarStyle: Int = 0,
    onClose: () -> Unit,
    onJump: (Int) -> Unit,
    onEdit: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onDeleteRound: (String) -> Unit,
    onDeleteRounds: (Collection<String>) -> Unit
) {
    val c = LocalDsColors.current
    var pendingDelete by remember { mutableStateOf<Msg?>(null) }
    var multi by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBatch by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // 一次算完：每轮的提问/回答/分支序号。
    // 以前每行都调 session.siblings(id)，那是三趟全量遍历，500 轮就是平方级，
    // 打开面板和滚动时都会卡。
    val rounds = remember(chain, session) {
        val byBranch: Map<String, Pair<Int, Int>> = buildMap {
            session?.messages?.groupBy { it.parentId to it.role }?.forEach { (_, list) ->
                val sorted = list.sortedBy { it.createdAt }
                sorted.forEachIndexed { i, m -> put(m.id, i to sorted.size) }
            }
        }
        chain.mapIndexedNotNull { i, m ->
            if (!m.isUser) return@mapIndexedNotNull null
            val answer = chain.getOrNull(i + 1)?.takeIf { !it.isUser }
            val q = byBranch[m.id]
            val a = answer?.let { byBranch[it.id] }
            Round(
                chainIndex = i,
                question = m,
                answer = answer,
                qBranch = if ((q?.second ?: 0) > 1) "${q!!.first + 1}/${q.second}" else null,
                aBranch = if (a != null && a.second > 1) "${a.first + 1}/${a.second}" else null
            )
        }
    }

    // 打开面板时定位到「当前屏上第一轮」，并一直亮着，方便随时知道自己在哪
    var highlight by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(visible, anchorIndex, rounds.size) {
        if (!visible || rounds.isEmpty()) return@LaunchedEffect
        val idx = rounds.indexOfLast { it.chainIndex <= anchorIndex }.coerceAtLeast(0)
        withFrameNanos { }
        listState.scrollToItem(idx)
        highlight = idx
    }

    // 关闭时退出多选，避免下次打开还残留勾选
    LaunchedEffect(visible) {
        if (!visible) {
            multi = false
            selected = emptySet()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x33000000))
                    .clickable(onClick = onClose)
            )
            Column(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.76f)
                    .align(Alignment.CenterEnd)
                    .background(c.bg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .clickable(enabled = false) {}
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (multi) "已选 ${selected.size} 轮" else "对话轮次",
                            style = DsType.title.copy(color = c.text, fontSize = 17.sp)
                        )
                        Text(
                            if (multi) "点条目勾选，可批量删除" else "共 ${rounds.size} 轮",
                            style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp)
                        )
                    }
                    if (!multi) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c.surfaceAlt)
                                .clickable { multi = true },
                            contentAlignment = Alignment.Center
                        ) {
                            DsIcon(IconKind.Sliders, size = 15.dp, tint = c.text, stroke = 1.7f)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(c.surfaceAlt)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        DsIcon(IconKind.Close, size = 15.dp, tint = c.text, stroke = 1.8f)
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(1.dp)
                        .background(c.divider)
                )

                if (rounds.isEmpty()) {
                    Text(
                        "这个对话还没有提问",
                        style = DsType.body.copy(color = c.textTertiary, fontSize = 14.sp),
                        modifier = Modifier.padding(20.dp)
                    )
                }

                Box(Modifier.weight(1f)) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(rounds, key = { _, item -> item.question.id }) { ordinal, item ->
                        val question = item.question
                        TurnRow(
                            ordinal = ordinal + 1,
                            question = question.text,
                            questionBranch = item.qBranch,
                            answerBranch = item.aBranch,
                            multi = multi,
                            checked = question.id in selected,
                            highlight = highlight == ordinal,
                            onJump = { onJump(item.chainIndex) },
                            onToggle = {
                                selected = if (question.id in selected) {
                                    selected - question.id
                                } else {
                                    selected + question.id
                                }
                            },
                            onEdit = { onEdit(question.id) },
                            onRegenerate = { item.answer?.let { onRegenerate(it.id) } },
                            onDelete = { pendingDelete = question }
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
                    // 细滚动条：轮次多的时候方便知道自己翻到哪了
                    PanelScrollBar(listState, scrollBarStyle)
                }

                if (multi) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(c.divider)
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (selected.size == rounds.size) "全不选" else "全选",
                            style = DsType.body.copy(color = c.text, fontSize = 14.5.sp),
                            modifier = Modifier
                                .clickable {
                                    selected = if (selected.size == rounds.size) {
                                        emptySet()
                                    } else {
                                        rounds.map { it.question.id }.toSet()
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "删除 ${selected.size} 轮",
                            style = DsType.body.copy(
                                color = if (selected.isEmpty()) c.textTertiary else c.danger,
                                fontSize = 14.5.sp
                            ),
                            modifier = Modifier
                                .clickable(enabled = selected.isNotEmpty()) { confirmBatch = true }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { msg ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = c.surface,
            shape = RoundedCornerShape(16.dp),
            title = { Text("删除这一轮？", style = DsType.title.copy(color = c.text, fontSize = 16.sp)) },
            text = {
                Text(
                    "「${msg.text.take(30)}」以及它的回答会一起删除，后面的轮次会自动接上。",
                    style = DsType.body.copy(color = c.textSecondary, fontSize = 14.sp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRound(msg.id)
                    pendingDelete = null
                    onClose()
                }) { Text("删除", color = c.danger) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }

    if (confirmBatch) {
        AlertDialog(
            onDismissRequest = { confirmBatch = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text("删除 ${selected.size} 轮？", style = DsType.title.copy(color = c.text, fontSize = 16.sp))
            },
            text = {
                Text(
                    "这几轮的提问和回答会一起删除，后面的轮次会自动接上。",
                    style = DsType.body.copy(color = c.textSecondary, fontSize = 14.sp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRounds(selected)
                    confirmBatch = false
                    multi = false
                    selected = emptySet()
                    onClose()
                }) { Text("删除", color = c.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmBatch = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun TurnRow(
    ordinal: Int,
    question: String,
    questionBranch: String?,
    answerBranch: String?,
    multi: Boolean,
    checked: Boolean,
    highlight: Boolean,
    onJump: () -> Unit,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit
) {
    val c = LocalDsColors.current
    var menu by remember { mutableStateOf(false) }
    // 打开面板时把「当前这一轮」亮一下，1.5 秒后淡掉
    val bg by animateColorAsState(
        targetValue = if (highlight) c.pillOnBg else Color.Transparent,
        label = "turnHighlight"
    )

    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .background(bg)
                .clickable(onClick = if (multi) onToggle else onJump)
                // 右边留 28dp：滚动条的触摸区是 24dp，不能让「…」被它盖住
                .padding(start = 14.dp, end = 28.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(c.surfaceAlt),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "$ordinal",
                    style = DsType.label.copy(color = c.textSecondary, fontSize = 11.sp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    question.ifBlank { "（空）" },
                    style = DsType.body.copy(color = c.text, fontSize = 14.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp)
                )
                val tags = listOfNotNull(
                    questionBranch?.let { "问题 $it" },
                    answerBranch?.let { "回答 $it" }
                )
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row {
                        tags.forEach { tag ->
                            Box(
                                Modifier
                                    .padding(end = 6.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .border(1.dp, c.pillBorder, RoundedCornerShape(5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    tag,
                                    style = DsType.label.copy(color = c.textSecondary, fontSize = 10.5.sp)
                                )
                            }
                        }
                    }
                }
            }

            if (multi) {
                Box(
                    Modifier
                        .padding(start = 4.dp, top = 2.dp)
                        .size(21.dp)
                        .clip(CircleShape)
                        .background(if (checked) c.accent else Color.Transparent)
                        .border(1.4.dp, if (checked) c.accent else c.pillBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) DsIcon(IconKind.Check, size = 13.dp, tint = Color.White, stroke = 2.2f)
                }
            } else {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { menu = true }
                        .padding(6.dp)
                ) {
                    DsIcon(IconKind.More, size = 16.dp, tint = c.textTertiary, stroke = 1.5f)
                }
            }
        }

        DropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 10.dp,
            tonalElevation = 0.dp
        ) {
            PanelItem("跳到这一轮", IconKind.ChevronRight) { menu = false; onJump() }
            PanelItem("修改这一轮", IconKind.Pencil) { menu = false; onEdit() }
            PanelItem("重新生成回答", IconKind.Refresh) { menu = false; onRegenerate() }
            PanelItem("删除这一轮", IconKind.Trash, c.danger) { menu = false; onDelete() }
        }
    }
}

/**
 * 右侧滚动条：整条右边缘（22dp 宽）都能拖，滑块 8dp 带一条亮线当把手。
 * 手势检测不随条目数重建（pointerInput(Unit) + rememberUpdatedState），
 * 否则拖动过程中可见条目一变，手势就被重置，手感发涩。
 */
@Composable
private fun PanelScrollBar(
    state: androidx.compose.foundation.lazy.LazyListState,
    style: Int
) {
    val c = LocalDsColors.current
    val scope = rememberCoroutineScope()
    val info by remember { derivedStateOf { state.layoutInfo } }
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo
    if (total <= 0 || visible.isEmpty() || visible.size >= total) return

    val first = visible.first()
    val span = (total - visible.size).coerceAtLeast(1)
    val frac = ((first.index + first.offset.toFloat() / first.size.coerceAtLeast(1)) / span)
        .coerceIn(0f, 1f)
    val ratio = (visible.size.toFloat() / total).coerceIn(0.12f, 1f)

    var dragging by remember { mutableStateOf(false) }
    // 拖动走「增量滚动」，和手指滑列表是同一条路径；
    // 每次 scrollToItem 都要重新测量整列才能定位，长列表每帧都做就会发涩
    val deltas = remember { Channel<Float>(Channel.UNLIMITED) }
    LaunchedEffect(state) {
        for (d in deltas) if (d != 0f) state.scrollBy(d)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val track = maxHeight
        val thumbH = if (style == 1) 26.dp else (track * ratio).coerceAtLeast(48.dp)
        val travel = (track - thumbH).coerceAtLeast(1.dp)
        val thumbY = travel * frac
        val travelPx = with(density) { travel.toPx() }.coerceAtLeast(1f)
        val trackPx = with(density) { track.toPx() }
        val thumbPx = with(density) { thumbH.toPx() }
        val avgH = (visible.sumOf { it.size } / visible.size).toFloat().coerceAtLeast(1f)
        // 滑块走 1px，内容滚多少 px
        val scale = (avgH * total) / travelPx

        val onDrag = rememberUpdatedState<(Float) -> Unit> { dy -> deltas.trySend(dy * scale) }
        val onSeek = rememberUpdatedState<(Float) -> Unit> { y ->
            val f = ((y - thumbPx / 2f) / (trackPx - thumbPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            scope.launch {
                val pos = f * span
                val idx = pos.toInt().coerceIn(0, total - 1)
                state.scrollToItem(idx, ((pos - idx) * avgH).toInt())
            }
        }

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(24.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false }
                    ) { change, dy ->
                        change.consume()
                        onDrag.value(dy)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { off -> onSeek.value(off.y) }
                }
        ) {
            if (style == 1) {
                // 细线轨道 + 方块把手（平时半透明，拖动时变实）
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, bottom = 2.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(c.divider)
                )
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(y = thumbY)
                        .width(12.dp)
                        .height(thumbH)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.textSecondary.copy(alpha = if (dragging) 0.8f else 0.35f))
                )
            } else {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 5.dp)
                        .offset(y = thumbY)
                        .width(if (dragging) 10.dp else 8.dp)
                        .height(thumbH)
                        .clip(RoundedCornerShape(5.dp))
                        .background(c.textSecondary.copy(alpha = if (dragging) 0.8f else 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    // 把手中间那条亮线，一眼能看出是能拖的
                    Box(
                        Modifier
                            .width(2.dp)
                            .height((thumbH.value * 0.4f).coerceIn(12f, 32f).dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.6f))
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelItem(
    label: String,
    icon: IconKind,
    tint: Color = LocalDsColors.current.text,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, style = DsType.body.copy(color = tint, fontSize = 15.sp)) },
        leadingIcon = { DsIcon(icon, size = 19.dp, tint = tint, stroke = 1.6f) },
        onClick = onClick
    )
}
