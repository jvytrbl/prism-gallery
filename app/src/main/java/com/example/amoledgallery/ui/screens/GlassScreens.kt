package com.example.amoledgallery.ui.screens
import androidx.compose.material.icons.rounded.Lock
import com.example.amoledgallery.ui.i18n.lockedStrings
import com.example.amoledgallery.ui.i18n.cleanupStrings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.amoledgallery.ui.design.glass
import com.example.amoledgallery.ui.design.glassmorphismCard
import com.example.amoledgallery.ui.design.pressScale
import com.example.amoledgallery.ui.i18n.displayLabel
import com.example.amoledgallery.ui.i18n.strings
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.isLight
import com.example.amoledgallery.ui.theme.onAccent
import com.example.amoledgallery.ui.viewmodel.GalleryTab
import com.example.amoledgallery.ui.viewmodel.MediaFilter
import dev.chrisbanes.haze.HazeState

/** Height the Pictures grid reserves under the floating glass header (below the status bar). */
internal val GLASS_HEADER_HEIGHT: Dp = 148.dp

// ---------------------------------------------------------------------------------------------
// Pictures: a floating glass card with the title, quick actions and the filter chips.
// ---------------------------------------------------------------------------------------------

@Composable
internal fun GlassPicturesHeader(
    title: String,
    subtitle: String,
    hazeState: HazeState?,
    selectedFilter: MediaFilter,
    onFilterSelected: ((MediaFilter) -> Unit)?,
    onOpenOptions: (Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppTheme.current.palette
    val context = LocalContext.current
    val light = palette.isLight
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .glass(RoundedCornerShape(28.dp), state = hazeState)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = palette.onBackground, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = palette.textMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            GlassCircleButton(
                icon = if (light) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                contentDescription = if (light) strings.dark else strings.light,
                onClick = { switchPaletteBrightness(context, !light) }
            )
            Spacer(modifier = Modifier.width(8.dp))
            var anchor by remember { mutableStateOf<Rect?>(null) }
            GlassCircleButton(
                icon = Icons.Rounded.MoreHoriz,
                contentDescription = strings.options,
                onClick = { onOpenOptions(anchor) },
                modifier = Modifier.onGloballyPositioned { anchor = it.boundsInRoot() }
            )
        }
        if (onFilterSelected != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MediaFilter.entries.forEach { filter ->
                    GlassChip(filter.displayLabel, selected = filter == selectedFilter) { onFilterSelected(filter) }
                }
            }
        }
    }
}

