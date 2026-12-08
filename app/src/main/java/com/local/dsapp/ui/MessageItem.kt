package com.local.dsapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.dsapp.data.Block
import com.local.dsapp.data.Msg
import kotlinx.coroutines.delay

@Composable
fun MessageItem(
    msg: Msg,
    siblings: List<Msg>,
    autoCollapseThinking: Boolean,
    showUsage: Boolean,
    streaming: Boolean,
    onRegenerate: () -> Unit,
    onEdit: () -> Unit,
    onSwitchBranch: (Int) -> Unit,
    onToast: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    apiKey: String,
    voice: String,
    autoCollapseLong: Boolean,
    onEditReply: (String, String) -> Unit,
    onPreviewAttachment: (List<com.local.dsapp.data.Attachment>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetRating: (String, Int) -> Unit,
    ratingMax: Int,
    ratingDefault: Int
) {
    if (msg.isUser) {
        UserMessage(msg, siblings, autoCollapseLong, onSwitchBranch, onEdit, onToast, onPreviewAttachment)
    } else {
        AssistantMessage(
            msg, siblings, autoCollapseThinking, showUsage, streaming,
            onRegenerate, onSwitchBranch, onToast, onOpenUrl, apiKey, voice,
            onEditReply, onPreviewAttachment,
            onToggleFavorite, onSetRating, ratingMax, ratingDefault
        )
    }
}

/* ------------------------------------------------------------------ 通用 */

@Composable
private fun PagerArrow(left: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalDsColors.current
    Box(
        Modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(2.dp)
    ) {
        DsIcon(
            if (left) IconKind.ChevronLeft else IconKind.ChevronRight,
            size = 18.dp,
            tint = if (enabled) c.textSecondary else c.divider,
            stroke = 1.8f
        )
    }
}

/** 复制按钮：点一下变对勾 + toast，1.6 秒后复原 */
@Composable
private fun CopyAction(text: String, onToast: (String) -> Unit) {
    val c = LocalDsColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                clipboard.setText(AnnotatedString(text))
                copied = true
                onToast("已复制")
            }
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        DsIcon(
            if (copied) IconKind.Check else IconKind.Copy,
            size = 18.dp,
            tint = if (copied) c.accent else c.textTertiary,
            stroke = 1.6f
        )
    }
}

/* ------------------------------------------------------------------ 用户消息 */

/** 超过这个长度才折叠；折叠后显示 8 行（约 28sp*8） */
private const val COLLAPSE_CHARS = 200
private const val COLLAPSE_LINES = 8

