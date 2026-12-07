package com.local.dsapp.ui

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.dsapp.data.Attachment
import com.local.dsapp.data.Session
import kotlinx.coroutines.delay
import java.io.File

/** 预览最多显示这么多字符 */
private const val TEXT_PREVIEW_CHARS = 20000

/** 能当文本预览的扩展名（模型产出的 md / 脚本 / 配置都算） */
private val TEXT_EXTS = setOf(
    "txt", "md", "markdown", "json", "jsonl", "js", "jsx", "mjs", "ts", "tsx",
    "html", "htm", "css", "scss", "less", "cmd", "bat", "sh", "ps1", "py",
    "java", "kt", "kts", "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "php",
    "rb", "lua", "sql", "xml", "yml", "yaml", "toml", "ini", "conf", "cfg",
    "log", "csv", "tsv", "gradle", "properties", "gitignore", "env", "vue"
)

fun attachmentExt(a: Attachment): String =
    a.name.substringAfterLast('.', "").lowercase().ifBlank { "file" }

fun isPreviewableText(a: Attachment): Boolean {
    if (a.isImage) return false
    return attachmentExt(a) in TEXT_EXTS || a.mime.startsWith("text/")
}

/** 文件类型徽标：圆角方块 + 后缀名，颜色随类型变 */
@Composable
fun FileBadge(ext: String, size: androidx.compose.ui.unit.Dp = 38.dp) {
    val color = when (ext) {
        "pdf" -> Color(0xFFE0533D)
        "doc", "docx", "rtf" -> Color(0xFF3B7DD8)
        "xls", "xlsx", "csv", "tsv" -> Color(0xFF2E9E5B)
        "ppt", "pptx" -> Color(0xFFE07B39)
        "zip", "rar", "7z", "tar", "gz" -> Color(0xFFB08A2E)
        "md", "markdown" -> Color(0xFF7A5AF8)
        "js", "jsx", "ts", "tsx", "vue" -> Color(0xFFD6A700)
        "html", "htm", "css", "scss" -> Color(0xFFE0533D)
        "py", "java", "kt", "kts", "c", "h", "cpp", "go", "rs", "cs", "php",
        "rb", "sh", "cmd", "bat", "ps1", "lua" -> Color(0xFF5B8DEF)
        "json", "yml", "yaml", "xml", "toml", "ini", "conf" -> Color(0xFF2F9E9E)
        "txt", "log" -> Color(0xFF5B8DEF)
        else -> Color(0xFF8A8F99)
    }
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            ext.take(4).uppercase(),
            style = DsType.label.copy(color = Color.White, fontSize = (size.value * 0.26f).sp),
            maxLines = 1
        )
    }
}

fun fmtSize(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.2fKB", bytes / 1024f)
    else -> String.format("%.1fMB", bytes / 1048576f)
}

/**
 * 附件预览：图片左右滑动切换，文本类（txt/md/代码）显示前 2 万字并支持长按复制。
 * 下载直接写进系统相册/下载目录，不再弹「另存为」。
 */
