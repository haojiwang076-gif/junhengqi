package com.asmr.player.community

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.asmr.player.data.lyrics.LyricsTargetContext
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@HiltViewModel
class CommunityViewModel @Inject constructor(val repository: CommunityRepository) : ViewModel()

@Composable
internal fun CommunityDialog(
    work: String,
    tracks: List<LyricsTargetContext>,
    onSelected: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val repo = hiltViewModel<CommunityViewModel>().repository
    var selected by remember(work) { mutableIntStateOf(0) }
    val track = tracks.getOrNull(selected)
    var rating by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var editions by remember(track, rating) { mutableStateOf(emptyList<Edition>()) }
    var language by remember { mutableStateOf("简体中文") }
    var credit by remember { mutableStateOf("") }
    var notice by remember(track) { mutableStateOf("") }
    var fetching by remember(track, rating) { mutableStateOf(true) }
    var loadError by remember(track, rating) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun act(task: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { notice = task(); refresh++ }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { notice = "操作未完成 · " + e.localizedMessage.orEmpty() }
            finally { busy = false }
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && track != null) act {
            repo.upload(work, track, uri, language, credit)
            "已上传"
        }
    }
    LaunchedEffect(track,rating,refresh) {
        if (track != null) {
            fetching = true
            loadError = null
            try { editions = repo.list(work,track,rating) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { loadError = "加载失败 · " + e.localizedMessage.orEmpty() }
            finally { fetching = false }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("社区字幕") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (track == null) Text("暂无可匹配的音轨")
                else {
                    Box {
                        TextButton(onClick = { menu = true }, enabled = !busy) {
                            Text("音轨 · " + listOf(track.group,track.title).filter { it.isNotBlank() }.joinToString(" / "))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            tracks.forEachIndexed { i,target ->
                                DropdownMenuItem(text = { Text(listOf(target.group,target.title).filter { it.isNotBlank() }.joinToString(" / ")) },
                                    onClick = { selected = i; menu = false })
                            }
                        }
                    }
                    Row {
                        FilterChip(selected = !rating, onClick = { rating = false }, enabled = !busy, label = { Text("最多使用") })
                        Spacer(Modifier.width(8.dp))
                        FilterChip(selected = rating, onClick = { rating = true }, enabled = !busy, label = { Text("好评优先") })
                    }
                    if (fetching) LinearProgressIndicator()
                    else if (loadError != null) {
                        Text(loadError.orEmpty())
                        TextButton(onClick = { refresh++ }) { Text("重新加载") }
                    } else if (editions.isEmpty()) Text("暂无已发布译本")
                    editions.forEach { edition ->
                        Text(edition.language + " · " + edition.credit)
                        Text("近30天 " + edition.uses + " 人使用 · " + edition.likes + " 人点赞")
                        Row {
                            TextButton(enabled = !busy, onClick = { act { if (repo.select(track, edition)) {
                                onSelected()
                                "已为此音轨选用字幕"
                            } else "字幕已选用；使用统计同步失败，可再次选用重试" } }) { Text("选用") }
                            TextButton(enabled = !busy, onClick = { act { repo.like(edition); "已更新评价" } }) { Text(if (edition.liked) "取消点赞" else "点赞") }
                        }
                        HorizontalDivider()
                    }
                    OutlinedTextField(language, { language = it.take(32) }, label = { Text("字幕语言") }, singleLine = true)
                    OutlinedTextField(credit, { credit = it.take(64) }, label = { Text("译者署名") }, singleLine = true)
                    TextButton(enabled = !busy && language.isNotBlank() && credit.isNotBlank(),
                        onClick = { file.launch(arrayOf("*/*")) }) { Text("上传 LRC / SRT / VTT") }
                    if (busy) LinearProgressIndicator()
                    if (notice.isNotEmpty()) Text(notice)
                    TextButton(enabled = !busy && !fetching, onClick = { notice = ""; refresh++ }) { Text("刷新") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}
