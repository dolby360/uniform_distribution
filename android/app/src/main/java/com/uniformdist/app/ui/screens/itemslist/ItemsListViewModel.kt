package com.uniformdist.app.ui.screens.itemslist

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.uniformdist.app.data.cache.WardrobeStore
import com.uniformdist.app.data.model.ItemListEntry
import com.uniformdist.app.data.model.ListItemsResponse
import com.uniformdist.app.data.model.Season
import com.uniformdist.app.data.repository.OutfitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ItemTypeTab(val backendValue: String, val label: String) {
    SHIRTS("shirt", "Shirts"),
    PANTS("pants", "Pants"),
}

/** Background-sync state, surfaced as a small spinner / checkmark in the UI. */
enum class SyncStatus { SYNCING, SYNCED, FAILED }

data class ItemsListUiState(
    val shirts: List<ItemListEntry> = emptyList(),
    val pants: List<ItemListEntry> = emptyList(),
    /** Season inferred from the last week's wears; null = undetermined. */
    val currentSeason: Season? = null,
    val selectedTab: ItemTypeTab = ItemTypeTab.SHIRTS,
    val isLoading: Boolean = true,
    val error: String? = null,
    val pendingItem: ItemListEntry? = null,
    val isLogging: Boolean = false,
    val justLoggedMessage: String? = null,
    val syncStatus: SyncStatus = SyncStatus.SYNCING,
    val pendingDeleteItem: ItemListEntry? = null,
    val isDeleting: Boolean = false,
)