@Composable
fun AttachmentPreviewDialog(
    items: List<Attachment>,
    startIndex: Int,
    onClose: () -> Unit,
    onShare: (Attachment) -> Unit
) {
    if (items.isEmpty()) return
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex)) { items.size }
    val safePage = pager.currentPage.coerceIn(0, items.lastIndex)
    val current = items[safePage]

    // 预览是独立窗口，主界面的 toast 被它挡住，所以自己画一个
    var toastText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toastText) {
        if (toastText != null) {
            delay(1800)
            toastText = null
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0B0C))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (items.size > 1) {
                        Text(
                            "${safePage + 1}/${items.size}",
                            style = DsType.label.copy(color = Color(0xFFBBBBBB), fontSize = 13.sp)
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        current.name,
                        style = DsType.label.copy(color = Color.White, fontSize = 13.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0x33FFFFFF))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        DsIcon(IconKind.Close, size = 16.dp, tint = Color.White, stroke = 1.8f)
                    }
                }

                HorizontalPager(
                    state = pager,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { page ->
                    val a = items[page]
                    when {
                        a.isImage -> {
                            val bmp = remember(a.path) {
                                android.graphics.BitmapFactory.decodeFile(a.path)
                            }
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = a.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                } else {
                                    Text(
                                        "这张图已经不在本地了（可能是导入的旧会话）",
                                        style = DsType.body.copy(color = Color(0xFFAAAAAA), fontSize = 14.sp)
                                    )
                                }
                            }
                        }

                        isPreviewableText(a) -> {
                            val body = remember(a.path) {
                                runCatching {
                                    val f = File(a.path)
                                    if (f.exists()) f.readText().take(TEXT_PREVIEW_CHARS) else null
                                }.getOrNull()
                            }
                            if (body == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "这个文件已经不在本地了",
                                        style = DsType.body.copy(color = Color(0xFFAAAAAA), fontSize = 14.sp)
                                    )
                                }
                            } else {
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF17181A))
                                        .padding(12.dp)
                                ) {
                                    // 只读文本框：进来自动全选，可以拖动端点重新框选，
                                    // 选中后系统会浮出「复制」菜单
                                    val tv = remember(a.path, body) {
                                        mutableStateOf(
                                            TextFieldValue(
                                                text = body,
                                                selection = TextRange(0, body.length)
                                            )
                                        )
                                    }
                                    BasicTextField(
                                        value = tv.value,
                                        onValueChange = { tv.value = it },
                                        readOnly = true,
                                        textStyle = DsType.body.copy(
                                            color = Color(0xFFE8E8E8),
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        cursorBrush = SolidColor(Color.Transparent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    )
                                    Text(
                                        if (body.length >= TEXT_PREVIEW_CHARS) {
                                            "只预览前 $TEXT_PREVIEW_CHARS 字 · 已全选，可拖动选择"
                                        } else {
                                            "已全选，可拖动选择"
                                        },
                                        style = DsType.label.copy(color = Color(0xFF888888), fontSize = 11.sp),
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                            }
                        }

                        else -> {
                            Column(
                                Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                FileBadge(attachmentExt(a), 56.dp)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "这种文件不能预览，可以下载或分享",
                                    style = DsType.body.copy(color = Color(0xFFAAAAAA), fontSize = 14.sp)
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PreviewAction("下载", IconKind.File, Modifier.weight(1f)) {
                        toastText = runCatching { saveAttachment(ctx, current) }
                            .getOrElse { "保存失败：${it.message}" }
                    }
                    PreviewAction("分享到对话", IconKind.Share, Modifier.weight(1f)) {
                        onShare(current)
                    }
                }
            }

            toastText?.let { msg ->
                Text(
                    msg,
                    style = DsType.label.copy(color = Color(0xFF111111), fontSize = 13.sp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 78.dp, start = 24.dp, end = 24.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xF2FFFFFF))
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
private fun PreviewAction(
    label: String,
    icon: IconKind,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x26FFFFFF))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DsIcon(icon, size = 18.dp, tint = Color.White, stroke = 1.6f)
        Spacer(Modifier.width(6.dp))
        Text(label, style = DsType.body.copy(color = Color.White, fontSize = 14.sp))
    }
}

/**
 * 直接落盘：图片进相册（Pictures/dsapp），其它进 Download/dsapp。
 * Android 10+ 走 MediaStore，不需要权限、也不弹选择框。
 */
private fun saveAttachment(ctx: android.content.Context, a: Attachment): String {
    val src = File(a.path)
    if (!src.exists()) return "文件已不存在"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val isImg = a.isImage
        val collection = if (isImg) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, a.name)
            put(
                MediaStore.MediaColumns.MIME_TYPE,
                if (isImg) "image/jpeg" else a.mime.ifBlank { "application/octet-stream" }
            )
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                if (isImg) "${Environment.DIRECTORY_PICTURES}/dsapp"
                else "${Environment.DIRECTORY_DOWNLOADS}/dsapp"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = ctx.contentResolver.insert(collection, values)
            ?: return "保存失败：无法创建文件"
        try {
            ctx.contentResolver.openOutputStream(uri)?.use { out ->
                src.inputStream().use { it.copyTo(out) }
            } ?: throw IllegalStateException("打不开输出流")
        } catch (t: Throwable) {
            runCatching { ctx.contentResolver.delete(uri, null, null) }
            return "保存失败：${t.message}"
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        ctx.contentResolver.update(uri, values, null, null)
        return if (isImg) "已保存到相册（Pictures/dsapp）" else "已保存到 Download/dsapp"
    }

    // Android 9 及以下：写应用自己的外部目录，不需要权限
    val dir = File(
        ctx.getExternalFilesDir(
            if (a.isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
        ),
        "dsapp"
    ).apply { mkdirs() }
    val dest = File(dir, a.name)
    src.copyTo(dest, overwrite = true)
    return "已保存到 ${dest.absolutePath}"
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
