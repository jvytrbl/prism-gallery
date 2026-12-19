package com.example.amoledgallery.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.amoledgallery.data.cleanup.CleanupCategory
import com.example.amoledgallery.data.cleanup.CleanupGroup
import com.example.amoledgallery.data.cleanup.CleanupProgress
import com.example.amoledgallery.data.cleanup.CleanupSection
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.components.thumbnailRequest
import com.example.amoledgallery.ui.design.DialogButton
import com.example.amoledgallery.ui.design.DialogButtonStyle
import com.example.amoledgallery.ui.design.HazeSource
import com.example.amoledgallery.ui.design.ThemedButton
import com.example.amoledgallery.ui.design.ThemedDialog
import com.example.amoledgallery.ui.design.ThemedEmptyState
import com.example.amoledgallery.ui.design.ThemedProgressBar
import com.example.amoledgallery.ui.design.ThemedTopBar
import com.example.amoledgallery.ui.design.bottomBarContentPadding
import com.example.amoledgallery.ui.design.glassmorphismCard
import com.example.amoledgallery.ui.i18n.cleanupStrings
import com.example.amoledgallery.ui.i18n.readableSize
import com.example.amoledgallery.ui.i18n.strings
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.destructive
import com.example.amoledgallery.ui.theme.onAccent
import dev.chrisbanes.haze.HazeState

/**
 * Clean up: an overview of five sections (exact copies, similar shots, blurry photos, old screenshots, biggest
 * videos), each opening into its findings. A tap ticks or unticks a file, a long press shows it larger, and the
 * ticked files of the open section go to Recently deleted together, where they can still be restored.
 */
@Composable
fun CleanupScreen(
    sections: List<CleanupSection>,
    selection: Map<CleanupCategory, Set<Long>>,
    progress: CleanupProgress?,
    scanned: Boolean,
    onBack: () -> Unit,
    onToggle: (CleanupCategory, Long) -> Unit,
    onSetSelection: (CleanupCategory, Set<Long>) -> Unit,
    onRescan: () -> Unit,
    onTrash: (CleanupCategory) -> Unit,
    modifier: Modifier = Modifier,
    initialSection: CleanupCategory? = null,
) {
    val palette = LocalAppTheme.current.palette
    val haze = remember { HazeState() }
    var openName by rememberSaveable { mutableStateOf(initialSection?.name) }
    val open = sections.firstOrNull { it.category.name == openName }
    var preview by remember { mutableStateOf<MediaItem?>(null) }
    var confirm by remember { mutableStateOf(false) }

    BackHandler(enabled = open != null && preview == null) { openName = null }
    // Everything in the open section went to the trash: back to the overview.
    LaunchedEffect(open?.isEmpty) { if (open?.isEmpty == true) openName = null }
    BackHandler(enabled = preview != null) { preview = null }

    val ticked = open?.let { section -> section.allItems.filter { it.id in selection[section.category].orEmpty() }.distinctBy { it.id } }.orEmpty()
    val tickedBytes = ticked.sumOf { it.size }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            progress != null -> CleanupScanning(progress)
            !scanned && sections.isEmpty() -> Unit
            sections.all { it.isEmpty } -> ThemedEmptyState(
                icon = Icons.Rounded.CleaningServices,
                title = cleanupStrings.allClean,
                message = cleanupStrings.allCleanMessage,
            )
            open == null -> HazeSource(haze, Modifier.fillMaxSize()) {
                CleanupOverview(sections, onOpen = { openName = it.name })
            }
            else -> HazeSource(haze, Modifier.fillMaxSize()) {
                CleanupSectionPage(
                    section = open,
                    selected = selection[open.category].orEmpty(),
                    bottomSpace = if (ticked.isNotEmpty()) 132.dp else 32.dp,
                    onToggle = { onToggle(open.category, it) },
                    onPreview = { preview = it },
                )
            }
        }

        ThemedTopBar(
            title = open?.let { cleanupStrings.title(it.category) } ?: cleanupStrings.cleanUp,
            subtitle = open?.let { section -> cleanupStrings.found(section.allItems.size, readableSize(section.allItems.sumOf { it.size })) },
            onBack = { if (open != null) openName = null else onBack() },
            hazeState = haze,
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            when {
                progress != null -> Unit
                open == null -> TopBarTextAction(strings.rescan, palette.accent, onRescan)
                !open.category.grouped && !open.isEmpty -> {
                    val all = open.items.mapTo(HashSet()) { it.id }
                    val everything = selection[open.category].orEmpty().containsAll(all)
                    TopBarTextAction(
                        if (everything) cleanupStrings.selectNone else cleanupStrings.selectAll,
                        palette.accent,
                    ) { onSetSelection(open.category, if (everything) emptySet() else all) }
                }
            }
        }

        if (open != null && ticked.isNotEmpty() && progress == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = bottomBarContentPadding(20.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = cleanupStrings.frees(ticked.size, readableSize(tickedBytes)),
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                ThemedButton(
                    text = cleanupStrings.moveToTrash(ticked.size),
                    onClick = { confirm = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        preview?.let { item -> CleanupPreview(item) { preview = null } }
    }

    if (confirm && open != null) {
        // Whole sets ticked would keep nothing of them, so the message says as much.
        val selected = selection[open.category].orEmpty()
        val wholeSets = open.groups.count { group -> group.items.all { it.id in selected } }
        ThemedDialog(
            onDismissRequest = { confirm = false },
            title = cleanupStrings.confirmTitle,
            message = if (wholeSets > 0) {
                cleanupStrings.confirmMessageWholeSets(ticked.size, wholeSets)
            } else {
                cleanupStrings.confirmMessage(ticked.size, readableSize(tickedBytes))
            },
            buttons = listOf(
                DialogButton(strings.cancel, DialogButtonStyle.Cancel) { confirm = false },
                DialogButton(cleanupStrings.confirmButton, DialogButtonStyle.Destructive) {
                    confirm = false
                    onTrash(open.category)
                },
            ),
        )
    }
}

private fun CleanupCategory.icon(): ImageVector = when (this) {
    CleanupCategory.EXACT_COPIES -> Icons.Rounded.ContentCopy
    CleanupCategory.SIMILAR -> Icons.Rounded.BurstMode
    CleanupCategory.BLURRY -> Icons.Rounded.BlurOn
    CleanupCategory.OLD_SCREENSHOTS -> Icons.Rounded.Screenshot
    CleanupCategory.BIG_VIDEOS -> Icons.Rounded.VideoLibrary
}

/** A card surface in the current style: frosted glass, or the palette's surface colour. */
@Composable
private fun Modifier.cleanupCard(shape: Shape): Modifier {
    val theme = LocalAppTheme.current
    return if (theme.glass) glassmorphismCard(shape) else clip(shape).background(theme.palette.surface)
}

@Composable
private fun CleanupScanning(progress: CleanupProgress) {
    val palette = LocalAppTheme.current.palette
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(cleanupStrings.phase(progress.phase), color = palette.onBackground, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(16.dp))
        ThemedProgressBar(
            progress = if (progress.total > 0) progress.checked.toFloat() / progress.total else 0f,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(cleanupStrings.progress(progress.checked, progress.total), color = palette.textMuted, fontSize = 14.sp)
    }
}

@Composable
private fun CleanupOverview(sections: List<CleanupSection>, onOpen: (CleanupCategory) -> Unit) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusBarTop + 84.dp, bottom = navigationBottom + 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(sections.size, key = { sections[it].category.name }) { index ->
            CleanupSectionCard(sections[index], onClick = { onOpen(sections[index].category) })
        }
    }
}

