package com.local.dsapp.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.dsapp.data.Attachment
import com.local.dsapp.data.Session
import java.io.File

/** txt 预览最多显示这么多字符，再长就没意义了 */
private const val TXT_PREVIEW_CHARS = 8000

/**
 * 附件预览：图片全屏看，txt 显示前 8000 字。
 * 底部两个动作：下载（系统「另存为」，不申请存储权限）、分享（选一个对话，把附件塞进它的输入框）。
 */
@Composable
fun AttachmentPreviewDialog(
    attachment: Attachment,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onToast: (String) -> Unit
) {
    val c = LocalDsColors.current
    val ctx = LocalContext.current
    val isImage = attachment.isImage
    val isText = !isImage && (attachment.mime.startsWith("text/") || attachment.name.endsWith(".txt", true))

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(if (isImage) "image/jpeg" else "text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val src = File(attachment.path)
                require(src.exists()) { "文件已不存在" }
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { it.copyTo(out) }
                }
            }.onSuccess { onToast("已保存") }
                .onFailure { onToast("保存失败：${it.message}") }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(if (isImage) Color(0xFF000000) else c.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                // 图片全屏时点空白处退出
                .pointerInput(Unit) { detectTapGestures { onClose() } }
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        attachment.name,
                        style = DsType.label.copy(
                            color = if (isImage) Color.White else c.text,
                            fontSize = 13.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isImage) Color(0x33FFFFFF) else c.surfaceAlt)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        DsIcon(
                            IconKind.Close,
                            size = 16.dp,
                            tint = if (isImage) Color.White else c.text,
                            stroke = 1.8f
                        )
                    }
                }

                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // 内容区自己吃掉点击，免得点图也退出
                        .pointerInput(Unit) { detectTapGestures { } },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isImage -> {
                            val bmp = remember(attachment.path) {
                                android.graphics.BitmapFactory.decodeFile(attachment.path)
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = attachment.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            } else {
                                Text(
                                    "这张图已经不在本地了（可能是导入的旧会话）",
                                    style = DsType.body.copy(color = Color(0xFFBBBBBB), fontSize = 14.sp)
                                )
                            }
                        }

                        isText -> {
                            val body = remember(attachment.path) {
                                runCatching {
                                    val f = File(attachment.path)
                                    if (!f.exists()) null
                                    else f.readText().take(TXT_PREVIEW_CHARS)
                                }.getOrNull()
                            }
                            if (body == null) {
                                Text(
                                    "这个文件已经不在本地了",
                                    style = DsType.body.copy(color = c.textTertiary, fontSize = 14.sp)
                                )
                            } else {
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 18.dp)
                                ) {
                                    Text(
                                        body,
                                        style = DsType.body.copy(
                                            color = c.text,
                                            fontSize = 13.5.sp,
                                            lineHeight = 21.sp,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    )
                                    Text(
                                        if (body.length >= TXT_PREVIEW_CHARS) "只预览前 $TXT_PREVIEW_CHARS 字" else "",
                                        style = DsType.label.copy(color = c.textTertiary, fontSize = 11.sp),
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                DsIcon(IconKind.File, size = 44.dp, tint = c.textTertiary, stroke = 1.4f)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "这种文件不能预览，可以下载或分享",
                                    style = DsType.body.copy(color = c.textSecondary, fontSize = 14.sp)
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PreviewAction("下载", IconKind.File, Modifier.weight(1f), isImage) {
                        runCatching { saveLauncher.launch(attachment.name) }
                    }
                    PreviewAction("分享到对话", IconKind.Share, Modifier.weight(1f), isImage) {
                        onShare()
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewAction(
    label: String,
    icon: IconKind,
    modifier: Modifier = Modifier,
    onDark: Boolean,
    onClick: () -> Unit
) {
    val c = LocalDsColors.current
    val bg = if (onDark) Color(0x26FFFFFF) else c.surfaceAlt
    val fg = if (onDark) Color.White else c.text
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DsIcon(icon, size = 18.dp, tint = fg, stroke = 1.6f)
        Spacer(Modifier.width(6.dp))
        Text(label, style = DsType.body.copy(color = fg, fontSize = 14.sp))
    }
}

/** 分享目标：选一个对话，附件会填进它的输入框 */
@Composable
fun SharePickerDialog(
    sessions: List<Session>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    val c = LocalDsColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(c.surface)
        ) {
            Text(
                "分享到对话",
                style = DsType.title.copy(color = c.text, fontSize = 16.5.sp),
                modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 10.dp)
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.divider)
            )
            if (sessions.isEmpty()) {
                Text(
                    "还没有其它对话",
                    style = DsType.body.copy(color = c.textTertiary, fontSize = 14.sp),
                    modifier = Modifier.padding(18.dp)
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(sessions, key = { it.id }) { s ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(s.id) }
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DsIcon(IconKind.Turns, size = 17.dp, tint = c.textSecondary, stroke = 1.5f)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                s.title.ifBlank { "新对话" },
                                style = DsType.body.copy(color = c.text, fontSize = 14.5.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    "取消",
                    style = DsType.body.copy(color = c.textSecondary, fontSize = 14.5.sp),
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}
