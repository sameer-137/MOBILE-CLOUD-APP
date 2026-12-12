package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.components.ErrorStateCard
import com.example.components.LoadingStateView
import com.example.components.PriorityBadge
import com.example.components.TagPill
import com.example.store.PulseCloudViewModel
import com.example.types.ItemPriority
import com.example.types.SavedItem
import com.example.types.UiState
import com.example.utils.Validators

@Composable
fun SavedScreen(
    viewModel: PulseCloudViewModel,
    onOpenDetail: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val savedState by viewModel.savedItemsState.collectAsStateWithLifecycle()
    val priorityFilter by viewModel.priorityFilter.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.favoritesOnly.collectAsStateWithLifecycle()

    var editingNoteItem by remember { mutableStateOf<SavedItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Cloud Bookmarks",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Real-time Firestore sync • Offline persistence enabled",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        // Filter Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = favoritesOnly,
                onClick = viewModel::toggleFavoritesFilter,
                label = { Text("Favorites") },
                modifier = Modifier.testTag("filter_favorites_chip")
            )
            FilterChip(
                selected = priorityFilter == null,
                onClick = { viewModel.setPriorityFilter(null) },
                label = { Text("All Priorities") }
            )
            ItemPriority.entries.forEach { priority ->
                FilterChip(
                    selected = priorityFilter == priority,
                    onClick = {
                        viewModel.setPriorityFilter(if (priorityFilter == priority) null else priority)
                    },
                    label = { Text(priority.name) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (val state = savedState) {
            is UiState.Loading -> {
                LoadingStateView(message = "Syncing saved items from Cloud Firestore...")
            }
            is UiState.Error -> {
                ErrorStateCard(
                    title = "Firestore Sync Error",
                    message = state.message,
                    onRetry = { /* snapshots() listener reconnects automatically */ }
                )
            }
            is UiState.Success -> {
                val filtered = remember(state.data, priorityFilter, favoritesOnly) {
                    state.data.filter { item ->
                        val matchesPriority = priorityFilter == null || item.priorityEnum == priorityFilter
                        val matchesFavorite = !favoritesOnly || item.favorite
                        matchesPriority && matchesFavorite
                    }
                }

                if (filtered.isEmpty()) {
                    EmptySavedState(hasAnyItems = state.data.isNotEmpty())
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = filtered,
                            key = { it.id }
                        ) { item ->
                            SavedItemCard(
                                item = item,
                                onOpen = { onOpenDetail(item.apiPostId.toInt()) },
                                onToggleFavorite = { viewModel.toggleSavedFavorite(item) },
                                onCyclePriority = { viewModel.cycleSavedPriority(item) },
                                onEditNote = { editingNoteItem = item },
                                onDelete = { viewModel.deleteSavedItem(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    editingNoteItem?.let { item ->
        NoteEditorDialog(
            initialNote = item.note.orEmpty(),
            onDismiss = { editingNoteItem = null },
            onSave = { updatedNote ->
                editingNoteItem = null
                viewModel.updateSavedNote(item.id, updatedNote)
            }
        )
    }
}

@Composable
private fun EmptySavedState(hasAnyItems: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_bookmarks),
                contentDescription = "Empty cloud bookmarks illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(168.dp)
                    .clip(RoundedCornerShape(28.dp))
            )
            Text(
                text = if (hasAnyItems) "No bookmarks match filters" else stringResource(R.string.empty_saved_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasAnyItems) {
                    "Adjust your priority or favorite filters to see your saved items."
                } else {
                    stringResource(R.string.empty_saved_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedItemCard(
    item: SavedItem,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCyclePriority: () -> Unit,
    onEditNote: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("saved_item_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clickable(onClick = onCyclePriority)
                            .padding(vertical = 4.dp)
                    ) {
                        PriorityBadge(priority = item.priorityEnum)
                    }
                    Text(
                        text = "Post #${item.apiPostId}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEditNote,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = "Edit personal note",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (item.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (item.favorite) "Unstar favorite" else "Mark favorite",
                            tint = if (item.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete bookmark",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (!item.note.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (item.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.tags.forEach { tag ->
                        TagPill(label = tag)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember { mutableStateOf(initialNote) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cloud Note") },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it
                    error = null
                },
                label = { Text("Personal note (max ${Validators.MAX_NOTE_LEN})") },
                isError = error != null,
                supportingText = error?.let { msg -> { Text(msg) } },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = Validators.validateNote(note)
                    if (result.isValid) {
                        onSave(note.trim())
                    } else {
                        error = result.errorMessage
                    }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Save Note")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
