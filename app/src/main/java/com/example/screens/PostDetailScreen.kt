package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.components.ErrorStateCard
import com.example.components.LoadingStateView
import com.example.components.PostEditorDialog
import com.example.store.PulseCloudViewModel
import com.example.types.ItemPriority
import com.example.types.SavedItem
import com.example.types.UiState
import com.example.utils.Validators

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PostDetailScreen(
    postId: Int,
    viewModel: PulseCloudViewModel,
    onBack: () -> Unit
) {
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val savedState by viewModel.savedItemsState.collectAsStateWithLifecycle()

    LaunchedEffect(postId) {
        viewModel.loadPostDetail(postId)
    }

    val savedItem: SavedItem? = remember(savedState, postId) {
        (savedState as? UiState.Success)?.data?.firstOrNull { it.apiPostId.toInt() == postId }
    }

    var noteText by remember(savedItem?.id, savedItem?.note) {
        mutableStateOf(savedItem?.note.orEmpty())
    }
    var tagsInput by remember(savedItem?.id, savedItem?.tags) {
        mutableStateOf(savedItem?.tags?.joinToString(", ").orEmpty())
    }
    var selectedPriority by remember(savedItem?.id, savedItem?.priority) {
        mutableStateOf(savedItem?.priorityEnum ?: ItemPriority.MEDIUM)
    }
    var favorite by remember(savedItem?.id, savedItem?.favorite) {
        mutableStateOf(savedItem?.favorite ?: false)
    }
    var noteError by remember { mutableStateOf<String?>(null) }
    var showEditPostDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Story #$postId") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                actions = {
                    detailState.post?.let { post ->
                        IconButton(onClick = { showEditPostDialog = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit post via PUT"
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.deletePost(post.id)
                                onBack()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete post via DELETE"
                            )
                        }
                        IconButton(
                            onClick = { viewModel.toggleBookmark(post, savedItem) },
                            modifier = Modifier.testTag("detail_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (savedItem != null) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (savedItem != null) "Remove bookmark" else "Save bookmark",
                                tint = if (savedItem != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        when {
            detailState.isLoading && detailState.post == null -> {
                LoadingStateView(
                    message = "Loading story #$postId and comments...",
                    modifier = Modifier.padding(innerPadding)
                )
            }
            detailState.errorMessage != null && detailState.post == null -> {
                ErrorStateCard(
                    title = "Unable to Load Story",
                    message = detailState.errorMessage.orEmpty(),
                    onRetry = { viewModel.loadPostDetail(postId) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            detailState.post != null -> {
                val post = detailState.post!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Article Content Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${post.authorLabel} • REST ID #${post.id}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = post.title,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = post.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Cloud Bookmark & Notes Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Personal Cloud Notes (Firestore)",
                                style = MaterialTheme.typography.titleMedium
                            )

                            OutlinedTextField(
                                value = noteText,
                                onValueChange = {
                                    noteText = it
                                    noteError = null
                                },
                                label = { Text("Note (max ${Validators.MAX_NOTE_LEN} chars)") },
                                isError = noteError != null,
                                supportingText = noteError?.let { msg -> { Text(msg) } },
                                minLines = 2,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_note_input")
                            )

                            OutlinedTextField(
                                value = tagsInput,
                                onValueChange = { tagsInput = it },
                                label = { Text("Tags (comma separated, max 5)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "Priority",
                                style = MaterialTheme.typography.labelLarge
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ItemPriority.entries.forEach { tier ->
                                    FilterChip(
                                        selected = selectedPriority == tier,
                                        onClick = { selectedPriority = tier },
                                        label = { Text(tier.name) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Pin as Favorite",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Switch(
                                    checked = favorite,
                                    onCheckedChange = { favorite = it }
                                )
                            }

                            Button(
                                onClick = {
                                    val noteCheck = Validators.validateNote(noteText)
                                    noteError = noteCheck.errorMessage
                                    if (noteCheck.isValid) {
                                        viewModel.saveOrUpdateCloudBookmark(
                                            post = post,
                                            note = noteText,
                                            priority = selectedPriority,
                                            tags = Validators.parseAndValidateTags(tagsInput),
                                            favorite = favorite
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("save_bookmark_button")
                            ) {
                                Text(if (savedItem == null) "Save to Cloud Firestore" else "Update Cloud Bookmark")
                            }
                        }
                    }

                    // Upstream Comments Section
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Comments (${detailState.comments.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (detailState.comments.isEmpty()) {
                        Text(
                            text = "No upstream comments available for this post.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        detailState.comments.forEach { comment ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = comment.authorName,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = comment.email,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = comment.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (showEditPostDialog) {
                    PostEditorDialog(
                        dialogTitle = "Edit Story #${post.id} (PUT)",
                        confirmLabel = "Update",
                        initialTitle = post.title,
                        initialBody = post.body,
                        onDismiss = { showEditPostDialog = false },
                        onConfirm = { newTitle, newBody ->
                            showEditPostDialog = false
                            viewModel.updatePost(post.id, newTitle, newBody)
                        }
                    )
                }
            }
        }
    }
}
