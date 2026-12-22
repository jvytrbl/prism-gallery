@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.example.amoledgallery.ui.screens

import com.example.amoledgallery.ui.design.ThemedChipAction
import com.example.amoledgallery.ui.theme.onAccent
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.amoledgallery.data.vault.LockedEntry
import com.example.amoledgallery.data.vault.LockedFolderAuth
import com.example.amoledgallery.ui.design.DialogButton
import com.example.amoledgallery.ui.design.DialogButtonStyle
import com.example.amoledgallery.ui.design.ThemedButton
import com.example.amoledgallery.ui.design.ThemedDialog
import com.example.amoledgallery.ui.design.ThemedEmptyState
import com.example.amoledgallery.ui.design.ThemedTopBar
import com.example.amoledgallery.ui.design.blockTouchesBelow
import com.example.amoledgallery.ui.i18n.lockedStrings
import com.example.amoledgallery.ui.i18n.strings
import com.example.amoledgallery.ui.theme.LocalAppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whether the user has read the locked folder's warning; it is shown once, before the first use. */
object LockedFolderPrefs {
    private const val NAME = "locked_folder"
    private const val WARNING_READ = "warning_read"
    fun warningRead(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean(WARNING_READ, false)
    fun setWarningRead(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putBoolean(WARNING_READ, true).apply()
}

/** The warning about where locked files live and how they can be lost, with "I understand". */
@Composable
fun LockedFolderWarning(onAccept: () -> Unit, onDismiss: () -> Unit) {
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = lockedStrings.warningTitle,
        message = lockedStrings.warningMessage,
        buttons = listOf(
            DialogButton(strings.cancel, DialogButtonStyle.Cancel, onClick = onDismiss),
            DialogButton(lockedStrings.understood, DialogButtonStyle.Primary, onClick = onAccept),
        ),
    )
}

/** Blocks screenshots and screen recording (and the recent-apps preview) while it is shown. */
@Composable
fun SecureScreen() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * The locked folder. Locked, it shows only a lock and "Unlock" (the system prompt: fingerprint or screen lock).
 * Unlocked, a grid of the locked photos and videos; a tap opens one full size, with "Unlock & move back" and
 * "Delete". It locks again when left or when the app goes to the background, and screenshots are blocked throughout.
 */
@Composable
fun LockedFolderScreen(
    unlocked: Boolean,
    entries: List<LockedEntry>,
    moving: Float?,
    onBack: () -> Unit,
    onUnlocked: () -> Unit,
    onLock: () -> Unit,
    loadThumbnail: suspend (LockedEntry) -> Bitmap?,
    openFile: suspend (LockedEntry) -> File?,
    onMoveBack: (LockedEntry) -> Unit,
    onDelete: (LockedEntry) -> Unit,
    modifier: Modifier = Modifier,
    /** Screenshot tests only: no system prompt, no stored settings, no window flags. */
    preview: Boolean = false,
    /** What "Add" offers to pick from (the gallery's photos and videos), and what to do with the picked ones. */
    pickable: List<com.example.amoledgallery.model.MediaItem> = emptyList(),
    onAdd: (List<com.example.amoledgallery.model.MediaItem>) -> Unit = {},
    initiallyPicking: Boolean = false,
    /** Several at once: move back or delete the ticked files; progress (0..1) while moving back. */
    onMoveBackMany: (List<LockedEntry>) -> Unit = {},
    onDeleteMany: (List<LockedEntry>) -> Unit = {},
    restoring: Float? = null,
    initialSelection: Set<String>? = null,
) {
    val context = LocalContext.current
    val palette = LocalAppTheme.current.palette
    if (!preview) SecureScreen()

    // Lock as soon as the app leaves the screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lockNow by rememberUpdatedState(onLock)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) lockNow() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var warningRead by remember { mutableStateOf(preview || LockedFolderPrefs.warningRead(context)) }
    val canUnlock = remember { preview || LockedFolderAuth.canUnlock(context) }
    fun unlock() {
        LockedFolderAuth.prompt(context, lockedStrings.promptTitle, lockedStrings.promptSubtitle) { ok -> if (ok) onUnlocked() }
    }
    // Ask straight away when opened (once the warning has been read).
    LaunchedEffect(warningRead) { if (!preview && warningRead && canUnlock && !unlocked) unlock() }

    var viewing by remember { mutableStateOf<LockedEntry?>(null) }
    BackHandler(enabled = viewing != null) { viewing = null }
    var picking by remember { mutableStateOf(initiallyPicking) }
    // null = not picking several; otherwise the ticked ids (possibly none yet).
    var selection by remember { mutableStateOf(initialSelection) }
    var confirmDeleteMany by remember { mutableStateOf(false) }
    BackHandler(enabled = selection != null && viewing == null) { selection = null }
    // Files that left the folder drop out of the selection; locking or emptying it ends picking.
    LaunchedEffect(entries, unlocked) {
        selection?.let { current ->
            val ids = entries.mapTo(HashSet()) { it.id }
            selection = if (!unlocked || entries.isEmpty()) null else current.filterTo(HashSet()) { it in ids }
        }
    }
    val selected = selection?.let { ids -> entries.filter { it.id in ids } }.orEmpty()
    val language = LocalAppTheme.current.language
    val compactActions = unlocked &&
        (language == com.example.amoledgallery.ui.theme.DesignLanguage.IOS_LIQUID_GLASS ||
            language == com.example.amoledgallery.ui.theme.DesignLanguage.GOOGLE_EXPRESSIVE)
    val topBarHaze = remember { dev.chrisbanes.haze.HazeState() }
    // The top bar's actions: while picking, select all / cancel; otherwise select, add and lock.
    fun lockedActions(): List<Triple<String, Color, () -> Unit>> = when {
        !unlocked -> emptyList()
        selection != null -> {
            val all = selected.size == entries.size
            listOf(
                Triple(if (all) strings.deselectAllItems else strings.selectAllItems, palette.accent) {
                    selection = if (all) emptySet() else entries.mapTo(HashSet()) { it.id }
                },
                Triple(strings.cancel, palette.textMuted) { selection = null },
            )
        }
        else -> buildList {
            if (entries.isNotEmpty()) add(Triple(strings.select, palette.accent) { selection = emptySet() })
            add(Triple(lockedStrings.add, palette.accent) { picking = true })
            add(Triple(lockedStrings.lock, palette.accent) { onLock() })
        }
    }
    BackHandler(enabled = picking) { picking = false }
    // An entry that was moved back or deleted closes its viewer.
    LaunchedEffect(entries) { if (viewing != null && entries.none { it.id == viewing?.id }) viewing = null }

    Box(modifier = modifier.fillMaxSize()) {
        com.example.amoledgallery.ui.design.HazeSource(topBarHaze, Modifier.fillMaxSize()) {
        when {
            !unlocked -> LockedState(canUnlock = canUnlock, onUnlock = { if (!warningRead) Unit else unlock() })
            entries.isEmpty() -> ThemedEmptyState(icon = Icons.Rounded.Lock, title = lockedStrings.emptyTitle, message = lockedStrings.emptyMessage)
            else -> LockedGrid(
                entries = entries,
                loadThumbnail = loadThumbnail,
                selection = selection,
                bottomSpace = if (selected.isNotEmpty()) 104.dp else 24.dp,
                topSpace = if (compactActions) 112.dp else 84.dp,
                onOpen = { entry ->
                    val current = selection
                    if (current != null) {
                        selection = if (entry.id in current) current - entry.id else current + entry.id
                    } else {
                        viewing = entry
                    }
                },
                onHold = { entry -> selection = (selection ?: emptySet()) + entry.id },
            )
        }
        }

        ThemedTopBar(
            title = if (selection != null) strings.itemsSelected(selected.size) else lockedStrings.lockedFolder,
            subtitle = if (unlocked && entries.isNotEmpty() && selection == null) lockedStrings.items(entries.size) else null,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
            hazeState = topBarHaze,
            // iOS and Material centre or enlarge their title, so the actions beside it would squeeze it; they
            // get a second row of chips instead (as in Recently deleted).
            secondaryActions = if (compactActions) {
                {
                    lockedActions().forEach { (label, color, action) -> ThemedChipAction(label, color, action, topBarHaze) }
                }
            } else {
                null
            },
        ) {
            if (!compactActions) lockedActions().forEach { (label, color, action) -> TopBarTextAction(label, color, action) }
        }

        // Move back or delete just what is ticked.
        if (unlocked && selected.isNotEmpty() && restoring == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ThemedButton(
                    text = lockedStrings.moveBackCount(selected.size),
                    onClick = {
                        onMoveBackMany(selected)
                        selection = null
                    },
                    modifier = Modifier.weight(1.3f),
                )
                ThemedButton(
                    text = lockedStrings.deleteCount(selected.size),
                    onClick = { confirmDeleteMany = true },
                    style = DialogButtonStyle.Destructive,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (picking && unlocked) {
            LockedPicker(
                items = pickable,
                onCancel = { picking = false },
                onMove = { picked ->
                    picking = false
                    onAdd(picked)
                },
            )
        }

        viewing?.let { entry ->
            LockedViewer(entry, openFile, onClose = { viewing = null }, onMoveBack = onMoveBack, onDelete = onDelete)
        }

        if (restoring != null) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).blockTouchesBelow(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 48.dp)) {
                    com.example.amoledgallery.ui.design.ThemedProgressBar(progress = restoring, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(lockedStrings.movingBack, color = Color.White, fontSize = 15.sp)
                }
            }
        }

        if (moving != null) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).blockTouchesBelow(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = palette.accent)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(lockedStrings.moving, color = Color.White, fontSize = 15.sp)
                }
            }
        }
    }

    if (confirmDeleteMany) {
        ThemedDialog(
            onDismissRequest = { confirmDeleteMany = false },
            title = lockedStrings.deleteTitle,
            message = lockedStrings.deleteManyMessage(selected.size),
            buttons = listOf(
                DialogButton(strings.cancel, DialogButtonStyle.Cancel) { confirmDeleteMany = false },
                DialogButton(lockedStrings.delete, DialogButtonStyle.Destructive) {
                    confirmDeleteMany = false
                    onDeleteMany(selected)
                    selection = null
                },
            ),
        )
    }

    if (!warningRead) {
        LockedFolderWarning(
            onAccept = {
                LockedFolderPrefs.setWarningRead(context)
                warningRead = true
            },
            onDismiss = onBack,
        )
    }
}

