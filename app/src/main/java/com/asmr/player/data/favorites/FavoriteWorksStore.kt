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

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _works.value = decode(p.getString(KEY, null))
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
        return next.any { it.rj == key }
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
        save(_works.value.filterNot { it.rj == key })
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
                )
            }
        }.getOrDefault(emptyList())
    }
}
