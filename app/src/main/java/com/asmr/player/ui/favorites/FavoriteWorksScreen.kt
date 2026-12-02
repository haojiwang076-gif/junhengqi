package com.asmr.player.ui.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asmr.player.R
import com.asmr.player.data.favorites.FavoriteWork
import com.asmr.player.data.favorites.FavoriteWorksStore
import com.asmr.player.i18n.appString
import com.asmr.player.ui.common.AsmrAsyncImage
import com.asmr.player.ui.common.LocalBottomOverlayPadding
import com.asmr.player.ui.common.LocalMainHeaderPadding
import com.asmr.player.ui.theme.AsmrTheme

/** 收藏页：显示收藏的整部作品，点开进入作品详情。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FavoriteWorksScreen(
    onOpenWork: (FavoriteWork) -> Unit,
    scrollToTopSignal: Long = 0L,
    modifier: Modifier = Modifier,
) {
    val colorScheme = AsmrTheme.colorScheme
    val allWorks by FavoriteWorksStore.works.collectAsState()
    val newestFirst by FavoriteWorksStore.sortNewestFirst.collectAsState()
    // 按收藏时间排序；时间相同（例如一次同步进来的）保持原有顺序
    val works = remember(allWorks, newestFirst) {
        if (newestFirst) allWorks.sortedByDescending { it.addedAt } else allWorks.sortedBy { it.addedAt }
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0L) gridState.animateScrollToItem(0)
    }

    if (works.isEmpty()) {
        Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = colorScheme.primary.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text(appString(R.string.favorites_works_empty), style = MaterialTheme.typography.bodyMedium, color = colorScheme.textSecondary)
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = LocalMainHeaderPadding.current + 12.dp,
            bottom = LocalBottomOverlayPadding.current + 24.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "sort_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    appString(R.string.favorites_sort_by_time),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.textSecondary
                )
                FilterChip(
                    selected = newestFirst,
                    onClick = { FavoriteWorksStore.setSortNewestFirst(true) },
                    label = { Text(appString(R.string.favorites_sort_newest)) }
                )
                FilterChip(
                    selected = !newestFirst,
                    onClick = { FavoriteWorksStore.setSortNewestFirst(false) },
                    label = { Text(appString(R.string.favorites_sort_oldest)) }
                )
            }
        }
        items(works, key = { it.rj }) { work ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenWork(work) }
            ) {
                Column {
                    Box {
                        AsmrAsyncImage(
                            model = work.coverUrl.ifBlank { null },
                            contentDescription = work.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        )
                        IconButton(
                            onClick = { FavoriteWorksStore.remove(work.rj) },
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = appString(R.string.favorites_work_remove),
                                tint = colorScheme.primary
                            )
                        }
                    }
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            work.title.ifBlank { work.rj },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row {
                            Text(
                                listOf(work.rj, com.asmr.player.data.asmrone.AsmrOneAccountRepository.progressLabel(work.progress), work.cv).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