@Composable
private fun UserMessage(
    msg: Msg,
    siblings: List<Msg>,
    autoCollapseLong: Boolean,
    onSwitchBranch: (Int) -> Unit,
    onEdit: () -> Unit,
    onToast: (String) -> Unit,
    onPreviewAttachment: (List<com.local.dsapp.data.Attachment>, Int) -> Unit
) {
    val c = LocalDsColors.current
    var menu by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(msg.id) { mutableStateOf(false) }
    val collapsed = autoCollapseLong && !expanded && !selecting && msg.text.length > COLLAPSE_CHARS
    val clipboard = LocalClipboardManager.current

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.End
    ) {
        Box {
            Box(
                Modifier
                    .widthIn(max = 280.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.userBubble)
                    .then(
                        if (selecting) Modifier
                        else Modifier.combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onEdit() },
                            onLongClick = { menu = true }
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column {
                    // 附件缩略图（图片直接显示，其它文件显示文件名）
                    if (msg.attachments.isNotEmpty()) {
                        Row(
                            Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = if (msg.text.isBlank()) 0.dp else 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            msg.attachments.forEachIndexed { index, a ->
                                // 点图片/文件是「预览」（多张可左右滑），长按才出消息菜单
                                val tap = Modifier.combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onPreviewAttachment(msg.attachments, index) },
                                    onLongClick = { menu = true }
                                )
                                if (a.isImage) {
                                    val bmp = remember(a.path) {
                                        android.graphics.BitmapFactory.decodeFile(a.path)
                                    }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = a.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(120.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .then(tap)
                                        )
                                    } else {
                                        // 图片文件已经不在本地（导入的旧会话）：给个占位，别留空白
                                        Box(
                                            Modifier
                                                .size(120.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0x14000000))
                                                .then(tap),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            DsIcon(IconKind.Image, size = 26.dp, tint = c.textSecondary, stroke = 1.5f)
                                        }
                                    }
                                } else {
                                    // 文件卡片：类型徽标 + 文件名 + 「TXT 30.15KB」
                                    val ext = attachmentExt(a)
                                    Row(
                                        Modifier
                                            .widthIn(max = 250.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(c.surface)
                                            .border(1.dp, c.divider, RoundedCornerShape(12.dp))
                                            .then(tap)
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FileBadge(ext, 34.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                a.name,
                                                style = DsType.body.copy(color = c.text, fontSize = 13.sp),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                listOf(ext.uppercase(), fmtSize(a.size))
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" "),
                                                style = DsType.label.copy(
                                                    color = c.textTertiary,
                                                    fontSize = 11.sp
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (msg.text.isNotBlank()) {
                        Box {
                            val maxLines = if (collapsed) COLLAPSE_LINES else Int.MAX_VALUE
                            if (selecting) {
                                SelectionContainer {
                                    Text(
                                        msg.text,
                                        style = DsType.body.copy(color = c.text),
                                        maxLines = maxLines,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            } else {
                                Text(
                                    msg.text,
                                    style = DsType.body.copy(color = c.text),
                                    maxLines = maxLines,
                                    overflow = TextOverflow.Clip
                                )
                            }
                            // 截断处淡出，暗示下面还有内容
                            if (collapsed) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, c.userBubble)
                                            )
                                        )
                                )
                            }
                        }
                    }
                }
            }

            // 展开按钮：压在气泡右下角，点它不算「点消息编辑」
            if (collapsed) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(c.surface)
                        .border(1.dp, c.divider, CircleShape)
                        .clickable { expanded = true },
                    contentAlignment = Alignment.Center
                ) {
                    DsIcon(IconKind.ChevronDown, size = 15.dp, tint = c.textSecondary, stroke = 1.8f)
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
                MenuItem("复制", IconKind.Copy) {
                    menu = false
                    clipboard.setText(AnnotatedString(msg.text))
                    onToast("已复制")
                }
                MenuItem("选择文本", IconKind.SelectText) {
                    menu = false
                    selecting = true
                }
                MenuItem("修改", IconKind.Pencil) {
                    menu = false
                    onEdit()
                }
            }
        }

        if (selecting) {
            Text(
                "拖动手柄选择，完成后点这里",
                style = DsType.label.copy(color = c.accent, fontSize = 12.5.sp),
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clickable { selecting = false }
                    .padding(4.dp)
            )
        }

        if (siblings.size > 1) {
            val idx = siblings.indexOfFirst { it.id == msg.id }
            Row(
                Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PagerArrow(left = true, enabled = idx > 0) { onSwitchBranch(-1) }
                Text(
                    "${idx + 1}/${siblings.size}",
                    style = DsType.label.copy(color = c.textSecondary, fontSize = 16.sp),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                PagerArrow(left = false, enabled = idx < siblings.size - 1) { onSwitchBranch(1) }
            }
        }
    }
}

/* ------------------------------------------------------------------ 助手消息 */

