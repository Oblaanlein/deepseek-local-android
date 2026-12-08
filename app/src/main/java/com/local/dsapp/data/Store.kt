package com.local.dsapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地存储。官方网页版用 IndexedDB，这里用 SharedPreferences 存 JSON：
 * 一条索引（id / 标题 / 更新时间）+ 每条会话一个 key。
 * 结构保持和官方一致，将来要换成 Room 或加分支树都不用改上层。
 */
class Store(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("dsapp-sessions", Context.MODE_PRIVATE)

    /**
     * id 索引缓存。
     *
     * 原来 save() / delete() 里都调 sessions()，而 sessions() 会把**每个会话的 JSON 全解析一遍**——
     * 一次保存等于把整个数据库重读一次，删除一个对话要卡好几百毫秒（大会话几十 MB）。
     * 索引只是一串 id，缓存在内存里就够了，写入时同步维护。
     */
    private var indexCache: MutableList<String>? = null

    @Synchronized
    private fun index(): MutableList<String> {
        indexCache?.let { return it }
        val raw = prefs.getString(KEY_INDEX, null)
        val arr = runCatching { JSONArray(raw ?: "[]") }.getOrNull() ?: JSONArray()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optString(i).takeIf { it.isNotEmpty() }?.let { id -> list.add(id) }
        }
        indexCache = list
        return list
    }

    private fun writeIndex() {
        prefs.edit().putString(KEY_INDEX, JSONArray(index()).toString()).apply()
    }

    fun sessions(): List<Session> = index().mapNotNull { load(it) }.sortedByDescending { it.updatedAt }

    fun load(id: String): Session? {
        val raw = prefs.getString(key(id), null) ?: return null
        return runCatching { sessionFromJson(JSONObject(raw)) }.getOrNull()
    }

    @Synchronized
    fun save(session: Session) {
        prefs.edit().putString(key(session.id), session.toJson().toString()).apply()
        val ids = index()
        if (!ids.contains(session.id)) {
            ids.add(0, session.id)
            writeIndex()
        }
    }

    @Synchronized
    fun delete(id: String) {
        index().remove(id)
        prefs.edit().remove(key(id)).apply()
        writeIndex()
    }

    /** 批量删除：索引只写一次，比逐个 delete 少一半 IO */
    @Synchronized
    fun deleteAll(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val set = ids.toHashSet()
        index().removeAll(set)
        val editor = prefs.edit()
        set.forEach { editor.remove(key(it)) }
        editor.putString(KEY_INDEX, JSONArray(index()).toString())
        editor.apply()
    }

    fun clear() {
        indexCache = null
        prefs.edit().clear().apply()
    }

    private fun key(id: String) = "s_$id"

    private companion object {
        const val KEY_INDEX = "index"
    }
}

/** 应用设置（API Key 单独放一个 prefs，方便以后换 EncryptedSharedPreferences） */
class Settings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("dsapp-settings", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("apiKey", "") ?: ""
        set(v) = prefs.edit().putString("apiKey", v).apply()

    /** 模型：deepseek-flash / deepseek-v4-pro */
    var model: String
        get() = prefs.getString("model", MODEL_FLASH) ?: MODEL_FLASH
        set(v) = prefs.edit().putString("model", v).apply()

    /** 长用户消息自动折叠（超出可视高度时截断 + 淡出 + 下箭头） */
    var autoCollapseLong: Boolean
        get() = prefs.getBoolean("autoCollapseLong", true)
        set(v) = prefs.edit().putBoolean("autoCollapseLong", v).apply()

    /** 朗读音色：stella（海星，女声）/ tide（暗潮，男声） */
    var voice: String
        get() = prefs.getString("voice", "stella") ?: "stella"
        set(v) = prefs.edit().putString("voice", v).apply()

    /** 思考结束后自动收起思考过程 */
    var autoCollapseThinking: Boolean
        get() = prefs.getBoolean("autoCollapse", true)
        set(v) = prefs.edit().putBoolean("autoCollapse", v).apply()

    /** 是否显示每条回答的 token 用量 */
    var showUsage: Boolean
        get() = prefs.getBoolean("showUsage", true)
        set(v) = prefs.edit().putBoolean("showUsage", v).apply()

    /** 星级评分上限 1..5 */
    var ratingMax: Int
        get() = prefs.getInt("ratingMax", 5).coerceIn(1, 5)
        set(v) = prefs.edit().putInt("ratingMax", v.coerceIn(1, 5)).apply()

    /** 点一下星星时的默认评分，不会超过上限 */
    var ratingDefault: Int
        get() = prefs.getInt("ratingDefault", 5).coerceIn(1, ratingMax)
        set(v) = prefs.edit().putInt("ratingDefault", v.coerceIn(1, ratingMax)).apply()

    /** 轮次栏滚动条样式：0 = 宽条（默认），1 = 细线 + 方块把手 */
    var scrollBarStyle: Int
        get() = prefs.getInt("scrollBarStyle", 0)
        set(v) = prefs.edit().putInt("scrollBarStyle", v).apply()

    /** 0 = 跟随系统，1 = 亮，2 = 暗 */
    var themeMode: Int
        get() = prefs.getInt("themeMode", 0)
        set(v) = prefs.edit().putInt("themeMode", v).apply()
}