@HiltViewModel
class ItemsListViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: OutfitRepository,
    private val wardrobeStore: WardrobeStore,
    private val imageLoader: ImageLoader,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ItemsListUiState())
    val uiState: StateFlow<ItemsListUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // 1) Show whatever we cached last time, instantly (images come from
            //    Coil's disk cache, keyed by hash — no network needed).
            wardrobeStore.load()?.let { cached -> applyItems(cached) }
            // 2) Refresh from the backend in the background.
            sync()
        }
    }

    /** Re-run the background sync (also used by the Retry button). */
    fun loadItems() {
        viewModelScope.launch { sync() }
    }

    private var firstScreenEntry = true

    /**
     * Called each time the wardrobe screen (re)enters composition. The first
     * entry is covered by the init-block sync; later entries mean the user came
     * back from another screen (e.g. item detail, where they may have changed
     * an item's season or deleted a photo), so refresh quietly to pick that up.
     */
    fun onScreenEntered() {
        if (firstScreenEntry) {
            firstScreenEntry = false
            return
        }
        viewModelScope.launch { sync(surfaceErrors = false) }
    }

    /**
     * Fetch the latest list, render it, persist it for instant next-launch, and
     * prewarm the image cache so every thumbnail (both tabs) is on disk by the
     * time the checkmark shows. Images are cached by [ItemListEntry.image_hash],
     * so unchanged ones are never re-downloaded.
     */
    private suspend fun sync(surfaceErrors: Boolean = true) {
        _uiState.value = _uiState.value.copy(syncStatus = SyncStatus.SYNCING, error = null)
        try {
            val fresh = repository.listItems()
            applyItems(fresh)
            wardrobeStore.save(fresh)
            prewarmImages(fresh.shirts + fresh.pants)
            _uiState.value = _uiState.value.copy(syncStatus = SyncStatus.SYNCED)
        } catch (e: Exception) {
            // The SyncIndicator always reflects FAILED; callers running after a
            // successful foreground action (e.g. delete) pass surfaceErrors=false
            // so a transient refresh failure isn't shown as if the action failed.
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                syncStatus = SyncStatus.FAILED,
                error = if (surfaceErrors) e.message else _uiState.value.error,
            )
        }
    }

    private fun prewarmImages(items: List<ItemListEntry>) {
        items.forEach { item ->
            imageLoader.enqueue(buildImageRequest(item))
        }
    }

    /**
     * Coil request for an item's thumbnail: fetched from the (rotating) signed
     * URL but cached under the stable content hash, so later loads hit the disk
     * cache instead of the network.
     */
    fun buildImageRequest(item: ItemListEntry): ImageRequest {
        val builder = ImageRequest.Builder(context).data(item.image_url)
        item.image_hash?.takeIf { it.isNotBlank() }?.let { hash ->
            builder.memoryCacheKey(hash)
                .diskCacheKey(hash)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
        }
        return builder.build()
    }

    private fun applyItems(response: ListItemsResponse) {
        _uiState.value = _uiState.value.copy(
            // The backend ranks each list as "what to wear next" (season tier,
            // then even wear-spreading with a worn-this-week penalty). Render
            // its order as-is — do not re-sort client-side.
            shirts = response.shirts,
            pants = response.pants,
            currentSeason = response.current_season
                ?.let { Season.fromBackend(it) }
                ?.takeIf { it != Season.ALL },
            isLoading = false,
        )
    }

    fun selectTab(tab: ItemTypeTab) {
        _uiState.value = _uiState.value.copy(selectedTab = tab)
    }

    fun requestMarkWorn(item: ItemListEntry) {
        _uiState.value = _uiState.value.copy(pendingItem = item)
    }

    fun cancelMarkWorn() {
        _uiState.value = _uiState.value.copy(pendingItem = null)
    }

    /** Long-press entry point: ask the user to confirm deleting [item]. */
    fun requestDelete(item: ItemListEntry) {
        _uiState.value = _uiState.value.copy(pendingDeleteItem = item)
    }

    fun cancelDelete() {
        if (_uiState.value.isDeleting) return
        _uiState.value = _uiState.value.copy(pendingDeleteItem = null)
    }

    /** Delete the item pending confirmation, then refresh the wardrobe. */
    fun confirmDelete() {
        val item = _uiState.value.pendingDeleteItem ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDeleting = true, error = null)
            try {
                val response = repository.deleteItem(item.id)
                if (!response.success) {
                    _uiState.value = _uiState.value.copy(
                        isDeleting = false,
                        pendingDeleteItem = null,
                        error = "Failed to delete item: ${response.error ?: "unknown error"}",
                    )
                    return@launch
                }
                // Drop it from the visible lists immediately so the grid updates
                // even before the background sync returns.
                val newShirts = _uiState.value.shirts.filterNot { it.id == item.id }
                val newPants = _uiState.value.pants.filterNot { it.id == item.id }
                _uiState.value = _uiState.value.copy(
                    shirts = newShirts,
                    pants = newPants,
                    isDeleting = false,
                    pendingDeleteItem = null,
                    justLoggedMessage = "Item deleted",
                )
                // Persist the trimmed list now so a failed reconcile sync can't
                // resurrect the deleted item from the disk cache on next launch.
                wardrobeStore.save(ListItemsResponse(shirts = newShirts, pants = newPants))
                // Reconcile with the backend; the delete already succeeded, so
                // a transient refresh failure shouldn't be shown as an error.
                sync(surfaceErrors = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isDeleting = false,
                    pendingDeleteItem = null,
                    error = "Failed to delete item: ${e.message}",
                )
            }
        }
    }

    fun dismissJustLoggedMessage() {
        _uiState.value = _uiState.value.copy(justLoggedMessage = null)
    }

    /**
     * Log a wear for the pending item. wornAtIso = null means "now"; otherwise
     * an ISO-8601 timestamp the backend will use instead of server time.
     */
    fun confirmMarkWorn(wornAtIso: String?) {
        val item = _uiState.value.pendingItem ?: return
        val itemType = _uiState.value.selectedTab.backendValue
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLogging = true, error = null)
            try {
                val response = repository.confirmMatch(
                    itemId = item.id,
                    itemType = itemType,
                    originalPhotoUrl = "",
                    wornAt = wornAtIso,
                )
                _uiState.value = _uiState.value.copy(
                    isLogging = false,
                    pendingItem = null,
                    justLoggedMessage = "Logged! Worn ${response.wear_count} times",
                )
                sync()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLogging = false,
                    pendingItem = null,
                    error = "Failed to log wear: ${e.message}",
                )
            }
        }
    }
}