@Composable
private fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalAppTheme.current.palette
    val background by animateColorAsState(
        if (selected) palette.accent else palette.onBackground.copy(alpha = 0.08f),
        label = "glass_chip_bg"
    )
    val content by animateColorAsState(if (selected) palette.onAccent else palette.onBackground, label = "glass_chip_fg")
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 34.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = content, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
internal fun GlassCircleButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppTheme.current.palette
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .size(44.dp)
            .clip(CircleShape)
            .background(palette.onBackground.copy(alpha = 0.08f))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = palette.onBackground, modifier = Modifier.size(22.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Albums: the same floating glass card as Pictures, and album covers with a frosted caption.
// ---------------------------------------------------------------------------------------------

/** Height the album list reserves under the floating glass header (below the status bar). */
internal val GLASS_ALBUMS_HEADER_HEIGHT: Dp = 100.dp

@Composable
internal fun GlassAlbumsHeader(
    title: String,
    subtitle: String,
    hazeState: HazeState?,
    onSearch: () -> Unit,
    onCreate: () -> Unit,
    onMenu: (Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppTheme.current.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .glass(RoundedCornerShape(28.dp), state = hazeState)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.onBackground, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = palette.textMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        GlassCircleButton(Icons.Rounded.Search, strings.searchAlbums, onSearch)
        Spacer(modifier = Modifier.width(8.dp))
        GlassCircleButton(Icons.Rounded.Add, strings.newAlbum, onCreate)
        Spacer(modifier = Modifier.width(8.dp))
        var anchor by remember { mutableStateOf<Rect?>(null) }
        GlassCircleButton(
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = strings.options,
            onClick = { onMenu(anchor) },
            modifier = Modifier.onGloballyPositioned { anchor = it.boundsInRoot() }
        )
    }
}

/**
 * An album cover with its name and count on a frosted caption floating over the bottom of the photo.
 * [clickModifier] is the album list's own click/long-press handling, applied inside the clip like the iOS tile.
 */
@Suppress("ModifierParameter")
@Composable
internal fun GlassAlbumTile(
    name: String,
    countText: String,
    compact: Boolean,
    interaction: MutableInteractionSource,
    clickModifier: Modifier,
    modifier: Modifier = Modifier,
    cover: @Composable (androidx.compose.ui.graphics.Shape) -> Unit
) {
    val palette = LocalAppTheme.current.palette
    val shape = RoundedCornerShape(if (compact) 16.dp else 24.dp)
    val captionShape = RoundedCornerShape(if (compact) 11.dp else 16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.95f)
            .clip(shape)
            .then(clickModifier)
    ) {
        cover(shape)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(if (compact) 5.dp else 8.dp)
                .glassmorphismCard(captionShape)
                .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 5.dp else 8.dp)
        ) {
            Text(name, color = palette.onBackground, fontSize = if (compact) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!compact) Text(countText, color = palette.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tab bar: one floating glass pill. The active tab is filled with the accent; Menu is icon-only.
// ---------------------------------------------------------------------------------------------

@Composable
internal fun GlassBottomBar(currentTab: GalleryTab, onTabSelected: (GalleryTab) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Box(modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .glass(CircleShape)
                .height(62.dp)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GalleryTab.entries.forEach { tab ->
                GlassTab(tab, selected = tab == currentTab) {
                    if (tab != currentTab) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTabSelected(tab)
                }
            }
        }
    }
}

@Composable
private fun GlassTab(tab: GalleryTab, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalAppTheme.current.palette
    val label = when (tab) {
        GalleryTab.BILDER -> strings.tabPictures
        GalleryTab.ALBEN -> strings.tabAlbums
        GalleryTab.MENU -> strings.tabMenu
    }
    val icon = when (tab) {
        GalleryTab.BILDER -> if (selected) Icons.Rounded.Image else Icons.Outlined.Image
        GalleryTab.ALBEN -> if (selected) Icons.Rounded.Collections else Icons.Outlined.Collections
        GalleryTab.MENU -> Icons.Rounded.Menu
    }
    // The Menu tab only shows its label while it is the open tab.
    val showLabel = tab != GalleryTab.MENU || selected
    val background by animateColorAsState(if (selected) palette.accent else Color.Transparent, label = "glass_tab_bg")
    val content by animateColorAsState(if (selected) palette.onAccent else palette.onBackground.copy(alpha = 0.78f), label = "glass_tab_fg")
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .pressScale(interaction)
            .fillMaxHeight()
            .clip(CircleShape)
            .background(background)
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))
            .padding(horizontal = if (showLabel) 18.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(22.dp))
        if (showLabel) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, color = content, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Menu: three shortcut tiles, the storage card and the settings rows.
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ColumnScope.GlassMenuContent(
    favoriteCount: Int,
    trashedCount: Int,
    internalFreeBytes: Long,
    internalTotalBytes: Long,
    appVersionName: String,
    onOpenFavorites: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenLockedFolder: () -> Unit = {},
    onOpenDesign: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenInfo: () -> Unit
) {
    val palette = LocalAppTheme.current.palette
    // Equal-height tiles, whichever label wraps onto two lines.
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassTile(Icons.Rounded.Favorite, strings.favorites, "$favoriteCount", onOpenFavorites, Modifier.weight(1f).fillMaxHeight())
        GlassTile(Icons.Rounded.Delete, strings.recentlyDeleted, "$trashedCount", onOpenTrash, Modifier.weight(1f).fillMaxHeight())
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassTile(Icons.Rounded.CleaningServices, cleanupStrings.cleanUp, null, onOpenDuplicates, Modifier.weight(1f).fillMaxHeight())
        GlassTile(Icons.Rounded.Lock, lockedStrings.lockedFolder, null, onOpenLockedFolder, Modifier.weight(1f).fillMaxHeight())
    }

    // Storage: used share of the device storage as an accent bar.
    val used = if (internalTotalBytes > 0) (1f - internalFreeBytes.toFloat() / internalTotalBytes).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassmorphismCard(RoundedCornerShape(26.dp))
            .clickable(onClick = onOpenStorage)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings.storage, color = palette.onBackground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = palette.textMuted, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            if (internalTotalBytes > 0) strings.freeOf(formatStorageSize(internalFreeBytes), formatStorageSize(internalTotalBytes)) else strings.unknown,
            color = palette.textMuted,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(palette.onBackground.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(used)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(palette.accent)
            )
        }
    }

    Column(modifier = Modifier.fillMaxWidth().glassmorphismCard(RoundedCornerShape(26.dp))) {
        GlassRow(Icons.Rounded.Palette, strings.appearance, null, onOpenDesign)
        GlassRowDivider()
        GlassRow(Icons.Rounded.Settings, strings.settings, null, onOpenSettings)
        GlassRowDivider()
        GlassRow(Icons.Rounded.Info, strings.info, appVersionName.ifBlank { null }, onOpenInfo)
    }
}

