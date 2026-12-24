package com.uniformdist.app.ui.screens.itemslist

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.uniformdist.app.data.model.ItemListEntry
import com.uniformdist.app.data.model.Season
import com.uniformdist.app.ui.theme.NeverWorn
import com.uniformdist.app.ui.theme.WornAWhileAgo
import com.uniformdist.app.ui.theme.WornLongAgo
import com.uniformdist.app.ui.theme.WornRecently
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ItemsListScreen(
    onAddItem: (itemType: String) -> Unit,
    onItemDetail: (String) -> Unit,
    viewModel: ItemsListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // Refresh quietly when coming back from another screen (item detail may
    // have changed an item's season or deleted a photo).
    LaunchedEffect(Unit) {
        viewModel.onScreenEntered()
    }

    LaunchedEffect(uiState.justLoggedMessage) {
        uiState.justLoggedMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissJustLoggedMessage()
        }
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { msg ->
            if (uiState.shirts.isNotEmpty() || uiState.pants.isNotEmpty()) {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    if (uiState.pendingItem != null) {
        MarkWornDialog(
            isLogging = uiState.isLogging,
            onConfirm = { wornAtIso -> viewModel.confirmMarkWorn(wornAtIso) },
            onDismiss = { viewModel.cancelMarkWorn() },
        )
    }

    if (uiState.pendingDeleteItem != null) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelDelete() },
            title = { Text("Delete item?") },
            text = {
                Text("This removes the item, all its photos, and its wear history. This can't be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmDelete() },
                    enabled = !uiState.isDeleting,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    if (uiState.isDeleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text("Delete")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelDelete() }, enabled = !uiState.isDeleting) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "My Wardrobe",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        uiState.currentSeason?.let { season ->
                            Spacer(modifier = Modifier.width(10.dp))
                            CurrentSeasonBadge(season)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAddItem(uiState.selectedTab.backendValue) },
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
            ) {
                Icon(Icons.Default.AddAPhoto, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add ${uiState.selectedTab.backendValue}", style = MaterialTheme.typography.labelLarge)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                uiState.isLoading -> {
                    LoadingPlaceholderGrid()
                }

                uiState.error != null && uiState.shirts.isEmpty() && uiState.pants.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "Couldn't load your wardrobe",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                uiState.error ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = { viewModel.loadItems() }) { Text("Retry") }
                        }
                    }
                }

                else -> {
                    val pagerState = rememberPagerState(
                        initialPage = uiState.selectedTab.ordinal,
                        pageCount = { ItemTypeTab.entries.size },
                    )
                    val scope = rememberCoroutineScope()

                    // Keep the ViewModel's selected tab in sync with the pager
                    // (so swiping updates which type a logged wear belongs to).
                    LaunchedEffect(pagerState.currentPage) {
                        viewModel.selectTab(ItemTypeTab.entries[pagerState.currentPage])
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        WardrobeTabs(
                            selectedIndex = pagerState.currentPage,
                            counts = listOf(uiState.shirts.size, uiState.pants.size),
                            onSelect = { index ->
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                        )

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val tab = ItemTypeTab.entries[page]
                            val items = if (tab == ItemTypeTab.SHIRTS) uiState.shirts else uiState.pants

                            if (items.isEmpty()) {
                                EmptyWardrobe(label = tab.label.lowercase())
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 8.dp,
                                        bottom = 96.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(items, key = { it.id }) { item ->
                                        ItemCell(
                                            item = item,
                                            imageModel = viewModel.buildImageRequest(item),
                                            onTap = { viewModel.requestMarkWorn(item) },
                                            onLongPress = { viewModel.requestDelete(item) },
                                            onInfoTap = { onItemDetail(item.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SyncIndicator(
                status = uiState.syncStatus,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            )
        }
    }
}

/**
 * Small pill showing the season inferred from the last week's wears
 * (only rendered when every tagged item worn that week agrees on one season).
 */
@Composable
private fun CurrentSeasonBadge(season: Season) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (season == Season.WINTER) Icons.Outlined.AcUnit else Icons.Outlined.WbSunny,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                season.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** Pill-style segmented control driving (and driven by) the pager. */
@Composable
private fun WardrobeTabs(
    selectedIndex: Int,
    counts: List<Int>,
    onSelect: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            ItemTypeTab.entries.forEachIndexed { index, tab ->
                val selected = selectedIndex == index
                val pillColor by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    label = "tabPill",
                )
                val textColor by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "tabText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(pillColor)
                        .clickable { onSelect(index) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${tab.label} · ${counts[index]}",
                        style = MaterialTheme.typography.labelLarge,
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyWardrobe(label: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Outlined.Checkroom,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "No $label yet",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Snap a photo to start tracking your wardrobe",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Pulsing placeholder cards shown while the wardrobe loads from cache/network. */
@Composable
private fun LoadingPlaceholderGrid() {
    val pulse by rememberInfiniteTransition(label = "placeholderPulse").animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "placeholderAlpha",
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        items(6) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .alpha(pulse)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

@Composable
private fun SyncIndicator(status: SyncStatus, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        shadowElevation = 2.dp,
    ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            when (status) {
                SyncStatus.SYNCING -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                SyncStatus.SYNCED -> Icon(
                    Icons.Default.Check,
                    contentDescription = "Up to date",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                SyncStatus.FAILED -> Icon(
                    Icons.Default.CloudOff,
                    contentDescription = "Sync failed",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemCell(
    item: ItemListEntry,
    imageModel: Any,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onInfoTap: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "pressScale")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress,
            ),
    ) {
        AsyncImage(
            model = imageModel,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        // Bottom scrim keeps the overlaid stats readable on any photo.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                "Worn ${item.wear_count}×",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(recencyColor(item.days_since_worn), CircleShape),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    lastWornLabel(item.days_since_worn),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }
        IconButton(
            onClick = onInfoTap,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(34.dp)
                .background(Color.Black.copy(alpha = 0.35f), CircleShape),
        ) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = "Item details",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        // Season badge: only shown for items explicitly tagged winter or summer.
        val season = Season.fromBackend(item.season)
        if (season != Season.ALL) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(28.dp)
                    .background(Color.Black.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (season == Season.WINTER) Icons.Outlined.AcUnit else Icons.Outlined.WbSunny,
                    contentDescription = season.label,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

// Color-codes how due an item is for a wear: green = worn recently,
// amber = a while ago, terracotta = neglected, gray = never worn.
private fun recencyColor(daysSince: Int?): Color = when {
    daysSince == null -> NeverWorn
    daysSince <= 7 -> WornRecently
    daysSince < 30 -> WornAWhileAgo
    else -> WornLongAgo
}

private fun lastWornLabel(daysSince: Int?): String = when {
    daysSince == null -> "Never worn"
    daysSince == 0 -> "Last worn today"
    daysSince == 1 -> "Last worn yesterday"
    daysSince < 30 -> "Last worn $daysSince days ago"
    else -> "Last worn 30+ days ago"
}
