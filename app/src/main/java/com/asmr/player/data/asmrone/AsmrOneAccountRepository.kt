package com.asmr.player.data.asmrone

import android.content.Context
import com.asmr.player.data.favorites.FavoriteWork
import com.asmr.player.data.favorites.FavoriteWorksStore
import com.asmr.player.data.remote.NetworkHeaders
import com.asmr.player.data.remote.api.Asmr200Api
import com.asmr.player.data.remote.api.AsmrOneEndpoint
import com.asmr.player.data.settings.SettingsRepository
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class AsmrOneAccountState(
    val userName: String = "",
    val loggedIn: Boolean = false,
    val busy: Boolean = false,
    val lastSyncAt: Long = 0L,
    /** 最近一次登录/同步的结果说明，直接显示给用户 */
    val message: String = "",
)

/**
 * asmr.one 账号：登录（POST /api/auth/me），并把账号里的“我的进度”（想听/在听/听过/重听/搁置）
 * 同步成 App 的作品收藏；在 App 里收藏/取消收藏时，同步回 asmr.one（标记为“想听”/删除标记）。
 */
@Singleton
class AsmrOneAccountRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val okHttpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val _state = MutableStateFlow(
        AsmrOneAccountState(
            userName = prefs.getString(KEY_USER, "").orEmpty(),
            loggedIn = !prefs.getString(KEY_TOKEN, null).isNullOrBlank(),
            lastSyncAt = prefs.getLong(KEY_LAST_SYNC, 0L),
        )
    )
    val state: StateFlow<AsmrOneAccountState> = _state.asStateFlow()

    private val token: String get() = prefs.getString(KEY_TOKEN, "").orEmpty()

    @Volatile
    private var started = false

    /** 在 Application.onCreate 里调用：监听收藏变化并在启动时自动同步一次。 */
    fun start() {
        if (started) return
        started = true
        FavoriteWorksStore.onUserToggled = { work, nowFavorite -> pushFavorite(work, nowFavorite) }
        if (_state.value.loggedIn) syncNow()
    }

    fun login(name: String, password: String) {
        val userName = name.trim()
        if (userName.isBlank() || password.isBlank()) {
            _state.value = _state.value.copy(message = "请输入用户名和密码")
            return
        }
        scope.launch {
            _state.value = _state.value.copy(busy = true, message = "正在登录…")
            val result = runCatching {
                val body = JsonObject().apply {
                    addProperty("name", userName)
                    addProperty("password", password)
                }.toString().toRequestBody(jsonType)
                val request = baseRequest("auth/me").post(body).build()
                okHttpClient.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (response.code == 401 || response.code == 403) throw IOException("用户名或密码不对")
                    if (!response.isSuccessful) throw IOException("登录失败（HTTP ${response.code}）")
                    val json = JsonParser.parseString(text).asJsonObject
                    val newToken = json.str("token")
                    if (newToken.isBlank()) throw IOException("登录失败：服务器没有返回登录凭证")
                    val displayName = (json.get("user") as? JsonObject)?.str("name").orEmpty().ifBlank { userName }
                    prefs.edit().putString(KEY_TOKEN, newToken).putString(KEY_USER, displayName).apply()
                    displayName
                }
            }
            result.onSuccess { displayName ->
                _state.value = _state.value.copy(userName = displayName, loggedIn = true, busy = false, message = "登录成功")
                syncNow()
            }.onFailure { error ->
                _state.value = _state.value.copy(busy = false, message = error.readable("登录失败"))
            }
        }
    }

    fun logout() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USER).remove(KEY_LAST_SYNC).apply()
        _state.value = AsmrOneAccountState(message = "已退出登录，App 里的收藏会保留")
    }

    /** 把 asmr.one 上标记过的作品同步进 App 的收藏。 */
    fun syncNow() {
        if (!_state.value.loggedIn) return
        scope.launch {
            syncMutex.withLock {
                _state.value = _state.value.copy(busy = true, message = "正在从 asmr.one 同步…")
                val result = runCatching { pullAllProgress() }
                result.onSuccess { (total, added) ->
                    val now = System.currentTimeMillis()
                    prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
                    _state.value = _state.value.copy(
                        busy = false,
                        lastSyncAt = now,
                        message = "同步完成：asmr.one 上有 $total 部标记作品，新加入收藏 $added 部"
                    )
                }.onFailure { error ->
                    if (error is AuthExpiredException) {
                        prefs.edit().remove(KEY_TOKEN).apply()
                        _state.value = _state.value.copy(loggedIn = false, busy = false, message = "登录已过期，请重新登录")
                    } else {
                        _state.value = _state.value.copy(busy = false, message = error.readable("同步失败"))
                    }
                }
            }
        }
    }

    private suspend fun pullAllProgress(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val remote = LinkedHashMap<String, FavoriteWork>()
        for (filter in PROGRESS_FILTERS) {
            var page = 1
            while (page <= MAX_PAGES) {
                val json = getJson("review?order=updated_at&sort=desc&page=$page&filter=$filter")
                val works = (json.get("works") as? JsonArray) ?: JsonArray()
                if (works.size() == 0) break
                works.forEach { element ->
                    val work = (element as? JsonObject)?.toFavoriteWork(filter) ?: return@forEach
                    if (!remote.containsKey(work.rj)) remote[work.rj] = work
                }
                val pagination = json.get("pagination") as? JsonObject
                val total = pagination?.int("totalCount") ?: 0
                val pageSize = pagination?.int("pageSize")?.takeIf { it > 0 } ?: works.size()
                if (page * pageSize >= total) break
                page++
            }
        }
        val added = FavoriteWorksStore.mergeRemote(remote.values.toList())
        remote.size to added
    }

    private fun pushFavorite(work: FavoriteWork, nowFavorite: Boolean) {
        if (!_state.value.loggedIn) return
        val workId = work.rj.filter(Char::isDigit).trimStart('0').toLongOrNull() ?: return
        if (!work.rj.startsWith("RJ") && !work.rj.startsWith("BJ") && !work.rj.startsWith("VJ")) return
        scope.launch {
            runCatching {
                val request = if (nowFavorite) {
                    val body = JsonObject().apply {
                        addProperty("user_name", _state.value.userName)
                        addProperty("work_id", workId)
                        addProperty("progress", "marked")
                    }.toString().toRequestBody(jsonType)
                    baseRequest("review?starOnly=false&progressOnly=true").put(body).build()
                } else {
                    baseRequest("review?work_id=$workId").delete().build()
                }
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.code == 401) throw AuthExpiredException()
                    if (!response.isSuccessful && response.code != 404) {
                        throw IOException("HTTP ${response.code}")
                    }
                }
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    message = if (error is AuthExpiredException) "登录已过期，请重新登录"
                    else error.readable(if (nowFavorite) "同步收藏到 asmr.one 失败" else "在 asmr.one 取消标记失败")
                )
            }
        }
    }

    private suspend fun getJson(path: String): JsonObject {
        val request = baseRequest(path).get().build()
        return okHttpClient.newCall(request).execute().use { response ->
            if (response.code == 401) throw AuthExpiredException()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
        }
    }

    private suspend fun baseRequest(path: String): Request.Builder {
        val site = runCatching { settingsRepository.asmrOneSite.first() }.getOrDefault(AsmrOneEndpoint.MIRROR_200)
        val base = AsmrOneEndpoint.directBaseUrl(site) ?: Asmr200Api.BASE_URL
        return Request.Builder()
            .url(base.trimEnd('/') + "/" + path.trimStart('/'))
            .header("Accept", "application/json")
            .header(NetworkHeaders.HEADER_SILENT_IO_ERROR, NetworkHeaders.SILENT_IO_ERROR_ON)
            .apply { token.takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }
    }

    private fun JsonObject.toFavoriteWork(progress: String): FavoriteWork? {
        val id = int("id") ?: return null
        val rj = str("source_id").ifBlank { str("original_workno") }.ifBlank {
            "RJ" + id.toString().padStart(if (id >= 1_000_000) 8 else 6, '0')
        }
        val circle = (get("circle") as? JsonObject)?.str("name").orEmpty().ifBlank { str("name") }
        val cv = (get("vas") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.str("name")?.takeIf(String::isNotBlank) }
            ?.joinToString(" / ")
            .orEmpty()
        val cover = str("mainCoverUrl").ifBlank { str("samCoverUrl") }
        return FavoriteWork(
            rj = FavoriteWorksStore.normalizeRj(rj),
            title = str("title"),
            cv = cv,
            circle = circle,
            coverUrl = cover,
            sourceName = "AsmrOne",
            addedAt = System.currentTimeMillis(),
            progress = str("progress").ifBlank { progress },
        )
    }

    private class AuthExpiredException : IOException("登录已过期")

    private fun Throwable.readable(prefix: String): String {
        val detail = message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName
        return if (this is IOException && detail.any { it.code > 127 }) detail else "$prefix：$detail"
    }

    companion object {
        private const val PREFS = "asmr_one_account"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER = "user_name"
        private const val KEY_LAST_SYNC = "last_sync_at"
        private const val MAX_PAGES = 50
        val PROGRESS_FILTERS = listOf("marked", "listening", "listened", "replay", "postponed")

        fun progressLabel(progress: String): String = when (progress) {
            "marked" -> "想听"
            "listening" -> "在听"
            "listened" -> "听过"
            "replay" -> "重听"
            "postponed" -> "搁置"
            else -> ""
        }
    }
}

private fun JsonObject.str(key: String): String {
    val value: JsonElement = get(key) ?: return ""
    return if (value.isJsonPrimitive) value.asString.orEmpty().trim() else ""
}

private fun JsonObject.int(key: String): Int? {
    val value: JsonElement = get(key) ?: return null
    return if (value.isJsonPrimitive) runCatching { value.asInt }.getOrNull() else null
}
