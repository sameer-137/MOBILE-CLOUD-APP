package com.example.store

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.services.ItemRepository
import com.example.services.PostRepository
import com.example.services.UserRepository
import com.example.types.FeedPost
import com.example.types.ItemPriority
import com.example.types.PostComment
import com.example.types.SavedItem
import com.example.types.UiState
import com.example.types.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PostDetailUiState(
    val post: FeedPost? = null,
    val comments: List<PostComment> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Per-user scoped ViewModel coordinating REST API feed state and Cloud Firestore repositories.
 * Instantiated with viewModel(key = currentUserId, factory = viewModelFactory { ... }).
 */
class PulseCloudViewModel(
    val currentUserId: String,
    private val userRepository: UserRepository,
    private val itemRepository: ItemRepository,
    private val postRepository: PostRepository
) : ViewModel() {

    val apiBaseUrl: String get() = postRepository.apiBaseUrl

    // Real-time Firestore User Profile stream with two-tier CancellationException unwrapping
    val userProfileState: StateFlow<UiState<UserProfile?>> =
        userRepository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing user profile", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load cloud profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    // Real-time Firestore Saved Items stream with two-tier CancellationException unwrapping
    val savedItemsState: StateFlow<UiState<List<SavedItem>>> =
        itemRepository.observeSavedItems(currentUserId)
            .map<List<SavedItem>, UiState<List<SavedItem>>> { items ->
                UiState.Success(items)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing saved items", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync saved items."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _feedState = MutableStateFlow<UiState<List<FeedPost>>>(UiState.Loading)
    val feedState: StateFlow<UiState<List<FeedPost>>> = _feedState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _priorityFilter = MutableStateFlow<ItemPriority?>(null)
    val priorityFilter: StateFlow<ItemPriority?> = _priorityFilter.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    private val _pendingBookmarkIds = MutableStateFlow<Set<Int>>(emptySet())
    val pendingBookmarkIds: StateFlow<Set<Int>> = _pendingBookmarkIds.asStateFlow()

    private val _detailState = MutableStateFlow(PostDetailUiState())
    val detailState: StateFlow<PostDetailUiState> = _detailState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var cachedPosts: List<FeedPost> = emptyList()

    init {
        viewModelScope.launch {
            userRepository.ensureCurrentUserProfile()
        }
        loadFeed(isPullToRefresh = false)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setPriorityFilter(priority: ItemPriority?) {
        _priorityFilter.value = priority
    }

    fun toggleFavoritesFilter() {
        _favoritesOnly.value = !_favoritesOnly.value
    }

    fun loadFeed(isPullToRefresh: Boolean = false) {
        viewModelScope.launch {
            if (isPullToRefresh) {
                _isRefreshing.value = true
            } else if (cachedPosts.isEmpty()) {
                _feedState.value = UiState.Loading
            }

            postRepository.fetchPosts()
                .onSuccess { posts ->
                    val localCreated = cachedPosts.filter { it.isLocalCreated }
                    val merged = localCreated + posts.filterNot { remote ->
                        localCreated.any { it.id == remote.id }
                    }
                    cachedPosts = merged
                    _feedState.value = UiState.Success(merged)
                }
                .onFailure { error ->
                    if (cachedPosts.isNotEmpty()) {
                        _snackbarEvents.tryEmit(error.message ?: "Unable to refresh feed.")
                    } else {
                        _feedState.value = UiState.Error(error.message ?: "Failed to load feed.")
                    }
                }
            _isRefreshing.value = false
        }
    }

    fun createPost(title: String, body: String) {
        viewModelScope.launch {
            postRepository.createPost(title, body)
                .onSuccess { created ->
                    cachedPosts = listOf(created) + cachedPosts
                    _feedState.value = UiState.Success(cachedPosts)
                    _snackbarEvents.tryEmit("Published post #${created.id} via REST API (201 Created).")
                }
                .onFailure { error ->
                    _snackbarEvents.tryEmit(error.message ?: "Failed to create post.")
                }
        }
    }

    fun updatePost(postId: Int, title: String, body: String) {
        val previous = cachedPosts
        // Optimistic UI update
        cachedPosts = cachedPosts.map { post ->
            if (post.id == postId) post.copy(title = title.trim(), body = body.trim()) else post
        }
        _feedState.value = UiState.Success(cachedPosts)
        if (_detailState.value.post?.id == postId) {
            _detailState.value = _detailState.value.copy(
                post = _detailState.value.post?.copy(title = title.trim(), body = body.trim())
            )
        }

        viewModelScope.launch {
            postRepository.updatePost(postId, title, body)
                .onSuccess {
                    _snackbarEvents.tryEmit("Updated post #$postId via PUT.")
                }
                .onFailure { error ->
                    cachedPosts = previous
                    _feedState.value = UiState.Success(previous)
                    _snackbarEvents.tryEmit(error.message ?: "Update failed; reverted changes.")
                }
        }
    }

    fun deletePost(postId: Int) {
        val previous = cachedPosts
        cachedPosts = cachedPosts.filterNot { it.id == postId }
        _feedState.value = UiState.Success(cachedPosts)

        viewModelScope.launch {
            postRepository.deletePost(postId)
                .onSuccess {
                    _snackbarEvents.tryEmit("Deleted post #$postId via DELETE.")
                }
                .onFailure { error ->
                    cachedPosts = previous
                    _feedState.value = UiState.Success(previous)
                    _snackbarEvents.tryEmit(error.message ?: "Delete failed; post restored.")
                }
        }
    }

    fun loadPostDetail(postId: Int) {
        val cached = cachedPosts.firstOrNull { it.id == postId }
        _detailState.value = PostDetailUiState(
            post = cached,
            comments = emptyList(),
            isLoading = true,
            errorMessage = null
        )

        viewModelScope.launch {
            val postResult = if (cached != null) Result.success(cached) else postRepository.fetchPostById(postId)
            val commentsResult = postRepository.fetchComments(postId)

            postResult.onSuccess { resolvedPost ->
                val resolvedComments = commentsResult.getOrDefault(emptyList())
                _detailState.value = PostDetailUiState(
                    post = resolvedPost,
                    comments = resolvedComments,
                    isLoading = false,
                    errorMessage = null
                )
            }.onFailure { error ->
                _detailState.value = _detailState.value.copy(
                    isLoading = false,
                    errorMessage = error.message ?: "Failed to load post details."
                )
            }
        }
    }

    fun toggleBookmark(post: FeedPost, existingSaved: SavedItem?) {
        viewModelScope.launch {
            _pendingBookmarkIds.value = _pendingBookmarkIds.value + post.id
            if (existingSaved != null) {
                itemRepository.deleteItem(currentUserId, existingSaved.id)
                    .onSuccess {
                        _snackbarEvents.tryEmit("Removed from Cloud Bookmarks.")
                        syncProfileSavedCountDelta(-1)
                    }
                    .onFailure { error ->
                        _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to remove bookmark.")
                    }
            } else {
                itemRepository.savePost(
                    userId = currentUserId,
                    post = post,
                    priority = ItemPriority.MEDIUM,
                    tags = listOf("api-feed")
                ).onSuccess {
                    _snackbarEvents.tryEmit("Saved to Cloud Firestore (offline-ready).")
                    syncProfileSavedCountDelta(+1)
                }.onFailure { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to save bookmark.")
                }
            }
            _pendingBookmarkIds.value = _pendingBookmarkIds.value - post.id
        }
    }

    fun saveOrUpdateCloudBookmark(
        post: FeedPost,
        note: String,
        priority: ItemPriority,
        tags: List<String>,
        favorite: Boolean
    ) {
        viewModelScope.launch {
            itemRepository.savePost(
                userId = currentUserId,
                post = post,
                note = note,
                priority = priority,
                tags = tags,
                favorite = favorite
            ).onSuccess {
                _snackbarEvents.tryEmit("Cloud bookmark synced.")
            }.onFailure { error ->
                _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to save bookmark.")
            }
        }
    }

    fun toggleSavedFavorite(item: SavedItem) {
        viewModelScope.launch {
            itemRepository.toggleFavorite(currentUserId, item.id, !item.favorite)
                .onFailure { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to update favorite.")
                }
        }
    }

    fun cycleSavedPriority(item: SavedItem) {
        val next = when (item.priorityEnum) {
            ItemPriority.LOW -> ItemPriority.MEDIUM
            ItemPriority.MEDIUM -> ItemPriority.HIGH
            ItemPriority.HIGH -> ItemPriority.LOW
        }
        viewModelScope.launch {
            itemRepository.changePriority(currentUserId, item.id, next)
                .onSuccess { _snackbarEvents.tryEmit("Priority set to ${next.name}.") }
                .onFailure { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to update priority.")
                }
        }
    }

    fun updateSavedNote(itemId: String, note: String) {
        viewModelScope.launch {
            itemRepository.updateNote(currentUserId, itemId, note)
                .onSuccess { _snackbarEvents.tryEmit("Personal note saved to cloud.") }
                .onFailure { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to save note.")
                }
        }
    }

    fun deleteSavedItem(itemId: String) {
        viewModelScope.launch {
            itemRepository.deleteItem(currentUserId, itemId)
                .onSuccess {
                    _snackbarEvents.tryEmit("Bookmark deleted from Firestore.")
                    syncProfileSavedCountDelta(-1)
                }
                .onFailure { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to delete bookmark.")
                }
        }
    }

    fun updateProfile(displayName: String, bio: String) {
        viewModelScope.launch {
            userRepository.updateProfile(currentUserId, displayName, bio)
                .onSuccess { _snackbarEvents.tryEmit("Profile updated in Cloud Firestore.") }
                .onFailure { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to update profile.")
                }
        }
    }

    private fun syncProfileSavedCountDelta(delta: Int) {
        val currentList = (savedItemsState.value as? UiState.Success)?.data ?: return
        val newCount = (currentList.size + delta).coerceAtLeast(0).toLong()
        viewModelScope.launch {
            userRepository.syncSavedCount(currentUserId, newCount)
        }
    }

    private companion object {
        const val TAG = "PulseCloudVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
