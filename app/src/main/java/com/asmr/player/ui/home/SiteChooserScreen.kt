package com.asmr.player.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asmr.player.R
import com.asmr.player.domain.model.CollectedSearchSource
import com.asmr.player.i18n.appString
import com.asmr.player.ui.common.LocalBottomOverlayPadding
import com.asmr.player.ui.common.LocalMainHeaderPadding
import com.asmr.player.ui.theme.AsmrTheme

@Composable
fun SiteChooserScreen(
    onManualSubtitle: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onChooseSite: (CollectedSearchSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    var uploadOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (uploadOpen) com.asmr.player.community.HomeSubtitleUpload(
        onManual = { work -> uploadOpen = false; onManualSubtitle(work) }, onClose = { uploadOpen = false }
    )
    val colorScheme = AsmrTheme.colorScheme
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = LocalMainHeaderPadding.current + 32.dp,
                    bottom = LocalBottomOverlayPadding.current + 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                appString(R.string.home_choose_site_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.textPrimary
            )
            Spacer(Modifier.height(4.dp))
            SiteCard(
                icon = Icons.Rounded.Folder,
                title = appString(R.string.ui_library),
                subtitle = appString(R.string.home_local_library_desc),
                onClick = onOpenLibrary
            )
            if (com.asmr.player.BuildConfig.COMMUNITY_URL.isNotEmpty()) {
                SiteCard(Icons.Rounded.CloudUpload, "社区音频上传", "按 RJ 号上传音轨字幕", { uploadOpen = true })
            }
            SiteCard(
                icon = Icons.Rounded.Headphones,
                title = "asmr.one",
                subtitle = appString(R.string.home_site_asmr_one_desc),
                onClick = { onChooseSite(CollectedSearchSource.AsmrOne) }
            )
            SiteCard(
                icon = Icons.Rounded.Language,
                title = "jp-asmr",
                subtitle = appString(R.string.home_site_jp_asmr_desc),
                onClick = { onChooseSite(CollectedSearchSource.JapaneseAsmr) }
            )
        }
    }
}

@Composable
private fun SiteCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colorScheme = AsmrTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = colorScheme.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colorScheme.textSecondary)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colorScheme.textSecondary)
        }
    }
}