@Composable
private fun CleanupSectionCard(section: CleanupSection, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val context = LocalContext.current
    val all = section.allItems
    val shape = RoundedCornerShape(theme.shapes.cardCornerRadius.coerceAtLeast(16.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cleanupCard(shape)
            .clickable(enabled = !section.isEmpty, onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(section.category.icon(), contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    cleanupStrings.title(section.category),
                    color = palette.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = if (section.isEmpty) cleanupStrings.nothingFound
                    else cleanupStrings.found(all.size, readableSize(all.sumOf { it.size })),
                    color = palette.textMuted,
                    fontSize = 13.sp,
                )
            }
            if (!section.isEmpty) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textMuted)
            }
        }
        if (!section.isEmpty) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                all.take(4).forEach { item ->
                    AsyncImage(
                        model = remember(item.id) { thumbnailRequest(context, item) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface),
                    )
                }
                repeat((4 - all.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CleanupSectionPage(
    section: CleanupSection,
    selected: Set<Long>,
    bottomSpace: androidx.compose.ui.unit.Dp,
    onToggle: (Long) -> Unit,
    onPreview: (MediaItem) -> Unit,
) {
    val palette = LocalAppTheme.current.palette
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val columns = 3
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusBarTop + 84.dp, bottom = navigationBottom + bottomSpace),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "about", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = cleanupStrings.explanation(section.category) + "\n" + cleanupStrings.holdToPreview,
                color = palette.textMuted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (section.category.grouped) {
            section.groups.forEachIndexed { index, group ->
                item(key = "head-$index-${group.items.first().id}", span = { GridItemSpan(maxLineSpan) }) {
                    CleanupGroupHeader(group, first = index == 0)
                }
                group.items.forEachIndexed { position, item ->
                    item(key = "g$index-${item.id}") {
                        CleanupTile(
                            item = item,
                            ticked = item.id in selected,
                            keptLabel = position == 0 && item.id !in selected,
                            onClick = { onToggle(item.id) },
                            onLongClick = { onPreview(item) },
                        )
                    }
                }
            }
        } else {
            section.items.forEach { item ->
                item(key = item.id) {
                    CleanupTile(
                        item = item,
                        ticked = item.id in selected,
                        keptLabel = false,
                        onClick = { onToggle(item.id) },
                        onLongClick = { onPreview(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupGroupHeader(group: CleanupGroup, first: Boolean) {
    val palette = LocalAppTheme.current.palette
    val firstItem = group.items.first()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            cleanupStrings.setOf(group.items.size),
            color = palette.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${readableSize(group.items.sumOf { it.size })} · ${firstItem.relativePath.trimEnd('/').ifBlank { firstItem.displayName }}",
            color = palette.textMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanupTile(
    item: MediaItem,
    ticked: Boolean,
    keptLabel: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    val context = LocalContext.current
    val shape = RoundedCornerShape(theme.shapes.cardCornerRadius.coerceAtMost(14.dp))
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(palette.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = remember(item.id) { thumbnailRequest(context, item) },
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // A ticked file is the one that goes; it is dimmed so what stays stands out.
        if (ticked) Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (ticked) palette.destructive else Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            if (ticked) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(15.dp))
            }
        }
        val label = when {
            keptLabel -> cleanupStrings.keep
            item.isVideo -> readableSize(item.size)
            else -> null
        }
        if (label != null) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

/** The file larger, over everything; a tap anywhere closes it. */
@Composable
private fun CleanupPreview(item: MediaItem, onClose: () -> Unit) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = if (item.isVideo) remember(item.id) { thumbnailRequest(context, item) } else item.uri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(16.dp),
        )
    }
}
