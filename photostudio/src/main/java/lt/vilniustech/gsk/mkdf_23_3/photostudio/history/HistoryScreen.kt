package lt.vilniustech.gsk.mkdf_23_3.photostudio.history

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SectionHeader
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SpaceFox
import lt.vilniustech.gsk.mkdf_23_3.designsystem.Tag
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R
import lt.vilniustech.gsk.mkdf_23_3.photostudio.StudioViewModel

/** Filter for the history grid: everything, favourites, or one category. */
private sealed interface HistoryFilter {
    data object All : HistoryFilter
    data object Favorites : HistoryFilter
    data class Category(val category: PhotoCategory) : HistoryFilter
}

/** Photos saved from the editor (links to the gallery), with favourites and categories. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(vm: StudioViewModel, onBack: () -> Unit, onOpen: (SavedPhoto) -> Unit) {
    val photos by vm.savedPhotos.collectAsStateWithLifecycle()
    var filterIndex by rememberSaveable { mutableStateOf(0) }
    val filters = remember { listOf(HistoryFilter.All, HistoryFilter.Favorites) + PhotoCategory.entries.map { HistoryFilter.Category(it) } }
    val filter = filters[filterIndex]
    val shown = photos.filter {
        when (filter) {
            HistoryFilter.All -> true
            HistoryFilter.Favorites -> it.favorite
            is HistoryFilter.Category -> it.category == filter.category
        }
    }
    var actionsFor by remember { mutableStateOf<SavedPhoto?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.studio_action_back)) }
            SectionHeader(stringResource(R.string.studio_history_title), Modifier.weight(1f).padding(end = 16.dp))
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filters.forEachIndexed { index, f ->
                FilterChip(
                    selected = index == filterIndex,
                    onClick = { filterIndex = index },
                    shape = MaterialTheme.shapes.small,
                    label = {
                        Text(
                            when (f) {
                                HistoryFilter.All -> stringResource(R.string.studio_history_all)
                                HistoryFilter.Favorites -> stringResource(R.string.studio_history_favorites)
                                is HistoryFilter.Category -> stringResource(f.category.label)
                            },
                        )
                    },
                )
            }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(if (photos.isEmpty()) R.string.studio_history_empty else R.string.studio_history_empty_filter),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { saved ->
                    HistoryTile(saved, onClick = { actionsFor = saved }, onToggleFavorite = { vm.toggleFavorite(saved) })
                }
            }
        }
    }

    actionsFor?.let { saved ->
        AlertDialog(
            onDismissRequest = { actionsFor = null },
            title = { Text(stringResource(R.string.studio_history_photo)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.studio_history_category), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhotoCategory.entries.forEach { category ->
                            FilterChip(
                                selected = saved.category == category,
                                onClick = { vm.setCategory(saved, category); actionsFor = saved.copy(category = category) },
                                label = { Text(stringResource(category.label)) },
                            )
                        }
                    }
                    TextButton(onClick = { vm.deleteSaved(saved); actionsFor = null }) {
                        Text(stringResource(R.string.studio_action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionsFor = null; onOpen(saved) }) { Text(stringResource(R.string.studio_action_edit)) }
            },
            dismissButton = { TextButton(onClick = { actionsFor = null }) { Text(stringResource(R.string.studio_action_cancel)) } },
        )
    }
}

@Composable
private fun HistoryTile(saved: SavedPhoto, onClick: () -> Unit, onToggleFavorite: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = Uri.parse(saved.uri),
            contentDescription = stringResource(saved.category.label),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        IconButton(onClick = onToggleFavorite, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(
                if (saved.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = stringResource(R.string.studio_history_favorite),
                tint = if (saved.favorite) SpaceFox.Orange else Color.White,
            )
        }
        Box(Modifier.align(Alignment.BottomStart).padding(8.dp).background(Color(0xAA140C28), MaterialTheme.shapes.small)) {
            Tag(stringResource(saved.category.label))
        }
    }
}
