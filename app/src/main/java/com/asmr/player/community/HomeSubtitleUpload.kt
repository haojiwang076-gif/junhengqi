package com.asmr.player.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.asmr.player.subtitle.communityRjPattern
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun HomeSubtitleUpload(onManual: (String) -> Unit, onClose: () -> Unit) {
    val repo = hiltViewModel<CommunityViewModel>().repository
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(emptyList<CommunityRepository.LocalSubtitle>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var rj by rememberSaveable { mutableStateOf("") }
    var credit by rememberSaveable { mutableStateOf("匿名") }
    LaunchedEffect(refresh) {
        scanning = true
        try { entries = repo.detectLocal() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { notice = "读取字幕失败 · " + e.localizedMessage.orEmpty() }
        finally { scanning = false }
    }
    AlertDialog(
        onDismissRequest = { if (!sending) onClose() },
        title = { Text("社区音频上传") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Text("选择本地字幕上传，审核后显示在对应作品的音轨下。")
                    OutlinedTextField(credit, { credit = it.take(64) }, label = { Text("译者署名") }, singleLine = true)
                    TextButton(enabled = !scanning && !sending, onClick = { refresh++ }) { Text("重新检测字幕") }
                    if (scanning || sending) LinearProgressIndicator()
                    if (!scanning && entries.isEmpty()) Text("未检测到已绑定 RJ 号的本地字幕。")
                }
                item {
                    HorizontalDivider()
                    Text("手动上传字幕文件")
                    OutlinedTextField(rj, { rj = it.trim().uppercase().take(14) }, label = { Text("作品 RJ 号") }, singleLine = true)
                    TextButton(enabled = !sending && communityRjPattern.matches(rj), onClick = { onManual(rj) }) {
                        Text("选择该作品的音轨和文件")
                    }
                }
                entries.groupBy { it.work }.forEach { (work, rows) ->
                    item { Text(work, style = MaterialTheme.typography.titleMedium) }
                    items(rows, key = { "${it.target.trackId}/${it.name}" }) { entry ->
                        TextButton(enabled = !sending && credit.isNotBlank(), onClick = {
                            sending = true
                            scope.launch {
                                try {
                                    repo.uploadLocal(entry, credit)
                                    notice = "${entry.work} · ${entry.name} 已提交审核"
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { notice = "上传失败 · " + e.localizedMessage.orEmpty() }
                                finally { sending = false }
                            }
                        }) { Text(listOf(entry.target.group, entry.name).filter { it.isNotBlank() }.joinToString(" / ")) }
                    }
                }
            }
        },
        confirmButton = { Column {
            if (notice.isNotEmpty()) Text(notice)
            TextButton(enabled = !sending, onClick = onClose) { Text("关闭") }
        } }
    )
}
