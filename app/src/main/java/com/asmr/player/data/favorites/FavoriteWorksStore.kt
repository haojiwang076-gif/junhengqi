package com.asmr.player.data.favorites

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 收藏的一个作品（整部作品，而不是单个音频）。 */
data class FavoriteWork(
    val rj: String = "",
    val title: String = "",
    val cv: String = "",
    val circle: String = "",
    val coverUrl: String = "",
    /** 来源：AsmrOne / JapaneseAsmr，打开详情时使用 */
    val sourceName: String = "",
    val addedAt: Long = 0L,
    /** asmr.one 上的进度标记：marked/listening/listened/replay/postponed，本地收藏为空 */
    val progress: String = "",
)

/**
 * 作品收藏：保存在 SharedPreferences 里的 JSON 列表，最新收藏在前。
 * 在 [com.asmr.player.AsmrApp.onCreate] 里初始化。
 */
object FavoriteWorksStore {
    private const val PREFS = "favorite_works"
    private const val KEY = "works_json"
    private val gson = Gson()
    private var prefs: SharedPreferences? = null
    private val _works = MutableStateFlow<List<FavoriteWork>>(emptyList())
    val works: StateFlow<List<FavoriteWork>> = _works.asStateFlow()
    private const val KEY_SORT_NEWEST = "sort_newest_first"
    private val _sortNewestFirst = MutableStateFlow(true)
    /** 收藏页排序：true = 收藏时间从新到旧，false = 从旧到新 */
    val sortNewestFirst: StateFlow<Boolean> = _sortNewestFirst.asStateFlow()

    fun setSortNewestFirst(newestFirst: Boolean) {
        _sortNewestFirst.value = newestFirst
        prefs?.edit()?.putBoolean(KEY_SORT_NEWEST, newestFirst)?.apply()
    }

    /** 用户在 App 里点收藏/取消收藏时回调（用于同步到 asmr.one）。 */
    @Volatile
    var onUserToggled: ((FavoriteWork, Boolean) -> Unit)? = null

    /** 合并从 asmr.one 拉下来的作品：没收藏的加进来，已收藏的补全信息和进度。返回新加入的数量。 */
    fun mergeRemote(remote: List<FavoriteWork>): Int {
        if (remote.isEmpty()) return 0
        val current = _works.value.toMutableList()
        var added = 0
        val newOnes = mutableListOf<FavoriteWork>()
        for (work in remote) {
            val key = normalizeRj(work.rj)
            if (key.isBlank()) continue
            val index = current.indexOfFirst { it.rj == key }
            if (index < 0) {
                newOnes += work.copy(rj = key, title = cleanTitle(work.title), coverUrl = cleanCover(work.coverUrl))
                added++
            } else {
                val old = current[index]
                current[index] = old.copy(
                    title = cleanTitle(old.title).ifBlank { cleanTitle(work.title) },
                    cv = old.cv.ifBlank { work.cv },
                    circle = old.circle.ifBlank { work.circle },
                    coverUrl = cleanCover(old.coverUrl).ifBlank { cleanCover(work.coverUrl) },
                    sourceName = old.sourceName.ifBlank { work.sourceName },
                    progress = work.progress.ifBlank { old.progress },
                )
            }
        }
        save(newOnes + current)
        return added
    }

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _works.value = decode(p.getString(KEY, null))
        _sortNewestFirst.value = p.getBoolean(KEY_SORT_NEWEST, true)
    }

    fun normalizeRj(rj: String?): String = rj?.trim()?.uppercase().orEmpty()

    /** 详情页加载前的占位标题（"专辑"/"Album"）不能当作作品标题保存。 */
    private fun cleanTitle(title: String?): String =
        title?.trim().orEmpty().takeUnless { it in setOf("专辑", "Album") }.orEmpty()

    private fun cleanCover(url: String?): String =
        url?.trim().orEmpty().takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty()

    fun isFavorite(rj: String?): Boolean {
        val key = normalizeRj(rj)
        return key.isNotBlank() && _works.value.any { it.rj == key }
    }

    /** 切换收藏状态，返回切换后是否为已收藏。 */
    fun toggle(work: FavoriteWork): Boolean {
        val key = normalizeRj(work.rj)
        if (key.isBlank()) return false
        val current = _works.value
        val next = if (current.any { it.rj == key }) {
            current.filterNot { it.rj == key }
        } else {
            listOf(
                work.copy(
                    rj = key,
                    title = cleanTitle(work.title),
                    coverUrl = cleanCover(work.coverUrl),
                    addedAt = System.currentTimeMillis()
                )
            ) + current
        }
        save(next)
        val nowFavorite = next.any { it.rj == key }
        runCatching { onUserToggled?.invoke(next.firstOrNull { it.rj == key } ?: work.copy(rj = key), nowFavorite) }
        return nowFavorite
    }

    /** 用详情页加载到的信息补全已收藏作品里缺的标题/封面/声优/社团（不改变收藏状态和来源）。 */
    fun fillMissing(rj: String, title: String, cv: String, circle: String, coverUrl: String) {
        val key = normalizeRj(rj)
        val current = _works.value
        val index = current.indexOfFirst { it.rj == key }
        if (index < 0) return
        val old = current[index]
        val updated = old.copy(
            title = cleanTitle(old.title).ifBlank { cleanTitle(title) },
            cv = old.cv.ifBlank { cv },
            circle = old.circle.ifBlank { circle },
            coverUrl = cleanCover(old.coverUrl).ifBlank { cleanCover(coverUrl) },
        )
        if (updated == old) return
        save(current.toMutableList().also { it[index] = updated })
    }

    fun remove(rj: String) {
        val key = normalizeRj(rj)
        val removed = _works.value.firstOrNull { it.rj == key } ?: return
        save(_works.value.filterNot { it.rj == key })
        runCatching { onUserToggled?.invoke(removed, false) }
    }

    private fun save(list: List<FavoriteWork>) {
        _works.value = list
        prefs?.edit()?.putString(KEY, gson.toJson(list))?.apply()
    }

    private fun decode(json: String?): List<FavoriteWork> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<FavoriteWork?>>() {}.type
            val raw: List<FavoriteWork?> = gson.fromJson(json, type) ?: emptyList()
            @Suppress("SENSELESS_COMPARISON")
            raw.filterNotNull().filter { it.rj != null && it.rj.isNotBlank() }.map {
                FavoriteWork(
                    rj = it.rj,
                    title = it.title ?: "",
                    cv = it.cv ?: "",
                    circle = it.circle ?: "",
                    coverUrl = it.coverUrl ?: "",
                    sourceName = it.sourceName ?: "",
                    addedAt = it.addedAt,
                    progress = it.progress ?: "",
                )
            }
        }.getOrDefault(emptyList())
    }
}