@Composable
private fun AssistantMessage(
    msg: Msg,
    siblings: List<Msg>,
    autoCollapseThinking: Boolean,
    showUsage: Boolean,
    streaming: Boolean,
    onRegenerate: () -> Unit,
    onSwitchBranch: (Int) -> Unit,
    onToast: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    apiKey: String,
    voice: String,
    onEditReply: (String, String) -> Unit,
    onPreviewAttachment: (List<com.local.dsapp.data.Attachment>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetRating: (String, Int) -> Unit,
    ratingMax: Int,
    ratingDefault: Int
) {
    val c = LocalDsColors.current
    val thinking = msg.thinkingText
    val hasText = msg.plainText.isNotBlank()
    val isThisStreaming = streaming && msg.status == Msg.STATUS_STREAMING

    var expanded by remember(msg.id) {
        mutableStateOf(!(autoCollapseThinking && msg.status != Msg.STATUS_STREAMING))
    }
    var menu by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var editingReply by remember { mutableStateOf(false) }
    val readStatus = ReadAloud.statusOf(msg.id)
    val clipboard = LocalClipboardManager.current

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp)
            // 长按挂在整条消息上：内层内容 Column 的命中区随文本宽度浮动，容易漏
            .then(
                if (selecting || isThisStreaming) Modifier
                else Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = { menu = true }
                )
            )
    ) {
        if (thinking.isNotBlank()) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isThisStreaming && !hasText) "正在思考" else "已思考（用时 ${msg.thinkSeconds.coerceAtLeast(1)} 秒）",
                    style = DsType.label.copy(color = c.textSecondary, fontSize = 14.sp)
                )
                Spacer(Modifier.width(4.dp))
                DsIcon(
                    if (expanded) IconKind.ChevronDown else IconKind.ChevronRight,
                    size = 15.dp,
                    tint = c.textSecondary,
                    stroke = 1.6f
                )
            }

            if (expanded) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(top = 4.dp, bottom = 8.dp)
                ) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(c.divider, RoundedCornerShape(1.dp))
                    )
                    Row(Modifier.padding(start = 10.dp)) {
                        Text("•", style = DsType.thinking.copy(color = c.textTertiary))
                        Text(
                            thinking,
                            style = DsType.thinking.copy(color = c.textSecondary),
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }

        Box {
            Column {
                msg.blocks.forEach { b ->
                    when (b) {
                        is Block.Tool -> ToolRow(b)
                        is Block.Text -> if (b.text.isNotBlank()) {
                            if (selecting) {
                                SelectionContainer { Markdown(b.text, c) }
                            } else {
                                Markdown(b.text, c)
                            }
                        }
                        is Block.Thinking -> Unit
                    }
                }

                if (isThisStreaming && !hasText && thinking.isBlank()) {
                    Text("正在生成…", style = DsType.body.copy(color = c.textSecondary))
                }

                msg.error?.let {
                    Text(
                        it,
                        style = DsType.label.copy(color = c.danger, fontSize = 13.5.sp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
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
                MenuItem("复制", IconKind.Copy) {
                    menu = false
                    clipboard.setText(AnnotatedString(msg.plainText))
                    onToast("已复制")
                }
                MenuItem("选择文本", IconKind.SelectText) {
                    menu = false
                    selecting = true
                }
                MenuItem("重新生成", IconKind.Refresh) {
                    menu = false
                    onRegenerate()
                }
                MenuItem("修改回复", IconKind.Pencil) {
                    menu = false
                    editingReply = true
                }
                MenuItem("朗读", IconKind.Speaker) {
                    menu = false
                    ReadAloud.toggle(apiKey, msg.id, msg.plainText, voice) { onToast(it) }
                }
            }
        }

        if (selecting) {
            Text(
                "拖动手柄选择，完成后点这里",
                style = DsType.label.copy(color = c.accent, fontSize = 12.5.sp),
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clickable { selecting = false }
                    .padding(4.dp)
            )
        }

        if (!isThisStreaming) {
            val citations = msg.blocks.filterIsInstance<Block.Text>().flatMap { it.citations }
            if (citations.isNotEmpty()) Citations(citations, onOpenUrl)
            ActionRow(
                msg = msg,
                siblings = siblings,
                showUsage = showUsage,
                onSwitchBranch = onSwitchBranch,
                onRegenerate = onRegenerate,
                onToggleSpeak = {
                    ReadAloud.toggle(apiKey, msg.id, msg.plainText, voice) { onToast(it) }
                },
                onToast = onToast,
                onToggleFavorite = { onToggleFavorite(msg.id) },
                onSetRating = { onSetRating(msg.id, it) },
                ratingMax = ratingMax,
                ratingDefault = ratingDefault
            )
        }
    }

    // 修改回复：直接编辑 Markdown 原文，确认后原地替换这条回答的正文
    if (editingReply) {
        var draft by remember(editingReply) { mutableStateOf(msg.plainText) }
        AlertDialog(
            onDismissRequest = { editingReply = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(16.dp),
            title = { Text("修改回复", style = DsType.title.copy(color = c.text, fontSize = 16.sp)) },
            text = {
                Column {
                    Text(
                        "下面是这条回答的 Markdown 原文，改完点确认即生效",
                        style = DsType.label.copy(color = c.textSecondary, fontSize = 12.sp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceAlt)
                            .padding(10.dp)
                    ) {
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            textStyle = DsType.body.copy(
                                color = c.text,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditReply(msg.id, draft)
                    editingReply = false
                }) { Text("确认", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = { editingReply = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ActionRow(
    msg: Msg,
    siblings: List<Msg>,
    showUsage: Boolean,
    onSwitchBranch: (Int) -> Unit,
    onRegenerate: () -> Unit,
    onToggleSpeak: () -> Unit,
    onToast: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onSetRating: (Int) -> Unit,
    ratingMax: Int,
    ratingDefault: Int
) {
    val c = LocalDsColors.current
    var ratingDialog by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            // 官方这里的分页箭头比正文左边缘还要凸出一点
            .offset(x = (-8).dp)
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (siblings.size > 1) {
            val idx = siblings.indexOfFirst { it.id == msg.id }
            PagerArrow(left = true, enabled = idx > 0) { onSwitchBranch(-1) }
            Text(
                "${idx + 1}/${siblings.size}",
                style = DsType.label.copy(color = c.textSecondary, fontSize = 13.sp),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            PagerArrow(left = false, enabled = idx < siblings.size - 1) { onSwitchBranch(1) }
            Spacer(Modifier.width(6.dp))
        }

        CopyAction(msg.plainText, onToast)

        // 朗读：空闲是播放三角，加载/播放中是四根跳动竖条（同官方）
        val readStatus = ReadAloud.statusOf(msg.id)
        Box(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleSpeak)
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            if (readStatus == ReadAloud.Status.Idle) {
                DsIcon(IconKind.Speaker, size = 18.dp, tint = c.textTertiary, stroke = 1.6f)
            } else {
                ReadingBars(playing = readStatus == ReadAloud.Status.Playing, tint = c.accent)
            }
        }

        // 收藏
        Box(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleFavorite)
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            DsIcon(
                if (msg.favorited) IconKind.BookmarkFilled else IconKind.Bookmark,
                size = 18.dp,
                tint = if (msg.favorited) c.accent else c.textTertiary,
                stroke = 1.6f
            )
        }

        // 星级：点一下给默认分（再点取消），长按自己选 1..上限
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onSetRating(if (msg.rating > 0) 0 else ratingDefault) },
                    onLongClick = { ratingDialog = true }
                )
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DsIcon(
                if (msg.rating > 0) IconKind.StarFilled else IconKind.Star,
                size = 18.dp,
                tint = if (msg.rating > 0) Color(0xFFE0A030) else c.textTertiary,
                stroke = 1.5f
            )
            if (msg.rating > 0) {
                Spacer(Modifier.width(3.dp))
                Text(
                    "${msg.rating}",
                    style = DsType.label.copy(color = c.textSecondary, fontSize = 12.sp)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Box(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRegenerate)
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            DsIcon(IconKind.Refresh, size = 18.dp, tint = c.textTertiary, stroke = 1.6f)
        }
    }

    if (showUsage) {
        val detail = com.local.dsapp.data.Pricing.detail(msg)
        var openDetail by remember { mutableStateOf(false) }
        val text = if (detail == null) {
            msg.model.orEmpty()
        } else {
            "输入 ${detail.total - detail.out} · 输出 ${detail.out} tokens · " +
                com.local.dsapp.data.Pricing.format(detail.cny) +
                " · 上下文 ${com.local.dsapp.data.Pricing.contextPercent(detail)}%"
        }
        if (text.isNotBlank()) {
            Text(
                text,
                style = DsType.label.copy(color = c.textTertiary, fontSize = 11.5.sp),
                modifier = Modifier
                    .padding(top = 2.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(enabled = detail != null) { openDetail = true }
                    .padding(vertical = 2.dp)
            )
        }
        if (openDetail && detail != null) {
            UsageDialog(detail) { openDetail = false }
        }
    }

    if (ratingDialog) {
        AlertDialog(
            onDismissRequest = { ratingDialog = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(16.dp),
            title = { Text("给这条回答打分", style = DsType.title.copy(color = c.text, fontSize = 16.sp)) },
            text = {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        (1..ratingMax.coerceIn(1, 5)).forEach { star ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onSetRating(star)
                                        ratingDialog = false
                                    }
                                    .padding(6.dp)
                            ) {
                                DsIcon(
                                    if (star <= msg.rating) IconKind.StarFilled else IconKind.Star,
                                    size = 30.dp,
                                    tint = if (star <= msg.rating) Color(0xFFE0A030) else c.textTertiary,
                                    stroke = 1.4f
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "点一下给默认 ${ratingDefault.coerceAtMost(ratingMax)} 星，再点一下取消",
                        style = DsType.label.copy(color = c.textTertiary, fontSize = 11.5.sp),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetRating(0)
                    ratingDialog = false
                }) { Text("清除评分", color = c.danger) }
            },
            dismissButton = {
                TextButton(onClick = { ratingDialog = false }) { Text("取消") }
            }
        )
    }
}

/** 点用量行弹出的明细，内容和网页版悬停提示一致 */
@Composable
private fun UsageDialog(
    d: com.local.dsapp.data.Pricing.Detail,
    onDismiss: () -> Unit
) {
    val c = LocalDsColors.current
    val fx = com.local.dsapp.data.Pricing.USD_TO_CNY

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                "本次调用（${if (d.peak) "高峰价" else "低谷价"}）",
                style = DsType.title.copy(color = c.text, fontSize = 16.sp)
            )
        },
        text = {
            Column {
                UsageLine("输入（缓存命中）", "${d.hit} tokens", "$" + d.hitPrice + "/M")
                UsageLine("输入（缓存未命中）", "${d.miss} tokens", "$" + d.missPrice + "/M")
                UsageLine("输出", "${d.out} tokens", "$" + d.outPrice + "/M")
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                Spacer(Modifier.height(10.dp))
                Text(
                    "合计 ${d.total} tokens ≈ ${com.local.dsapp.data.Pricing.format(d.cny)}" +
                        "（\$${"%.5f".format(d.usd)} × $fx）",
                    style = DsType.body.copy(color = c.text, fontSize = 14.sp)
                )

                // 上下文占用：这次请求带进去多少（= 命中 + 未命中），占上限的百分之几
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                Spacer(Modifier.height(10.dp))
                val used = com.local.dsapp.data.Pricing.contextUsed(d)
                val ratio = com.local.dsapp.data.Pricing.contextRatio(d)
                val pct = com.local.dsapp.data.Pricing.contextPercent(d)
                val barColor = when {
                    ratio >= 0.85f -> c.danger
                    ratio >= 0.6f -> Color(0xFFE0A030)
                    else -> c.accent
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "上下文占用",
                        style = DsType.body.copy(color = c.text, fontSize = 14.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "$pct%",
                        style = DsType.body.copy(color = barColor, fontSize = 14.sp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.divider)
                ) {
                    if (ratio > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(ratio)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(barColor)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "${com.local.dsapp.data.Pricing.fmtTokens(used)} / " +
                        "${com.local.dsapp.data.Pricing.fmtTokens(com.local.dsapp.data.Pricing.CONTEXT_LIMIT)} tokens" +
                        "（本次请求的输入量）",
                    style = DsType.label.copy(color = c.textTertiary, fontSize = 11.5.sp)
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    "按 deepseek 官方价目表（美元）折算人民币（${d.model}）",
                    style = DsType.label.copy(color = c.textTertiary, fontSize = 11.5.sp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    )
}

@Composable
private fun UsageLine(label: String, value: String, unit: String) {
    val c = LocalDsColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = DsType.label.copy(color = c.textSecondary, fontSize = 13.sp),
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = DsType.label.copy(color = c.text, fontSize = 13.sp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            unit,
            style = DsType.label.copy(color = c.textTertiary, fontSize = 11.5.sp)
        )
    }
}

@Composable
private fun MenuItem(label: String, icon: IconKind, onClick: () -> Unit) {
    val c = LocalDsColors.current
    DropdownMenuItem(
        text = { Text(label, style = DsType.body.copy(color = c.text, fontSize = 15.sp)) },
        leadingIcon = { DsIcon(icon, size = 19.dp, tint = c.text, stroke = 1.6f) },
        onClick = onClick
    )
}

@Composable
private fun ToolRow(b: Block.Tool) {
    val c = LocalDsColors.current
    val label = when (b.kind) {
        "search", "deep_search" -> "已搜索：${b.query ?: "网页"}"
        "image_search", "deep_image_search" -> "已搜索图片：${b.query ?: ""}"
        "read_link" -> "已读取链接"
        else -> "已调用联网能力"
    }
    Row(
        Modifier
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceAlt)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DsIcon(IconKind.Globe, size = 14.dp, tint = c.textSecondary, stroke = 1.6f)
        Spacer(Modifier.width(6.dp))
        Text(label, style = DsType.label.copy(color = c.textSecondary), maxLines = 1)
    }
}

@Composable
private fun Citations(citations: List<com.local.dsapp.data.Citation>, onOpenUrl: (String) -> Unit) {
    val c = LocalDsColors.current
    val seen = mutableSetOf<String>()
    val unique = citations.filter { seen.add(it.url) }
    Column(Modifier.padding(top = 8.dp, bottom = 2.dp)) {
        Text("参考来源", style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp))
        unique.forEachIndexed { i, cite ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onOpenUrl(cite.url) }
                    .padding(vertical = 5.dp)
            ) {
                Text("${i + 1}", style = DsType.label.copy(color = c.accent, fontSize = 12.5.sp))
                Spacer(Modifier.width(8.dp))
                Text(
                    cite.title ?: cite.url,
                    style = DsType.label.copy(color = c.accent, fontSize = 12.5.sp),
                    maxLines = 1
                )
            }
        }
    }
}
