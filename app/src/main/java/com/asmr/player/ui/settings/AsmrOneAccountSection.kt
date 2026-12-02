package com.asmr.player.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asmr.player.data.asmrone.AsmrOneAccountRepository
import com.asmr.player.ui.theme.AsmrTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AsmrOneAccountViewModel @Inject constructor(
    val repository: AsmrOneAccountRepository,
) : ViewModel()

/** 设置 → asmr.one 账号：登录后把 asmr.one 上的进度标记同步成收藏。 */
@Composable
fun AsmrOneAccountSection(viewModel: AsmrOneAccountViewModel = hiltViewModel()) {
    val repository = viewModel.repository
    val state by repository.state.collectAsStateWithLifecycle()
    val colorScheme = AsmrTheme.colorScheme
    var name by rememberSaveable { mutableStateOf(state.userName) }
    var password by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.loggedIn) {
            Text(
                "已登录：${state.userName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.textPrimary
            )
            Text(
                "asmr.one 上标记为想听、在听、听过、重听、搁置的作品会同步到 App 的收藏；在 App 里收藏会在 asmr.one 标记为“想听”，取消收藏会删除那个作品在 asmr.one 上的标记。每次打开 App 自动同步一次。",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.textSecondary
            )
            if (state.lastSyncAt > 0L) {
                Text(
                    "上次同步：" + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(state.lastSyncAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.textSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { repository.syncNow() }, enabled = !state.busy) { Text("立即同步") }
                OutlinedButton(onClick = { repository.logout() }, enabled = !state.busy) { Text("退出登录") }
            }
        } else {
            Text(
                "登录 asmr.one 账号",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.textPrimary
            )
            Text(
                "登录后，asmr.one 上标记过的作品会同步到 App 的收藏，App 里的收藏也会同步回 asmr.one。不登录也能正常浏览和播放。",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.textSecondary
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("用户名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    repository.login(name, password)
                    password = ""
                },
                enabled = !state.busy && name.isNotBlank() && password.isNotBlank()
            ) { Text("登录") }
        }
        if (state.message.isNotBlank()) {
            Text(state.message, style = MaterialTheme.typography.bodySmall, color = colorScheme.primary)
        }
    }
}