@Composable
private fun LockedState(canUnlock: Boolean, onUnlock: () -> Unit) {
    val palette = LocalAppTheme.current.palette
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(88.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(42.dp))
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(lockedStrings.lockedFolder, color = palette.onBackground, fontSize = 22.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            if (canUnlock) lockedStrings.subtitle else lockedStrings.needsScreenLock,
            color = palette.textMuted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        if (canUnlock) {
            Spacer(modifier = Modifier.height(24.dp))
            ThemedButton(text = lockedStrings.unlock, onClick = onUnlock, modifier = Modifier.fillMaxWidth(0.7f))
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun LockedGrid(
    entries: List<LockedEntry>,
    loadThumbnail: suspend (LockedEntry) -> Bitmap?,
    selection: Set<String>?,
    bottomSpace: androidx.compose.ui.unit.Dp,
    topSpace: androidx.compose.ui.unit.Dp,
    onOpen: (LockedEntry) -> Unit,
    onHold: (LockedEntry) -> Unit,
) {
    val theme = LocalAppTheme.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = theme.shapes.gridHorizontalPadding, end = theme.shapes.gridHorizontalPadding,
            top = statusBarTop + topSpace, bottom = navigationBottom + bottomSpace,
        ),
        horizontalArrangement = Arrangement.spacedBy(theme.shapes.gridSpacing),
        verticalArrangement = Arrangement.spacedBy(theme.shapes.gridSpacing),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                lockedStrings.holdToSelect,
                color = theme.palette.textMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
        items(entries, key = { it.id }) { entry ->
            val thumb by produceState<Bitmap?>(null, entry.id) { value = loadThumbnail(entry) }
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(theme.shapes.gridItemCornerRadius))
                    .background(theme.palette.surface)
                    .combinedClickable(onClick = { onOpen(entry) }, onLongClick = { onHold(entry) }),
            ) {
                thumb?.let { Image(it.asImageBitmap(), entry.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                // Picking several: ticked tiles are dimmed with a filled check, the others show an empty ring.
                if (selection != null) {
                    val ticked = entry.id in selection
                    if (ticked) Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (ticked) theme.palette.accent else Color.Black.copy(alpha = 0.25f))
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (ticked) Icon(Icons.Rounded.Check, null, tint = theme.palette.onAccent, modifier = Modifier.size(16.dp))
                    }
                }
                if (entry.isVideo) {
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        val s = entry.durationMs / 1000
                        Text("%d:%02d".format(s / 60, s % 60), color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LockedViewer(
    entry: LockedEntry,
    openFile: suspend (LockedEntry) -> File?,
    onClose: () -> Unit,
    onMoveBack: (LockedEntry) -> Unit,
    onDelete: (LockedEntry) -> Unit,
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val file by produceState<File?>(null, entry.id) { value = openFile(entry) }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black).blockTouchesBelow()) {
        val f = file
        when {
            f == null -> Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(10.dp))
                Text(lockedStrings.opening, color = Color.White)
            }
            entry.isVideo -> {
                val player = remember(f) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(ExoMediaItem.fromUri(android.net.Uri.fromFile(f)))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(player) { onDispose { player.release() } }
                AndroidView(factory = { PlayerView(it).apply { this.player = player } }, modifier = Modifier.fillMaxSize())
            }
            else -> {
                val image by produceState<Bitmap?>(null, f) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { decoder, info, _ ->
                                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                val longest = maxOf(info.size.width, info.size.height)
                                if (longest > 3000) {
                                    val scale = 3000f / longest
                                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                                }
                            }
                        }.getOrNull()
                    }
                }
                var scale by remember { mutableFloatStateOf(1f) }
                var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                val zoom = rememberTransformableState { z, pan, _ ->
                    scale = (scale * z).coerceIn(1f, 5f)
                    offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
                }
                image?.let {
                    Image(
                        it.asImageBitmap(), entry.displayName, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().transformable(zoom).graphicsLayer {
                            scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier.statusBarsPadding().padding(8.dp).size(48.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, strings.close, tint = Color.White)
        }

        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemedButton(text = lockedStrings.moveBack, onClick = { onMoveBack(entry) }, modifier = Modifier.weight(1.4f))
            ThemedButton(text = lockedStrings.delete, onClick = { confirmDelete = true }, style = DialogButtonStyle.Destructive, modifier = Modifier.weight(1f))
        }
    }
    if (confirmDelete) {
        ThemedDialog(
            onDismissRequest = { confirmDelete = false },
            title = lockedStrings.deleteTitle,
            message = lockedStrings.deleteMessage,
            buttons = listOf(
                DialogButton(strings.cancel, DialogButtonStyle.Cancel) { confirmDelete = false },
                DialogButton(lockedStrings.delete, DialogButtonStyle.Destructive) {
                    confirmDelete = false
                    onDelete(entry)
                },
            ),
        )
    }
}

/** "Move to Locked folder" from anywhere (the viewer's menu, the Move sheet); null where it isn't offered. */
val LocalMoveToLockedFolder = androidx.compose.runtime.staticCompositionLocalOf<((List<com.example.amoledgallery.model.MediaItem>) -> Unit)?> { null }

/** Files waiting to be moved into the locked folder, once the checks of [LockedMoveHost] are passed. */
class LockedMoveRequest {
    var pending by mutableStateOf<List<com.example.amoledgallery.model.MediaItem>?>(null)
}

/**
 * Runs a [LockedMoveRequest]: without a screen lock it explains that one is needed; on first use it shows the
 * warning first; otherwise it hands the files to [onMove] right away. While files are being encrypted, [progress]
 * (0..1) shows as a dialog.
 */
@Composable
fun LockedMoveHost(request: LockedMoveRequest, progress: Float?, onMove: (List<com.example.amoledgallery.model.MediaItem>) -> Unit) {
    val context = LocalContext.current
    val items = request.pending
    if (items != null) {
        when {
            !LockedFolderAuth.canUnlock(context) -> ThemedDialog(
                onDismissRequest = { request.pending = null },
                title = lockedStrings.lockedFolder,
                message = lockedStrings.needsScreenLock,
                buttons = listOf(DialogButton(strings.close, DialogButtonStyle.Primary) { request.pending = null }),
            )
            !LockedFolderPrefs.warningRead(context) -> LockedFolderWarning(
                onAccept = {
                    LockedFolderPrefs.setWarningRead(context)
                    request.pending = null
                    onMove(items)
                },
                onDismiss = { request.pending = null },
            )
            else -> LaunchedEffect(items) {
                request.pending = null
                onMove(items)
            }
        }
    }
    if (progress != null) {
        ThemedDialog(onDismissRequest = {}, title = lockedStrings.moving, dismissible = false) {
            com.example.amoledgallery.ui.design.ThemedProgressBar(progress = progress, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * "Add": the gallery's photos and videos in a grid to tick, then "Move N items". The moved files are encrypted into
 * the folder and Android asks to delete the originals, as with every other way in.
 */
@Composable
private fun LockedPicker(
    items: List<com.example.amoledgallery.model.MediaItem>,
    onCancel: () -> Unit,
    onMove: (List<com.example.amoledgallery.model.MediaItem>) -> Unit,
) {
    val theme = LocalAppTheme.current
    val palette = theme.palette
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier = Modifier.fillMaxSize().background(palette.background).blockTouchesBelow()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = theme.shapes.gridHorizontalPadding, end = theme.shapes.gridHorizontalPadding,
                top = statusBarTop + 84.dp, bottom = navigationBottom + if (picked.isEmpty()) 24.dp else 104.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(theme.shapes.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(theme.shapes.gridSpacing),
        ) {
            items(items, key = { it.id }, contentType = { "media_tile" }) { item ->
                com.example.amoledgallery.ui.components.MediaGridItem(
                    item = item,
                    onClick = { picked = if (item.id in picked) picked - item.id else picked + item.id },
                    isSelectionMode = true,
                    isSelected = item.id in picked,
                    modifier = Modifier.aspectRatio(1f),
                )
            }
        }
        ThemedTopBar(
            title = if (picked.isEmpty()) lockedStrings.pickTitle else strings.itemsSelected(picked.size),
            onBack = onCancel,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        if (picked.isNotEmpty()) {
            ThemedButton(
                text = lockedStrings.moveCount(picked.size),
                onClick = { onMove(items.filter { it.id in picked }) },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}
