package com.local.dsapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.dsapp.data.Store
import com.local.dsapp.ui.DsIcon
import com.local.dsapp.ui.DsTheme
import com.local.dsapp.ui.DsType
import com.local.dsapp.ui.IconKind
import com.local.dsapp.ui.LocalDsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一条收藏：所属对话 + 那条回答 + 它的提问（用来做预览） */
data class FavItem(
    val msgId: String,
    val question: String,
    val answer: String
)

data class FavGroup(
    val sessionId: String,
    val title: String,
    val items: List<FavItem>
)

/**
 * 收藏夹：两级列表。
 * 一级按对话分组（标题 + 收藏条数），二级是这条对话里的收藏，点一条跳到原文。
 */
class FavoritesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DsTheme(dark = isSystemInDarkTheme()) { FavoritesScreen(this) }
        }
    }
}

@Composable
private fun FavoritesScreen(activity: ComponentActivity) {
    val c = LocalDsColors.current
    // null = 还在读
    var groups by remember { mutableStateOf<List<FavGroup>?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        groups = withContext(Dispatchers.IO) { loadFavorites(activity) }
    }

    BackHandler(enabled = openId != null) { openId = null }

    val openGroup = groups?.firstOrNull { it.sessionId == openId }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 顶栏：二级时左边是返回箭头
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (openGroup != null) {
                Box(
                    Modifier
                        .clickable { openId = null }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    DsIcon(IconKind.ChevronLeft, size = 22.dp, tint = c.text, stroke = 1.9f)
                }
            } else {
                Spacer(Modifier.width(14.dp))
            }
            Text(
                openGroup?.title?.ifBlank { "新对话" } ?: "收藏夹",
                style = DsType.title.copy(color = c.text, fontSize = 16.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (openGroup != null) {
                Text(
                    "${openGroup.items.size} 条",
                    style = DsType.label.copy(color = c.textTertiary, fontSize = 12.sp),
                    modifier = Modifier.padding(end = 16.dp)
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(c.divider)
        )

        when {
            groups == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("读取中…", style = DsType.body.copy(color = c.textTertiary, fontSize = 14.sp))
            }

            groups!!.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DsIcon(IconKind.Bookmark, size = 34.dp, tint = c.textTertiary, stroke = 1.4f)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "还没有收藏。在回答下面点书签图标即可收藏",
                        style = DsType.body.copy(color = c.textTertiary, fontSize = 13.5.sp)
                    )
                }
            }

            openGroup == null -> LazyColumn(Modifier.fillMaxSize()) {
                items(groups!!, key = { it.sessionId }) { g ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { openId = g.sessionId }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                g.title.ifBlank { "新对话" },
                                style = DsType.body.copy(color = c.text, fontSize = 17.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${g.items.size} 条收藏",
                                style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp)
                            )
                        }
                        DsIcon(IconKind.ChevronRight, size = 16.dp, tint = c.textTertiary)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp)
                            .height(1.dp)
                            .background(c.divider.copy(alpha = 0.6f))
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }

            else -> LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 14.dp, end = 14.dp, top = 12.dp, bottom = 20.dp
                )
            ) {
                items(openGroup.items, key = { it.msgId }) { item ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surface)
                            .clickable {
                                activity.startActivity(
                                    Intent(activity, MainActivity::class.java).apply {
                                        putExtra("sessionId", openGroup.sessionId)
                                        putExtra("msgId", item.msgId)
                                        addFlags(
                                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        )
                                    }
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            "问：" + item.question.replace("\n", " ").take(80),
                            style = DsType.label.copy(color = c.textSecondary, fontSize = 12.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            item.answer.replace("\n", " ").take(160),
                            style = DsType.body.copy(color = c.text, fontSize = 14.sp, lineHeight = 21.sp),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** 扫一遍所有会话，把收藏的回答按对话分组 */
private fun loadFavorites(ctx: Context): List<FavGroup> {
    return Store(ctx).sessions().mapNotNull { s ->
        val byId = s.messages.associateBy { it.id }
        val items = s.messages
            .filter { it.favorited && !it.isUser }
            .sortedByDescending { it.createdAt }
            .map { m ->
                FavItem(
                    msgId = m.id,
                    question = m.parentId?.let { byId[it]?.text }.orEmpty(),
                    answer = m.plainText
                )
            }
        if (items.isEmpty()) null else FavGroup(s.id, s.title, items)
    }
}
