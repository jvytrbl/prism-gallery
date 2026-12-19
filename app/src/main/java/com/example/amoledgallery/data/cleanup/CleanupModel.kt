package com.example.amoledgallery.data.cleanup

import androidx.compose.runtime.Immutable
import com.example.amoledgallery.model.MediaItem

/** The sections of the clean-up screen, in the order they are shown. */
enum class CleanupCategory(val grouped: Boolean) {
    /** Files that are byte for byte the same. */
    EXACT_COPIES(grouped = true),
    /** Photos of the same scene taken within minutes: bursts and near-repeats. */
    SIMILAR(grouped = true),
    /** Photos without any sharp part. */
    BLURRY(grouped = false),
    /** Screenshots older than [CleanupRules.OLD_SCREENSHOT_DAYS] days. */
    OLD_SCREENSHOTS(grouped = false),
    /** The videos that take up the most space. */
    BIG_VIDEOS(grouped = false),
}

/** A set of alike files; the first is the one suggested to keep. */
@Immutable
data class CleanupGroup(val items: List<MediaItem>)

/** One section's findings. Grouped sections fill [groups]; the others [items]. */
@Immutable
data class CleanupSection(
    val category: CleanupCategory,
    val groups: List<CleanupGroup> = emptyList(),
    val items: List<MediaItem> = emptyList(),
) {
    /** Every file in the section, once. */
    val allItems: List<MediaItem> get() = if (category.grouped) groups.flatMap { it.items } else items

    val isEmpty: Boolean get() = groups.isEmpty() && items.isEmpty()

    /** What is ticked straight after a scan: the extra copies and the weaker shots of a burst; nothing else. */
    fun suggestedSelection(): Set<Long> =
        if (category.grouped) groups.flatMap { g -> g.items.drop(1).map { it.id } }.toSet() else emptySet()

    /** The section without the given files; a set left with fewer than two is dropped. */
    fun without(ids: Set<Long>): CleanupSection = copy(
        groups = groups.mapNotNull { g -> g.items.filterNot { it.id in ids }.takeIf { it.size > 1 }?.let(::CleanupGroup) },
        items = items.filterNot { it.id in ids },
    )
}

/** How far a scan has got, for the progress line. */
data class CleanupProgress(val phase: Phase, val checked: Int, val total: Int) {
    enum class Phase { COMPARING_FILES, LOOKING_AT_PHOTOS }
}
