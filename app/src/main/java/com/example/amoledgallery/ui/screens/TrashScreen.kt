package com.example.amoledgallery.ui.screens
import com.example.amoledgallery.ui.i18n.strings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import com.example.amoledgallery.ui.design.ThemedButton
import com.example.amoledgallery.ui.design.bottomBarContentPadding
import com.example.amoledgallery.ui.i18n.trashSelectionStrings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.components.MediaGridItem
import androidx.compose.ui.draw.clipToBounds
import com.example.amoledgallery.ui.design.DialogButton
import com.example.amoledgallery.ui.design.DialogButtonStyle
import com.example.amoledgallery.ui.design.ThemedChipAction
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.design.ThemedDialog
import com.example.amoledgallery.ui.design.ThemedEmptyState
import com.example.amoledgallery.ui.design.ThemedTopBar
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.destructive
import dev.chrisbanes.haze.HazeState
import com.example.amoledgallery.ui.design.HazeSource

/**
 * MediaStore trash. Tapping an item opens it in the fullscreen viewer (in its reduced trash mode, with
 * restore and delete permanently); everything can be restored or deleted at once through the top bar.
 * Holding an item, or "Select", starts picking several: taps then tick and untick, and the bar at the bottom
 * restores or deletes just those.
 */
@Composable
fun TrashScreen(
    trashedItems: List<MediaItem>,
    onBack: () -> Unit,
    onItemClick: (MediaItem, Int) -> Unit,
    onRestoreAll: () -> Unit,
    onEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier,
    onRestoreItems: (List<MediaItem>) -> Unit = {},
    onDeleteItems: (List<MediaItem>) -> Unit = {},
    initialSelection: Set<Long>? = null
) {
    var showEmptyConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    // null = not picking; otherwise the ticked ids (possibly none yet).
    var selection by remember { mutableStateOf(initialSelection) }
    val selecting = selection != null
    // Items that left the trash (restored or deleted, here or from the viewer) drop out of the selection.
    LaunchedEffect(trashedItems) {
        selection?.let { current ->
            val ids = trashedItems.mapTo(HashSet()) { it.id }
            selection = if (trashedItems.isEmpty()) null else current.filterTo(HashSet()) { it in ids }
        }
    }
    BackHandler(enabled = selecting) { selection = null }
    val selectedItems = selection?.let { ids -> trashedItems.filter { it.id in ids } }.orEmpty()
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val compactActions = trashedItems.isNotEmpty() &&
        (theme.language == DesignLanguage.GOOGLE_EXPRESSIVE || theme.language == DesignLanguage.IOS_LIQUID_GLASS)
    val trashHaze = remember { HazeState() }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = modifier.fillMaxSize()) {
        if (trashedItems.isEmpty()) {
            ThemedEmptyState(
                icon = Icons.Rounded.DeleteOutline,
                title = strings.trashEmpty,
                message = strings.trashEmptyMessage
            )
        } else {
            HazeSource(trashHaze, Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = theme.shapes.gridHorizontalPadding,
                        end = theme.shapes.gridHorizontalPadding,
                        top = statusBarTop + if (compactActions) 112.dp else 64.dp,
                        bottom = navigationBottom + if (selecting) 104.dp else 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(theme.shapes.gridSpacing),
                    verticalArrangement = Arrangement.spacedBy(theme.shapes.gridSpacing)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = strings.trashInfo + "\n" + trashSelectionStrings.holdToSelect,
                            color = palette.textMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }

                    // The regular media tile: the small cached thumbnail, cropped to a square, with the video
                    // badge. It records its position, so the viewer grows out of it.
                    items(trashedItems, key = { it.id }, contentType = { "media_tile" }) { item ->
                        MediaGridItem(
                            item = item,
                            onClick = {
                                val current = selection
                                if (current != null) {
                                    selection = if (item.id in current) current - item.id else current + item.id
                                } else {
                                    onItemClick(item, trashedItems.indexOf(item))
                                }
                            },
                            isSelectionMode = selecting,
                            isSelected = selection?.contains(item.id) == true,
                            onLongClick = { selection = (selection ?: emptySet()) + item.id },
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clipToBounds()
                        )
                    }
                }
            }
        }

        ThemedTopBar(
            title = if (selecting) strings.itemsSelected(selectedItems.size) else strings.trash,
            subtitle = if (trashedItems.isEmpty() || selecting) null else strings.items(trashedItems.size),
            onBack = onBack,
            hazeState = trashHaze,
            modifier = Modifier.align(Alignment.TopCenter),
            // iOS and Material center/size their title so that two text actions beside it would leave
            // no room for strings.trash; they get a compact second row instead.
            secondaryActions = if (compactActions) {
                {
                    if (selecting) {
                        val all = selectedItems.size == trashedItems.size
                        ThemedChipAction(
                            if (all) strings.deselectAllItems else strings.selectAllItems, palette.accent,
                            { selection = if (all) emptySet() else trashedItems.mapTo(HashSet()) { it.id } }, trashHaze
                        )
                        ThemedChipAction(strings.cancel, palette.textMuted, { selection = null }, trashHaze)
                    } else {
                        ThemedChipAction(strings.select, palette.accent, { selection = emptySet() }, trashHaze)
                        ThemedChipAction(strings.restore, palette.accent, onRestoreAll, trashHaze)
                        ThemedChipAction(strings.emptyAction, palette.destructive, { showEmptyConfirmDialog = true }, trashHaze)
                    }
                }
            } else {
                null
            }
        ) {
            if (trashedItems.isNotEmpty() && !compactActions) {
                if (selecting) {
                    val all = selectedItems.size == trashedItems.size
                    TopBarTextAction(if (all) strings.deselectAllItems else strings.selectAllItems, palette.accent) {
                        selection = if (all) emptySet() else trashedItems.mapTo(HashSet()) { it.id }
                    }
                    TopBarTextAction(strings.cancel, palette.textMuted) { selection = null }
                } else {
                    TopBarTextAction(strings.select, palette.accent) { selection = emptySet() }
                    TopBarTextAction(strings.restore, palette.accent, onRestoreAll)
                    TopBarTextAction(strings.emptyAction, palette.destructive) { showEmptyConfirmDialog = true }
                }
            }
        }

        // Restore or delete just what is ticked.
        if (selecting && selectedItems.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = bottomBarContentPadding(20.dp)),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThemedButton(
                    text = trashSelectionStrings.restoreCount(selectedItems.size),
                    onClick = {
                        onRestoreItems(selectedItems)
                        selection = null
                    },
                    modifier = Modifier.weight(1f)
                )
                ThemedButton(
                    text = trashSelectionStrings.deleteCount(selectedItems.size),
                    onClick = { showDeleteSelectedDialog = true },
                    style = DialogButtonStyle.Destructive,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showDeleteSelectedDialog) {
        ThemedDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            title = trashSelectionStrings.deleteSelectedTitle,
            message = trashSelectionStrings.deleteSelectedMessage(selectedItems.size),
            buttons = listOf(
                DialogButton(strings.cancel, DialogButtonStyle.Cancel) { showDeleteSelectedDialog = false },
                DialogButton(strings.deletePermanently, DialogButtonStyle.Destructive) {
                    showDeleteSelectedDialog = false
                    onDeleteItems(selectedItems)
                    selection = null
                }
            )
        )
    }

    if (showEmptyConfirmDialog) {
        ThemedDialog(
            onDismissRequest = { showEmptyConfirmDialog = false },
            title = strings.emptyTrashTitle,
            message = strings.emptyTrashMessage(trashedItems.size),
            buttons = listOf(
                DialogButton(strings.cancel, DialogButtonStyle.Cancel) { showEmptyConfirmDialog = false },
                DialogButton(strings.emptyAction, DialogButtonStyle.Destructive) {
                    showEmptyConfirmDialog = false
                    onEmptyTrash()
                }
            )
        )
    }
}

@Composable
internal fun TopBarTextAction(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text = text,
        color = color,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}
