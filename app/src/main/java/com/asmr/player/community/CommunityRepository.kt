package com.asmr.player.community

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.asmr.player.BuildConfig
import com.asmr.player.data.local.db.dao.TrackDao
import com.asmr.player.data.lyrics.LyricsTargetContext
import com.asmr.player.data.lyrics.ManualLyricsSourceRepository
import com.asmr.player.playback.PlayerConnection
import com.asmr.player.util.SubtitleParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal fun trackKey(target: LyricsTargetContext): String {
    val identity = target.relativePathNoExt.ifBlank { target.group + "/" + target.title }
    return digest(identity.toByteArray())
}

private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    .joinToString("") { "%02x".format(it) }

internal data class Edition(val id: String, val language: String, val credit: String, val ext: String,
                            val uses: Int, val likes: Int, val liked: Boolean)

@Singleton
class CommunityRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tracks: TrackDao,
    private val bindings: ManualLyricsSourceRepository,
    private val player: PlayerConnection
) {
    private val http = OkHttpClient.Builder().followRedirects(false).build()
    private val prefs = context.getSharedPreferences("community-subtitle-session", Context.MODE_PRIVATE)
    private fun post(path: String, data: JSONObject, token: String? = null): String {
        val request = Request.Builder().url(BuildConfig.COMMUNITY_URL + path)
            .header("Accept", "application/json")
            .header("apikey", BuildConfig.COMMUNITY_KEY)
            .post(data.toString().toRequestBody("application/json".toMediaType()))
        token?.let { request.header("Authorization", "Bearer " + it) }
        http.newCall(request.build()).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP " + it.code)
            return it.body?.string().orEmpty()
        }
    }

    @Synchronized private fun accessToken(): String {
        val now = System.currentTimeMillis() / 1000
        val existing = prefs.getString("access", null)
        if (existing != null && prefs.getLong("expires", 0) > now + 60) return existing
        val refresh = prefs.getString("refresh", null)
        val session = JSONObject(if (refresh == null) post("/auth/v1/signup", JSONObject())
            else post("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh)))
        val token = session.getString("access_token")
        check(prefs.edit().putString("access", token).putString("refresh", session.getString("refresh_token"))
            .putLong("expires", now + session.getLong("expires_in")).commit())
        return token
    }

    private fun rpc(name: String, args: JSONObject) = post("/rest/v1/rpc/tide_" + name, args, accessToken())
    private fun query(work: String, target: LyricsTargetContext) = JSONObject().put("w", work).put("t", trackKey(target))

    internal suspend fun list(work: String, target: LyricsTargetContext, rating: Boolean) = withContext(Dispatchers.IO) {
        val rows = JSONArray(rpc("list", query(work, target).put("by_rating", rating)))
        List(rows.length()) { i ->
            val r = rows.getJSONObject(i)
            Edition(UUID.fromString(r.getString("id")).toString(), r.getString("language"), r.getString("credit"),
                r.getString("ext"), r.getInt("users_30d"), r.getInt("likes"), r.getBoolean("liked"))
        }
    }

    internal suspend fun upload(work: String, target: LyricsTargetContext, uri: Uri, language: String, credit: String) =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }.orEmpty()
            val ext = name.substringAfterLast('.').lowercase()
            require(ext in setOf("lrc","vtt","srt")) { "LRC / SRT / VTT" }
            val bytes = ByteArrayOutputStream()
            resolver.openInputStream(uri)!!.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    require(bytes.size() + count <= 524288) { "512 KiB" }
                    bytes.write(buffer, 0, count)
                }
            }
            val body = bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
            require(SubtitleParser.parseText(ext, body).isNotEmpty()) { "Invalid subtitles" }
            rpc("upload", query(work,target).put("lang",language.trim()).put("author_name",credit.trim())
                .put("fmt",ext).put("subtitle_text",body))
        }

    internal suspend fun select(target: LyricsTargetContext, edition: Edition): Boolean {
        withContext(Dispatchers.IO) {
            require(edition.ext in setOf("lrc","vtt","srt"))
            val body = JSONTokener(rpc("read", JSONObject().put("sid",edition.id))).nextValue() as? String
                ?: throw IOException("Unavailable")
            require(SubtitleParser.parseText(edition.ext, body).isNotEmpty())
            val bytes = body.toByteArray()
            val dir = File(context.filesDir,"community-subtitles").apply { mkdirs() }
            val file = File(dir, digest(bytes) + "." + edition.ext)
            if (!file.exists()) {
                val temp = File.createTempFile("subtitle-", ".tmp", dir)
                try { temp.writeBytes(bytes); check(temp.renameTo(file) || file.exists()) } finally { temp.delete() }
            }
            bindings.upsert(target, Uri.fromFile(file).toString())
            val trackId = tracks.getTrackByPathOnce(target.mediaId)?.id ?: target.trackId
            if (trackId > 0) tracks.allowSubtitleAutoImportForTracks(listOf(trackId))
        }
        withContext(Dispatchers.Main) { player.requestLyricsReload() }
        return withContext(Dispatchers.IO) {
            try {
                rpc("use", JSONObject().put("sid", edition.id))
                true
            } catch (_: IOException) {
                false
            }
        }
    }

    internal suspend fun like(edition: Edition) = withContext(Dispatchers.IO) {
        rpc("like", JSONObject().put("sid",edition.id).put("value",!edition.liked))
    }
}