@Composable
private fun GlassTile(icon: ImageVector, label: String, value: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppTheme.current.palette
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressScale(interaction, 0.96f)
            .glassmorphismCard(RoundedCornerShape(22.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(14.dp)
    ) {
        GlassIconSquare(icon)
        Spacer(modifier = Modifier.height(14.dp))
        Text(label, color = palette.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
        Text(value ?: " ", color = palette.textMuted, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun GlassRow(icon: ImageVector, title: String, value: String?, onClick: () -> Unit) {
    val palette = LocalAppTheme.current.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconSquare(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Text(title, color = palette.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, color = palette.textMuted, fontSize = 14.sp, maxLines = 1)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = palette.textMuted, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun GlassRowDivider() {
    val palette = LocalAppTheme.current.palette
    Box(
        modifier = Modifier
            .padding(start = 64.dp, end = 14.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.onBackground.copy(alpha = 0.08f))
    )
}

/** The accent-tinted rounded square behind menu icons. */
@Composable
private fun GlassIconSquare(icon: ImageVector) {
    val palette = LocalAppTheme.current.palette
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(palette.accent.copy(alpha = if (palette.isLight) 0.16f else 0.20f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = palette.accent, modifier = Modifier.size(20.dp))
    }
}

/**
 * Glassmorphism's month header above each month of photos: the month in bold, the year beside it in a light
 * weight of the accent colour, and the number of items on the right, so the grid reads like chapters.
 */
@Composable
fun GlassMonthHeader(timestampSeconds: Long, count: Int, modifier: Modifier = Modifier) {
    val palette = LocalAppTheme.current.palette
    val locale = com.example.amoledgallery.ui.i18n.LanguageState.locale
    val date = java.util.Date(timestampSeconds * 1000L)
    val month = java.text.SimpleDateFormat("LLLL", locale).format(date).replaceFirstChar { it.titlecase(locale) }
    val year = java.text.SimpleDateFormat("yyyy", locale).format(date)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = androidx.compose.ui.text.buildAnnotatedString {
                withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = palette.onBackground)) { append(month) }
                append("  ")
                withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Light, color = palette.accent)) { append(year) }
            },
            fontSize = 26.sp,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = strings.items(count),
            color = palette.textMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}
